package com.docvault.feature.documents.ui.edit

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.feature.money.ui.AccountEditorDialog
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.ui.PersonAvatar
import com.docvault.feature.people.ui.PersonEditorSheet
import com.docvault.feature.people.ui.PersonPickerSheet
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.SavedSeal
import com.docvault.core.designsystem.FabCornerRadius
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.AnimatedSupportingText
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.FavoriteIcon
import com.docvault.core.designsystem.component.FormSkeleton
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.SheetOption
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.pressScale
import com.docvault.core.files.MimeTypes
import com.docvault.core.util.DateFormatting
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.documents.ui.CategoryFieldLabels
import com.docvault.core.designsystem.component.ForceSecureWindow
import com.docvault.feature.cards.ui.CardBackWarning
import com.docvault.feature.documents.ui.components.AddFilesTile
import com.docvault.feature.documents.ui.components.AttachmentThumbnail
import com.docvault.feature.documents.ui.components.FileTileHeight
import com.docvault.feature.documents.ui.components.FileTileWidth
import com.docvault.feature.documents.ui.components.PendingFileThumbnail
import com.docvault.feature.documents.ui.components.summaryFor
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.sp
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.component.BackButton
import com.docvault.core.designsystem.component.LedgerInset
import com.docvault.core.designsystem.component.LedgerSection
import com.docvault.core.designsystem.component.LightStatusBarIcons
import com.docvault.core.designsystem.component.ledgerFieldColors
import java.util.Locale

/**
 * Add / edit a document, laid out as a ledger (section 16): an navy header with the files as the
 * same previews as Detail, closed by a blue rule; then what was found in them, and "Document",
 * "Dates" (or the card) and "Details" as letter-spaced labels over fields written on hairline
 * rules; and a Save bar that stays above the keyboard. Same fields and behaviour as before.
 *
 * When adding, the screen grows out of the "Add document" FAB and shrinks back into it on cancel
 * (section 11, D4). A successful save shows the blue "saved" seal before closing (D5).
 *
 * @param onSaved called after a successful save (and the seal) with the document id and whether it was new.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditScreen(
    onBack: () -> Unit,
    onSaved: (documentId: Long, isNew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DocumentEditViewModel = hiltViewModel(),
) {
    val loaded by viewModel.uiState.collectAsStateWithLifecycle()
    val state = viewModel.typed(loaded)
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = LocalActivity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var showAddFiles by rememberSaveable { mutableStateOf(false) }
    var showPersonPicker by rememberSaveable { mutableStateOf(false) }
    // Section 13: moving a card to another category asks first (its card details go).
    var confirmLeaveCards by rememberSaveable { mutableStateOf<Long?>(null) }
    // Section 17: the same for a loan (its EMIs and prepayments go).
    var confirmLeaveLoans by rememberSaveable { mutableStateOf<Long?>(null) }
    // Card forms never show in screenshots or Recents, whatever "Hide in recent apps" says.
    ForceSecureWindow(enabled = state.isCard || state.storedCard != null)
    var scanStarting by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    // Saved: the seal plays, then the screen closes (D5). Saveable, so rotating meanwhile still closes.
    var savedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var savedIsNew by rememberSaveable { mutableStateOf(false) }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.onFilesPicked(it)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        viewModel.onCaptureResult(success)
    }
    // Section 9: the ML Kit scanner screen (Play services). Its result survives rotation and the app lock.
    val scanDocument = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onScanResult(result)
    }
    val launchTakePhoto = {
        val uri = viewModel.prepareCapture()
        try {
            takePicture.launch(uri)
        } catch (_: ActivityNotFoundException) {
            viewModel.onCameraUnavailable()
        }
    }
    val launchScanner: () -> Unit = launch@{
        if (scanStarting || activity == null) return@launch
        scanStarting = true
        scope.launch {
            try {
                val sender = viewModel.scannerIntent(activity)
                if (sender == null) {
                    viewModel.onScannerFailed()
                } else {
                    try {
                        scanDocument.launch(IntentSenderRequest.Builder(sender).build())
                    } catch (_: ActivityNotFoundException) {
                        viewModel.onScannerFailed()
                    }
                }
            } finally {
                scanStarting = false
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DocumentEditEvent.Saved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    if (event.cardNumberDropped) {
                        Toast.makeText(context, R.string.card_no_lock_note, Toast.LENGTH_LONG).show()
                    }
                    // The screen closes right away, so file problems are reported with a toast.
                    resources.summaryFor(event.failures)?.let {
                        Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                    }
                    if (reducedMotion) {
                        onSaved(event.documentId, event.isNew)
                    } else {
                        focusManager.clearFocus(force = true)
                        savedIsNew = event.isNew
                        savedId = event.documentId
                    }
                }
                is DocumentEditEvent.FileErrors ->
                    resources.summaryFor(event.failures)?.let {
                        snackbarHostState.showSnackbar(it, SnackbarKind.WARNING)
                    }
                DocumentEditEvent.CameraUnavailable ->
                    snackbarHostState.showSnackbar(resources.getString(R.string.camera_unavailable), SnackbarKind.WARNING)
                DocumentEditEvent.ScannerFailed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.scanner_failed),
                        kind = SnackbarKind.WARNING,
                        actionLabel = resources.getString(R.string.edit_take_photo),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) launchTakePhoto()
                }
                DocumentEditEvent.Discarded -> onBack()
            }
        }
    }

    val requestBack = { if (state.hasChanges) confirmDiscard = true else onBack() }
    BackHandler(enabled = state.hasChanges && !state.isSaving) { confirmDiscard = true }
    // The seal is short; Back waits for it instead of asking to discard what was just saved.
    BackHandler(enabled = savedId != null) {}

    val showForm = !state.notFound && !state.isLoading
    val scrollState = rememberScrollState()
    // The navy header: the bar stays, the file band under it scrolls away. Once the band is gone
    // the bar takes its blue rule, so the header still ends on a line.
    var bandHeight by remember { mutableIntStateOf(0) }
    val bandGone by remember { derivedStateOf { bandHeight == 0 || scrollState.value >= bandHeight } }
    // The ink runs under the status bar in both themes, so its icons are light.
    LightStatusBarIcons(lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f)
    Box(
        modifier = modifier
            .sharedContainer(SharedKeys.ADD_DOCUMENT, cornerRadius = 0.dp, otherCornerRadius = FabCornerRadius, enabled = state.isNew)
            .fillMaxSize(),
    ) {
        Scaffold(
            snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
            topBar = {
                InkTopBar(
                    title = stringResource(if (state.isNew) R.string.edit_title_add else R.string.edit_title_edit),
                    onBack = requestBack,
                    ruled = bandGone || !showForm,
                )
            },
            bottomBar = {
                if (showForm) SaveBar(enabled = !state.isSaving, onSave = viewModel::save)
            },
        ) { padding ->
            if (state.notFound) {
                EmptyState(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.detail_not_found_title),
                    body = stringResource(R.string.detail_not_found_body),
                    modifier = Modifier.padding(padding).padding(top = 48.dp),
                )
            } else {
                // Nothing for 200 ms, then a skeleton of the form; the form cross-fades in (section 11 E).
                LoadingContent(
                    loading = state.isLoading,
                    skeleton = { FormSkeleton() },
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    EditForm(
                        state = state,
                        viewModel = viewModel,
                        scrollState = scrollState,
                        onBandHeight = { bandHeight = it },
                        onAddFiles = { showAddFiles = true },
                        onPickPerson = { showPersonPicker = true },
                        onSelectCategory = { id ->
                            state.categories.firstOrNull { it.id == id }?.let { category ->
                                when {
                                    state.storedCard != null && !category.isCards -> confirmLeaveCards = id
                                    state.storedLoan != null && !category.isLoans -> confirmLeaveLoans = id
                                    else -> viewModel.setCategory(category)
                                }
                            }
                        },
                    )
                }
            }
        }
        savedId?.let { id -> SavedSeal(onFinished = { onSaved(id, savedIsNew) }) }
    }

    if (showAddFiles) {
        AddFilesSheet(
            scannerAvailable = state.scannerAvailable,
            onScan = launchScanner,
            onTakePhoto = launchTakePhoto,
            onPickFiles = { pickFiles.launch(MimeTypes.PICKER_TYPES) },
            onDismiss = { showAddFiles = false },
        )
    }

    // Section 14: "Whose document is it?" and "Add family member" (adds and picks in one go).
    if (showPersonPicker) {
        PersonPickerSheet(
            people = state.people,
            selectedId = state.form.personId,
            onSelect = viewModel::setPerson,
            onAddPerson = viewModel::startAddPerson,
            onDismiss = { showPersonPicker = false },
        )
    }
    state.personDraft?.let { draft ->
        PersonEditorSheet(
            draft = draft,
            onChange = viewModel::updatePersonDraft,
            onSave = viewModel::savePersonDraft,
            onDismiss = viewModel::dismissPersonDraft,
        )
    }

    confirmLeaveCards?.let { categoryId ->
        ConfirmDialog(
            title = stringResource(R.string.card_leave_title),
            text = stringResource(R.string.card_leave_body),
            confirmLabel = stringResource(R.string.card_leave_confirm),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                confirmLeaveCards = null
                viewModel.updateForm { it.copy(categoryId = categoryId) }
            },
            onDismiss = { confirmLeaveCards = null },
        )
    }

    confirmLeaveLoans?.let { categoryId ->
        ConfirmDialog(
            title = stringResource(R.string.loan_leave_title),
            text = stringResource(R.string.loan_leave_body),
            confirmLabel = stringResource(R.string.card_leave_confirm),
            destructive = true,
            onConfirm = {
                confirmLeaveLoans = null
                viewModel.updateForm { it.copy(categoryId = categoryId) }
            },
            onDismiss = { confirmLeaveLoans = null },
        )
    }

    state.accountDraft?.let { draft ->
        AccountEditorDialog(
            draft = draft,
            onChange = viewModel::updateAccountDraft,
            onSave = viewModel::saveAccountDraft,
            onDismiss = viewModel::dismissAccountDraft,
        )
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.edit_discard_title),
            text = stringResource(R.string.edit_discard_body),
            confirmLabel = stringResource(R.string.action_discard),
            dismissLabel = stringResource(R.string.edit_keep_editing),
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                viewModel.discard()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/** The blue rule that closes the navy header, as on Home's vault band. */
private const val HEADER_RULE_ALPHA = 0.6f

/** File names and quiet text on the ink. */
private const val ON_INK_MUTED_ALPHA = 0.72f

/**
 * The bar of the navy header (section 16, Ledger): the back arrow and the screen's name on the
 * brand ink, running up under the status bar. It shows the header's blue rule ([ruled]) once the
 * file band under it has scrolled away, or when there is no band.
 */
@Composable
private fun InkTopBar(title: String, onBack: () -> Unit, ruled: Boolean) {
    val brand = LocalBrandColors.current
    val reduced = LocalReducedMotion.current
    val ruleAlpha by animateFloatAsState(
        targetValue = if (ruled) HEADER_RULE_ALPHA else 0f,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "headerRule",
    )
    Surface(color = brand.ink, contentColor = brand.onInk) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val rule = Dimens.hairline.toPx()
                    drawRect(
                        color = brand.signatureOnInk.copy(alpha = ruleAlpha),
                        topLeft = Offset(0f, size.height - rule),
                        size = Size(size.width, rule),
                    )
                }
                .statusBarsPadding()
                .heightIn(min = 64.dp)
                .padding(start = Dimens.space4, end = Dimens.screenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = onBack)
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = Dimens.space4)
                    .semantics { heading() },
            )
        }
    }
}

/** The sticky bottom bar: a hairline, then a full-width 56 dp Save button, lifted above the keyboard. */
@Composable
private fun SaveBar(enabled: Boolean, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().imePadding()) {
            HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
            Button(
                onClick = onSave,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.screenPadding, vertical = Dimens.space12)
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * The form as a ledger (section 16): the files on the navy header band, then what was found in
 * them, then "Document", the card or "Dates", and "Details" as letter-spaced section labels with
 * their fields written on hairline rules straight on the page — no filled boxes.
 */
@Composable
private fun EditForm(
    state: DocumentEditUiState,
    viewModel: DocumentEditViewModel,
    scrollState: ScrollState,
    onBandHeight: (Int) -> Unit,
    onAddFiles: () -> Unit,
    onPickPerson: () -> Unit,
    onSelectCategory: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    val fieldModifier = Modifier.fillMaxWidth()
    val category = state.categories.firstOrNull { it.id == form.categoryId }
    val labels = CategoryFieldLabels.forCategory(category?.id ?: form.categoryId, category?.systemKey)
    val isCard = state.isCard

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        FilesBand(
            state = state,
            viewModel = viewModel,
            onAddFiles = onAddFiles,
            modifier = Modifier.onSizeChanged { onBandHeight(it.height) },
        )

        Column(
            modifier = Modifier
                .padding(horizontal = Dimens.screenPadding)
                .padding(top = Dimens.space8, bottom = Dimens.space24),
        ) {
            if (isCard) {
                CardBackWarning(Modifier.padding(horizontal = LedgerInset).padding(top = Dimens.space8))
            }

            // Section 12: what the new files' text suggests (D98), right under the files it came from.
            // It comes and goes with its own gap, so the form keeps no empty gap when there is nothing.
            SuggestionsCard(
                state = state,
                onApply = viewModel::applySuggestion,
                onApplyAll = viewModel::applyAllSuggestions,
                onDismiss = viewModel::dismissSuggestions,
                modifier = Modifier.padding(top = Dimens.space8),
            )

            // What: category icon + large title, the category chips, whose it is, the provider.
            LedgerSection(
                title = stringResource(R.string.edit_section_document),
                modifier = Modifier.padding(top = Dimens.space8),
            ) {
                TitleHeader(
                    category = category,
                    title = form.title,
                    hint = labels.titleHint?.let { stringResource(it) },
                    titleMissing = state.errors.titleMissing,
                    onTitleChange = { value -> viewModel.updateForm { it.copy(title = value) } },
                )
                CategoryChipRow(
                    categories = state.categories,
                    selectedId = form.categoryId,
                    isError = state.errors.categoryMissing,
                    onSelect = onSelectCategory,
                    modifier = Modifier.padding(top = Dimens.space8),
                )
                // Section 14: whose document it is. Quiet while no family member exists (D104).
                PersonRow(person = state.person, onClick = onPickPerson)
                TextField(
                    value = form.provider,
                    onValueChange = { value -> viewModel.updateForm { it.copy(provider = value) } },
                    label = { Text(stringResource(labels.provider)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    colors = ledgerFieldColors(),
                    modifier = fieldModifier,
                )
            }

            // Section 13: the card group replaces the dates (the expiry date comes from MM / YY).
            if (isCard) {
                CardFormSection(
                    state = state,
                    onNumberChange = viewModel::setCardNumber,
                    onCardChange = viewModel::updateCard,
                    modifier = Modifier.padding(top = Dimens.space16),
                )
            } else if (state.isLoan) {
                // Section 17 part C: the loan has its own dates and amount.
                LoanFormSection(
                    state = state,
                    onLoanChange = viewModel::updateLoan,
                    onPickAccount = viewModel::pickLoanAccount,
                    onAddAccount = viewModel::startAddAccount,
                    modifier = Modifier.padding(top = Dimens.space16),
                )
            } else {
                LedgerSection(
                    title = stringResource(R.string.edit_section_dates),
                    modifier = Modifier.padding(top = Dimens.space16),
                ) {
                    DateField(
                        label = stringResource(labels.issueDate),
                        date = form.issueDate,
                        onDateChange = { date -> viewModel.updateForm { it.copy(issueDate = date) } },
                        ledger = true,
                        modifier = fieldModifier,
                    )
                    val expiryLabel = stringResource(labels.expiryDate)
                    DateField(
                        label = expiryLabel,
                        date = form.expiryDate,
                        onDateChange = { date -> viewModel.updateForm { it.copy(expiryDate = date) } },
                        ledger = true,
                        modifier = fieldModifier,
                    )
                    ExpiryQuickChips(
                        fieldLabel = expiryLabel,
                        from = form.issueDate ?: LocalDate.now(),
                        onPick = { date -> viewModel.updateForm { it.copy(expiryDate = date) } },
                    )
                }
            }

            LedgerSection(
                title = stringResource(R.string.edit_section_details),
                modifier = Modifier.padding(top = Dimens.space16),
            ) {
                // A card has no reference number (it is searchable plain text; the number must never go
                // there) and its money is the credit limit in the card group.
                if (!isCard) {
                    TextField(
                        value = form.referenceNumber,
                        onValueChange = { value -> viewModel.updateForm { it.copy(referenceNumber = value) } },
                        label = { Text(stringResource(labels.reference)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                        colors = ledgerFieldColors(),
                        modifier = fieldModifier,
                    )
                    if (!state.isLoan) AmountRow(state = state, amountLabel = stringResource(labels.amount), viewModel = viewModel)
                }
                TextField(
                    value = form.notes,
                    onValueChange = { value -> viewModel.updateForm { it.copy(notes = value) } },
                    label = { Text(stringResource(R.string.field_notes)) },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = ledgerFieldColors(),
                    modifier = fieldModifier,
                )
                FavoriteRow(
                    checked = form.isFavorite,
                    onCheckedChange = { checked -> viewModel.updateForm { it.copy(isFavorite = checked) } },
                )
            }
        }
    }
}

/** "For": the family member's circle and name, or "Everyone"; opens the "For" sheet. A ledger line. */
@Composable
private fun PersonRow(person: Person?, onClick: () -> Unit) {
    val value = person?.name ?: stringResource(R.string.person_filter_everyone)
    val label = stringResource(R.string.person_for)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.person_picker_title), onClick = onClick)
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = LedgerInset, vertical = Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (person != null) {
                PersonAvatar(person, size = 32.dp)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_group),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp).size(24.dp),
                )
            }
            Spacer(Modifier.width(Dimens.space12))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The category as a tinted icon next to the large title, written on a ledger line. */
@Composable
private fun TitleHeader(
    category: Category?,
    title: String,
    titleMissing: Boolean,
    onTitleChange: (String) -> Unit,
    hint: String? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = LedgerInset)) {
        CategoryBadge(
            iconKey = category?.iconKey ?: CategoryIcons.FALLBACK_KEY,
            colorHex = category?.colorHex ?: "#757575",
            size = 48.dp,
            shape = MaterialTheme.shapes.medium,
        )
        TextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text(stringResource(R.string.field_title_required)) },
            isError = titleMissing,
            supportingText = if (titleMissing) {
                { AnimatedSupportingText(stringResource(R.string.edit_error_title)) }
            } else {
                null
            },
            placeholder = hint?.let { { Text(it, style = MaterialTheme.typography.headlineSmall) } },
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            colors = ledgerFieldColors(),
            modifier = Modifier.weight(1f).padding(start = Dimens.space4),
        )
    }
}

/** The category picker: a horizontal row of chips with the category icons, the selected one in view. */
@Composable
private fun CategoryChipRow(
    categories: List<Category>,
    selectedId: Long?,
    isError: Boolean,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Text(
            text = stringResource(R.string.field_category_required),
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = LedgerInset),
        )
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = categories.indexOfFirst { it.id == selectedId }.coerceAtLeast(0),
        )
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = LedgerInset),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(categories, key = { it.id }) { category ->
                DocVaultFilterChip(
                    selected = category.id == selectedId,
                    onClick = { onSelect(category.id) },
                    label = category.name,
                    leadingIcon = {
                        Icon(
                            imageVector = CategoryIcons.icon(category.iconKey),
                            contentDescription = null,
                            tint = CategoryColors.parse(category.colorHex),
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = Dimens.minTouchTarget),
                )
            }
        }
        if (isError) {
            CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodySmall) {
                AnimatedSupportingText(
                    text = stringResource(R.string.edit_error_category),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = LedgerInset),
                )
            }
        }
    }
}

/** "+1 year" / "+6 months": sets the expiry from the issue date (or today when there is none). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpiryQuickChips(fieldLabel: String, from: LocalDate, onPick: (LocalDate) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        modifier = Modifier.padding(horizontal = LedgerInset),
    ) {
        listOf(
            R.string.edit_expiry_plus_year to from.plusYears(1),
            R.string.edit_expiry_plus_6_months to from.plusMonths(6),
        ).forEach { (labelRes, date) ->
            val description = stringResource(R.string.edit_expiry_quick_cd, fieldLabel, DateFormatting.format(date))
            val interaction = remember { MutableInteractionSource() }
            AssistChip(
                onClick = { onPick(date) },
                interactionSource = interaction,
                label = { Text(stringResource(labelRes)) },
                modifier = Modifier
                    .pressScale(interaction)
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun AmountRow(state: DocumentEditUiState, amountLabel: String, viewModel: DocumentEditViewModel) {
    val form = state.form
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        TextField(
            value = form.amount,
            onValueChange = { value -> viewModel.updateForm { it.copy(amount = value) } },
            label = { Text(amountLabel) },
            isError = state.errors.amountInvalid,
            supportingText = if (state.errors.amountInvalid) {
                { AnimatedSupportingText(stringResource(R.string.edit_error_amount)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            colors = ledgerFieldColors(),
            modifier = Modifier.weight(1f),
        )
        TextField(
            value = form.currency,
            onValueChange = { value ->
                viewModel.updateForm { it.copy(currency = value.filter(Char::isLetter).take(3).uppercase()) }
            },
            label = { Text(stringResource(R.string.field_currency)) },
            isError = state.errors.currencyInvalid,
            supportingText = if (state.errors.currencyInvalid) {
                { AnimatedSupportingText(stringResource(R.string.edit_error_currency)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            colors = ledgerFieldColors(),
            modifier = Modifier.width(112.dp),
        )
    }
}

@Composable
private fun FavoriteRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { on ->
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onCheckedChange(on)
                },
            )
            .padding(horizontal = LedgerInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FavoriteIcon(
            favorite = checked,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = Dimens.space12),
        )
        Text(stringResource(R.string.field_favorite), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * The files, in the navy header under the bar (section 16, Ledger): the same 120 × 160 previews as
 * Detail, with a remove button, then the "Add files" tile, on the brand ink and closed by a thin blue
 * rule. The pages read as paper on the ink. The ink comes from [LocalBrandColors], so wallpaper
 * colors never change it.
 */
@Composable
private fun FilesBand(
    state: DocumentEditUiState,
    viewModel: DocumentEditViewModel,
    onAddFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val onInk = brand.onInk
    val muted = onInk.copy(alpha = ON_INK_MUTED_ALPHA)
    val fileCount = state.existingFiles.size + state.newFiles.size
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                // Top in the bar's ink, so bar and band read as one header; deeper towards the rule.
                val tones = Brush.verticalGradient(listOf(brand.ink, brand.inkDeep))
                val rule = brand.signatureOnInk.copy(alpha = HEADER_RULE_ALPHA)
                val ruleHeight = Dimens.hairline.toPx()
                onDrawBehind {
                    drawRect(tones)
                    drawRect(rule, topLeft = Offset(0f, size.height - ruleHeight), size = Size(size.width, ruleHeight))
                }
            }
            .padding(top = Dimens.space4, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        CompositionLocalProvider(LocalContentColor provides onInk) {
            val title = stringResource(R.string.edit_files)
            Text(
                text = (if (fileCount > 0) "$title · $fileCount" else title).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
                color = muted,
                modifier = Modifier
                    .padding(horizontal = Dimens.screenPadding + Dimens.space4)
                    .semantics {
                        heading()
                        contentDescription = title
                    },
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.screenPadding),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            ) {
                items(state.existingFiles, key = { "a" + it.id }) { attachment ->
                    RemovableFile(
                        name = attachment.displayName,
                        nameColor = muted,
                        onRemove = { viewModel.removeExistingFile(attachment) },
                    ) {
                        AttachmentThumbnail(
                            attachment = attachment,
                            modifier = Modifier.size(width = FileTileWidth, height = FileTileHeight),
                            shape = MaterialTheme.shapes.medium,
                            contentDescription = null,
                        )
                    }
                }
                items(state.newFiles, key = { "p" + it.id }) { file ->
                    RemovableFile(
                        name = file.displayName,
                        nameColor = muted,
                        onRemove = { viewModel.removeNewFile(file) },
                    ) {
                        PendingFileThumbnail(
                            pending = file,
                            modifier = Modifier.size(width = FileTileWidth, height = FileTileHeight),
                            shape = MaterialTheme.shapes.medium,
                            contentDescription = null,
                        )
                    }
                }
                item(key = "add_files") {
                    AddFilesTile(
                        onClick = onAddFiles,
                        containerColor = onInk.copy(alpha = 0.06f),
                        contentColor = muted,
                        borderColor = onInk.copy(alpha = 0.2f),
                    )
                }
            }
            if (fileCount == 0) {
                Text(
                    text = stringResource(R.string.edit_no_files),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier.padding(horizontal = Dimens.screenPadding + Dimens.space4),
                )
            }
            if (state.canCombineImages) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = Dimens.screenPadding)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .toggleable(
                            value = state.combineImagesAsPdf,
                            role = Role.Checkbox,
                            onValueChange = viewModel::setCombineImagesAsPdf,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.combineImagesAsPdf,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = onInk,
                            uncheckedColor = muted,
                            checkmarkColor = brand.ink,
                        ),
                        modifier = Modifier.size(Dimens.minTouchTarget),
                    )
                    Text(stringResource(R.string.edit_combine_pdf), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun RemovableFile(
    name: String,
    nameColor: Color,
    onRemove: () -> Unit,
    thumbnail: @Composable () -> Unit,
) {
    Column(Modifier.width(FileTileWidth), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Box {
            thumbnail()
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(Dimens.minTouchTarget),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.edit_remove_file, name),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "Add files" choices as a sheet: Scan document first when the scanner is available (it finds the
 * page edges, straightens and cleans up), then Take photo, then Choose files.
 */
@Composable
private fun AddFilesSheet(
    scannerAvailable: Boolean,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.edit_add_files)) {
        AddFilesOptions(
            scannerAvailable = scannerAvailable,
            onScan = { closeThen(onScan) },
            onTakePhoto = { closeThen(onTakePhoto) },
            onPickFiles = { closeThen(onPickFiles) },
        )
    }
}

@Composable
private fun AddFilesOptions(
    scannerAvailable: Boolean,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
) {
    Column {
        if (scannerAvailable) {
            SheetOption(
                text = stringResource(R.string.edit_scan_document),
                supportingText = stringResource(R.string.edit_scan_document_hint),
                icon = painterResource(R.drawable.ic_document_scanner),
                onClick = onScan,
            )
        }
        SheetOption(
            text = stringResource(R.string.edit_take_photo),
            supportingText = stringResource(R.string.edit_take_photo_hint),
            icon = painterResource(R.drawable.ic_photo_camera),
            onClick = onTakePhoto,
        )
        SheetOption(
            text = stringResource(R.string.edit_choose_files),
            supportingText = stringResource(R.string.edit_choose_files_hint),
            icon = painterResource(R.drawable.ic_folder_outlined),
            onClick = onPickFiles,
        )
    }
}

@ThemePreviews
@Composable
private fun TitleHeaderPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            LedgerSection(title = "Document") {
                TitleHeader(
                    category = Category(id = 2, name = "Insurance", iconKey = "shield", colorHex = "#1E88E5"),
                    title = "Car insurance",
                    titleMissing = false,
                    onTitleChange = {},
                )
                CategoryChipRow(
                    categories = listOf(
                        Category(id = 1, name = "Bills", iconKey = "receipt", colorHex = "#E53935"),
                        Category(id = 2, name = "Insurance", iconKey = "shield", colorHex = "#1E88E5"),
                        Category(id = 3, name = "Vehicle", iconKey = "car", colorHex = "#43A047"),
                    ),
                    selectedId = 2,
                    isError = false,
                    onSelect = {},
                )
                PersonRow(person = null, onClick = {})
            }
            LedgerSection(title = "Dates") {
                ExpiryQuickChips(fieldLabel = "Renewal date", from = LocalDate.of(2026, 12, 5), onPick = {})
                FavoriteRow(checked = true, onCheckedChange = {})
            }
        }
    }
}

@ThemePreviews
@Composable
private fun InkTopBarPreview() {
    PreviewSurface { InkTopBar(title = "Add document", onBack = {}, ruled = true) }
}

@ThemePreviews
@Composable
private fun AddFilesOptionsPreview() {
    PreviewSurface {
        AddFilesOptions(scannerAvailable = true, onScan = {}, onTakePhoto = {}, onPickFiles = {})
    }
}

@ThemePreviews
@Composable
private fun SaveBarPreview() {
    PreviewSurface { SaveBar(enabled = true, onSave = {}) }
}
