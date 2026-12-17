package com.docvault.feature.money.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.LedgerRow
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.feature.money.domain.CardBills
import com.docvault.feature.money.domain.CommitmentRepository
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import com.docvault.feature.money.work.MoneyDueChecker
import com.docvault.navigation.TransactionDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface TransactionDetailUiState {
    data object Loading : TransactionDetailUiState
    data object NotFound : TransactionDetailUiState
    /** @property billTitle the bill (part B) or card (part D) it pays, or null. */
    data class Content(val transaction: MoneyTransaction, val billTitle: String? = null) : TransactionDetailUiState
}

/** One money transaction (section 17): every field, its receipt or bill, Edit and Delete. */
@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val moneyRepository: MoneyRepository,
    private val dueChecker: MoneyDueChecker,
    commitmentRepository: CommitmentRepository,
) : ViewModel() {

    val transactionId: Long = savedStateHandle.toRoute<TransactionDetailRoute>().transactionId

    val uiState: StateFlow<TransactionDetailUiState> = combine(
        moneyRepository.observeTransaction(transactionId),
        commitmentRepository.observeCommitments(),
    ) { transaction, bills ->
        if (transaction == null) {
            TransactionDetailUiState.NotFound
        } else {
            val billTitle = bills.firstOrNull { it.id == transaction.commitmentId }?.title
            TransactionDetailUiState.Content(transaction, billTitle ?: transaction.documentTitle.takeIf { transaction.paysCard })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionDetailUiState.Loading)

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            moneyRepository.deleteTransaction(transactionId)
            // The due it paid may be open again.
            dueChecker.refresh()
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(
    onBack: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TransactionDetailViewModel = hiltViewModel(),
    quickAdd: QuickAddViewModel = hiltViewModel(key = "detail_quick_add"),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val transaction = (state as? TransactionDetailUiState.Content)?.transaction
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = transaction?.let { transactionTitle(it) }.orEmpty(),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    if (transaction != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.money_delete_transaction))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (transaction != null) {
                FloatingActionButton(onClick = { quickAdd.open(QuickAddRequest(transactionId = transaction.id)) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                }
            }
        },
    ) { padding ->
        when (val current = state) {
            TransactionDetailUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding))
            TransactionDetailUiState.NotFound -> {
                EmptyState(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.money_transaction_not_found),
                    body = stringResource(R.string.money_transaction_not_found_body),
                    modifier = Modifier.padding(padding).padding(top = 48.dp),
                )
            }
            is TransactionDetailUiState.Content -> TransactionDetails(
                transaction = current.transaction,
                billTitle = current.billTitle,
                onOpenDocument = onOpenDocument,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }

    if (confirmDelete && transaction != null) {
        ConfirmDialog(
            title = stringResource(R.string.money_delete_title),
            text = deleteText(transaction),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                viewModel.delete(onDone = onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
    QuickAddHost(quickAdd, onOpenDocument = onOpenDocument)
}

private val MoneyTransaction.paysCard: Boolean get() = documentId?.let { CardBills.isMarkedPayment(this, it) } == true

/** What deleting the entry does to the bill, loan or card it pays. */
@Composable
private fun deleteText(transaction: MoneyTransaction): String {
    val due = transaction.dueDate?.let { DateFormatting.format(it) }
    val paysLoan = transaction.principalMinor != null && transaction.documentId != null
    return when {
        transaction.commitmentId != null && due != null -> stringResource(R.string.money_delete_body_bill, due)
        paysLoan && due != null -> stringResource(R.string.money_delete_body_emi, due)
        paysLoan -> stringResource(R.string.money_delete_body_loan)
        transaction.paysCard && due != null -> stringResource(R.string.money_delete_body_card, due)
        else -> stringResource(R.string.money_delete_body)
    }
}

@Composable
private fun TransactionDetails(
    transaction: MoneyTransaction,
    billTitle: String?,
    onOpenDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unknown = stringResource(R.string.money_account_unknown)
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding)
            .padding(bottom = 96.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Dimens.space8)) {
            if (transaction.kind == TransactionKind.TRANSFER) {
                TransferIcon(size = 48.dp)
            } else {
                MoneyCategoryIcon(transaction.categoryIconKey, transaction.categoryColorHex, size = 48.dp)
            }
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = MoneyText.signed(transaction),
                    style = MaterialTheme.typography.numeralMedium.tabularNumbers(),
                    color = amountColor(transaction.kind),
                )
                Text(
                    text = stringResource(transaction.kind.labelRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (transaction.kind != TransactionKind.TRANSFER) {
            LedgerRow(
                title = stringResource(R.string.money_category),
                icon = painterResource(R.drawable.ic_money_category),
                value = transaction.categoryName ?: stringResource(R.string.money_no_category),
            )
        }
        LedgerRow(
            title = stringResource(R.string.money_date),
            icon = painterOf(Icons.Outlined.DateRange),
            value = DateFormatting.format(transaction.date),
            divider = true,
        )
        when (transaction.kind) {
            TransactionKind.TRANSFER -> {
                LedgerRow(
                    title = stringResource(R.string.money_transfer_from),
                    icon = painterResource(R.drawable.ic_money_transfer),
                    value = transaction.accountName ?: unknown,
                    divider = true,
                )
                LedgerRow(
                    title = stringResource(R.string.money_transfer_to),
                    icon = painterResource(R.drawable.ic_money_transfer),
                    value = transaction.toAccountName ?: unknown,
                    divider = true,
                )
            }
            else -> LedgerRow(
                title = stringResource(if (transaction.kind == TransactionKind.INCOME) R.string.money_received_in else R.string.money_paid_with),
                icon = painterResource(R.drawable.ic_payments),
                value = transaction.accountName ?: stringResource(R.string.money_not_set),
                divider = true,
            )
        }
        transaction.personName?.let { name ->
            LedgerRow(title = stringResource(R.string.money_person), icon = painterOf(Icons.Outlined.Person), value = name, divider = true)
        }
        if (billTitle != null && transaction.dueDate != null) {
            LedgerRow(
                title = stringResource(if (transaction.paysCard) R.string.card_pays_bill else R.string.money_pays_bill),
                icon = painterResource(R.drawable.ic_money_repeat),
                summary = stringResource(R.string.money_pays_bill_value, billTitle, DateFormatting.format(transaction.dueDate)),
                divider = true,
            )
        }
        val principal = transaction.principalMinor
        val interest = transaction.interestMinor
        if (principal != null && interest != null) {
            LedgerRow(
                title = transaction.dueDate?.takeIf { transaction.commitmentId == null }
                    ?.let { stringResource(R.string.loan_entry_emi, DateFormatting.format(it)) }
                    ?: stringResource(R.string.loan_entry_extra),
                icon = painterResource(R.drawable.ic_money_bank),
                summary = loanSplitText(principal, interest, transaction.currencyCode),
                divider = true,
            )
        }
        transaction.note?.takeIf { it.isNotBlank() }?.let { note ->
            LedgerRow(title = stringResource(R.string.money_note), icon = painterOf(Icons.Outlined.Edit), summary = note, divider = true)
        }
        transaction.documentId?.let { documentId ->
            Spacer(Modifier.padding(top = Dimens.space16))
            DocumentTile(
                title = transaction.documentTitle ?: stringResource(R.string.money_receipt_title_plain),
                onClick = { onOpenDocument(documentId) },
            )
        }
        Text(
            text = stringResource(
                R.string.detail_timestamps,
                DateFormatting.format(transaction.createdAt),
                DateFormatting.format(transaction.updatedAt),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimens.space24),
        )
    }
}

/** The linked receipt / bill document as a tile that opens it. */
@Composable
private fun DocumentTile(title: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                ImageVector.vectorResource(R.drawable.ic_category_receipt),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.money_linked_document_open),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
