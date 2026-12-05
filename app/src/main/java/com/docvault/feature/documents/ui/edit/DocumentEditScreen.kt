package com.docvault.feature.documents.ui.edit

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DateField
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.files.MimeTypes
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.documents.ui.CategoryFieldLabels
import com.docvault.feature.documents.ui.components.AttachmentThumbnail
import com.docvault.feature.documents.ui.components.PendingFileThumbnail
import com.docvault.feature.documents.ui.components.summaryFor
import kotlinx.coroutines.launch

/**
 * Add / edit a document.
 * @param onSaved called after a successful save with the document id and whether it was new.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditScreen(
    onBack: () -> Unit,
    onSaved: (documentId: Long, isNew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DocumentEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var scanStarting by remember { mutableStateOf(false) }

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
                    // The screen closes right away, so file problems are reported with a toast.
                    context.resources.summaryFor(event.failures)?.let {
                        Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                    }
                    onSaved(event.documentId, event.isNew)
                }
                is DocumentEditEvent.FileErrors ->
                    context.resources.summaryFor(event.failures)?.let { snackbarHostState.showSnackbar(it) }
                DocumentEditEvent.CameraUnavailable ->
                    snackbarHostState.showSnackbar(context.getString(R.string.camera_unavailable))
                DocumentEditEvent.ScannerFailed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.scanner_failed),
                        actionLabel = context.getString(R.string.edit_take_photo),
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

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DocVaultTopBar(
                title = stringResource(if (state.isNew) R.string.edit_title_add else R.string.edit_title_edit),
                scrollBehavior = scrollBehavior,
                onBack = requestBack,
                actions = {
                    if (!state.notFound) {
                        Button(
                            onClick = viewModel::save,
                            enabled = !state.isLoading && !state.isSaving,
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.notFound -> EmptyState(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.detail_not_found_title),
                body = stringResource(R.string.detail_not_found_body),
                modifier = Modifier.padding(padding).padding(top = 48.dp),
            )
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> EditForm(
                state = state,
                viewModel = viewModel,
                onPickFiles = { pickFiles.launch(MimeTypes.PICKER_TYPES) },
                onTakePhoto = launchTakePhoto,
                onScan = launchScanner,
                modifier = Modifier.padding(padding),
            )
        }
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

@Composable
private fun EditForm(
    state: DocumentEditUiState,
    viewModel: DocumentEditViewModel,
    onPickFiles: () -> Unit,
    onTakePhoto: () -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    val labels = CategoryFieldLabels.forCategory(form.categoryId)
    val fieldModifier = Modifier.fillMaxWidth()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilesSection(state, viewModel, onPickFiles, onTakePhoto, onScan)

        OutlinedTextField(
            value = form.title,
            onValueChange = { value -> viewModel.updateForm { it.copy(title = value) } },
            label = { Text(stringResource(R.string.field_title_required)) },
            isError = state.errors.titleMissing,
            supportingText = if (state.errors.titleMissing) {
                { Text(stringResource(R.string.edit_error_title)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = fieldModifier,
        )

        CategoryDropdown(
            categories = state.categories,
            selectedId = form.categoryId,
            isError = state.errors.categoryMissing,
            onSelect = { id -> viewModel.updateForm { it.copy(categoryId = id) } },
        )

        OutlinedTextField(
            value = form.provider,
            onValueChange = { value -> viewModel.updateForm { it.copy(provider = value) } },
            label = { Text(stringResource(labels.provider)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = fieldModifier,
        )
        OutlinedTextField(
            value = form.referenceNumber,
            onValueChange = { value -> viewModel.updateForm { it.copy(referenceNumber = value) } },
            label = { Text(stringResource(labels.reference)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
            modifier = fieldModifier,
        )
        DateField(
            label = stringResource(labels.issueDate),
            date = form.issueDate,
            onDateChange = { date -> viewModel.updateForm { it.copy(issueDate = date) } },
            modifier = fieldModifier,
        )
        DateField(
            label = stringResource(labels.expiryDate),
            date = form.expiryDate,
            onDateChange = { date -> viewModel.updateForm { it.copy(expiryDate = date) } },
            modifier = fieldModifier,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = form.amount,
                onValueChange = { value -> viewModel.updateForm { it.copy(amount = value) } },
                label = { Text(stringResource(labels.amount)) },
                isError = state.errors.amountInvalid,
                supportingText = if (state.errors.amountInvalid) {
                    { Text(stringResource(R.string.edit_error_amount)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = form.currency,
                onValueChange = { value ->
                    viewModel.updateForm { it.copy(currency = value.filter(Char::isLetter).take(3).uppercase()) }
                },
                label = { Text(stringResource(R.string.field_currency)) },
                isError = state.errors.currencyInvalid,
                supportingText = if (state.errors.currencyInvalid) {
                    { Text(stringResource(R.string.edit_error_currency)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                modifier = Modifier.width(112.dp),
            )
        }
        OutlinedTextField(
            value = form.notes,
            onValueChange = { value -> viewModel.updateForm { it.copy(notes = value) } },
            label = { Text(stringResource(R.string.field_notes)) },
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = fieldModifier,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.updateForm { it.copy(isFavorite = !it.isFavorite) } }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.field_favorite), modifier = Modifier.weight(1f))
            Switch(
                checked = form.isFavorite,
                onCheckedChange = { checked -> viewModel.updateForm { it.copy(isFavorite = checked) } },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilesSection(
    state: DocumentEditUiState,
    viewModel: DocumentEditViewModel,
    onPickFiles: () -> Unit,
    onTakePhoto: () -> Unit,
    onScan: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.edit_files), style = MaterialTheme.typography.titleSmall)
        if (state.existingFiles.isNotEmpty() || state.newFiles.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.existingFiles, key = { "a" + it.id }) { attachment ->
                    RemovableFile(
                        name = attachment.displayName,
                        onRemove = { viewModel.removeExistingFile(attachment) },
                    ) { AttachmentThumbnail(attachment, Modifier.size(88.dp)) }
                }
                items(state.newFiles, key = { "p" + it.id }) { file ->
                    RemovableFile(
                        name = file.displayName,
                        onRemove = { viewModel.removeNewFile(file) },
                    ) { PendingFileThumbnail(file, Modifier.size(88.dp)) }
                }
            }
        } else {
            Text(
                text = stringResource(R.string.edit_no_files),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Wraps at large font sizes now that there can be three actions.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedButton(onClick = onPickFiles) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.edit_add_files), modifier = Modifier.padding(start = 4.dp))
            }
            if (state.scannerAvailable) {
                // Scan first: it finds the page edges, straightens and cleans up; "Take photo" stays for
                // anything that isn't a flat page and as the fallback when the scanner fails.
                val scanDescription = stringResource(R.string.edit_scan_document_description)
                FilledTonalButton(onClick = onScan) {
                    // TalkBack reads the longer description instead of the short label (not both).
                    Text(
                        text = stringResource(R.string.edit_scan_document),
                        modifier = Modifier.semantics { contentDescription = scanDescription },
                    )
                }
                OutlinedButton(onClick = onTakePhoto) { Text(stringResource(R.string.edit_take_photo)) }
            } else {
                FilledTonalButton(onClick = onTakePhoto) { Text(stringResource(R.string.edit_take_photo)) }
            }
        }
        if (state.canCombineImages) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setCombineImagesAsPdf(!state.combineImagesAsPdf) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.combineImagesAsPdf,
                    onCheckedChange = viewModel::setCombineImagesAsPdf,
                )
                Text(stringResource(R.string.edit_combine_pdf), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun RemovableFile(
    name: String,
    onRemove: () -> Unit,
    thumbnail: @Composable () -> Unit,
) {
    Column(Modifier.width(88.dp)) {
        Box {
            thumbnail()
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.edit_remove_file, name),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    categories: List<Category>,
    selectedId: Long?,
    isError: Boolean,
    onSelect: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = categories.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.field_category_required)) },
            leadingIcon = selected?.let { { CategoryBadge(it.iconKey, it.colorHex, size = 28.dp) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = isError,
            supportingText = if (isError) {
                { Text(stringResource(R.string.edit_error_category)) }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    leadingIcon = { CategoryBadge(category.iconKey, category.colorHex, size = 28.dp) },
                    onClick = {
                        onSelect(category.id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
