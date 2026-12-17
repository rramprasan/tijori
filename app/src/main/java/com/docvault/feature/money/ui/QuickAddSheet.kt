package com.docvault.feature.money.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.core.designsystem.component.DocVaultSheetScope
import com.docvault.core.designsystem.component.SavedSeal
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.documents.ui.components.summaryFor
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.ui.PersonAvatar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * The quick add sheet's host (section 17): keeps the camera, file and scanner launchers in
 * composition (their results come back while the sheet is open) and shows the sheet while
 * [viewModel] has it open. [onOpenDocument] opens a linked bill or receipt.
 */
@Composable
fun QuickAddHost(viewModel: QuickAddViewModel, onOpenDocument: (Long) -> Unit = {}) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = viewModel.typed(uiState)
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var scanStarting by remember { mutableStateOf(false) }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.onFilesPicked(it) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { viewModel.onCaptureResult(it) }
    val scanDocument = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { viewModel.onScanResult(it) }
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

    if (!state.open) return
    QuickAddSheet(
        state = state,
        viewModel = viewModel,
        onScan = launchScanner,
        onTakePhoto = launchTakePhoto,
        onPickFiles = { pickFiles.launch(arrayOf("image/*", "application/pdf")) },
        onOpenDocument = onOpenDocument,
        showMessage = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(
    state: QuickAddUiState,
    viewModel: QuickAddViewModel,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    showMessage: (String) -> Unit,
) {
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val reduced = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    // The seal plays after a save; then the sheet closes, or (Save & add another) the form is fresh.
    var seal by remember { mutableStateOf<Boolean?>(null) }
    var sheetScope by remember { mutableStateOf<DocVaultSheetScope?>(null) }
    val formScroll = rememberScrollState()
    val amountFocus = remember { FocusRequester() }
    val currentSheet by rememberUpdatedState(sheetScope)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is QuickAddEvent.Saved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    resources.summaryFor(event.failures)?.let(showMessage)
                    if (reduced) {
                        if (!event.addAnother) currentSheet?.closeThen() ?: viewModel.close()
                    } else {
                        focusManager.clearFocus(force = true)
                        seal = event.addAnother
                    }
                    // The fresh form starts at its amount, not at the Save button just tapped.
                    if (event.addAnother) formScroll.scrollTo(0)
                }
                is QuickAddEvent.FileErrors -> resources.summaryFor(event.failures)?.let(showMessage)
                // Back to the amount, with its error in view. TalkBack stays on Save and a live region
                // inside a text field isn't read, so the error is spoken here, on every try.
                QuickAddEvent.AmountMissing -> {
                    formScroll.scrollTo(0)
                    amountFocus.requestFocus()
                    @Suppress("DEPRECATION")
                    view.announceForAccessibility(resources.getString(R.string.money_amount_error))
                }
                QuickAddEvent.CameraUnavailable -> showMessage(resources.getString(R.string.camera_unavailable))
                QuickAddEvent.ScannerFailed -> showMessage(resources.getString(R.string.scanner_failed))
            }
        }
    }

    DocVaultBottomSheet(
        onDismiss = viewModel::close,
        title = stringResource(
            when {
                state.form.due != null -> R.string.money_mark_paid
                state.isEdit -> R.string.money_edit_title
                else -> R.string.money_add_title
            },
        ),
    ) {
        val sheet = this
        sheetScope = sheet
        Box {
            QuickAddForm(
                state = state,
                scrollState = formScroll,
                amountFocus = amountFocus,
                viewModel = viewModel,
                onScan = onScan,
                onTakePhoto = onTakePhoto,
                onPickFiles = onPickFiles,
                onOpenDocument = { id -> sheet.closeThen { onOpenDocument(id) } },
                onCancel = { sheet.closeThen() },
            )
            seal?.let { addAnother ->
                SavedSeal(
                    onFinished = {
                        seal = null
                        if (!addAnother) sheet.closeThen()
                    },
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }

    state.accountDraft?.let { draft ->
        AccountEditorDialog(
            draft = draft,
            onChange = viewModel::updateAccountDraft,
            onSave = viewModel::saveAccountDraft,
            onDismiss = viewModel::dismissAccountDraft,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddForm(
    state: QuickAddUiState,
    scrollState: ScrollState,
    amountFocus: FocusRequester,
    viewModel: QuickAddViewModel,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    val form = state.form
    val isNew = !state.isEdit
    // "Mark paid" (part B): the bill says the category, the person and the note.
    val due = form.due
    LaunchedEffect(Unit) {
        // Quick add starts with the number keyboard up; editing waits for a tap.
        if (isNew && form.amount.isEmpty()) amountFocus.requestFocus()
    }
    val edge = Modifier.padding(horizontal = SheetPadding)
    val chipsPadding = PaddingValues(horizontal = SheetPadding)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        if (due != null) DueHeader(due, edge)
        // Expense · Income · Transfer; a bill's payment has only one.
        if (due == null && !form.paysBill) BoxWithConstraints(edge.fillMaxWidth()) {
            val kinds = listOf(TransactionKind.EXPENSE, TransactionKind.INCOME, TransactionKind.TRANSFER)
            // Three labels share the width: without room for the check the fill marks the choice,
            // and the text stops growing before it loses letters.
            val fontScale = LocalDensity.current.fontScale
            val showCheck = maxWidth / kinds.size >= KindWithCheckWidth * fontScale
            val labelSize = MaterialTheme.typography.labelLarge.fontSize * (MAX_KIND_FONT_SCALE / fontScale).coerceAtMost(1f)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { index, kind ->
                    SegmentedButton(
                        selected = form.kind == kind,
                        onClick = { viewModel.setKind(kind) },
                        shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                        icon = { if (showCheck) SegmentedButtonDefaults.Icon(active = form.kind == kind) },
                    ) { Text(stringResource(kind.labelRes()), fontSize = labelSize, maxLines = 1) }
                }
            }
        }

        val amountError = stringResource(R.string.money_amount_error).takeIf { QuickAddError.AMOUNT in state.errors }
        val lastAmount = due?.lastAmountMinor?.takeIf { due.bill.isVariable }
            ?.let { stringResource(R.string.money_last_time, MoneyText.amount(it, form.currencyCode)) }
            ?: due?.cardBill?.let { stringResource(R.string.card_pay_part_hint) }
        // A card's bill isn't paid with the card itself.
        val paidWith = due?.ref?.cardDocumentId?.let { card -> state.paidWith.filter { it.cardDocumentId != card } } ?: state.paidWith
        val symbol = remember(form.currencyCode) { Money.currencyOrNull(form.currencyCode)?.symbol ?: form.currencyCode }
        OutlinedTextField(
            value = form.amount,
            onValueChange = { value -> viewModel.updateForm { it.copy(amount = value.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
            label = { Text(stringResource(R.string.money_amount)) },
            prefix = { Text(symbol, style = MaterialTheme.typography.numeralMedium) },
            textStyle = MaterialTheme.typography.numeralMedium.tabularNumbers(),
            singleLine = true,
            isError = amountError != null,
            supportingText = (amountError ?: lastAmount)?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = edge
                .fillMaxWidth()
                .focusRequester(amountFocus)
                .semantics { amountError?.let { error(it) } },
        )

        if (form.kind == TransactionKind.TRANSFER) {
            AccountChips(
                title = stringResource(if (due != null) R.string.money_paid_with else R.string.money_transfer_from),
                paidWith = paidWith,
                selectedId = form.accountId,
                onPick = { viewModel.pickAccount(it) },
                onAdd = { viewModel.startAddAccount() },
                contentPadding = chipsPadding,
            )
            // "Mark paid" goes to the card named above.
            if (due == null) {
                AccountChips(
                    title = stringResource(R.string.money_transfer_to),
                    paidWith = state.paidWith,
                    selectedId = form.toAccountId,
                    onPick = { viewModel.pickAccount(it, to = true) },
                    onAdd = { viewModel.startAddAccount(forTransferTo = true) },
                    contentPadding = chipsPadding,
                )
            }
            val accountsError = when {
                QuickAddError.ACCOUNTS_MISSING in state.errors ->
                    if (due != null) R.string.card_pay_error_from else R.string.money_transfer_error_missing
                QuickAddError.ACCOUNTS_SAME in state.errors -> R.string.money_transfer_error_same
                else -> null
            }
            accountsError?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = edge.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            if (due == null) {
                CategoryChips(
                    categories = state.categories,
                    selectedId = form.categoryId,
                    onPick = { id -> viewModel.updateForm { it.copy(categoryId = id) } },
                    contentPadding = chipsPadding,
                )
            }
            AccountChips(
                title = stringResource(if (form.kind == TransactionKind.INCOME) R.string.money_received_in else R.string.money_paid_with),
                paidWith = paidWith,
                selectedId = form.accountId,
                onPick = { viewModel.pickAccount(it) },
                onAdd = { viewModel.startAddAccount() },
                contentPadding = chipsPadding,
            )
        }

        DateChips(date = form.date, onDate = { date -> viewModel.updateForm { it.copy(date = date) } }, contentPadding = chipsPadding)

        // Section 14: only when there are family members.
        if (state.people.isNotEmpty() && due == null) {
            PersonChips(
                people = state.people,
                selectedId = form.personId,
                onPick = { id -> viewModel.updateForm { it.copy(personId = id) } },
                contentPadding = chipsPadding,
            )
        }

        if (due == null) {
            OutlinedTextField(
                value = form.note,
                onValueChange = { value -> viewModel.updateForm { it.copy(note = value) } },
                label = { Text(stringResource(R.string.money_note)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = edge.fillMaxWidth(),
            )
        }

        // An EMI's entry is linked to its loan and a card bill's to its card: no place for a receipt.
        if (due?.emi == null && due?.cardBill == null) {
            ReceiptSection(
                state = state,
                viewModel = viewModel,
                onScan = onScan,
                onTakePhoto = onTakePhoto,
                onPickFiles = onPickFiles,
                onOpenDocument = onOpenDocument,
                modifier = edge,
            )
        }

        // Two lines when a large font leaves no room for both buttons.
        FlowRow(
            modifier = edge.fillMaxWidth().padding(top = Dimens.space4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (isNew && due == null) {
                TextButton(onClick = { viewModel.save(addAnother = true) }, enabled = !state.saving) {
                    Text(stringResource(R.string.money_save_add_another))
                }
            } else {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
            Button(onClick = { viewModel.save() }, enabled = !state.saving) {
                Text(stringResource(if (due != null) R.string.money_mark_paid else R.string.action_save))
            }
        }
    }
}

/** Which bill "Mark paid" is for: its name (and person) and the due date. */
@Composable
private fun DueHeader(due: DueToPay, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_money_repeat),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(Dimens.space12))
        Column(Modifier.weight(1f)) {
            Text(due.bill.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.money_due_of, DateFormatting.format(due.ref.dueDate)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            due.cardBill?.let { bill ->
                Text(
                    stringResource(if (bill.card.paymentIsSpending) R.string.card_pay_as_spending else R.string.card_pay_as_transfer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            due.emi?.let { emi ->
                Text(
                    loanSplitText(emi.principalMinor, emi.interestMinor, due.bill.currencyCode),
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Room for "Received", its check and the padding at font scale 1. */
private val KindWithCheckWidth = 112.dp
private const val MAX_KIND_FONT_SCALE = 1.3f

@Composable
internal fun FieldTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** The state of a chip row that opens with its selected chip in view (an edit, or a guessed category). */
@Composable
internal fun rememberChipRowState(selectedIndex: Int): LazyListState {
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (selectedIndex < 0) return@LaunchedEffect
        val layout = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val chip = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (chip == null || chip.offset + chip.size > layout.viewportEndOffset) listState.scrollToItem(selectedIndex)
    }
    return listState
}

/** The categories as a row of chips; tapping the picked one again clears it. */
@Composable
internal fun CategoryChips(categories: List<MoneyCategory>, selectedId: Long?, onPick: (Long?) -> Unit, contentPadding: PaddingValues) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        FieldTitle(stringResource(R.string.money_category), Modifier.padding(contentPadding))
        LazyRow(
            state = rememberChipRowState(categories.indexOfFirst { it.id == selectedId }),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(categories, key = { it.id }) { category ->
                DocVaultFilterChip(
                    selected = selectedId == category.id,
                    onClick = { onPick(if (selectedId == category.id) null else category.id) },
                    label = category.name,
                    leadingIcon = { MoneyCategoryIcon(category.iconKey, category.colorHex, size = FilterChipDefaults.IconSize + 6.dp) },
                )
            }
        }
    }
}

/** "For": No one, then the family members (section 14). */
@Composable
internal fun PersonChips(people: List<Person>, selectedId: Long?, onPick: (Long?) -> Unit, contentPadding: PaddingValues) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        FieldTitle(stringResource(R.string.money_person), Modifier.padding(contentPadding))
        LazyRow(contentPadding = contentPadding, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            item(key = "none") {
                DocVaultFilterChip(
                    selected = selectedId == null,
                    onClick = { onPick(null) },
                    label = stringResource(R.string.money_person_none),
                )
            }
            items(people, key = { it.id }) { person ->
                DocVaultFilterChip(
                    selected = selectedId == person.id,
                    onClick = { onPick(person.id) },
                    label = person.name,
                    leadingIcon = { PersonAvatar(person, size = FilterChipDefaults.IconSize + 4.dp) },
                )
            }
        }
    }
}

/** "Paid with" / "Received in" / transfer sides: a row of labels and saved cards, then "New". */
@Composable
internal fun AccountChips(
    title: String,
    paidWith: List<PaidWithOption>,
    selectedId: Long?,
    onPick: (PaidWithOption) -> Unit,
    onAdd: () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        FieldTitle(title, Modifier.padding(contentPadding))
        LazyRow(
            state = rememberChipRowState(paidWith.indexOfFirst { it.accountId != null && it.accountId == selectedId }),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        ) {
            items(paidWith, key = { option -> option.accountId?.let { "a$it" } ?: "c${option.cardDocumentId}" }) { option ->
                DocVaultFilterChip(
                    selected = option.accountId != null && option.accountId == selectedId,
                    onClick = { onPick(option) },
                    label = option.name,
                    leadingIcon = {
                        Icon(
                            painterResource(AccountTypes.iconRes(option.type)),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                )
            }
            item(key = "new") {
                AssistChip(
                    onClick = onAdd,
                    label = { Text(stringResource(R.string.money_account_new)) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
        }
    }
}

/** Money is noted once it has moved (D154): no date after [today], whose month is also the last one Money shows. */
@OptIn(ExperimentalMaterial3Api::class)
private class DatesUpTo(private val today: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = DateFormatting.fromPickerMillis(utcTimeMillis) <= today

    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}

/** Today · Yesterday · a picked date (opens the date picker). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateChips(date: LocalDate, onDate: (LocalDate) -> Unit, contentPadding: PaddingValues) {
    val today = remember { LocalDate.now() }
    val yesterday = today.minusDays(1)
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        FieldTitle(stringResource(R.string.money_date), Modifier.padding(contentPadding))
        LazyRow(contentPadding = contentPadding, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            item {
                DocVaultFilterChip(selected = date == today, onClick = { onDate(today) }, label = stringResource(R.string.money_today))
            }
            item {
                DocVaultFilterChip(selected = date == yesterday, onClick = { onDate(yesterday) }, label = stringResource(R.string.money_yesterday))
            }
            item {
                val other = date != today && date != yesterday
                DocVaultFilterChip(
                    selected = other,
                    onClick = { picking = true },
                    label = if (other) DateFormatting.format(date) else stringResource(R.string.money_date_pick),
                    leadingIcon = { Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
        }
    }
    if (picking) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateFormatting.toPickerMillis(date),
            selectableDates = remember { DatesUpTo(today) },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onDate(DateFormatting.fromPickerMillis(it)) }
                        picking = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

/**
 * The bill this payment is for (Record payment, or an edited transaction's link), or the
 * receipt: Add receipt (scan, photo, file), then what its text suggests, tap to use (D98, D144).
 */
@Composable
private fun ReceiptSection(
    state: QuickAddUiState,
    viewModel: QuickAddViewModel,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    // "Mark paid" offers a receipt; the bill's own document (a policy, an agreement) is linked without one.
    val linkedId = form.documentId.takeIf { form.due == null }
    when {
        linkedId != null -> LinkedTile(
            title = form.documentTitle ?: stringResource(R.string.money_receipt_title_plain),
            supporting = stringResource(R.string.money_linked_document),
            onOpen = { onOpenDocument(linkedId) },
            onRemove = if (form.keepsDocument) null else viewModel::unlinkDocument,
            removeLabel = stringResource(R.string.money_unlink_document),
            modifier = modifier,
        )
        state.receiptFiles.isEmpty() -> {
            var menu by remember { mutableStateOf(false) }
            Box(modifier) {
                OutlinedButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_category_receipt), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Dimens.space8))
                    Text(stringResource(R.string.money_add_receipt))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (state.scannerAvailable) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_scan_document)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null) },
                            onClick = {
                                menu = false
                                onScan()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_take_photo)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null) },
                        onClick = {
                            menu = false
                            onTakePhoto()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_choose_files)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_folder_outlined), contentDescription = null) },
                        onClick = {
                            menu = false
                            onPickFiles()
                        },
                    )
                }
            }
        }
        else -> Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            val count = state.receiptFiles.size
            LinkedTile(
                title = stringResource(R.string.money_receipt),
                supporting = pluralStringResource(R.plurals.money_receipt_files, count, count),
                onOpen = null,
                onRemove = viewModel::removeReceipt,
                removeLabel = stringResource(R.string.money_remove_receipt),
            )
            val suggestions = state.suggestions
            when {
                state.readingReceipt -> Text(
                    stringResource(R.string.money_receipt_reading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                !suggestions.isEmpty -> {
                    Text(
                        stringResource(R.string.money_receipt_suggestions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                        suggestions.amountMinor?.let { minor ->
                            item {
                                AssistChip(
                                    onClick = viewModel::useSuggestedAmount,
                                    label = { Text(stringResource(R.string.money_use_amount, MoneyText.amount(minor, form.currencyCode))) },
                                )
                            }
                        }
                        suggestions.date?.let { date ->
                            item {
                                AssistChip(
                                    onClick = viewModel::useSuggestedDate,
                                    label = { Text(stringResource(R.string.money_use_date, DateFormatting.format(date))) },
                                )
                            }
                        }
                        suggestions.shop?.let { shop ->
                            item {
                                AssistChip(
                                    onClick = viewModel::useSuggestedShop,
                                    label = { Text(stringResource(R.string.money_use_note, shop), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A linked document or the staged receipt, with a remove button. */
@Composable
internal fun LinkedTile(
    title: String,
    supporting: String,
    onOpen: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    removeLabel: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onOpen ?: {},
        enabled = onOpen != null,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(start = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_category_receipt),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(Dimens.space12))
            Column(Modifier.weight(1f).padding(vertical = Dimens.space8)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = removeLabel) }
        }
    }
}
