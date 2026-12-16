package com.docvault.feature.money.ui

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.GroupNote
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyKind

/** Room under a list for its FAB. */
private val FabClearance = 88.dp

/** A slice of one rounded group: large corners only on the first / last row (as on Categories). */
@Composable
private fun groupSliceShape(first: Boolean, last: Boolean): Shape {
    val corner = MaterialTheme.shapes.large as RoundedCornerShape
    val none = CornerSize(0.dp)
    return corner.copy(
        topStart = if (first) corner.topStart else none,
        topEnd = if (first) corner.topEnd else none,
        bottomStart = if (last) corner.bottomStart else none,
        bottomEnd = if (last) corner.bottomEnd else none,
    )
}

// --- Paid with ---

/**
 * Settings → Money → Paid with (D139): Cash, bank accounts, UPI apps and the labels of saved
 * cards. No balances: a label only says how something was paid. Archived labels stay on old
 * transactions but aren't offered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyAccountsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MoneyAccountsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.money_paid_with), scrollBehavior = scrollBehavior, onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::startAdd,
                // Described by its icon: Material leaves the text of an extended FAB out for TalkBack.
                icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.money_account_add)) },
                text = { Text(stringResource(R.string.money_account_add)) },
            )
        },
    ) { padding ->
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 3, grouped = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            val activeCount = state.accounts.count { !it.isArchived }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Dimens.screenPadding, end = Dimens.screenPadding, top = Dimens.space8, bottom = FabClearance),
            ) {
                val last = state.accounts.lastIndex
                itemsIndexed(state.accounts, key = { _, account -> account.id }) { index, account ->
                    val activeIndex = if (account.isArchived) -1 else index
                    AccountRow(
                        account = account,
                        canMoveUp = !account.isArchived && activeIndex > 0,
                        canMoveDown = !account.isArchived && activeIndex < activeCount - 1,
                        onMoveUp = { viewModel.move(account, -1) },
                        onMoveDown = { viewModel.move(account, +1) },
                        onEdit = { viewModel.startEdit(account) },
                        onArchive = { viewModel.setArchived(account, !account.isArchived) },
                        onDelete = { viewModel.requestDelete(account) },
                        modifier = Modifier
                            .animateItem()
                            .clip(groupSliceShape(first = index == 0, last = index == last))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
                item(key = "note") {
                    GroupNote(
                        text = stringResource(R.string.money_accounts_note),
                        icon = painterResource(R.drawable.ic_payments),
                        modifier = Modifier.padding(top = Dimens.space12),
                    )
                }
            }
        }
    }

    state.draft?.let { draft ->
        AccountEditorDialog(draft = draft, onChange = viewModel::updateDraft, onSave = viewModel::saveDraft, onDismiss = viewModel::dismissDraft)
    }
    state.pendingDelete?.let { account ->
        ConfirmDialog(
            title = stringResource(R.string.money_account_delete_title, account.name),
            text = deleteText(
                entries = account.transactionCount,
                bills = state.pendingDeleteBills,
                emptyText = R.string.money_account_delete_body_empty,
                entriesText = R.plurals.money_account_delete_body,
                billsText = R.plurals.money_account_delete_bills,
                loans = state.pendingDeleteLoans,
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
}

/** What uses a label or category about to be deleted: entries, bills, loans or nothing. */
@Composable
private fun deleteText(
    entries: Int,
    bills: Int,
    @StringRes emptyText: Int,
    @PluralsRes entriesText: Int,
    @PluralsRes billsText: Int,
    loans: Int = 0,
): String = listOfNotNull(
    entries.takeIf { it > 0 }?.let { pluralStringResource(entriesText, it, it) },
    bills.takeIf { it > 0 }?.let { pluralStringResource(billsText, it, it) },
    loans.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.money_account_delete_loans, it, it) },
).joinToString(" ").ifEmpty { stringResource(emptyText) }

@Composable
private fun AccountRow(
    account: MoneyAccount,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val status = when {
        account.type == AccountType.CARD && account.cardDocumentId == null -> stringResource(R.string.money_account_card_removed)
        account.isArchived -> stringResource(R.string.money_account_archived)
        else -> null
    }
    val count = pluralStringResource(R.plurals.money_transaction_count, account.transactionCount, account.transactionCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.money_account_edit), role = Role.Button, onClick = onEdit)
            .heightIn(min = 64.dp)
            .padding(start = Dimens.cardPadding, end = Dimens.space4, top = Dimens.space8, bottom = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .alpha(if (account.isPickable) 1f else 0.6f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(AccountTypes.iconRes(account.type)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(Dimens.space16))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(account.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = listOfNotNull(stringResource(AccountTypes.labelRes(account.type)), status, count).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!account.isArchived) {
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.money_move_up, account.name))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.money_move_down, account.name))
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.money_account_more, account.name))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.money_rename)) },
                    onClick = {
                        menu = false
                        onEdit()
                    },
                )
                // A card label without its card can't be picked anyway; unarchiving it would change nothing.
                if (account.type != AccountType.CARD || account.cardDocumentId != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (account.isArchived) R.string.money_unarchive else R.string.money_archive)) },
                        onClick = {
                            menu = false
                            onArchive()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete)) },
                    onClick = {
                        menu = false
                        onDelete()
                    },
                )
            }
        }
    }
}

// --- Categories ---

/** Settings → Money → Categories: Expense · Income, each a rounded group of categories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyCategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MoneyCategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { DocVaultTopBar(title = stringResource(R.string.money_categories_title), scrollBehavior = scrollBehavior, onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::startAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.money_category_add)) },
                text = { Text(stringResource(R.string.money_category_add)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Dimens.screenPadding, end = Dimens.screenPadding, top = Dimens.space8, bottom = FabClearance),
        ) {
            item(key = "kind") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = Dimens.space16)) {
                    val kinds = listOf(MoneyKind.EXPENSE, MoneyKind.INCOME)
                    kinds.forEachIndexed { index, kind ->
                        SegmentedButton(
                            selected = state.kind == kind,
                            onClick = { viewModel.setKind(kind) },
                            shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                        ) {
                            Text(stringResource(if (kind == MoneyKind.EXPENSE) R.string.money_kind_expense else R.string.money_kind_income))
                        }
                    }
                }
            }
            val last = state.categories.lastIndex
            itemsIndexed(state.categories, key = { _, category -> category.id }) { index, category ->
                MoneyCategoryRow(
                    category = category,
                    canMoveUp = index > 0,
                    canMoveDown = index < last,
                    onMoveUp = { viewModel.move(category, -1) },
                    onMoveDown = { viewModel.move(category, +1) },
                    onEdit = { viewModel.startEdit(category) },
                    onDelete = { viewModel.requestDelete(category) },
                    modifier = Modifier
                        .animateItem()
                        .clip(groupSliceShape(first = index == 0, last = index == last))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
            item(key = "note") {
                GroupNote(
                    text = stringResource(R.string.money_categories_note),
                    icon = painterOf(Icons.Outlined.Info),
                    modifier = Modifier.padding(top = Dimens.space12),
                )
            }
        }
    }

    state.draft?.let { draft ->
        MoneyCategoryEditorSheet(draft = draft, onChange = viewModel::updateDraft, onSave = viewModel::saveDraft, onDismiss = viewModel::dismissDraft)
    }
    state.pendingDelete?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.money_category_delete_title, category.name),
            text = deleteText(
                entries = category.transactionCount,
                bills = state.pendingDeleteBills,
                emptyText = R.string.money_category_delete_body_empty,
                entriesText = R.plurals.money_category_delete_body,
                billsText = R.plurals.money_category_delete_bills,
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
}

@Composable
private fun MoneyCategoryRow(
    category: MoneyCategory,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.money_category_edit), role = Role.Button, onClick = onEdit)
            .heightIn(min = 64.dp)
            .padding(start = Dimens.cardPadding, end = Dimens.space4, top = Dimens.space8, bottom = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoneyCategoryIcon(category.iconKey, category.colorHex)
        Spacer(Modifier.width(Dimens.space16))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(category.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pluralStringResource(R.plurals.money_transaction_count, category.transactionCount, category.transactionCount),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.money_move_up, category.name))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.money_move_down, category.name))
        }
        // System categories (EMI, Insurance) are used by bills and loans: they can't be deleted.
        if (category.isSystem) {
            Spacer(Modifier.width(48.dp))
        } else {
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.money_category_delete, category.name))
            }
        }
    }
}

/** Name, icon and color of a money category, in a bottom sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoneyCategoryEditorSheet(
    draft: MoneyCategoryDraft,
    onChange: ((MoneyCategoryDraft) -> MoneyCategoryDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(if (draft.isNew) R.string.money_category_add else R.string.money_category_edit),
    ) {
        val sheet = this
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SheetPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyCategoryIcon(draft.iconKey, draft.colorHex, size = 48.dp)
                Spacer(Modifier.width(Dimens.space16))
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { value -> onChange { it.copy(name = value) } },
                    label = { Text(stringResource(R.string.money_category_name)) },
                    singleLine = true,
                    isError = draft.error != null,
                    supportingText = draft.error?.let { error ->
                        {
                            Text(
                                stringResource(
                                    when (error) {
                                        MoneyCategoryDraftError.NAME_BLANK -> R.string.money_category_error_blank
                                        MoneyCategoryDraftError.NAME_TAKEN -> R.string.money_category_error_taken
                                    },
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(stringResource(R.string.money_category_icon), style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.selectableGroup()) {
                MoneyIcons.keys.forEach { key ->
                    val selected = key == draft.iconKey
                    val label = stringResource(MoneyIcons.labelRes(key))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = label }
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onChange { it.copy(iconKey = key) } }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                MoneyIcons.icon(key),
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            Text(stringResource(R.string.money_category_color), style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.selectableGroup()) {
                CategoryColors.palette.forEachIndexed { index, hex ->
                    val selected = hex.equals(draft.colorHex, ignoreCase = true)
                    val label = stringResource(R.string.categories_color_option, index + 1, CategoryColors.palette.size)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = label }
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onChange { it.copy(colorHex = hex) } }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(CategoryColors.parse(hex)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.space8),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
            ) {
                TextButton(onClick = { sheet.closeThen() }) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = onSave) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}
