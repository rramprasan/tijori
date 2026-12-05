package com.docvault.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.docvault.R
import com.docvault.ShareResult
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.notifications.NotificationTarget
import com.docvault.feature.backup.ui.BackupScreen
import com.docvault.feature.categories.ui.CategoriesScreen
import com.docvault.feature.documents.domain.DeleteResult
import com.docvault.feature.documents.ui.DeletedDocumentViewModel
import com.docvault.feature.documents.ui.components.summaryFor
import com.docvault.feature.documents.ui.detail.DocumentDetailScreen
import com.docvault.feature.documents.ui.edit.DocumentEditScreen
import com.docvault.feature.documents.ui.list.DocumentListScreen
import com.docvault.feature.documents.ui.viewer.ViewerScreen
import com.docvault.feature.home.ui.HomeScreen
import com.docvault.feature.reminders.ui.RemindersScreen
import com.docvault.feature.search.ui.SearchScreen
import com.docvault.feature.settings.ui.LicensesScreen
import com.docvault.feature.settings.ui.SettingsScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/**
 * App shell: a Scaffold with the bottom bar and the NavHost for all destinations.
 *
 * Back behaviour: switching tabs pops back to Home (the start destination) while
 * saving each tab's state, so Back from any tab returns to Home and Back on Home exits.
 * The bottom bar is shown on the four tabs only (not on detail, edit, viewer and other full screens).
 */
@Composable
fun DocVaultNavHost(
    modifier: Modifier = Modifier,
    shareResults: Flow<ShareResult> = emptyFlow(),
    notificationTargets: Flow<NotificationTarget> = emptyFlow(),
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val onTopLevel = TopLevelDestination.entries.any { currentDestination.isOnTab(it) }
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    val deletedDocuments: DeletedDocumentViewModel = hiltViewModel()

    LaunchedEffect(deletedDocuments) {
        deletedDocuments.undoFailed.collect {
            snackbarHostState.showSnackbar(resources.getString(R.string.document_delete_undo_failed), SnackbarKind.WARNING)
        }
    }

    // A document was deleted on its page: close it and offer Undo here, on the screen below (D50).
    val onDocumentDeleted: (DeleteResult) -> Unit = { result ->
        navController.popBackStack()
        scope.launch {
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
    // edit screen on top of it for "Mark as renewed"; the group summary opens the Reminders tab.
    LaunchedEffect(notificationTargets) {
        notificationTargets.collect { target ->
            when (target) {
                is NotificationTarget.Document -> {
                    navController.navigate(DocumentDetailRoute(target.documentId))
                    if (target.edit) navController.navigate(DocumentEditRoute(documentId = target.documentId))
                }
                NotificationTarget.Reminders -> navController.navigateToTopLevel(TopLevelDestination.REMINDERS)
                NotificationTarget.Backup -> navController.navigate(BackupRoute) { launchSingleTop = true }
            }
        }
    }

    val openDocument: (Long) -> Unit = { id -> navController.navigate(DocumentDetailRoute(id)) }
    val addDocument: (Long?) -> Unit = { categoryId -> navController.navigate(DocumentEditRoute(categoryId = categoryId)) }
    val openSearch: () -> Unit = { navController.navigate(SearchRoute) { launchSingleTop = true } }

    // The viewer is true black edge to edge (section 11 B): the strips under the system bars too.
    val onViewer = currentDestination?.hasRoute<ViewerRoute>() == true
    Scaffold(
        modifier = modifier,
        containerColor = if (onViewer) Color.Black else MaterialTheme.colorScheme.background,
        snackbarHost = { DocVaultSnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onTopLevel) {
                DocVaultBottomBar(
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
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenDocument = openDocument,
                    onOpenCategory = { id -> navController.navigate(DocumentListRoute(categoryId = id)) },
                    onOpenAllDocuments = { navController.navigateToTopLevel(TopLevelDestination.DOCUMENTS) },
                    onOpenFavorites = { navController.navigate(DocumentListRoute(favoritesOnly = true)) },
                    onOpenExpiring = { navController.navigate(DocumentListRoute(sortByExpiry = true)) },
                    onOpenExpired = { navController.navigate(DocumentListRoute(expiredOnly = true)) },
                    onAddDocument = { addDocument(null) },
                    onSearch = openSearch,
                    onManageCategories = { navController.navigate(CategoriesRoute) { launchSingleTop = true } },
                )
            }
            // The Documents tab: all documents, no back arrow.
            composable<DocumentsRoute> {
                DocumentListScreen(
                    onOpenDocument = openDocument,
                    onAddDocument = addDocument,
                    onSearch = openSearch,
                )
            }
            composable<RemindersRoute> { RemindersScreen(onOpenDocument = openDocument) }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenBackup = { navController.navigate(BackupRoute) { launchSingleTop = true } },
                    onOpenLicenses = { navController.navigate(LicensesRoute) { launchSingleTop = true } },
                )
            }
            composable<LicensesRoute> { LicensesScreen(onBack = { navController.popBackStack() }) }
            composable<BackupRoute> { BackupScreen(onBack = { navController.popBackStack() }) }

            composable<DocumentListRoute> {
                DocumentListScreen(
                    onOpenDocument = openDocument,
                    onAddDocument = addDocument,
                    onSearch = openSearch,
                    onBack = { navController.popBackStack() },
                )
            }
            composable<DocumentDetailRoute> {
                DocumentDetailScreen(
                    onBack = { navController.popBackStack() },
                    onDeleted = onDocumentDeleted,
                    onEdit = { id -> navController.navigate(DocumentEditRoute(documentId = id)) },
                    onOpenAttachment = { id -> navController.navigate(ViewerRoute(id)) },
                    onOpenCategory = { id -> navController.navigate(DocumentListRoute(categoryId = id)) },
                )
            }
            composable<DocumentEditRoute> {
                DocumentEditScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { id, isNew ->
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
            composable<SearchRoute> {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDocument = openDocument,
                    onOpenCategory = { id -> navController.navigate(DocumentListRoute(categoryId = id)) },
                )
            }
            composable<CategoriesRoute> {
                CategoriesScreen(onBack = { navController.popBackStack() })
            }
            composable<ViewerRoute> {
                ViewerScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
