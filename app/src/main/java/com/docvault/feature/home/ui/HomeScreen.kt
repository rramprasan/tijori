package com.docvault.feature.home.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.res.vectorResource
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.ui.PersonFilterRow
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.LocalAppCovered
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.FabCornerRadius
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.HomeSkeleton
import com.docvault.core.designsystem.component.LightStatusBarIcons
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingNumber
import com.docvault.core.designsystem.numeralLarge
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.pressScale
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyAccentOnInk
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.documents.ui.components.expiryWords
import com.docvault.feature.documents.ui.components.SAVED_HIGHLIGHT_MS
import com.docvault.feature.documents.ui.components.PreviewSamples
import com.docvault.feature.documents.ui.components.urgencyIcon
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The category index (section 16, Ledger): two columns, one with large text so names fit. */
private const val CATEGORY_COLUMNS = 2
private const val CATEGORY_COLUMNS_LARGE_TEXT = 1
private const val LARGE_FONT_SCALE = 1.3f

/** Home lists at most this many expiring documents; "See all" opens the rest. */
private const val EXPIRING_ROWS = 5

/** Home shows at most this many favorites as tiles (2 × 2); "See all" opens the rest. */
private const val FAVORITE_TILES = 4

/** The Recent timeline on Home is a short log; "See all" opens the full list. */
private const val RECENT_ROWS = 3

/** Bottom padding so the last item can scroll above the extended FAB. */
private val FabClearance = 96.dp

/** Lazy list key of the vault band; its position drives the collapsing header. */
private const val KEY_HERO = "summary"

/** The small top bar appears once this much of the band has scrolled away. */
private const val HERO_COLLAPSED_AT = 0.6f

/** Opening entrance (D1): the band fades in, the sections below rise this far. */
private val EntranceRise = 12.dp

/**
 * The sections a document can be in. A document can be in several at once; only the one in the
 * section the user tapped grows into the document's page (shared keys must be unique, D3).
 */
private const val SECTION_EXPIRING = "expiring"
private const val SECTION_FAVORITES = "favorites"
private const val SECTION_RECENT = "recent"

/** Scroll distance per event (px) that counts as a direction change for the FAB. */
private const val FAB_SCROLL_THRESHOLD = 1f

/** Onyx "ink" of the vault band: ≤ 8 % white light in the top corner. */
private const val HERO_LIGHT_ALPHA = 0.08f

/** The gold rule under the vault band (section 16). */
private const val BAND_RULE_ALPHA = 0.6f

/** Hairlines on the band: the search button's ring and the lines between stats. */
private const val BAND_LINE_ALPHA = 0.16f

/** The gold status pill's fill. */
private const val STATUS_PILL_ALPHA = 0.14f

/** The date column of an expiring row and the dotted leaders of the category index. */
private val DateColumnWidth = 48.dp
private const val LEADER_ALPHA = 0.55f

/**
 * Home, laid out like a statement (section 16, Ledger) instead of a stack of cards: a full-width
 * onyx vault band (greeting, wordmark, Search, stats) under the status bar, then expiring documents
 * as dated rows, the categories as an index with counts, favorites and recent documents as rows, plus
 * "Add document". The band gives way to a small top bar on scroll and the FAB shrinks to its icon
 * while scrolling down.
 */
@Composable
fun HomeScreen(
    onOpenDocument: (documentId: Long) -> Unit,
    onOpenCategory: (categoryId: Long, PersonFilter) -> Unit,
    onOpenAllDocuments: (PersonFilter) -> Unit,
    onOpenFavorites: (PersonFilter) -> Unit,
    onOpenExpiring: (PersonFilter) -> Unit,
    onOpenExpired: (PersonFilter) -> Unit,
    onAddDocument: (personId: Long?) -> Unit,
    onSearch: () -> Unit,
    onManageCategories: () -> Unit,
    modifier: Modifier = Modifier,
    highlightedDocumentId: Long? = null,
    onHighlightShown: () -> Unit = {},
    playEntrance: Boolean = false,
    onEntrancePlayed: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reduced = LocalReducedMotion.current
    val entrance = remember { HomeEntrance(hidden = playEntrance && !reduced) }
    LaunchedEffect(playEntrance, state.isLoading) {
        if (playEntrance && !state.isLoading) {
            entrance.play(reduced)
            onEntrancePlayed()
        }
    }
    // The just-saved highlight plays once, on the first list that is shown after saving (D5).
    LaunchedEffect(highlightedDocumentId, state.isLoading) {
        if (highlightedDocumentId != null && !state.isLoading) {
            delay(SAVED_HIGHLIGHT_MS.toLong())
            onHighlightShown()
        }
    }
    HomeContent(
        state = state,
        entrance = entrance,
        highlightedDocumentId = highlightedDocumentId,
        // Lists opened from Home keep its person filter (section 14); a new document starts with that person.
        actions = HomeActions(
            onOpenDocument = onOpenDocument,
            onOpenCategory = { id -> onOpenCategory(id, state.personFilter) },
            onOpenAllDocuments = { onOpenAllDocuments(state.personFilter) },
            onOpenFavorites = { onOpenFavorites(state.personFilter) },
            onOpenExpiring = { onOpenExpiring(state.personFilter) },
            onOpenExpired = { onOpenExpired(state.personFilter) },
            onAddDocument = { onAddDocument((state.personFilter as? PersonFilter.Of)?.personId) },
            onSearch = onSearch,
            onManageCategories = onManageCategories,
            onPersonFilter = viewModel::setPersonFilter,
        ),
        modifier = modifier,
    )
}

/**
 * Home's opening entrance (section 11, D1): the vault band fades in while the sections below rise
 * [EntranceRise], staggered (step 0 = the band,
 * then one step per section, at most [Motion.STAGGER_MAX]). Every step uses the signature spring.
 * Values are read in graphics layers only. Fully shown unless [hidden] / [play] say otherwise.
 */
@Stable
private class HomeEntrance(hidden: Boolean) {
    private val steps = List(Motion.STAGGER_MAX) { Animatable(if (hidden) 0f else 1f) }

    /** 0 = hidden, 1 = in place (may overshoot 1 slightly). */
    fun progress(step: Int): Float = steps[step.coerceIn(0, steps.lastIndex)].value

    suspend fun play(reducedMotion: Boolean) = coroutineScope {
        steps.forEach { it.snapTo(if (reducedMotion) 1f else 0f) }
        if (reducedMotion) return@coroutineScope
        steps.forEachIndexed { index, step ->
            launch {
                delay(Motion.stagger(index).toLong())
                step.animateTo(1f, Motion.signatureSpring())
            }
        }
    }
}

/** The section rises into place during the opening entrance ([HomeEntrance], step [step] ≥ 1). */
private fun Modifier.entranceRise(entrance: HomeEntrance, step: Int): Modifier = graphicsLayer {
    val progress = entrance.progress(step)
    alpha = progress.coerceIn(0f, 1f)
    translationY = (1f - progress) * EntranceRise.toPx()
}

/** Everything Home can open; one object so the stateless content and previews stay short. */
private class HomeActions(
    val onOpenDocument: (Long) -> Unit = {},
    val onOpenCategory: (Long) -> Unit = {},
    val onOpenAllDocuments: () -> Unit = {},
    val onOpenFavorites: () -> Unit = {},
    val onOpenExpiring: () -> Unit = {},
    val onOpenExpired: () -> Unit = {},
    val onAddDocument: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onManageCategories: () -> Unit = {},
    val onPersonFilter: (PersonFilter) -> Unit = {},
)

@Composable
private fun HomeContent(
    state: HomeUiState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    entrance: HomeEntrance = remember { HomeEntrance(hidden = false) },
    highlightedDocumentId: Long? = null,
) {
    val listState = rememberLazyListState()
    // FAB: collapses to its icon while scrolling down, expands again on scroll up.
    var fabExpanded by rememberSaveable { mutableStateOf(true) }
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -FAB_SCROLL_THRESHOLD) {
                    fabExpanded = false
                } else if (available.y > FAB_SCROLL_THRESHOLD) {
                    fabExpanded = true
                }
                return Offset.Zero
            }
        }
    }
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 } }
    val heroCollapsed by remember { derivedStateOf { listState.heroCollapse() > HERO_COLLAPSED_AT } }
    // The onyx band runs under the status bar, so its icons are light until the small bar takes over.
    if (!state.isLoading && !heroCollapsed) {
        LightStatusBarIcons(lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f)
    }

    Scaffold(
        modifier = modifier.nestedScroll(fabScroll),
        floatingActionButton = {
            AddDocumentFab(expanded = fabExpanded || atTop, onClick = actions.onAddDocument)
        },
    ) { padding ->
        val topInset = padding.calculateTopPadding()
        val countUp = rememberStatsCountUp(ready = !state.isLoading, hasDocuments = state.totalDocumentCount > 0)
        // Nothing for 200 ms, then a skeleton of this layout; the content cross-fades in (section 11 E).
        LoadingContent(
            loading = state.isLoading,
            skeleton = { HomeSkeleton(Modifier.padding(top = topInset)) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .consumeWindowInsets(padding),
        ) {
            HomeList(
                state = state,
                actions = actions,
                listState = listState,
                entrance = entrance,
                countUp = countUp,
                highlightedDocumentId = highlightedDocumentId,
                topInset = topInset,
                modifier = Modifier.fillMaxSize(),
            )
            // The small bar exists only while content is under it, so it is always on surfaceContainer.
            AnimatedVisibility(
                visible = heroCollapsed,
                enter = Motion.enterFade(LocalReducedMotion.current),
                exit = Motion.exitFade(LocalReducedMotion.current),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsedHomeBar(topInset = topInset, onSearch = actions.onSearch)
            }
        }
    }
}

/** Home's stats have counted up in this process (it happens once, on a cold start). */
private object StatsCountUp {
    var played = false
}

/**
 * On a cold start only, Home's header stats count up from 0 (≤ 600 ms, section 11 E); after that
 * they roll like odometers when they change. Waits while the lock screen covers the app, so it is
 * seen. Returns 0..1 (1 = done; always 1 with "Remove animations").
 */
@Composable
private fun rememberStatsCountUp(ready: Boolean, hasDocuments: Boolean): State<Float> {
    val reduced = LocalReducedMotion.current
    val covered = LocalAppCovered.current
    val fraction = remember { Animatable(if (StatsCountUp.played || reduced) 1f else 0f) }
    LaunchedEffect(ready, covered) {
        if (!ready || covered || StatsCountUp.played) return@LaunchedEffect
        StatsCountUp.played = true
        if (reduced || !hasDocuments) {
            fraction.snapTo(1f)
        } else {
            fraction.animateTo(1f, Motion.tween(false, Motion.DURATION_XLONG, Motion.EmphasizedDecelerate))
        }
    }
    return fraction.asState()
}

@Composable
private fun HomeList(
    state: HomeUiState,
    actions: HomeActions,
    listState: LazyListState,
    entrance: HomeEntrance,
    highlightedDocumentId: Long?,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    countUp: State<Float> = remember { mutableFloatStateOf(1f) },
) {
    // The section of the row or card that was tapped (kept when coming back, so the page shrinks into it).
    var sharedSection by rememberSaveable { mutableStateOf<String?>(null) }
    val openFrom: (String, Long) -> Unit = { section, id ->
        sharedSection = section
        actions.onOpenDocument(id)
    }
    val categoryColumns =
        if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) CATEGORY_COLUMNS_LARGE_TEXT else CATEGORY_COLUMNS
    val edge = Modifier.padding(horizontal = Dimens.screenPadding)
    // No side padding on the list: the band and the horizontal rows run edge to edge.
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = FabClearance),
        verticalArrangement = Arrangement.spacedBy(Dimens.itemGap),
    ) {
        item(key = KEY_HERO) {
            VaultBand(
                today = state.today,
                topInset = topInset,
                documentCount = state.documentCount,
                expiringCount = state.expiringCount,
                expiredCount = state.expiredCount,
                onOpenAll = actions.onOpenAllDocuments,
                onOpenExpiring = actions.onOpenExpiring,
                onOpenExpired = actions.onOpenExpired,
                onSearch = actions.onSearch,
                countUp = countUp,
                modifier = Modifier.graphicsLayer { alpha = entrance.progress(0).coerceIn(0f, 1f) },
            )
        }
        // Section 14: Everyone · each person · Shared, only once a family member exists (D102).
        if (state.people.isNotEmpty()) {
            item(key = "people") {
                PersonFilterRow(
                    people = state.people,
                    selected = state.personFilter,
                    onSelect = actions.onPersonFilter,
                    modifier = Modifier.entranceRise(entrance, step = 1).padding(top = Dimens.space8),
                )
            }
        }

        if (state.totalDocumentCount == 0) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_body),
                    actionLabel = stringResource(R.string.action_add_document),
                    onAction = actions.onAddDocument,
                    hero = true,
                    modifier = Modifier.entranceRise(entrance, step = 2).then(edge),
                )
            }
        } else if (state.documentCount == 0) {
            // A person (or Shared) with no documents yet.
            item(key = "empty_person") {
                val person = (state.personFilter as? PersonFilter.Of)?.let { state.peopleById[it.personId] }
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_group),
                    title = if (person != null) {
                        stringResource(R.string.home_person_empty_title, person.name)
                    } else {
                        stringResource(R.string.home_shared_empty_title)
                    },
                    body = if (person != null) {
                        stringResource(R.string.home_person_empty_body, person.name)
                    } else {
                        stringResource(R.string.home_shared_empty_body)
                    },
                    actionLabel = stringResource(R.string.action_add_document),
                    onAction = actions.onAddDocument,
                    modifier = Modifier.entranceRise(entrance, step = 2).then(edge),
                )
            }
        }

        if (state.expiringSoon.isNotEmpty()) {
            item(key = "expiring_header") {
                SectionHeader(
                    title = stringResource(R.string.home_expiring_soon),
                    actionLabel = stringResource(R.string.action_see_all),
                    onAction = actions.onOpenExpiring,
                    modifier = Modifier.entranceRise(entrance, step = 2),
                )
            }
            item(key = "expiring_rows") {
                // One item, so the rows sit together on their dividers (no list gap between them).
                Column(Modifier.entranceRise(entrance, step = 3).then(edge)) {
                    state.expiringSoon.take(EXPIRING_ROWS).forEachIndexed { index, document ->
                        ExpiryRow(
                            document = document,
                            category = state.categoriesById[document.categoryId],
                            today = state.today,
                            onClick = { openFrom(SECTION_EXPIRING, document.id) },
                            divider = index > 0,
                            sharedElements = sharedSection == SECTION_EXPIRING,
                        )
                    }
                }
            }
        }

        item(key = "categories_header") {
            SectionHeader(
                title = stringResource(R.string.home_categories),
                actionLabel = stringResource(R.string.action_manage),
                onAction = actions.onManageCategories,
                modifier = Modifier.entranceRise(entrance, step = 4),
            )
        }
        item(key = "categories_index") {
            CategoryIndex(
                categories = state.categories,
                columns = categoryColumns,
                onOpenCategory = actions.onOpenCategory,
                modifier = Modifier.entranceRise(entrance, step = 5).then(edge),
            )
        }

        if (state.favorites.isNotEmpty()) {
            item(key = "favorites_header") {
                SectionHeader(
                    title = stringResource(R.string.home_favorites),
                    actionLabel = stringResource(R.string.action_see_all),
                    onAction = actions.onOpenFavorites,
                    modifier = Modifier.entranceRise(entrance, step = 5),
                )
            }
            item(key = "favorites_tiles") {
                FavoriteTiles(
                    documents = state.favorites.take(FAVORITE_TILES),
                    categoriesById = state.categoriesById,
                    cards = state.cards,
                    columns = categoryColumns,
                    onOpen = { openFrom(SECTION_FAVORITES, it) },
                    sharedElements = sharedSection == SECTION_FAVORITES,
                    highlightedDocumentId = highlightedDocumentId,
                    modifier = Modifier.entranceRise(entrance, step = 5).then(edge),
                )
            }
        }

        if (state.recent.isNotEmpty()) {
            item(key = "recent_header") {
                SectionHeader(
                    title = stringResource(R.string.home_recent),
                    actionLabel = stringResource(R.string.action_see_all),
                    onAction = actions.onOpenAllDocuments,
                    modifier = Modifier.entranceRise(entrance, step = 5),
                )
            }
            item(key = "recent_timeline") {
                RecentTimeline(
                    documents = state.recent.take(RECENT_ROWS),
                    categoriesById = state.categoriesById,
                    peopleById = state.peopleById,
                    today = state.today,
                    onOpen = { openFrom(SECTION_RECENT, it) },
                    sharedElements = sharedSection == SECTION_RECENT,
                    highlightedDocumentId = highlightedDocumentId,
                    modifier = Modifier
                        .entranceRise(entrance, step = 5)
                        .then(edge)
                        .animateContentSize(Motion.tween(LocalReducedMotion.current, Motion.DURATION_MEDIUM)),
                )
            }
        }

        item(key = "offline") {
            OfflineNote(Modifier.entranceRise(entrance, step = 5).fillMaxWidth().padding(top = Dimens.sectionGap))
        }
    }
}

/**
 * How far the hero has scrolled out of view: 0 = fully visible (or not reached yet), 1 = gone.
 * Reads the list's layout info, so call it from a layer / draw block or a `derivedStateOf`.
 */
private fun LazyListState.heroCollapse(): Float {
    val hero = layoutInfo.visibleItemsInfo.firstOrNull { it.key == KEY_HERO }
        ?: return if (firstVisibleItemIndex > 0) 1f else 0f
    if (hero.size <= 0) return 0f
    return (-hero.offset.toFloat() / hero.size).coerceIn(0f, 1f)
}

/** "Good morning · Saturday, 5 December": quiet text that makes Home feel alive without data. */
@Composable
private fun Greeting(
    today: LocalDate,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val context = LocalContext.current
    val hour = remember(today) { LocalTime.now().hour }
    val greeting = stringResource(
        when (hour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..16 -> R.string.home_greeting_afternoon
            else -> R.string.home_greeting_evening
        },
    )
    val date = remember(today) {
        val millis = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        DateUtils.formatDateTime(
            context,
            millis,
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR,
        )
    }
    Text(
        text = stringResource(R.string.home_greeting_with_date, greeting, date),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = modifier,
    )
}

/**
 * The vault band (section 16, Ledger): full width and running up under the status bar, in the onyx
 * "ink" (two close tones and a very soft light in the top corner) and closed by a thin gold rule —
 * a statement header, not a floating card. It holds the greeting, the shield + "Tijori" wordmark
 * with Search, the "Encrypted · Offline" pill, and the vault's state as numerals in columns that
 * open the matching lists (D58). Stats that are 0 are hidden; an empty vault shows a short tagline.
 * The ink comes from [LocalBrandColors], so wallpaper colors never change it.
 */
@Composable
private fun VaultBand(
    today: LocalDate,
    documentCount: Int,
    expiringCount: Int,
    expiredCount: Int,
    onOpenAll: () -> Unit,
    onOpenExpiring: () -> Unit,
    onOpenExpired: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    countUp: State<Float> = remember { mutableFloatStateOf(1f) },
) {
    val brand = LocalBrandColors.current
    val ink = brand.ink
    val onInk = brand.onInk
    val inkDeep = brand.inkDeep
    val rule = brand.signatureOnInk.copy(alpha = BAND_RULE_ALPHA)
    val line = onInk.copy(alpha = BAND_LINE_ALPHA)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                val tones = Brush.linearGradient(listOf(ink, inkDeep), start = Offset.Zero, end = Offset(size.width, size.height))
                val light = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = HERO_LIGHT_ALPHA), Color.Transparent),
                    center = Offset(size.width, 0f),
                    radius = size.maxDimension * 0.75f,
                )
                val ruleHeight = Dimens.hairline.toPx()
                onDrawBehind {
                    drawRect(tones)
                    drawRect(light)
                    drawRect(rule, topLeft = Offset(0f, size.height - ruleHeight), size = Size(size.width, ruleHeight))
                }
            }
            .padding(top = topInset)
            .padding(horizontal = Dimens.screenPadding + Dimens.space4)
            .padding(top = Dimens.space8, bottom = Dimens.space24),
    ) {
        CompositionLocalProvider(LocalContentColor provides onInk) {
            Greeting(today = today, color = onInk.copy(alpha = 0.72f))
            Row(
                modifier = Modifier.padding(top = Dimens.space8),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_category_shield),
                    contentDescription = null,
                    tint = brand.signatureOnInk,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = onSearch, modifier = Modifier.border(Dimens.hairline, line, CircleShape)) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
                }
            }
            VaultStatusPill(dot = brand.signatureOnInk, modifier = Modifier.padding(top = Dimens.space12))
            if (documentCount == 0) {
                Text(
                    text = stringResource(R.string.home_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onInk.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = Dimens.space16),
                )
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 20.dp).height(IntrinsicSize.Min)) {
                    LedgerStat(
                        count = documentCount,
                        label = pluralStringResource(R.plurals.home_stat_label_documents, documentCount),
                        onClick = onOpenAll,
                        countUp = countUp,
                        first = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (expiringCount > 0) {
                        VerticalDivider(thickness = Dimens.hairline, color = line, modifier = Modifier.padding(vertical = Dimens.space4))
                        LedgerStat(
                            count = expiringCount,
                            label = pluralStringResource(R.plurals.home_stat_label_expiring, expiringCount),
                            onClick = onOpenExpiring,
                            countUp = countUp,
                            icon = Icons.Filled.DateRange,
                            iconTint = urgencyAccentOnInk(ExpiryUrgency.WITHIN_7_DAYS),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (expiredCount > 0) {
                        VerticalDivider(thickness = Dimens.hairline, color = line, modifier = Modifier.padding(vertical = Dimens.space4))
                        LedgerStat(
                            count = expiredCount,
                            label = pluralStringResource(R.plurals.home_stat_label_expired, expiredCount),
                            onClick = onOpenExpired,
                            countUp = countUp,
                            icon = Icons.Filled.Warning,
                            iconTint = urgencyAccentOnInk(ExpiryUrgency.EXPIRED),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** "● Encrypted · Offline" on a faint gold pill: always true (section 15), never a control. */
@Composable
private fun VaultStatusPill(dot: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(dot.copy(alpha = STATUS_PILL_ALPHA), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Text(
            text = stringResource(R.string.home_vault_status),
            style = MaterialTheme.typography.labelMedium,
            color = LocalContentColor.current.copy(alpha = 0.92f),
        )
    }
}

/**
 * One column of the band's stats: a big Outfit numeral over a small label, no tile — the thin
 * lines between columns separate them. Tapping opens the matching list.
 */
@Composable
private fun LedgerStat(
    count: Int,
    label: String,
    onClick: () -> Unit,
    countUp: State<Float>,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
) {
    val onInk = LocalContentColor.current
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction)
            .clip(MaterialTheme.shapes.small)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .heightIn(min = Dimens.minTouchTarget)
            .padding(start = if (first) 0.dp else Dimens.space16, end = Dimens.space8, top = Dimens.space4, bottom = Dimens.space4),
    ) {
        StatNumber(count = count, countUp = countUp)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(14.dp))
            }
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = onInk.copy(alpha = 0.78f), maxLines = 2)
        }
    }
}

/**
 * The stat's numeral: counts up during [countUp] (cold start), then rolls like an odometer when
 * the count changes (a document saved or deleted). Only this composable reads the count-up.
 */
@Composable
private fun StatNumber(count: Int, countUp: State<Float>) {
    val fraction = countUp.value
    val style = MaterialTheme.typography.numeralLarge
    if (fraction < 1f) {
        Text(text = (count * fraction).roundToInt().toString(), style = style, maxLines = 1)
    } else {
        RollingNumber(value = count, style = style)
    }
}

/** The small bar the hero collapses into: the wordmark and Search, on `surfaceContainer`. */
@Composable
private fun CollapsedHomeBar(topInset: Dp, onSearch: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .padding(top = topInset)
                .heightIn(min = 64.dp)
                .padding(start = Dimens.screenPadding, end = Dimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onSearch) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
            }
        }
    }
}

/**
 * "Add document": extended on top and while scrolling up, just the icon while scrolling down.
 * The label fades and the width follows ([Motion] tokens; snaps with "Remove animations").
 */
@Composable
private fun AddDocumentFab(expanded: Boolean, onClick: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val label = stringResource(R.string.action_add_document)
    // Add document grows out of it and shrinks back into it (D4).
    // Solid primary (onyx in light, gold in dark): the screen's one primary action (section 16).
    FloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.sharedContainer(SharedKeys.ADD_DOCUMENT, cornerRadius = FabCornerRadius),
    ) {
        Row(
            modifier = Modifier
                .animateContentSize(Motion.tween(reduced, Motion.DURATION_MEDIUM))
                .padding(horizontal = Dimens.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, contentDescription = if (expanded) null else label)
            AnimatedVisibility(visible = expanded, enter = Motion.enterFade(reduced), exit = Motion.exitFade(reduced)) {
                Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = Dimens.space12))
            }
        }
    }
}

/**
 * A section label (section 16, Ledger): small letter-spaced capitals in `onSurfaceVariant`, like
 * the headings of a statement, with an optional text action at the end. TalkBack reads the title
 * as written, not spelled out.
 */
@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        // itemGap (8) + 16 = the 24 dp section gap.
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.space16)
            .heightIn(min = Dimens.minTouchTarget)
            .padding(start = Dimens.screenPadding + Dimens.space4, end = Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics {
                heading()
                contentDescription = title
            },
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * An "Expiring soon" row (section 16, Ledger): a date column (day over short month, plus the year
 * when it isn't this year), title and provider · category, and on the right the urgency icon and
 * words ("6 days left", "Today", "Expired") in the urgency color. Urgency is never color only.
 * Rows sit straight on the page; [divider] draws the hairline above every row but the first.
 */
@Composable
private fun ExpiryRow(
    document: Document,
    category: Category?,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = false,
    sharedElements: Boolean = false,
) {
    val expiry = document.expiryDate ?: return
    val status = ExpiryStatus.of(expiry, today)
    val colors = urgencyColors(status.urgency)
    val days = status.daysLeft
    val icon = urgencyIcon(status.urgency)
    val month = remember(expiry, today) {
        val short = expiry.month.getDisplayName(DateTextStyle.SHORT, Locale.getDefault()).uppercase(Locale.getDefault())
        if (expiry.year == today.year) short else "$short \u2019${expiry.year % 100}"
    }
    val subtitle = listOfNotNull(document.provider, category?.name).joinToString(" · ")
    Column(
        // Grows into the document's page (D3) when it is the row that was tapped.
        modifier = modifier
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = 0.dp, enabled = sharedElements)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(vertical = Dimens.space8),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(DateColumnWidth)
                    .clearAndSetSemantics { contentDescription = DateFormatting.format(expiry) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = expiry.dayOfMonth.toString(),
                    style = MaterialTheme.typography.numeralMedium.copy(fontSize = 22.sp, lineHeight = 24.sp),
                    maxLines = 1,
                )
                Text(
                    text = month,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                Text(
                    text = expiryWords(days),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
    }
}


/**
 * The categories as an index (section 16, Ledger): [columns] columns of entries, each on a
 * hairline — icon in the category's color, name, a dotted leader and the count, like a table of
 * contents. Empty categories get quieter names, so full ones stand out.
 */
@Composable
private fun CategoryIndex(
    categories: List<Category>,
    columns: Int,
    onOpenCategory: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        categories.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space24)) {
                row.forEach { category ->
                    CategoryIndexEntry(
                        category = category,
                        onClick = { onOpenCategory(category.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CategoryIndexEntry(
    category: Category,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = CategoryColors.parse(category.colorHex)
    val hasDocuments = category.documentCount > 0
    val textColor = if (hasDocuments) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val countText = pluralStringResource(R.plurals.document_count, category.documentCount, category.documentCount)
    Column(modifier) {
        HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = Dimens.minTouchTarget)
                .semantics(mergeDescendants = true) {},
            contentAlignment = Alignment.CenterStart,
        ) {
            // The name takes what it needs (up to most of the width); the leader fills the rest.
            val nameMax = maxWidth * 0.7f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = CategoryIcons.icon(category.iconKey),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = Dimens.space12).widthIn(max = nameMax),
                )
                DotLeader(Modifier.weight(1f).padding(start = Dimens.space8, end = Dimens.space8, top = Dimens.space8))
                Text(
                    text = category.documentCount.toString(),
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                    color = textColor,
                    modifier = Modifier.semantics { contentDescription = countText },
                )
            }
        }
    }
}

/** A dotted line from a name to its count. Decorative. */
@Composable
private fun DotLeader(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outline.copy(alpha = LEADER_ALPHA)
    Canvas(modifier.height(2.dp)) {
        val dot = 1.5.dp.toPx()
        drawLine(
            color = color,
            start = Offset(dot, size.height / 2),
            end = Offset(size.width - dot, size.height / 2),
            strokeWidth = dot,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 4.dp.toPx())),
        )
    }
}

/** "Works offline · stored only on this phone" as a small, non-interactive label. */
@Composable
private fun OfflineNote(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.space12, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_offline), contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.offline_badge), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ---- Previews (FLAG_SECURE makes emulator screenshots black) ----

private fun previewState(): HomeUiState {
    val today = PreviewSamples.today
    val expiring = listOf(
        PreviewSamples.passport,
        PreviewSamples.carInsurance,
        Document(id = 4, title = "Electricity bill", categoryId = 1, expiryDate = today),
        Document(id = 5, title = "Health cover", categoryId = 2, provider = "CarePlus", expiryDate = today.plusDays(21)),
    )
    return HomeUiState(
        isLoading = false,
        today = today,
        expiringSoon = expiring,
        categories = listOf(
            PreviewSamples.bills.copy(documentCount = 1),
            PreviewSamples.insurance,
            Category(id = 3, name = "Warranties", iconKey = "verified", colorHex = "#43A047", documentCount = 1),
            Category(id = 4, name = "IDs", iconKey = "badge", colorHex = "#5E35B1"),
            Category(id = 5, name = "Medical", iconKey = "medical", colorHex = "#E53935"),
        ),
        recent = listOf(PreviewSamples.warranty, PreviewSamples.carInsurance),
        favorites = listOf(PreviewSamples.carInsurance),
        documentCount = 12,
        totalDocumentCount = 12,
    )
}

@ThemePreviews
@Composable
private fun HomeContentPreview() {
    PreviewSurface { HomeContent(state = previewState(), actions = HomeActions()) }
}

@ThemePreviews
@Composable
private fun HomeEmptyPreview() {
    PreviewSurface {
        HomeContent(
            state = HomeUiState(isLoading = false, categories = previewState().categories.map { it.copy(documentCount = 0) }),
            actions = HomeActions(),
        )
    }
}

@ThemePreviews
@Composable
private fun VaultBandPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
            VaultBand(PreviewSamples.today, 12, 2, 1, {}, {}, {}, {})
            VaultBand(PreviewSamples.today, 0, 0, 0, {}, {}, {}, {})
        }
    }
}

@ThemePreviews
@Composable
private fun CollapsedBarAndFabPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
            CollapsedHomeBar(topInset = 0.dp, onSearch = {})
            Row(Modifier.padding(Dimens.screenPadding), horizontalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                AddDocumentFab(expanded = true, onClick = {})
                AddDocumentFab(expanded = false, onClick = {})
            }
        }
    }
}

@ThemePreviews
@Composable
private fun ExpiryRowsPreview() {
    val state = previewState()
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            SectionHeader(stringResource(R.string.home_expiring_soon), stringResource(R.string.action_see_all), {})
            state.expiringSoon.forEachIndexed { index, document ->
                ExpiryRow(document, state.categoriesById[document.categoryId], state.today, onClick = {}, divider = index > 0)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CategoryIndexPreview() {
    val state = previewState()
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            CategoryIndex(state.categories, columns = CATEGORY_COLUMNS, onOpenCategory = {})
            CategoryIndex(state.categories.take(3), columns = CATEGORY_COLUMNS_LARGE_TEXT, onOpenCategory = {})
            OfflineNote(Modifier.fillMaxWidth())
        }
    }
}
