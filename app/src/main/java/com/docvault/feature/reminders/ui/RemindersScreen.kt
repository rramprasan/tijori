package com.docvault.feature.reminders.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.BuildConfig
import com.docvault.R
import com.docvault.feature.people.ui.PersonFilterRow
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import kotlinx.coroutines.launch

/** The Reminders tab: upcoming reminders grouped by this week / this month / later. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onOpenDocument: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    var menuOpen by remember { mutableStateOf(false) }
    val access = rememberNotificationAccess(state.permissionAsked, viewModel::onNotificationPermissionAsked)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RemindersEvent.Deleted -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getString(R.string.reminder_deleted),
                        kind = SnackbarKind.UNDO,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(event.reminder)
                }
                is RemindersEvent.CheckFinished -> launch {
                    val message = event.posted?.let {
                        resources.getQuantityString(R.plurals.reminder_check_done, it, it)
                    } ?: resources.getString(R.string.reminder_check_failed)
                    snackbarHostState.showSnackbar(message, if (event.posted != null) SnackbarKind.SUCCESS else SnackbarKind.WARNING)
                }
            }
        }
    }

    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.reminders_title),
                scrollBehavior = scrollBehavior,
                actions = {
                    if (BuildConfig.DEBUG) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reminder_debug_run_check)) },
                                    enabled = !state.isCheckRunning,
                                    onClick = {
                                        menuOpen = false
                                        viewModel.runCheckNow()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val entrance = rememberListEntrance(ready = !state.isLoading)
        // Nothing for 200 ms, then row skeletons; the list cross-fades in (section 11 E).
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                // Section 14: whose reminders (only once a family member exists, D102).
                if (state.people.isNotEmpty()) {
                    item(key = "people") {
                        PersonFilterRow(
                            people = state.people,
                            selected = state.personFilter,
                            onSelect = viewModel::setPersonFilter,
                            modifier = Modifier.padding(vertical = Dimens.space4),
                        )
                    }
                }
                if (!access.canPost && state.hasEnabledReminders) {
                    item(key = "banner") {
                        NotificationsOffBanner(
                            onTurnOn = access::turnOn,
                            modifier = animateListItem(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)),
                        )
                    }
                }
                if (state.sections.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            icon = Icons.Outlined.Notifications,
                            title = stringResource(R.string.reminders_empty_title),
                            body = stringResource(R.string.reminders_empty_body),
                            modifier = Modifier.padding(top = 48.dp),
                        )
                    }
                }
                var row = 0
                state.sections.forEachIndexed { index, section ->
                    val headerRow = row++
                    item(key = "header_${section.period}") {
                        RollingText(
                            text = stringResource(
                                R.string.section_header_count,
                                stringResource(section.period.labelRes()),
                                section.items.size,
                            ),
                            rollUp = rememberRollDirection(section.items.size.toLong()),
                            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                            modifier = animateListItem(Modifier.riseIn(entrance, headerRow))
                                .padding(
                                    start = Dimens.screenPadding,
                                    end = Dimens.screenPadding,
                                    top = if (index == 0) Dimens.space8 else Dimens.sectionGap,
                                    bottom = Dimens.space4,
                                )
                                .semantics { heading() },
                        )
                    }
                    val firstRow = row
                    row += section.items.size
                    itemsIndexed(section.items, key = { _, it -> it.reminder.id }) { i, item ->
                        ReminderRow(
                            reminder = item.reminder,
                            today = state.today,
                            documentTitle = item.documentTitle,
                            personName = item.personId?.let { state.peopleById[it]?.name },
                            onToggle = { viewModel.setEnabled(item.reminder, it) },
                            onDelete = { viewModel.delete(item.reminder) },
                            onClick = { onOpenDocument(item.reminder.documentId) },
                            modifier = animateListItem(Modifier.riseIn(entrance, firstRow + i)),
                        )
                    }
                }
            }
        }
    }
}

private fun ReminderPeriod.labelRes(): Int = when (this) {
    ReminderPeriod.THIS_WEEK -> R.string.reminders_this_week
    ReminderPeriod.THIS_MONTH -> R.string.reminders_this_month
    ReminderPeriod.LATER -> R.string.reminders_later
}
