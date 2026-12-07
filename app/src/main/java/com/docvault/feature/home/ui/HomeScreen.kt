package com.docvault.feature.home.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.docvault.core.designsystem.animateListItem
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.EmptyState
import com.docvault.core.designsystem.component.HomeSkeleton
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingNumber
import com.docvault.core.designsystem.component.ScrollToStartOnChange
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
import com.docvault.feature.documents.ui.components.DocumentCard
import com.docvault.feature.documents.ui.components.DocumentCardCorner
import com.docvault.feature.documents.ui.components.SAVED_HIGHLIGHT_MS
import com.docvault.feature.documents.ui.components.PreviewSamples
import com.docvault.feature.documents.ui.components.urgencyIcon
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CATEGORY_COLUMNS = 3

/** Large text (accessibility font sizes): two wider tiles per row so names and counts fit. */
private const val CATEGORY_COLUMNS_LARGE_TEXT = 2
private const val LARGE_FONT_SCALE = 1.3f

/** Category tint over the tile surface (section 10: ~12 %). */
private const val CATEGORY_TINT_ALPHA = 0.12f

private val ExpiringCardWidth = 200.dp
private val FavoriteCardWidth = 260.dp

/** Bottom padding so the last item can scroll above the extended FAB. */
private val FabClearance = 96.dp

/** Lazy list keys of the first items; the hero's position drives the collapsing header. */
private const val KEY_GREETING = "greeting"
private const val KEY_HERO = "summary"

/** The small top bar appears once this much of the hero has scrolled away. */
private const val HERO_COLLAPSED_AT = 0.6f

/** The hero shrinks to 94 % while it scrolls away (and fades out). */
private const val HERO_MIN_SCALE = 0.94f

/** Opening entrance (D1): the hero grows from this scale, the sections below rise this far. */
private const val ENTRANCE_HERO_SCALE = 0.94f
private val EntranceRise = 12.dp

/**
 * The sections a document card can be in. A document can be in several at once; only the card in
 * the section the user tapped grows into the document's page (shared keys must be unique, D3).
 */
private const val SECTION_EXPIRING = "expiring"
private const val SECTION_FAVORITES = "favorites"
private const val SECTION_RECENT = "recent"

/** Scroll distance per event (px) that counts as a direction change for the FAB. */
private const val FAB_SCROLL_THRESHOLD = 1f

/** The "Expiring soon" ring is full at this many days left and empty on the day. */
private const val RING_FULL_DAYS = 30f
private val RingSize = 60.dp
private val RingStroke = 4.dp

/** Deep-teal "ink" behind the hero: ≤ 8 % white light in the top corner (section 11). */
private const val HERO_LIGHT_ALPHA = 0.08f
private const val HERO_DEEP_TONE = 0.22f
private val HairlineWidth = 40.dp
private val HairlineHeight = 2.dp

/**
 * Home: greeting, the vault hero (wordmark + stats), search pill, expiring soon (with days-left
 * rings), category grid, favorites and recent documents, plus "Add document". The hero collapses
 * into a small top bar on scroll and the FAB shrinks to its icon while scrolling down.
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
 * Home's opening entrance (section 11, D1): the hero scales up from [ENTRANCE_HERO_SCALE] and
 * fades in while the sections below rise [EntranceRise], staggered (step 0 = greeting + hero,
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
                modifier = Modifier.fillMaxSize().padding(top = topInset),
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
    countUp: State<Float> = remember { mutableFloatStateOf(1f) },
) {
    // The section of the card that was tapped (kept when coming back, so the page shrinks into it).
    var sharedSection by rememberSaveable { mutableStateOf<String?>(null) }
    val openFrom: (String, Long) -> Unit = { section, id ->
        sharedSection = section
        actions.onOpenDocument(id)
    }
    val categoryColumns =
        if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) CATEGORY_COLUMNS_LARGE_TEXT else CATEGORY_COLUMNS
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            top = Dimens.space8,
            bottom = FabClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.itemGap),
    ) {
        item(key = KEY_GREETING) {
            Greeting(
                today = state.today,
                modifier = Modifier.graphicsLayer { alpha = entrance.progress(0).coerceIn(0f, 1f) },
            )
        }
        item(key = KEY_HERO) {
            VaultHero(
                documentCount = state.documentCount,
                expiringCount = state.expiringCount,
                expiredCount = state.expiredCount,
                onOpenAll = actions.onOpenAllDocuments,
                onOpenExpiring = actions.onOpenExpiring,
                onOpenExpired = actions.onOpenExpired,
                countUp = countUp,
                // Shrinks and fades while it scrolls away; read in the layer, so no recomposition.
                // The opening entrance (D1) grows it from 0.94 the same way.
                modifier = Modifier.graphicsLayer {
                    val collapse = listState.heroCollapse()
                    val entered = entrance.progress(0)
                    alpha = (1f - collapse) * entered.coerceIn(0f, 1f)
                    val scale = (1f - (1f - HERO_MIN_SCALE) * collapse) *
                        (ENTRANCE_HERO_SCALE + (1f - ENTRANCE_HERO_SCALE) * entered)
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
        item(key = "search") {
            SearchPill(
                onClick = actions.onSearch,
                modifier = Modifier.entranceRise(entrance, step = 1).padding(top = Dimens.space4),
            )
        }
        // Section 14: Everyone · each person · Shared, only once a family member exists (D102).
        if (state.people.isNotEmpty()) {
            item(key = "people") {
                PersonFilterRow(
                    people = state.people,
                    selected = state.personFilter,
                    onSelect = actions.onPersonFilter,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.entranceRise(entrance, step = 1),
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
                    modifier = Modifier.entranceRise(entrance, step = 2),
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
                    modifier = Modifier.entranceRise(entrance, step = 2),
                )
            }
        }

        if (state.expiringSoon.isNotEmpty()) {
            item(key = "expiring_header") {
                SectionHeader(stringResource(R.string.home_expiring_soon), modifier = Modifier.entranceRise(entrance, step = 2))
            }
            item(key = "expiring_row") {
                LazyRow(
                    state = rememberRowStartingAtFirst(state.expiringSoon.first().id),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap),
                    modifier = Modifier.entranceRise(entrance, step = 3),
                ) {
                    items(state.expiringSoon, key = { it.id }) { document ->
                        ExpiringCard(
                            document = document,
                            category = state.categoriesById[document.categoryId],
                            today = state.today,
                            onClick = { openFrom(SECTION_EXPIRING, document.id) },
                            sharedElements = sharedSection == SECTION_EXPIRING,
                            modifier = animateListItem(),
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
        items(state.categories.chunked(categoryColumns), key = { row -> "cat_" + row.first().id }) { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap),
                modifier = Modifier.entranceRise(entrance, step = 5),
            ) {
                row.forEach { category ->
                    CategoryTile(
                        category = category,
                        onClick = { actions.onOpenCategory(category.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(categoryColumns - row.size) { Spacer(Modifier.weight(1f)) }
            }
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
            item(key = "favorites_row") {
                LazyRow(
                    state = rememberRowStartingAtFirst(state.favorites.first().id),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap),
                    modifier = Modifier.entranceRise(entrance, step = 5),
                ) {
                    items(state.favorites, key = { it.id }) { document ->
                        DocumentCard(
                            document = document,
                            category = state.categoriesById[document.categoryId],
                            cover = state.covers[document.id],
                            card = state.cards[document.id],
                            onClick = { openFrom(SECTION_FAVORITES, document.id) },
                            today = state.today,
                            sharedElements = sharedSection == SECTION_FAVORITES,
                            justSaved = document.id == highlightedDocumentId,
                            person = document.personId?.let(state.peopleById::get),
                            modifier = animateListItem(Modifier.width(FavoriteCardWidth)),
                        )
                    }
                }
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
            items(state.recent, key = { "recent_" + it.id }) { document ->
                DocumentCard(
                    document = document,
                    category = state.categoriesById[document.categoryId],
                    cover = state.covers[document.id],
                    card = state.cards[document.id],
                    onClick = { openFrom(SECTION_RECENT, document.id) },
                    today = state.today,
                    sharedElements = sharedSection == SECTION_RECENT,
                    justSaved = document.id == highlightedDocumentId,
                    person = document.personId?.let(state.peopleById::get),
                    modifier = animateListItem(Modifier.entranceRise(entrance, step = 5)),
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
        ?: return if (firstVisibleItemIndex > 1) 1f else 0f
    if (hero.size <= 0) return 0f
    return (-hero.offset.toFloat() / hero.size).coerceIn(0f, 1f)
}

/** A row state that jumps back to the start when a different document becomes first (e.g. after a date edit). */
@Composable
private fun rememberRowStartingAtFirst(firstId: Long): LazyListState {
    val listState = rememberLazyListState()
    ScrollToStartOnChange(listState, key = firstId.toString())
    return listState
}

/** "Good morning · Saturday, 5 December": quiet text that makes Home feel alive without data. */
@Composable
private fun Greeting(today: LocalDate, modifier: Modifier = Modifier) {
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Dimens.space4, vertical = Dimens.space4),
    )
}

/**
 * The vault hero (section 11): a deep teal "ink" card — two close tones and a very soft light in
 * the top corner — with the "Tijori" wordmark, a short brass hairline, and the vault's state as big
 * numerals that open the matching lists (D58). Stats that are 0 are hidden; an empty vault shows
 * a short tagline. Ink = `primary` in light, `primaryContainer` in dark (both deep teal with the
 * brand palette, and still dark-on-light-text with wallpaper colors).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultHero(
    documentCount: Int,
    expiringCount: Int,
    expiredCount: Int,
    onOpenAll: () -> Unit,
    onOpenExpiring: () -> Unit,
    onOpenExpired: () -> Unit,
    modifier: Modifier = Modifier,
    countUp: State<Float> = remember { mutableFloatStateOf(1f) },
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val ink = if (dark) colors.primaryContainer else colors.primary
    val onInk = if (dark) colors.onPrimaryContainer else colors.onPrimary
    val inkDeep = lerp(ink, Color.Black, HERO_DEEP_TONE)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .drawWithCache {
                val tones = Brush.linearGradient(listOf(ink, inkDeep), start = Offset.Zero, end = Offset(size.width, size.height))
                val light = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = HERO_LIGHT_ALPHA), Color.Transparent),
                    center = Offset(size.width, 0f),
                    radius = size.maxDimension * 0.75f,
                )
                onDrawBehind {
                    drawRect(tones)
                    drawRect(light)
                }
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides onInk) {
            Column(Modifier.padding(start = Dimens.space24, end = Dimens.space24, top = Dimens.space24, bottom = 20.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.semantics { heading() },
                )
                // The brand's one brass moment on Home.
                Box(
                    Modifier
                        .padding(top = Dimens.space8)
                        .size(width = HairlineWidth, height = HairlineHeight)
                        .background(LocalBrandColors.current.brassOnInk, CircleShape),
                )
                if (documentCount == 0) {
                    Text(
                        text = stringResource(R.string.home_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onInk.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = Dimens.space16, bottom = Dimens.space4),
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.padding(top = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space8),
                    ) {
                        HeroStat(
                            count = documentCount,
                            label = pluralStringResource(R.plurals.home_stat_label_documents, documentCount),
                            onClick = onOpenAll,
                            countUp = countUp,
                        )
                        if (expiringCount > 0) {
                            HeroStat(
                                count = expiringCount,
                                label = pluralStringResource(R.plurals.home_stat_label_expiring, expiringCount),
                                onClick = onOpenExpiring,
                                countUp = countUp,
                                icon = Icons.Filled.DateRange,
                                iconTint = urgencyAccentOnInk(ExpiryUrgency.WITHIN_7_DAYS),
                            )
                        }
                        if (expiredCount > 0) {
                            HeroStat(
                                count = expiredCount,
                                label = pluralStringResource(R.plurals.home_stat_label_expired, expiredCount),
                                onClick = onOpenExpired,
                                countUp = countUp,
                                icon = Icons.Filled.Warning,
                                iconTint = urgencyAccentOnInk(ExpiryUrgency.EXPIRED),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A big Fraunces numeral over a small label, on a faint tile; tapping opens the matching list. */
@Composable
private fun HeroStat(
    count: Int,
    label: String,
    onClick: () -> Unit,
    countUp: State<Float>,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
) {
    val onInk = LocalContentColor.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = onInk.copy(alpha = 0.10f),
        contentColor = onInk,
        interactionSource = interaction,
        modifier = Modifier.pressScale(interaction).widthIn(min = 84.dp),
    ) {
        Column(Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space8)) {
            StatNumber(count = count, countUp = countUp)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(14.dp))
                }
                Text(text = label, style = MaterialTheme.typography.labelMedium, color = onInk.copy(alpha = 0.85f))
            }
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
    FloatingActionButton(onClick = onClick, modifier = Modifier.sharedContainer(SharedKeys.ADD_DOCUMENT, cornerRadius = FabCornerRadius)) {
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

/** Looks like a search field but is a button that opens the Search screen. */
@Composable
private fun SearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction).fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = Dimens.space16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text(stringResource(R.string.home_search_pill), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        // itemGap (8) + 16 = the 24 dp section gap.
        modifier = modifier.fillMaxWidth().padding(top = Dimens.space16).heightIn(min = Dimens.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * Days-left ring + text, then title and provider. The ring is full at 30 days and empty on the
 * day; it shows the number of days left, or the urgency icon once due. The urgency icon and words
 * mean color is never the only signal. Every card has the same lines, so cards in the row are the
 * same height.
 */
@Composable
private fun ExpiringCard(
    document: Document,
    category: Category?,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sharedElements: Boolean = false,
) {
    val expiry = document.expiryDate ?: return
    val status = ExpiryStatus.of(expiry, today)
    val colors = urgencyColors(status.urgency)
    val days = status.daysLeft
    val icon = urgencyIcon(status.urgency)
    val interaction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
        interactionSource = interaction,
        // Grows into the document's page (D3) when it is the card that was tapped.
        modifier = modifier
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = DocumentCardCorner, enabled = sharedElements)
            .pressScale(interaction)
            .width(ExpiringCardWidth),
    ) {
        Column(Modifier.padding(Dimens.cardPadding)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space12), verticalAlignment = Alignment.CenterVertically) {
                DaysLeftRing(
                    fraction = (days / RING_FULL_DAYS).coerceIn(0f, 1f),
                    color = colors.accent,
                    track = colors.content.copy(alpha = 0.15f),
                    ringKey = document.id,
                ) {
                    if (days > 0) {
                        Text(
                            text = days.toString(),
                            style = MaterialTheme.typography.numeralMedium,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 12.sp,
                                maxFontSize = MaterialTheme.typography.numeralMedium.fontSize,
                            ),
                            modifier = Modifier.padding(horizontal = Dimens.space8),
                        )
                    } else if (icon != null) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    if (days > 0) {
                        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = pluralStringResource(R.plurals.home_card_days_left, days.toCount(), days.toCount()),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = stringResource(if (days == 0L) R.string.home_card_today else R.string.home_card_expired),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = when {
                            days >= 0L -> DateFormatting.format(expiry)
                            days == -1L -> stringResource(R.string.home_card_yesterday)
                            else -> pluralStringResource(R.plurals.home_card_days_ago, (-days).toCount(), (-days).toCount())
                        },
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(Dimens.space12))
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = document.provider ?: category?.name.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A thin circular arc ([fraction] of a full turn, from 12 o'clock) around [content]. It draws in
 * once (450 ms) the first time the card with [ringKey] appears — not again after scrolling away
 * and back, or returning to Home — and is drawn complete when animations are off. The sweep is
 * read in the draw phase, so animating it never recomposes.
 */
@Composable
private fun DaysLeftRing(
    fraction: Float,
    color: Color,
    track: Color,
    ringKey: Long,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var drawn by rememberSaveable(ringKey) { mutableStateOf(false) }
    val progress = remember(ringKey) { Animatable(if (drawn || reduced) 1f else 0f) }
    LaunchedEffect(ringKey) {
        if (!drawn) {
            progress.animateTo(1f, Motion.tween(reduced, Motion.DURATION_LONG, Motion.EmphasizedDecelerate))
            drawn = true
        }
    }
    Box(
        modifier = Modifier
            .size(RingSize)
            .drawBehind {
                val stroke = RingStroke.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(inset, inset)
                drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
                val sweep = 360f * fraction * progress.value
                if (sweep > 0f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private fun Long.toCount(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/**
 * A filled tile tinted with the category color; icon top-left, name and count below.
 * Empty categories stay untinted with quieter text, so full ones stand out.
 */
@Composable
private fun CategoryTile(
    category: Category,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val color = CategoryColors.parse(category.colorHex)
    val hasDocuments = category.documentCount > 0
    val interaction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (hasDocuments) color.copy(alpha = CATEGORY_TINT_ALPHA).compositeOver(base) else base,
        ),
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.space12),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Icon(
                imageVector = CategoryIcons.icon(category.iconKey),
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(bottom = Dimens.space4).size(24.dp),
            )
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (hasDocuments) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.document_count, category.documentCount, category.documentCount),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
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
private fun VaultHeroPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
            Greeting(today = PreviewSamples.today)
            VaultHero(12, 2, 1, {}, {}, {})
            VaultHero(0, 0, 0, {}, {}, {})
            SearchPill(onClick = {})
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
private fun ExpiringCardsPreview() {
    val state = previewState()
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
                state.expiringSoon.take(2).forEach {
                    ExpiringCard(it, state.categoriesById[it.categoryId], state.today, onClick = {})
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
                state.expiringSoon.drop(2).forEach {
                    ExpiringCard(it, state.categoriesById[it.categoryId], state.today, onClick = {})
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CategoryTilesPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
                CategoryTile(PreviewSamples.insurance, onClick = {}, modifier = Modifier.weight(1f))
                CategoryTile(PreviewSamples.bills, onClick = {}, modifier = Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
            OfflineNote(Modifier.fillMaxWidth())
        }
    }
}
