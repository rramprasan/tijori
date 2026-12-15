package com.docvault.feature.people.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.vector.ImageVector
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.component.ConfirmDialog
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.GroupNote
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.people.domain.Person

/** Settings → Family members (section 14): one rounded group of people, like Categories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.people_title),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
        floatingActionButton = {
            if (state.people.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::startAdd,
                    // Described by its icon: Material leaves the text of an extended FAB out for TalkBack.
                    icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.people_add)) },
                    text = { Text(stringResource(R.string.people_add)) },
                )
            }
        },
    ) { padding ->
        val entrance = rememberListEntrance(ready = !state.isLoading)
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(count = 3, grouped = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (state.people.isEmpty()) {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_group),
                    title = stringResource(R.string.people_empty_title),
                    body = stringResource(R.string.people_empty_body),
                    actionLabel = stringResource(R.string.people_add),
                    onAction = viewModel::startAdd,
                    modifier = Modifier.padding(top = 48.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dimens.screenPadding,
                        end = Dimens.screenPadding,
                        top = Dimens.space8,
                        bottom = 88.dp,
                    ),
                ) {
                    val last = state.people.lastIndex
                    itemsIndexed(state.people, key = { _, person -> person.id }) { index, person ->
                        PersonRow(
                            person = person,
                            canMoveUp = index > 0,
                            canMoveDown = index < last,
                            onMoveUp = { viewModel.move(person, -1) },
                            onMoveDown = { viewModel.move(person, +1) },
                            onEdit = { viewModel.startEdit(person) },
                            onDelete = { viewModel.requestDelete(person) },
                            modifier = animateListItem(Modifier.riseIn(entrance, index))
                                .clip(groupSliceShape(first = index == 0, last = index == last))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        )
                    }
                    item(key = "note") {
                        GroupNote(
                            text = stringResource(R.string.people_note),
                            icon = painterResource(R.drawable.ic_group),
                            modifier = Modifier.padding(top = Dimens.space12),
                        )
                    }
                }
            }
        }
    }

    state.draft?.let { draft ->
        PersonEditorSheet(
            draft = draft,
            onChange = viewModel::updateDraft,
            onSave = viewModel::saveDraft,
            onDismiss = viewModel::dismissDraft,
        )
    }

    state.pendingDelete?.let { person ->
        ConfirmDialog(
            title = stringResource(R.string.people_delete_title, person.name),
            text = if (person.documentCount == 0) {
                stringResource(R.string.people_delete_body_empty, person.name)
            } else {
                pluralStringResource(R.plurals.people_delete_body, person.documentCount, person.documentCount, person.name)
            },
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
    }
}

/** A slice of one rounded group: large corners only on the first / last row (as on Categories). */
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

/** Tap to rename or recolor; arrows to reorder; delete keeps their documents (D105). */
@Composable
private fun PersonRow(
    person: Person,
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
            .clickable(onClickLabel = stringResource(R.string.people_edit, person.name), role = Role.Button, onClick = onEdit)
            .heightIn(min = 64.dp)
            .padding(start = Dimens.cardPadding, end = Dimens.space4, top = Dimens.space8, bottom = Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(person)
        Spacer(Modifier.width(Dimens.space16))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(person.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pluralStringResource(R.plurals.document_count, person.documentCount, person.documentCount),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.people_move_up, person.name))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.people_move_down, person.name))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.people_delete, person.name))
        }
    }
}
