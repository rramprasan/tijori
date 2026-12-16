package com.docvault.feature.categories.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.feature.categories.domain.Category

/** Manage categories: add, rename, restyle, reorder, delete (user categories only). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.categories_title),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::startAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.categories_add))
            }
        },
    ) { padding ->
        val entrance = rememberListEntrance(ready = !state.isLoading)
        // Nothing for 200 ms, then a grouped-rows skeleton; the list cross-fades in (section 11 E).
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 8, grouped = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Dimens.screenPadding,
                    end = Dimens.screenPadding,
                    top = Dimens.space8,
                    bottom = 88.dp,
                ),
            ) {
                // One rounded group: each row draws its slice of the group's background and corners.
                val last = state.categories.lastIndex
                itemsIndexed(state.categories, key = { _, category -> category.id }) { index, category ->
                    CategoryRow(
                        category = category,
                        canMoveUp = index > 0,
                        canMoveDown = index < last,
                        onMoveUp = { viewModel.move(category, -1) },
                        onMoveDown = { viewModel.move(category, +1) },
                        onEdit = { viewModel.startEdit(category) },
                        onDelete = { viewModel.requestDelete(category) },
                        // Reordering slides the rows; a new or deleted category fades in / out.
                        modifier = animateListItem(Modifier.riseIn(entrance, index))
                            .clip(groupSliceShape(first = index == 0, last = index == last))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
            }
        }
    }

    state.draft?.let { draft ->
        CategoryEditorDialog(
            draft = draft,
            onChange = viewModel::updateDraft,
            onSave = viewModel::saveDraft,
            onDismiss = viewModel::dismissDraft,
        )
    }

    state.cannotDelete?.let { category ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCannotDelete,
            title = { Text(stringResource(R.string.categories_cannot_delete_title, category.name)) },
            text = { Text(stringResource(R.string.categories_cannot_delete_body)) },
            confirmButton = { TextButton(onClick = viewModel::dismissCannotDelete) { Text(stringResource(R.string.action_ok)) } },
        )
    }

    state.pendingDelete?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.categories_delete_title, category.name),
            text = if (category.documentCount == 0) {
                stringResource(R.string.categories_delete_body_empty)
            } else {
                pluralStringResource(R.plurals.categories_delete_body, category.documentCount, category.documentCount)
            },
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
}

/**
 * A slice of one rounded group: the large corners only on the first / last row, so a lazy list of
 * rows reads as a single [com.docvault.core.designsystem.component.GroupedSection].
 */
@Composable
private fun groupSliceShape(first: Boolean, last: Boolean): Shape {
    val corner = (MaterialTheme.shapes.large as RoundedCornerShape)
    val none = CornerSize(0.dp)
    return corner.copy(
        topStart = if (first) corner.topStart else none,
        topEnd = if (first) corner.topEnd else none,
        bottomStart = if (last) corner.bottomStart else none,
        bottomEnd = if (last) corner.bottomEnd else none,
    )
}

/** Tap the row to edit; reorder arrows, and delete for the user's own categories. */
@Composable
private fun CategoryRow(
    category: Category,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editLabel = stringResource(R.string.categories_edit, category.name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = editLabel, role = Role.Button, onClick = onEdit)
            .heightIn(min = 64.dp)
            .padding(start = Dimens.cardPadding, end = Dimens.space4, top = Dimens.space8, bottom = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(category.iconKey, category.colorHex)
        Spacer(Modifier.width(Dimens.space16))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(category.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pluralStringResource(R.plurals.document_count, category.documentCount, category.documentCount),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.categories_move_up, category.name))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.categories_move_down, category.name))
        }
        if (!category.isDefault) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.categories_delete, category.name))
            }
        }
    }
}

@Composable
private fun CategoryEditorDialog(
    draft: CategoryDraft,
    onChange: ((CategoryDraft) -> CategoryDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (draft.isNew) R.string.categories_add else R.string.categories_edit_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { value -> onChange { it.copy(name = value) } },
                    label = { Text(stringResource(R.string.categories_name)) },
                    singleLine = true,
                    isError = draft.error != null,
                    supportingText = draft.error?.let { error ->
                        {
                            Text(
                                stringResource(
                                    when (error) {
                                        CategoryDraftError.NAME_BLANK -> R.string.categories_error_blank
                                        CategoryDraftError.NAME_TAKEN -> R.string.categories_error_taken
                                    },
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.categories_icon), style = MaterialTheme.typography.labelLarge)
                FlowRow {
                    CategoryIcons.keys.forEach { key ->
                        val selected = key == draft.iconKey
                        val label = stringResource(R.string.categories_icon_option, stringResource(CategoryIcons.labelRes(key)))
                        // 48dp touch target around a 40dp tile; read as a radio choice by TalkBack.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = label }
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onChange { it.copy(iconKey = key) } },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .border(
                                        BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        MaterialTheme.shapes.small,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    CategoryIcons.icon(key),
                                    contentDescription = null,
                                    tint = CategoryColors.parse(draft.colorHex),
                                )
                            }
                        }
                    }
                }
                Text(stringResource(R.string.categories_color), style = MaterialTheme.typography.labelLarge)
                FlowRow {
                    CategoryColors.palette.forEachIndexed { index, hex ->
                        val selected = hex.equals(draft.colorHex, ignoreCase = true)
                        val label = stringResource(R.string.categories_color_option, index + 1, CategoryColors.palette.size)
                        // 48dp touch target around the 32dp swatch.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = label }
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onChange { it.copy(colorHex = hex) } },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(CategoryColors.parse(hex)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
