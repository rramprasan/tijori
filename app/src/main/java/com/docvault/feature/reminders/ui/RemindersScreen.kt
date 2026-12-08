package com.docvault.feature.reminders.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.BuildConfig
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.INK_LINE_ALPHA
import com.docvault.core.designsystem.component.LedgerFootnote
import com.docvault.core.designsystem.component.LightStatusBarIcons
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.RowsSkeleton
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.inkBand
import com.docvault.core.designsystem.component.painterOf
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.numeralLarge
import com.docvault.core.designsystem.rememberListEntrance
import com.docvault.core.designsystem.riseIn
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyAccentOnInk
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.people.ui.PersonFilterRow
import com.docvault.feature.reminders.domain.UpcomingReminder
import com.docvault.feature.settings.ui.formatTime
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Lazy list key of the band; its position drives the small bar. */
private const val KEY_BAND = "band"

/** The small bar appears once this much of the band has scrolled away. */
private const val BAND_COLLAPSED_AT = 0.6f

/** Fill of today's cell in the week strip (blue on ink). */
private const val TODAY_CELL_ALPHA = 0.18f

/**
 * The Reminders tab (section 16, Ledger): an navy band like Home's with the two numbers that matter
 * (due in the next 7 days, overdue) and a 7-day strip, then the agenda — This week / This month /
 * Later — as dated rows with a switch. A blue notice shows above the agenda while notifications are
 * blocked; a closing note says when reminders ring.
 */
@Composable
fun RemindersScreen(
    onOpenDocument: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = context.resources
    val access = rememberNotificationAccess(state.permissionAsked, viewModel::onNotificationPermissionAsked)
    val listState = rememberLazyListState()
    val bandCollapsed by remember { derivedStateOf { listState.bandCollapse() > BAND_COLLAPSED_AT } }
    // The band runs under the status bar, so its icons are light until the small bar takes over.
    if (!state.isLoading && !bandCollapsed) {
        LightStatusBarIcons(lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f)
    }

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

    val menu: @Composable () -> Unit = {
        if (BuildConfig.DEBUG) DebugMenu(running = state.isCheckRunning, onRunCheck = viewModel::runCheckNow)
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
    ) { padding ->
        val topInset = padding.calculateTopPadding()
        val entrance = rememberListEntrance(ready = !state.isLoading)
        // Nothing for 200 ms, then row skeletons; the list cross-fades in (section 11 E).
        LoadingContent(
            loading = state.isLoading,
            skeleton = { RowsSkeleton(Modifier.padding(top = topInset)) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .consumeWindowInsets(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = Dimens.space24),
            ) {
                item(key = KEY_BAND) {
                    RemindersBand(
                        summary = state.summary,
                        today = state.today,
                        topInset = topInset,
                        menu = menu,
                    )
                }
                // Section 14: whose reminders (only once a family member exists, D102).
                if (state.people.isNotEmpty()) {
                    item(key = "people") {
                        PersonFilterRow(
                            people = state.people,
                            selected = state.personFilter,
                            onSelect = viewModel::setPersonFilter,
                            modifier = Modifier.padding(top = Dimens.space12),
                        )
                    }
                }
                if (!access.canPost && state.hasEnabledReminders) {
                    item(key = "banner") {
                        NotificationsOffBanner(
                            onTurnOn = access::turnOn,
                            modifier = animateListItem(Modifier.padding(start = Dimens.screenPadding, end = Dimens.screenPadding, top = Dimens.space12)),
                        )
                    }
                }
                if (state.sections.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            icon = Icons.Outlined.Notifications,
                            title = stringResource(R.string.reminders_empty_title),
                            body = stringResource(R.string.reminders_empty_body),
                            modifier = Modifier.padding(top = Dimens.space24),
                        )
                    }
                }
                var row = 0
                state.sections.forEach { section ->
                    val headerRow = row++
                    item(key = "header_${section.period}") {
                        AgendaLabel(
                            text = stringResource(
                                R.string.section_header_count,
                                stringResource(section.period.labelRes()),
                                section.items.size,
                            ),
                            count = section.items.size,
                            modifier = animateListItem(Modifier.riseIn(entrance, headerRow)),
                        )
                    }
                    val firstRow = row
                    row += section.items.size
                    itemsIndexed(section.items, key = { _, it -> it.reminder.id }) { i, item ->
                        AgendaRow(
                            item = item,
                            today = state.today,
                            personName = item.personId?.let { state.peopleById[it]?.name },
                            onToggle = { viewModel.setEnabled(item.reminder, it) },
                            onDelete = { viewModel.delete(item.reminder) },
                            onClick = { onOpenDocument(item.reminder.documentId) },
                            divider = i > 0,
                            modifier = animateListItem(Modifier.riseIn(entrance, firstRow + i)),
                        )
                    }
                }
                val time = state.reminderTime
                if (time != null && state.summary.liveCount > 0) {
                    item(key = "footnote") {
                        LedgerFootnote(
                            text = stringResource(R.string.reminders_footnote, formatTime(context, time)),
                            icon = painterOf(Icons.Outlined.Notifications),
                            modifier = animateListItem(Modifier.padding(top = Dimens.sectionGap, start = Dimens.screenPadding, end = Dimens.screenPadding)),
                        )
                    }
                }
            }
            // The small bar exists only while content is under it, so it is always on surfaceContainer.
            AnimatedVisibility(
                visible = bandCollapsed,
                enter = Motion.enterFade(LocalReducedMotion.current),
                exit = Motion.exitFade(LocalReducedMotion.current),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsedRemindersBar(topInset = topInset, menu = menu)
            }
        }
    }
}

/**
 * How far the band has scrolled out of view: 0 = fully visible (or not reached yet), 1 = gone.
 * Reads the list's layout info, so call it from a `derivedStateOf`.
 */
private fun LazyListState.bandCollapse(): Float {
    val band = layoutInfo.visibleItemsInfo.firstOrNull { it.key == KEY_BAND } ?: return if (firstVisibleItemIndex > 0) 1f else 0f
    if (band.size == 0) return 0f
    return (-band.offset.toFloat() / band.size).coerceIn(0f, 1f)
}

/** Debug builds only: "Run the reminder check now" behind a ⋮ button. */
@Composable
private fun DebugMenu(running: Boolean, onRunCheck: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reminder_debug_run_check)) },
                enabled = !running,
                onClick = {
                    open = false
                    onRunCheck()
                },
            )
        }
    }
}

/**
 * The band (section 16): the title in Outfit on the navy ink, then — while any reminder is on — the
 * next 7 days' count and the overdue count (or how many are on) as numerals in columns, and a 7-day
 * strip from today. Blue dots mark days with reminders; today's dot turns orange while something is
 * overdue. The strip is decorative for TalkBack: the numbers and the agenda say the same.
 */
@Composable
private fun RemindersBand(
    summary: ReminderSummary,
    today: LocalDate,
    topInset: Dp,
    menu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val onInk = brand.onInk
    val line = onInk.copy(alpha = INK_LINE_ALPHA)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .inkBand()
            .padding(top = topInset)
            .padding(top = Dimens.space8, bottom = Dimens.space16),
    ) {
        CompositionLocalProvider(LocalContentColor provides onInk) {
            Row(
                modifier = Modifier.padding(start = Dimens.screenPadding + Dimens.space4, end = Dimens.screenPadding).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.reminders_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Box(Modifier.border(Dimens.hairline, line, CircleShape)) { menu() }
            }
            if (summary.liveCount > 0) {
                Row(
                    Modifier
                        .padding(horizontal = Dimens.screenPadding + Dimens.space4)
                        .padding(top = Dimens.space12)
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    BandStat(
                        count = summary.nextSevenDays,
                        label = stringResource(R.string.reminders_stat_next_days),
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(thickness = Dimens.hairline, color = line, modifier = Modifier.padding(vertical = Dimens.space4))
                    val overdue = summary.overdue
                    if (overdue.isNotEmpty()) {
                        BandStat(
                            count = overdue.size,
                            label = if (overdue.size == 1) {
                                stringResource(R.string.reminders_stat_overdue_named, overdue.first().documentTitle)
                            } else {
                                stringResource(R.string.reminders_stat_overdue)
                            },
                            numberColor = urgencyAccentOnInk(ExpiryUrgency.WITHIN_7_DAYS),
                            modifier = Modifier.weight(1f).padding(start = Dimens.space16),
                        )
                    } else {
                        BandStat(
                            count = summary.liveCount,
                            label = pluralStringResource(R.plurals.reminders_stat_live, summary.liveCount),
                            modifier = Modifier.weight(1f).padding(start = Dimens.space16),
                        )
                    }
                }
            }
            WeekStrip(
                days = summary.week,
                today = today,
                modifier = Modifier.padding(horizontal = Dimens.space12).padding(top = Dimens.space16),
            )
        }
    }
}

/** A big Outfit numeral over a small label on the ink; read as one line by TalkBack. */
@Composable
private fun BandStat(count: Int, label: String, modifier: Modifier = Modifier, numberColor: Color = Color.Unspecified) {
    val onInk = LocalContentColor.current
    Column(modifier.semantics(mergeDescendants = true) {}) {
        RollingText(
            text = count.toString(),
            rollUp = rememberRollDirection(count.toLong()),
            style = MaterialTheme.typography.numeralLarge,
            color = if (numberColor == Color.Unspecified) onInk else numberColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = onInk.copy(alpha = 0.78f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Seven equal cells from today: short weekday over the day number, with a dot for reminders. */
@Composable
private fun WeekStrip(days: List<ReminderWeekDay>, today: LocalDate, modifier: Modifier = Modifier) {
    if (days.isEmpty()) return
    val brand = LocalBrandColors.current
    val onInk = brand.onInk
    val locale = Locale.getDefault()
    Row(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        days.forEach { day ->
            val isToday = day.date == today
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(if (isToday) brand.signatureOnInk.copy(alpha = TODAY_CELL_ALPHA) else Color.Transparent, MaterialTheme.shapes.medium)
                    .padding(top = 6.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercase(locale),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                    color = onInk.copy(alpha = 0.6f),
                    maxLines = 1,
                )
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                    color = if (isToday) brand.signatureOnInk else onInk,
                    maxLines = 1,
                )
                val dot = when {
                    day.overdue -> urgencyAccentOnInk(ExpiryUrgency.WITHIN_7_DAYS)
                    day.count > 0 -> brand.signatureOnInk
                    else -> Color.Transparent
                }
                Box(Modifier.padding(top = 2.dp).size(5.dp).background(dot, CircleShape))
            }
        }
    }
}

/** The small bar the band collapses into: the title and the menu, on `surfaceContainer`. */
@Composable
private fun CollapsedRemindersBar(topInset: Dp, menu: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .padding(top = topInset)
                .heightIn(min = 64.dp)
                .padding(start = Dimens.screenPadding, end = Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.reminders_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            menu()
        }
    }
}

/** "THIS WEEK · 3": a letter-spaced agenda label; the count rolls when it changes. */
@Composable
private fun AgendaLabel(text: String, count: Int, modifier: Modifier = Modifier) {
    RollingText(
        text = text.uppercase(Locale.getDefault()),
        rollUp = rememberRollDirection(count.toLong()),
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp).tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = Dimens.screenPadding, end = Dimens.screenPadding, top = Dimens.space24, bottom = Dimens.space4)
            // TalkBack reads it as written, not spelled out.
            .clearAndSetSemantics {
                heading()
                contentDescription = text
            },
    )
}

private fun ReminderPeriod.labelRes(): Int = when (this) {
    ReminderPeriod.THIS_WEEK -> R.string.reminders_this_week
    ReminderPeriod.THIS_MONTH -> R.string.reminders_this_month
    ReminderPeriod.LATER -> R.string.reminders_later
}

@ThemePreviews
@Composable
private fun RemindersBandPreview() {
    val today = LocalDate.of(2026, 12, 8)
    val week = (0 until RemindersViewModel.STRIP_DAYS).map {
        ReminderWeekDay(today.plusDays(it.toLong()), count = if (it % 2 == 0) 1 else 0, overdue = it == 0)
    }
    PreviewSurface {
        Column {
            RemindersBand(
                summary = ReminderSummary(week = week, nextSevenDays = 3, overdue = emptyList<UpcomingReminder>(), liveCount = 9),
                today = today,
                topInset = 0.dp,
                menu = {},
            )
            AgendaLabel(text = "This week · 3", count = 3)
        }
    }
}
