package com.docvault.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews

/**
 * The one top bar of every secondary screen (section 11, group A): a large collapsing bar with
 * the title in Fraunces (`headlineMedium` expanded, `titleLarge` collapsed — the bar cross-fades
 * one into the other on scroll), the same back icon and actions everywhere, and a
 * `surfaceContainer` background only once content scrolls under it.
 *
 * Wire it with [rememberDocVaultTopBarScrollBehavior] and
 * `Scaffold(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection))`.
 *
 * @param onBack shows the back arrow; null on top-level tabs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocVaultTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    LargeTopAppBar(
        title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (onBack != null) BackButton(onBack) },
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = docVaultTopBarColors(),
        modifier = modifier,
    )
}

/** Collapses on scroll up and expands again only at the top of the content (`exitUntilCollapsed`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberDocVaultTopBarScrollBehavior(): TopAppBarScrollBehavior =
    TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

/** Surface while nothing is under the bar, `surfaceContainer` once content scrolls under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun docVaultTopBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = MaterialTheme.colorScheme.surface,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The app's back arrow (auto-mirrored for right-to-left languages). */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@ThemePreviews
@Composable
private fun DocVaultTopBarPreview() {
    PreviewSurface {
        val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                DocVaultTopBar(
                    title = "Categories",
                    scrollBehavior = scrollBehavior,
                    onBack = {},
                    actions = {
                        IconButton(onClick = {}) { Icon(Icons.Filled.Search, contentDescription = null) }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(Dimens.screenPadding),
            ) {
                repeat(4) { Text("Content", style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}
