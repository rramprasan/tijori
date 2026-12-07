package com.docvault.feature.documents.ui.edit

import android.app.Activity
import android.content.IntentSender
import android.net.Uri
import androidx.activity.result.ActivityResult
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.core.files.FileImportException
import com.docvault.core.files.PendingFile
import com.docvault.core.ocr.DocumentTextParser
import com.docvault.core.ocr.TextSuggestions
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.scanner.DocumentScanner
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DocumentRepository
import com.docvault.feature.documents.domain.PendingFilesRepository
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonNameTakenException
import com.docvault.feature.people.domain.PersonNames
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.people.ui.PersonDraft
import com.docvault.feature.people.ui.PersonDraftError
import com.docvault.navigation.DocumentEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DocumentEditUiState(
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    /** Editing a document that no longer exists. */
    val notFound: Boolean = false,
    val form: DocumentForm = DocumentForm(),
    val errors: FormErrors = FormErrors(),
    val categories: List<Category> = emptyList(),
    /** Stored attachments that stay (those marked for removal are left out). */
    val existingFiles: List<Attachment> = emptyList(),
    /** Staged files that will be attached on Save. */
    val newFiles: List<PendingFile> = emptyList(),
    val combineImagesAsPdf: Boolean = false,
    val isSaving: Boolean = false,
    val hasChanges: Boolean = false,
    /** "Scan document" is offered only when the ML Kit scanner can run (Play services, section 9). */
    val scannerAvailable: Boolean = false,
    /** Text is being read from newly added files (section 12). */
    val readingText: Boolean = false,
    /** What the new files' text suggests; shown as chips the user taps to apply (D98). */
    val suggestions: TextSuggestions = TextSuggestions(),
    val suggestionsDismissed: Boolean = false,
    /** Family members (section 14): the "For" row and its sheet. */
    val people: List<Person> = emptyList(),
    /** The one family member named in the new files' text, if any ("For: Riya" chip). */
    val suggestedPersonId: Long? = null,
    /** A family member being added from the "For" sheet. */
    val personDraft: PersonDraft? = null,
) {
    /** The suggestions that would change the form, in the order they are shown. */
    val visibleSuggestions: List<SuggestionField>
        get() = if (suggestionsDismissed) emptyList() else suggestions.fieldsDifferentFrom(form, suggestedPersonId)

    val person: Person? get() = form.personId?.let { id -> people.firstOrNull { it.id == id } }

    /** "Save photos as one PDF" is offered when at least two new images are waiting. */
    val canCombineImages: Boolean get() = newFiles.count { it.isImage } >= 2
}

sealed interface DocumentEditEvent {
    data class Saved(val documentId: Long, val isNew: Boolean, val failures: List<FileImportException>) : DocumentEditEvent
    data class FileErrors(val failures: List<FileImportException>) : DocumentEditEvent
    data object CameraUnavailable : DocumentEditEvent
    /** The scanner couldn't start or its result couldn't be read: offer "Take photo" instead. */
    data object ScannerFailed : DocumentEditEvent
    data object Discarded : DocumentEditEvent
}

/**
 * Add or edit a document. Nothing is written until Save: new files wait in staging, removed
 * attachments are only marked, so "Discard" really leaves the document as it was.
 * Form text, new file ids and removals live in [SavedStateHandle] (rotation + process death).
 */
@HiltViewModel
class DocumentEditViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    categoryRepository: CategoryRepository,
    private val documentRepository: DocumentRepository,
    private val pendingFilesRepository: PendingFilesRepository,
    private val settingsRepository: SettingsRepository,
    private val documentScanner: DocumentScanner,
    private val personRepository: PersonRepository,
) : ViewModel() {

    /** Checked once: Play services doesn't come or go while the form is open. */
    private val scannerAvailable = documentScanner.isAvailable()

    private val route = savedStateHandle.toRoute<DocumentEditRoute>()
    private val documentId: Long? = route.documentId

    private val form = MutableStateFlow(savedStateHandle.readForm() ?: DocumentForm())
    private val initialForm = MutableStateFlow<DocumentForm?>(null)
    private val notFound = MutableStateFlow(false)
    private val isSaving = MutableStateFlow(false)

    private val newFileIds = savedStateHandle.getStateFlow(KEY_NEW_FILES, arrayListOf<String>())
    private val removedIds = savedStateHandle.getStateFlow(KEY_REMOVED, LongArray(0))
    private val combineAsPdf = savedStateHandle.getStateFlow(KEY_COMBINE_PDF, false)
    private val showErrors = savedStateHandle.getStateFlow(KEY_SHOW_ERRORS, false)

    /** Scans that came with a scanner PDF, as "pdfId|pageId,pageId" (saved state needs plain types). */
    private val scans = savedStateHandle.getStateFlow(KEY_SCANS, arrayListOf<String>())

    private val newFiles: Flow<List<PendingFile>> =
        combine(pendingFilesRepository.pending, newFileIds) { pending, ids ->
            // After process death the in-memory pending list is empty; those files are dropped.
            val byId = pending.associateBy { it.id }
            ids.mapNotNull(byId::get)
        }

    private val existingFiles: Flow<List<Attachment>> =
        if (documentId == null) {
            flowOf(emptyList())
        } else {
            combine(documentRepository.observeAttachments(documentId), removedIds) { attachments, removed ->
                attachments.filterNot { it.id in removed }
            }
        }

    /** Text read from each new file, by pending file id (section 12; memory only). */
    private val fileTexts = MutableStateFlow<Map<String, String>>(emptyMap())
    private val readingIds = MutableStateFlow<Set<String>>(emptySet())
    private val suggestionsDismissed = savedStateHandle.getStateFlow(KEY_SUGGESTIONS_DISMISSED, false)

    private data class TextState(
        val reading: Boolean,
        val suggestions: TextSuggestions,
        val dismissed: Boolean,
        val personId: Long?,
    )

    private val people: Flow<List<Person>> = personRepository.observeAll()
    private val personDraft = MutableStateFlow<PersonDraft?>(null)

    /** The text of the files still in the form, in the order they were added. */
    private val filesText: Flow<String> = combine(fileTexts, newFileIds) { texts, ids ->
        ids.mapNotNull(texts::get).filter { it.isNotBlank() }.joinToString("\n\n")
    }.distinctUntilChanged()

    private val suggestions: Flow<TextSuggestions> = filesText
        .map { text -> DocumentTextParser.parse(text) }
        .flowOn(Dispatchers.Default)

    /** Section 14: the one family member whose name the text contains (whole words). */
    private val suggestedPerson: Flow<Long?> = combine(filesText, people) { text, people ->
        PersonNames.findIn(text, people)?.id
    }.flowOn(Dispatchers.Default)

    private val textState: Flow<TextState> = combine(
        readingIds,
        suggestions,
        suggestionsDismissed,
        suggestedPerson,
    ) { reading, found, dismissed, personId ->
        TextState(reading.isNotEmpty(), found, dismissed, personId)
    }

    private data class Lookups(val categories: List<Category>, val people: List<Person>, val personDraft: PersonDraft?)

    private val lookups: Flow<Lookups> = combine(categoryRepository.observeAll(), people, personDraft, ::Lookups)

    private data class Flags(
        val notFound: Boolean,
        val saving: Boolean,
        val combine: Boolean,
        val showErrors: Boolean,
        val text: TextState,
    )

    private val flags: Flow<Flags> = combine(notFound, isSaving, combineAsPdf, showErrors, textState) { nf, saving, combine, errors, text ->
        Flags(nf, saving, combine, errors, text)
    }

    private val formState: Flow<Pair<DocumentForm, DocumentForm?>> = combine(form, initialForm) { f, i -> f to i }

    val uiState: StateFlow<DocumentEditUiState> = combine(
        formState,
        lookups,
        existingFiles,
        newFiles,
        flags,
    ) { (current, initial), (categories, people, draft), existing, added, flags ->
        DocumentEditUiState(
            isNew = documentId == null,
            isLoading = initial == null && !flags.notFound,
            notFound = flags.notFound,
            form = current,
            errors = if (flags.showErrors) current.validate() else FormErrors(),
            categories = categories,
            existingFiles = existing,
            newFiles = added,
            combineImagesAsPdf = flags.combine,
            isSaving = flags.saving,
            scannerAvailable = scannerAvailable,
            readingText = flags.text.reading,
            suggestions = flags.text.suggestions,
            suggestionsDismissed = flags.text.dismissed,
            people = people,
            suggestedPersonId = flags.text.personId,
            personDraft = draft,
            hasChanges = initial != null &&
                (current != initial || added.isNotEmpty() || removedIds.value.isNotEmpty()),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentEditUiState(isNew = documentId == null, scannerAvailable = scannerAvailable))

    private val _events = Channel<DocumentEditEvent>(Channel.BUFFERED)
    val events: Flow<DocumentEditEvent> = _events.receiveAsFlow()

    init {
        val restored = savedStateHandle.readForm()
        if (documentId == null) {
            viewModelScope.launch {
                // Default currency from Settings (section 8), else the phone's currency.
                val initial = DocumentForm(
                    categoryId = route.categoryId,
                    currency = settingsRepository.defaultCurrencyCode(),
                    personId = route.personId,
                )
                initialForm.value = initial
                if (restored == null) {
                    setForm(initial)
                    if (route.pendingFileIds.isNotEmpty()) addNewFiles(route.pendingFileIds)
                }
            }
        } else {
            viewModelScope.launch {
                val defaultCurrency = settingsRepository.defaultCurrencyCode()
                val document = documentRepository.getById(documentId)
                if (document == null) {
                    notFound.value = true
                } else {
                    val initial = document.toForm(defaultCurrency)
                    initialForm.value = initial
                    if (restored == null) setForm(initial)
                }
            }
        }
    }

    fun updateForm(transform: (DocumentForm) -> DocumentForm) {
        setForm(transform(form.value))
    }

    /** Fills one field from the files' text (section 12, D98). */
    fun applySuggestion(field: SuggestionField) {
        val state = uiState.value
        updateForm { it.withSuggestion(state.suggestions, field, state.suggestedPersonId) }
    }

    /** "Fill all": every suggestion that would change the form. */
    fun applyAllSuggestions() {
        val state = uiState.value
        updateForm { form ->
            state.visibleSuggestions.fold(form) { acc, field -> acc.withSuggestion(state.suggestions, field, state.suggestedPersonId) }
        }
    }

    /** "For": the family member the document belongs to (null = Everyone / no one; section 14). */
    fun setPerson(personId: Long?) {
        updateForm { it.copy(personId = personId) }
    }

    /** "Add family member" from the "For" sheet. */
    fun startAddPerson() {
        personDraft.value = PersonDraft.new(uiState.value.people)
    }

    fun updatePersonDraft(transform: (PersonDraft) -> PersonDraft) {
        personDraft.update { current -> current?.let(transform)?.copy(error = null) }
    }

    fun dismissPersonDraft() {
        personDraft.value = null
    }

    /** Adds the family member and picks them for this document in one go. */
    fun savePersonDraft() {
        val draft = personDraft.value ?: return
        if (draft.name.isBlank()) {
            personDraft.value = draft.copy(error = PersonDraftError.NAME_BLANK)
            return
        }
        viewModelScope.launch {
            try {
                val id = personRepository.add(draft.name, draft.colorHex)
                personDraft.value = null
                setPerson(id)
            } catch (_: PersonNameTakenException) {
                personDraft.value = draft.copy(error = PersonDraftError.NAME_TAKEN)
            }
        }
    }

    fun dismissSuggestions() {
        savedStateHandle[KEY_SUGGESTIONS_DISMISSED] = true
    }

    fun setCombineImagesAsPdf(combine: Boolean) {
        savedStateHandle[KEY_COMBINE_PDF] = combine
    }

    /** Picked files are copied into staging right away (the picker's read grant is temporary). */
    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = pendingFilesRepository.stage(uris)
            addNewFiles(result.staged.map { it.id }, result.staged)
            if (result.failures.isNotEmpty()) _events.send(DocumentEditEvent.FileErrors(result.failures))
        }
    }

    /** Creates the camera target and remembers it across process death. Returns the URI for TakePicture. */
    fun prepareCapture(): Uri {
        val target = pendingFilesRepository.newCameraTarget()
        savedStateHandle[KEY_CAPTURE_PATH] = target.path
        return target.uri
    }

    fun onCaptureResult(success: Boolean) {
        val path = savedStateHandle.remove<String>(KEY_CAPTURE_PATH) ?: return
        viewModelScope.launch {
            try {
                pendingFilesRepository.completeCameraCapture(path, success)?.let { photo ->
                    addNewFiles(listOf(photo.id), listOf(photo), prefillTitle = false)
                }
            } catch (e: FileImportException) {
                _events.send(DocumentEditEvent.FileErrors(listOf(e)))
            }
        }
    }

    fun onCameraUnavailable() {
        onCaptureResult(success = false)
        viewModelScope.launch { _events.send(DocumentEditEvent.CameraUnavailable) }
    }

    /** The intent that opens the document scanner, or null if it can't start (then offer "Take photo"). */
    suspend fun scannerIntent(activity: Activity): IntentSender? = documentScanner.startIntent(activity)

    fun onScannerFailed() {
        viewModelScope.launch { _events.send(DocumentEditEvent.ScannerFailed) }
    }

    /**
     * The scanner closed. Cancel → nothing happens. Otherwise its pages are staged as new files
     * (and its PDF kept aside for "Save photos as one PDF", D55).
     */
    fun onScanResult(result: ActivityResult) {
        val scan = documentScanner.parseResult(result) ?: return
        viewModelScope.launch {
            val staged = pendingFilesRepository.stageScan(scan)
            addNewFiles(staged.pages.map { it.id }, staged.pages, prefillTitle = false)
            staged.pdf?.let { pdf ->
                val group = ScanGroup(pdf.id, staged.pages.map { it.id })
                savedStateHandle[KEY_SCANS] = ArrayList(scans.value + group.encode())
            }
            if (staged.failures.isNotEmpty()) _events.send(DocumentEditEvent.FileErrors(staged.failures))
        }
    }

    fun removeNewFile(file: PendingFile) {
        val remainingIds = newFileIds.value - file.id
        savedStateHandle[KEY_NEW_FILES] = ArrayList(remainingIds)
        // A scan whose pages are all removed no longer needs its PDF.
        val (emptied, kept) = scanGroups().partition { group -> group.pageIds.none { it in remainingIds } }
        if (emptied.isNotEmpty()) savedStateHandle[KEY_SCANS] = ArrayList(kept.map { it.encode() })
        val emptiedPdfs = scanPdfs(emptied).values
        viewModelScope.launch { pendingFilesRepository.remove(listOf(file) + emptiedPdfs) }
    }

    /** Marks a stored attachment for removal; it is deleted on Save. */
    fun removeExistingFile(attachment: Attachment) {
        savedStateHandle[KEY_REMOVED] = removedIds.value + attachment.id
    }

    fun save() {
        if (isSaving.value || initialForm.value == null) return
        val current = form.value
        if (current.validate().any) {
            savedStateHandle[KEY_SHOW_ERRORS] = true
            return
        }
        val files = uiState.value.newFiles
        val groups = scanGroups()
        val pdfByGroup = scanPdfs(groups)
        isSaving.value = true
        viewModelScope.launch {
            try {
                val cleaned = current.copy(currency = current.currency.trim().uppercase())
                val id = documentRepository.save(cleaned.toDocument(documentId ?: 0L))

                removedIds.value.forEach { attachmentId ->
                    documentRepository.getAttachment(attachmentId)?.let { documentRepository.deleteAttachment(it) }
                }

                val failures = mutableListOf<FileImportException>()
                if (files.isNotEmpty()) {
                    val images = files.filter { it.isImage }
                    if (combineAsPdf.value && images.size >= 2) {
                        val pdfNames = PdfNames(cleaned.title.trim())
                        // A scan whose pages are all still here uses the scanner's own PDF (D55)
                        // instead of a second one built by PdfTools.
                        val fileIds = files.mapTo(HashSet()) { it.id }
                        val wholeScans = groups.filter { group -> group.pageIds.all { it in fileIds } }
                            .mapNotNull { group -> pdfByGroup[group]?.let { group to it } }
                        val scannedIds = wholeScans.flatMapTo(HashSet()) { it.first.pageIds }
                        wholeScans.forEach { (_, pdf) ->
                            failures += documentRepository
                                .attachPendingFiles(id, listOf(pdf.copy(displayName = pdfNames.next())))
                                .failures
                        }
                        val looseImages = images.filterNot { it.id in scannedIds }
                        failures += if (looseImages.size >= 2) {
                            documentRepository.attachImagesAsPdf(id, looseImages, pdfNames.next()).failures
                        } else {
                            documentRepository.attachPendingFiles(id, looseImages).failures
                        }
                        failures += documentRepository.attachPendingFiles(id, files - images.toSet()).failures
                    } else {
                        failures += documentRepository.attachPendingFiles(id, files).failures
                    }
                }
                // Staged pages / photos and every scanner PDF (used or not) are done with.
                pendingFilesRepository.remove(files + pdfByGroup.values)
                // Expiry reminders were created/updated by DocumentRepository.save.

                // The form now matches what is stored; nothing is "unsaved" any more.
                savedStateHandle[KEY_NEW_FILES] = arrayListOf<String>()
                savedStateHandle[KEY_REMOVED] = LongArray(0)
                savedStateHandle[KEY_SCANS] = arrayListOf<String>()
                initialForm.value = cleaned
                setForm(cleaned)
                _events.send(DocumentEditEvent.Saved(id, isNew = documentId == null, failures = failures))
            } finally {
                isSaving.value = false
            }
        }
    }

    /** Drops the staged files of this form and leaves the document unchanged. */
    fun discard() {
        val files = uiState.value.newFiles + scanPdfs(scanGroups()).values
        savedStateHandle[KEY_NEW_FILES] = arrayListOf<String>()
        savedStateHandle[KEY_SCANS] = arrayListOf<String>()
        viewModelScope.launch {
            pendingFilesRepository.remove(files)
            _events.send(DocumentEditEvent.Discarded)
        }
    }

    private fun scanGroups(): List<ScanGroup> = scans.value.mapNotNull(ScanGroup::decode)

    /**
     * The staged scanner PDF of each group. After process death the in-memory pending list is
     * empty, so the groups find nothing and those scans are dropped like any other staged file.
     */
    private fun scanPdfs(groups: List<ScanGroup>): Map<ScanGroup, PendingFile> {
        val byId = pendingFilesRepository.pending.value.associateBy { it.id }
        return groups.mapNotNull { group -> byId[group.pdfId]?.let { group to it } }.toMap()
    }

    private fun setForm(value: DocumentForm) {
        form.value = value
        savedStateHandle.writeForm(value)
    }

    /**
     * Adds staged files to the form. When the title is still empty it is filled from the first
     * file's name ("Car insurance 2026.pdf" -> "Car insurance 2026"); camera photos only have
     * generated names, so they don't.
     */
    private fun addNewFiles(ids: List<String>, known: List<PendingFile> = emptyList(), prefillTitle: Boolean = true) {
        if (ids.isEmpty()) return
        savedStateHandle[KEY_NEW_FILES] = ArrayList((newFileIds.value + ids).distinct())
        val files = ids.mapNotNull { id -> known.firstOrNull { it.id == id } ?: pendingFilesRepository.pending.value.firstOrNull { it.id == id } }
        readText(files)
        if (prefillTitle && form.value.title.isBlank()) {
            val first = known.firstOrNull() ?: pendingFilesRepository.pending.value.firstOrNull { it.id == ids.first() }
            val name = first?.displayName?.substringBeforeLast('.')?.trim()
            if (!name.isNullOrEmpty()) setForm(form.value.copy(title = name))
        }
    }

    /**
     * Reads the text of newly added files in the background (section 12). Only the first few of a
     * batch (e.g. the first pages of a long scan): the key facts are almost always there.
     */
    private fun readText(files: List<PendingFile>) {
        val toRead = files.filter { (it.isImage || it.isPdf) && it.id !in fileTexts.value }.take(MAX_FILES_TO_READ)
        if (toRead.isEmpty()) return
        readingIds.value += toRead.map { it.id }
        viewModelScope.launch {
            for (file in toRead) {
                try {
                    val text = pendingFilesRepository.readText(file)
                    fileTexts.value += file.id to text
                } finally {
                    readingIds.value -= file.id
                }
            }
        }
    }

    private companion object {
        const val MAX_FILES_TO_READ = 4
        const val KEY_SUGGESTIONS_DISMISSED = "edit_suggestions_dismissed"
        const val KEY_NEW_FILES = "edit_new_files"
        const val KEY_REMOVED = "edit_removed_attachments"
        const val KEY_COMBINE_PDF = "edit_combine_pdf"
        const val KEY_SHOW_ERRORS = "edit_show_errors"
        const val KEY_CAPTURE_PATH = "edit_capture_path"
        const val KEY_SCANS = "edit_scans"
    }
}

/** One multi-page scan: the scanner's PDF and the staged page images it was made from. */
private data class ScanGroup(val pdfId: String, val pageIds: List<String>) {
    fun encode(): String = pdfId + "|" + pageIds.joinToString(",")

    companion object {
        fun decode(value: String): ScanGroup? {
            val pdfId = value.substringBefore('|', "").takeIf { it.isNotEmpty() } ?: return null
            val pages = value.substringAfter('|').split(',').filter { it.isNotEmpty() }
            return ScanGroup(pdfId, pages)
        }
    }
}

/** "Title.pdf", then "Title (2).pdf", ... when one save produces several PDFs. */
private class PdfNames(private val title: String) {
    private var count = 0

    fun next(): String {
        count++
        return if (count == 1) "$title.pdf" else "$title ($count).pdf"
    }
}
