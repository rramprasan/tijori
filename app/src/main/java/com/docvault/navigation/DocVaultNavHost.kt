package com.docvault.navigation

import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.docvault.R
import com.docvault.feature.money.ui.LoanScheduleScreen
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.ui.PeopleScreen
import com.docvault.ShareResult
import com.docvault.core.designsystem.LocalNavAnimatedVisibilityScope
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.LocalSharedTransitionScope
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.notifications.NotificationTarget
import com.docvault.feature.backup.ui.BackupScreen
import com.docvault.feature.categories.ui.CategoriesScreen
import com.docvault.feature.documents.ui.DeletedDocumentViewModel
import com.docvault.feature.documents.ui.components.summaryFor
import com.docvault.feature.documents.ui.detail.DocumentDetailScreen
import com.docvault.feature.documents.ui.edit.DocumentEditScreen
import com.docvault.feature.documents.ui.list.DocumentListScreen
import com.docvault.feature.documents.ui.viewer.ViewerScreen
import com.docvault.feature.home.ui.HomeScreen
import com.docvault.feature.money.ui.BillsScreen
import com.docvault.feature.money.ui.BudgetsScreen
import com.docvault.feature.money.ui.DebtsScreen
import com.docvault.feature.money.ui.MoneyAccountsScreen
import com.docvault.feature.money.ui.MoneyAvailabilityViewModel
import com.docvault.feature.money.ui.MoneyCategoriesScreen
import com.docvault.feature.money.ui.MoneyReportScreen
import com.docvault.feature.money.ui.MoneyScreen
import com.docvault.feature.money.ui.TransactionDetailScreen
import com.docvault.feature.money.ui.TransactionListScreen
import com.docvault.feature.reminders.ui.RemindersScreen
import com.docvault.feature.search.ui.SearchScreen
import com.docvault.feature.settings.ui.LicensesScreen
import com.docvault.feature.settings.ui.SettingsScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** Height of the M3 `NavigationBar` above the navigation-bar inset. */
private val BottomBarHeight = 80.dp

/**
 * A document is deleted this long after its page starts closing, so the user sees its card first
 * (the page shrinks back into it, D3) and then sees the card collapse (D5).
 */
private const val DELETE_AFTER_CLOSE_MS = Motion.DURATION_LONG + Motion.DURATION_XSHORT

/**
 * App shell: a Scaffold with the bottom bar and the NavHost for all destinations, inside a
 * `SharedTransitionLayout` for the container transforms (section 11, D3 / D4).
 *
 * Back behaviour: switching tabs pops back to Home (the start destination) while
 * saving each tab's state, so Back from any tab returns to Home and Back on Home exits.
 * The bottom bar is shown on the four tabs only (not on detail, edit, viewer and other full screens).
 *
 * Screen transitions (section 11): tabs fade through; pushed screens use shared axis X; the screen
 * under a document, the viewer or Edit stays and fades slowly while the card / FAB grows into it.
 * Popping a pushed screen also shrinks it to 0.9 with rounded corners ([Motion.popExit]); the
 * predictive back gesture seeks that with the finger, showing the screen below.
 *
 * @param playHomeEntrance Home plays its opening entrance (D1) the next time it is shown.
 */
@OptIn(ExperimentalLayoutApi::class) // the "ignoring visibility" insets (viewer)
@Composable
fun DocVaultNavHost(
    modifier: Modifier = Modifier,
    shareResults: Flow<ShareResult> = emptyFlow(),
    notificationTargets: Flow<NotificationTarget> = emptyFlow(),
    playHomeEntrance: Boolean = false,
    onHomeEntrancePlayed: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val onTopLevel = currentDestination.isTopLevel()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    val deletedDocuments: DeletedDocumentViewModel = hiltViewModel()
    // Section 17: the Money tab shows only while "Track money" is on.
    val moneyAvailability: MoneyAvailabilityViewModel = hiltViewModel()
    val moneyEnabled by moneyAvailability.enabled.collectAsStateWithLifecycle()
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    // The graph builder below keeps its first lambdas, so changing values reach it through States.
    val reducedMotionState = rememberUpdatedState(reducedMotion)
    val homeEntrance = rememberUpdatedState(playHomeEntrance)
    val homeEntrancePlayed = rememberUpdatedState(onHomeEntrancePlayed)
    // Just saved in Edit: its card gets a soft highlight on the next list it appears in (D5).
    val highlightedDocument = rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(deletedDocuments) {
        deletedDocuments.undoFailed.collect {
            snackbarHostState.showSnackbar(resources.getString(R.string.document_delete_undo_failed), SnackbarKind.WARNING)
        }
    }

    // A document was deleted from its page: the page closed first, then the card collapsed;
    // offer Undo here, on the screen below (D50). Undo brings the card back in place.
    LaunchedEffect(deletedDocuments) {
        deletedDocuments.deleted.collect { result ->
            launch {
                val message = resources.getString(R.string.document_deleted, result.title)
                if (!result.undoable) {
                    snackbarHostState.showSnackbar(message, SnackbarKind.INFO)
                    return@launch
                }
                var undone = false
                try {
                    val action = snackbarHostState.showSnackbar(
                        message = message,
                        kind = SnackbarKind.UNDO,
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        undone = true
                        deletedDocuments.undo(result.documentId)
                    }
                } finally {
                    // Dismissed, timed out, replaced by another snackbar or the activity went away.
                    if (!undone) deletedDocuments.finish(result.documentId)
                }
            }
        }
    }

    val onDeleteDocument: (Long) -> Unit = { id ->
        navController.popBackStack()
        deletedDocuments.delete(id, afterMillis = if (reducedMotionState.value) 0L else DELETE_AFTER_CLOSE_MS.toLong())
    }

    // "Share to Tijori": open Add Document with the shared files attached.
    LaunchedEffect(shareResults) {
        shareResults.collect { result ->
            if (result.stagedIds.isNotEmpty()) {
                navController.navigate(DocumentEditRoute(pendingFileIds = result.stagedIds))
            }
            resources.summaryFor(result.failures)?.let { message ->
                launch { snackbarHostState.showSnackbar(message, SnackbarKind.WARNING) }
            }
        }
    }

    // A tapped reminder notification: the document (Back returns to where the user was), or the
    // edit screen on top of it for "Mark as renewed"; the group summary opens the Reminders tab,
    // a bill's the Money tab.
    LaunchedEffect(notificationTargets) {
        notificationTargets.collect { target ->
            when (target) {
                is NotificationTarget.Document -> {
                    navController.navigate(DocumentDetailRoute(target.documentId))
                    if (target.edit) navController.navigate(DocumentEditRoute(documentId = target.documentId))
                }
                NotificationTarget.Reminders -> navController.navigateToTopLevel(TopLevelDestination.REMINDERS)
                NotificationTarget.Money -> navController.navigateToTopLevel(TopLevelDestination.MONEY)
                NotificationTarget.Backup -> navController.navigate(BackupRoute) { launchSingleTop = true }
            }
        }
    }

    val openDocument: (Long) -> Unit = { id -> navController.navigate(DocumentDetailRoute(id)) }
    val addDocument: (Long?, Long?) -> Unit = { categoryId, personId ->
        navController.navigate(DocumentEditRoute(categoryId = categoryId, personId = personId))
    }
    // Section 14: lists opened from Home keep its person filter.
    val openList: (DocumentListRoute, PersonFilter) -> Unit = { route, filter ->
        navController.navigate(
            route.copy(
                personId = (filter as? PersonFilter.Of)?.personId,
                sharedOnly = filter == PersonFilter.Shared,
            ),
        )
    }
    val openSearch: () -> Unit = { navController.navigate(SearchRoute) { launchSingleTop = true } }
    val onHighlightShown: () -> Unit = { highlightedDocument.value = null }

    // The viewer is true black edge to edge (section 11 B): the strips under the system bars too.
    val onViewer = currentDestination?.hasRoute<ViewerRoute>() == true
    Scaffold(
        modifier = modifier,
        containerColor = if (onViewer) Color.Black else MaterialTheme.colorScheme.background,
        // The viewer hides the system bars with its chrome; keep their space so pages don't jump.
        contentWindowInsets = if (onViewer) WindowInsets.systemBarsIgnoringVisibility else ScaffoldDefaults.contentWindowInsets,
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onTopLevel) {
                DocVaultBottomBar(
                    destinations = visibleTabs(moneyEnabled),
                    currentDestination = currentDestination,
                    onNavigate = { destination ->
                        if (!currentDestination.isOnTab(destination)) {
                            navController.navigateToTopLevel(destination)
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        // Bottom padding is per screen (below): a tab keeps room for the bottom bar while it
        // animates out under a full screen, so its FAB and cards don't jump when the bar goes.
        // Top padding is per screen too: the navy bands of Home and Reminders run up under the
        // status bar (section 16).
        val hostPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection),
            end = innerPadding.calculateEndPadding(layoutDirection),
        )
        // From the insets, not innerPadding: that is only updated in layout, so in composition it
        // still holds the last frame's value (with or without the bar) and the FAB would jump.
        // Ignoring visibility: the viewer hides the bars, and its pages must not move when it does.
        val navigationBar = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        val tabBottom = rememberUpdatedState(navigationBar + BottomBarHeight)
        val screenBottom = rememberUpdatedState(navigationBar)
        val statusBar = rememberUpdatedState(WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding())
        val underStatusBar = remember { mutableStateOf(0.dp) }

        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    modifier = Modifier
                        .padding(hostPadding)
                        .consumeWindowInsets(hostPadding),
                    enterTransition = {
                        if (isTabSwitch()) {
                            Motion.fadeThroughEnter(reducedMotion)
                        } else {
                            Motion.sharedAxisXEnter(density, forward = true, reducedMotion)
                        }
                    },
                    exitTransition = {
                        when {
                            isTabSwitch() -> Motion.fadeThroughExit(reducedMotion)
                            targetState.destination.isContainerScreen() -> Motion.containerHoldExit(reducedMotion)
                            else -> Motion.sharedAxisXExit(density, forward = true, reducedMotion)
                        }
                    },
                    popEnterTransition = {
                        when {
                            isTabSwitch() -> Motion.fadeThroughEnter(reducedMotion)
                            initialState.destination.isContainerScreen() -> Motion.containerHoldEnter(reducedMotion)
                            else -> Motion.sharedAxisXEnter(density, forward = false, reducedMotion)
                        }
                    },
                    // Predictive back seeks these with the finger (Navigation's seekable transitions).
                    popExitTransition = {
                        when {
                            isTabSwitch() -> Motion.fadeThroughExit(reducedMotion)
                            // The page shrinks back into its card / FAB (D3 / D4), or shared axis.
                            initialState.destination.isContainerScreen() ->
                                Motion.sharedAxisXExit(density, forward = false, reducedMotion)
                            else -> Motion.popExit(density, reducedMotion)
                        }
                    },
                ) {
                    composable<HomeRoute> {
                        Destination(tabBottom, underStatusBar) {
                            HomeScreen(
                                onOpenDocument = openDocument,
                                onOpenCategory = { id, filter -> openList(DocumentListRoute(categoryId = id), filter) },
                                onOpenAllDocuments = { filter ->
                                    if (filter == PersonFilter.Everyone) {
                                        navController.navigateToTopLevel(TopLevelDestination.DOCUMENTS)
                                    } else {
                                        openList(DocumentListRoute(), filter)
                                    }
                                },
                                onOpenFavorites = { filter -> openList(DocumentListRoute(favoritesOnly = true), filter) },
                                onOpenExpiring = { filter -> openList(DocumentListRoute(sortByExpiry = true), filter) },
                                onOpenExpired = { filter -> openList(DocumentListRoute(expiredOnly = true), filter) },
                                onAddDocument = { personId -> addDocument(null, personId) },
                                onSearch = openSearch,
                                onManageCategories = { navController.navigate(CategoriesRoute) { launchSingleTop = true } },
                                onOpenMoney = { navController.navigateToTopLevel(TopLevelDestination.MONEY) },
                                onOpenSettings = { navController.navigateToTopLevel(TopLevelDestination.SETTINGS) },
                                highlightedDocumentId = highlightedDocument.value,
                                onHighlightShown = onHighlightShown,
                                playEntrance = homeEntrance.value,
                                onEntrancePlayed = { homeEntrancePlayed.value() },
                            )
                        }
                    }
                    // The Documents tab: all documents, no back arrow.
                    composable<DocumentsRoute> {
                        Destination(tabBottom, statusBar) {
                            DocumentListScreen(
                                onOpenDocument = openDocument,
                                onAddDocument = addDocument,
                                onSearch = openSearch,
                                highlightedDocumentId = highlightedDocument.value,
                                onHighlightShown = onHighlightShown,
                            )
                        }
                    }
                    composable<MoneyRoute> {
                        Destination(tabBottom, statusBar) {
                            MoneyScreen(
                                onOpenTransaction = { id -> navController.navigate(TransactionDetailRoute(id)) },
                                onOpenList = { month, kind, categoryId ->
                                    navController.navigate(TransactionListRoute(month.year, month.monthValue, kind?.name, categoryId))
                                },
                                onOpenDocument = openDocument,
                                onOpenBills = { navController.navigate(BillsRoute) { launchSingleTop = true } },
                                onOpenBudgets = { navController.navigate(BudgetsRoute) { launchSingleTop = true } },
                                onOpenDebts = { navController.navigate(DebtsRoute) { launchSingleTop = true } },
                                onOpenReport = { month ->
                                    navController.navigate(MoneyReportRoute(month.year, month.monthValue)) { launchSingleTop = true }
                                },
                                onAddLoan = { categoryId -> addDocument(categoryId, null) },
                            )
                        }
                    }
                    composable<BillsRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            BillsScreen(onBack = { navController.popBackStack() }, onOpenDocument = openDocument)
                        }
                    }
                    composable<BudgetsRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { BudgetsScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<DebtsRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { DebtsScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<MoneyReportRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            MoneyReportScreen(
                                onBack = { navController.popBackStack() },
                                onOpenList = { month, kind, categoryId, personId ->
                                    navController.navigate(TransactionListRoute(month.year, month.monthValue, kind?.name, categoryId, personId))
                                },
                            )
                        }
                    }
                    composable<LoanScheduleRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { LoanScheduleScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<TransactionListRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            TransactionListScreen(
                                onBack = { navController.popBackStack() },
                                onOpenTransaction = { id -> navController.navigate(TransactionDetailRoute(id)) },
                            )
                        }
                    }
                    composable<TransactionDetailRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            TransactionDetailScreen(onBack = { navController.popBackStack() }, onOpenDocument = openDocument)
                        }
                    }
                    composable<MoneyAccountsRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { MoneyAccountsScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<MoneyCategoriesRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { MoneyCategoriesScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<RemindersRoute> {
                        // Its navy band runs up under the status bar too.
                        Destination(tabBottom, underStatusBar) { RemindersScreen(onOpenDocument = openDocument) }
                    }
                    composable<SettingsRoute> {
                        Destination(tabBottom, statusBar) {
                            SettingsScreen(
                                onOpenBackup = { navController.navigate(BackupRoute) { launchSingleTop = true } },
                                onOpenLicenses = { navController.navigate(LicensesRoute) { launchSingleTop = true } },
                                onOpenPeople = { navController.navigate(PeopleRoute) { launchSingleTop = true } },
                                onOpenMoneyAccounts = { navController.navigate(MoneyAccountsRoute) { launchSingleTop = true } },
                                onOpenMoneyCategories = { navController.navigate(MoneyCategoriesRoute) { launchSingleTop = true } },
                                onOpenBudgets = { navController.navigate(BudgetsRoute) { launchSingleTop = true } },
                            )
                        }
                    }
                    composable<LicensesRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { LicensesScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<BackupRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { BackupScreen(onBack = { navController.popBackStack() }) }
                    }

                    composable<DocumentListRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            DocumentListScreen(
                                onOpenDocument = openDocument,
                                onAddDocument = addDocument,
                                onSearch = openSearch,
                                onBack = { navController.popBackStack() },
                                highlightedDocumentId = highlightedDocument.value,
                                onHighlightShown = onHighlightShown,
                            )
                        }
                    }
                    composable<DocumentDetailRoute> {
                        Destination(screenBottom, statusBar) {
                            DocumentDetailScreen(
                                onBack = { navController.popBackStack() },
                                onDelete = onDeleteDocument,
                                onEdit = { id -> navController.navigate(DocumentEditRoute(documentId = id)) },
                                onOpenAttachment = { id -> navController.navigate(ViewerRoute(id)) },
                                onOpenCategory = { id -> navController.navigate(DocumentListRoute(categoryId = id)) },
                                onOpenPerson = { id -> navController.navigate(DocumentListRoute(personId = id)) },
                                onOpenDocument = openDocument,
                                onOpenLoanSchedule = { id -> navController.navigate(LoanScheduleRoute(id)) { launchSingleTop = true } },
                            )
                        }
                    }
                    composable<DocumentEditRoute> {
                        // Its navy header runs up under the status bar, like Home's band (section 16).
                        Destination(screenBottom, underStatusBar) {
                            DocumentEditScreen(
                                onBack = { navController.popBackStack() },
                                onSaved = { id, isNew ->
                                    highlightedDocument.value = id
                                    if (isNew) {
                                        // Replace "Add document" with the new document's detail screen.
                                        navController.navigate(DocumentDetailRoute(id)) {
                                            popUpTo<DocumentEditRoute> { inclusive = true }
                                        }
                                    } else {
                                        navController.popBackStack()
                                    }
                                },
                            )
                        }
                    }
                    composable<SearchRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) {
                            SearchScreen(
                                onBack = { navController.popBackStack() },
                                onOpenDocument = openDocument,
                                onOpenCategory = { id -> navController.navigate(DocumentListRoute(categoryId = id)) },
                            )
                        }
                    }
                    composable<CategoriesRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { CategoriesScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<PeopleRoute> {
                        Destination(screenBottom, statusBar, roundWhenLeaving = true) { PeopleScreen(onBack = { navController.popBackStack() }) }
                    }
                    composable<ViewerRoute> {
                        Destination(screenBottom, statusBar) { ViewerScreen(onBack = { navController.popBackStack() }) }
                    }
                }
            }
        }
    }
}

/**
 * One NavHost destination: provides its enter / exit scope for shared elements and pads it at the
 * bottom by [bottomPadding] (the bottom bar for tabs, the navigation bar for other screens) and at
 * the top by [topPadding] (the status bar; 0 for a screen that draws under it and pads itself).
 */
@Composable
private fun AnimatedContentScope.Destination(
    bottomPadding: State<Dp>,
    topPadding: State<Dp>,
    roundWhenLeaving: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
        val padding = PaddingValues(top = topPadding.value, bottom = bottomPadding.value)
        val reduced = LocalReducedMotion.current
        // While the page leaves (and shrinks, Motion.popExit) its corners round, so during a
        // predictive back gesture it reads as a card over the screen below.
        val corner = if (roundWhenLeaving) {
            transition.animateDp(
                transitionSpec = { Motion.tween(reduced, Motion.DURATION_MEDIUM) },
                label = "page corner",
            ) { state -> if (state == EnterExitState.PostExit) Motion.PredictiveBackCorner else 0.dp }
        } else {
            null
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (corner == null) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer {
                            val radius = corner.value
                            if (radius > 0.dp) {
                                shape = RoundedCornerShape(radius)
                                clip = true
                            }
                        }
                    },
                )
                .padding(padding)
                .consumeWindowInsets(padding),
        ) { content() }
    }
}

private fun NavDestination?.isTopLevel(): Boolean = TopLevelDestination.entries.any { isOnTab(it) }

/** Both ends of the transition are tabs (the bottom bar switched). */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.isTopLevel() && targetState.destination.isTopLevel()

/** Screens a card, attachment or the FAB grows into (D3 / D4): the screen below holds still. */
private fun NavDestination.isContainerScreen(): Boolean =
    hasRoute<DocumentDetailRoute>() || hasRoute<ViewerRoute>() || hasRoute<DocumentEditRoute>()

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
