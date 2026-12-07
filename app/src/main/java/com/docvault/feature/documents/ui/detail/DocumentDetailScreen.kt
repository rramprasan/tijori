package com.docvault.feature.documents.ui.detail

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.feature.people.ui.PersonChip
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.sharedPart
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.FavoriteIcon
import com.docvault.core.util.DateFormatting
import com.docvault.feature.categories.ui.CategoryChip
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.DocumentDetails
import com.docvault.feature.documents.ui.components.AttachmentThumbnail
import com.docvault.feature.documents.ui.components.ExpiryBadge
import com.docvault.feature.documents.ui.components.sendAttachment
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.ui.AskNotificationPermissionOnce
import com.docvault.feature.reminders.ui.NotificationAccess
import com.docvault.feature.reminders.ui.NotificationsOffBanner
import com.docvault.feature.reminders.ui.ReminderSheet
import com.docvault.feature.reminders.ui.rememberNotificationAccess
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Space a FAB takes at the bottom of a list, so the last row can scroll clear of it. */
private val FabClearance = 88.dp

/** Bottom padding of the large title inside [LargeTopAppBar] (Material spec). */
private val LargeTitleBottomPadding = 28.dp

/** Corner radius of the document cards this page grows out of (`shapes.medium`, D57). */
private val CardCorner = 16.dp

/** The bar counts as expanded (content not scrolled) below this collapsed fraction. */
private const val AT_TOP_FRACTION = 0.05f

/**
 * A document's page: a large collapsing title (up to 2 lines), category + expiry badge, the
 * attachments strip, the key facts card and the reminders. Edit is the FAB; Share and Delete
 * live in the overflow menu (Delete offers Undo, D50).
 *
 * The whole page is the other end of the document card's container transform (D3), with the
 * title and the first attachment travelling on their own; attachments grow into the viewer.
 *
 * @param onDelete closes the page and deletes the document (the NavHost offers Undo, D5).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    onBack: () -> Unit,
    onDelete: (documentId: Long) -> Unit,
    onEdit: (documentId: Long) -> Unit,
    onOpenAttachment: (attachmentId: Long) -> Unit,
    onOpenCategory: (categoryId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPerson: (personId: Long) -> Unit = {},
    viewModel: DocumentDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    var chooseShare by rememberSaveable { mutableStateOf(false) }
    // Reminder dialog: null = closed, NEW_REMINDER = add, otherwise the id of the reminder to edit.
    var reminderDialog by rememberSaveable { mutableStateOf<Long?>(null) }
    val permissionAsked by viewModel.notificationPermissionAsked.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess(permissionAsked, viewModel::onNotificationPermissionAsked)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // The title and first attachment travel to / from the card only while they are in their
    // resting place (not scrolled under the bar).
    val atTop by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction < AT_TOP_FRACTION } }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DocumentDetailEvent.ReminderDeleted -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.reminder_deleted),
                        kind = SnackbarKind.UNDO,
                        actionLabel = context.getString(R.string.action_undo),
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDeleteReminder(event.reminder)
                }
            }
        }
    }

    val details = (state as? DocumentDetailUiState.Content)?.details
    val hasEnabledReminders = details?.reminders?.any { it.isEnabled && !it.isFinished() } == true
    // The first time a document has reminders (just saved with an expiry date, or a reminder was
    // added), ask for the notification permission once (Android 13+).
    AskNotificationPermissionOnce(notificationAccess, hasEnabledReminders)

    fun share(attachment: Attachment) {
        scope.launch {
            val uri = viewModel.shareableUri(attachment)
            val error = when {
                uri == null -> R.string.viewer_share_failed
                !context.sendAttachment(uri, attachment.mimeType, view = false) -> R.string.viewer_no_app
                else -> null
            }
            if (error != null) snackbarHostState.showSnackbar(context.getString(error), SnackbarKind.WARNING)
        }
    }

    fun copy(label: String, value: String) {
        context.copySensitiveText(label, value)
        // Android 13+ confirms copies itself; a snackbar there would say it twice.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.detail_copied), SnackbarKind.SUCCESS) }
        }
    }

    Scaffold(
        modifier = modifier
            .sharedContainer(SharedKeys.documentCard(viewModel.documentId), cornerRadius = 0.dp, otherCornerRadius = CardCorner)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = details?.document?.title.orEmpty(),
                sharedTitleKey = SharedKeys.documentTitle(viewModel.documentId).takeIf { atTop },
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    if (details != null) {
                        val favorite = details.document.isFavorite
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(if (favorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                viewModel.toggleFavorite()
                            },
                        ) {
                            // Pops 1 → 1.2 → 1 and cross-fades (section 11 E).
                            FavoriteIcon(
                                favorite = favorite,
                                contentDescription = stringResource(
                                    if (favorite) R.string.action_unfavorite else R.string.action_favorite,
                                ),
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (details.attachments.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_share_file)) },
                                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            if (details.attachments.size == 1) share(details.attachments.first()) else chooseShare = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        // No confirm dialog: the app offers Undo after closing (D50).
                                        onDelete(details.document.id)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (details != null) {
                // TODO(section-10): group H collapses this with scroll and animates it.
                FloatingActionButton(onClick = { onEdit(details.document.id) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                }
            }
        },
    ) { padding ->
        when (val current = state) {
            // Usually a few ms, often while the card grows into this page (D3): show nothing rather
            // than a spinner flash (group E adds a delayed skeleton for slow loads).
            DocumentDetailUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding))
            DocumentDetailUiState.NotFound -> EmptyState(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.detail_not_found_title),
                body = stringResource(R.string.detail_not_found_body),
                modifier = Modifier.padding(padding).padding(top = 48.dp),
            )
            is DocumentDetailUiState.Content -> DetailContent(
                details = current.details,
                onOpenAttachment = onOpenAttachment,
                onAddFiles = { onEdit(current.details.document.id) },
                onOpenCategory = onOpenCategory,
                onOpenPerson = onOpenPerson,
                onCopy = ::copy,
                notificationAccess = notificationAccess,
                onAddReminder = { reminderDialog = NEW_REMINDER },
                onEditReminder = { reminderDialog = it.id },
                onToggleReminder = viewModel::setReminderEnabled,
                onDeleteReminder = viewModel::deleteReminder,
                contentPadding = padding,
                shareFirstAttachment = atTop,
            )
        }
    }

    if (reminderDialog != null && details != null) {
        val editing = details.reminders.firstOrNull { it.id == reminderDialog }
        if (reminderDialog == NEW_REMINDER || editing != null) {
            ReminderSheet(
                initial = editing,
                today = LocalDate.now(),
                onSave = { date, message, repeat ->
                    viewModel.saveCustomReminder(editing, date, message, repeat)
                    reminderDialog = null
                },
                onDismiss = { reminderDialog = null },
            )
        } else {
            // The reminder was deleted meanwhile.
            LaunchedEffect(Unit) { reminderDialog = null }
        }
    }

    if (chooseShare && details != null) {
        DocVaultBottomSheet(
            onDismiss = { chooseShare = false },
            title = stringResource(R.string.detail_share_choose),
        ) {
            val sheet = this
            details.attachments.forEach { attachment ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { sheet.closeThen { share(attachment) } }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = SheetPadding, vertical = Dimens.space8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
                ) {
                    AttachmentThumbnail(attachment, Modifier.size(40.dp), contentDescription = null)
                    Text(
                        text = attachment.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * [LargeTopAppBar] whose expanded title may wrap to 2 lines: the expanded height grows to fit
 * the measured title (also at large font scales), and the title is cut to 1 line once collapsed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(
    title: String,
    sharedTitleKey: String?,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }
    LargeTopAppBar(
        title = {
            // The bar composes the title twice (large and small); only the large one travels (D3).
            val large = LocalTextStyle.current.fontSize == MaterialTheme.typography.headlineMedium.fontSize
            Text(
                text = title,
                maxLines = if (collapsed) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (sharedTitleKey != null && large) Modifier.sharedPart(sharedTitleKey) else Modifier,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
        },
        actions = actions,
        expandedHeight = rememberExpandedTitleHeight(title),
        scrollBehavior = scrollBehavior,
    )
}

/** Expanded height of the large top bar that fits [title] in up to 2 lines of `headlineMedium`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberExpandedTitleHeight(title: String): Dp {
    val style = MaterialTheme.typography.headlineMedium
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val containerWidth = LocalWindowInfo.current.containerSize.width
    val lines = remember(title, style, density, containerWidth) {
        if (title.isEmpty()) {
            1
        } else {
            val available = containerWidth - with(density) { (Dimens.screenPadding * 2).roundToPx() }
            measurer.measure(
                text = title,
                style = style,
                maxLines = 2,
                constraints = Constraints(maxWidth = available.coerceAtLeast(1)),
            ).lineCount
        }
    }
    val lineHeight = with(density) { style.lineHeight.toDp() }
    return max(
        TopAppBarDefaults.LargeAppBarExpandedHeight,
        TopAppBarDefaults.LargeAppBarCollapsedHeight + lineHeight * lines + LargeTitleBottomPadding,
    )
}

@Composable
private fun DetailContent(
    details: DocumentDetails,
    onOpenAttachment: (Long) -> Unit,
    onAddFiles: () -> Unit,
    onOpenCategory: (Long) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onCopy: (label: String, value: String) -> Unit,
    notificationAccess: NotificationAccess,
    onAddReminder: () -> Unit,
    onEditReminder: (Reminder) -> Unit,
    onToggleReminder: (Reminder, Boolean) -> Unit,
    onDeleteReminder: (Reminder) -> Unit,
    contentPadding: PaddingValues,
    shareFirstAttachment: Boolean,
) {
    val document = details.document
    val today = LocalDate.now()
    var automaticExpanded by rememberSaveable { mutableStateOf(false) }
    val sideMargin = Modifier.padding(horizontal = Dimens.screenPadding)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(top = Dimens.space8, bottom = FabClearance),
        verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap),
    ) {
        item(key = "header") {
            // Wraps the badge to a second line with large text instead of cutting it off.
            FlowRow(
                modifier = sideMargin,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalArrangement = Arrangement.spacedBy(Dimens.space8),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                details.category?.let { category ->
                    CategoryChip(category, onClick = { onOpenCategory(category.id) })
                }
                // Section 14: whose document it is ("For Riya"); opens that person's documents.
                details.person?.let { person ->
                    PersonChip(person, onClick = { onOpenPerson(person.id) })
                }
                document.expiryDate?.let { ExpiryBadge(it, today = today) }
            }
        }

        item(key = "files") {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                DetailSectionTitle(stringResource(R.string.detail_files), sideMargin)
                if (details.attachments.isEmpty()) {
                    Text(
                        text = stringResource(R.string.detail_no_files),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = sideMargin,
                    )
                }
                AttachmentStrip(
                    attachments = details.attachments,
                    onOpen = { onOpenAttachment(it.id) },
                    onAddFiles = onAddFiles,
                    firstThumbKey = SharedKeys.documentThumb(document.id).takeIf { shareFirstAttachment },
                )
            }
        }

        item(key = "facts") {
            Column(sideMargin, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                DetailSectionTitle(stringResource(R.string.detail_facts))
                KeyFactsCard(document = document, onCopy = onCopy)
            }
        }

        item(key = "reminders") {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                Row(sideMargin, verticalAlignment = Alignment.CenterVertically) {
                    DetailSectionTitle(stringResource(R.string.detail_reminders), Modifier.weight(1f))
                    TextButton(onClick = onAddReminder) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.reminder_add), modifier = Modifier.padding(start = 6.dp))
                    }
                }
                val anyActive = details.reminders.any { it.isEnabled && !it.isFinished() }
                if (anyActive && !notificationAccess.canPost) {
                    NotificationsOffBanner(onTurnOn = notificationAccess::turnOn, modifier = sideMargin)
                }
                if (details.reminders.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (document.expiryDate == null) R.string.detail_reminders_none_no_date else R.string.detail_reminders_none,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = sideMargin,
                    )
                } else {
                    DetailReminderRows(
                        reminders = details.reminders,
                        today = today,
                        automaticExpanded = automaticExpanded,
                        onToggleAutomaticExpanded = { automaticExpanded = !automaticExpanded },
                        onEdit = onEditReminder,
                        onToggle = onToggleReminder,
                        onDelete = onDeleteReminder,
                    )
                }
            }
        }

        item(key = "timestamps") {
            Text(
                text = stringResource(
                    R.string.detail_timestamps,
                    DateFormatting.format(document.createdAt),
                    DateFormatting.format(document.updatedAt),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = sideMargin,
            )
        }
    }
}

/**
 * Copies [text] to the clipboard. Marked sensitive on Android 13+ so the system's clipboard
 * preview and keyboard suggestions don't show it (reference / ID numbers).
 */
private fun Context.copySensitiveText(label: String, text: String) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    clipboard.setPrimaryClip(clip)
}

private const val NEW_REMINDER = 0L
