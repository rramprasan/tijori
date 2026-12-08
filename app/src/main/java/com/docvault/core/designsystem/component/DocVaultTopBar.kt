package com.docvault.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.ThemePreviews

/**
 * The one top bar of every secondary screen (section 11, group A): a large collapsing bar with
 * the title in Outfit (`headlineMedium` expanded, `titleLarge` collapsed — the bar cross-fades
 * one into the other on scroll), the same back icon and actions everywhere, and a
 * `surfaceContainer` background only once content scrolls under it.
 *
 * Wire it with [rememberDocVaultTopBarScrollBehavior] and
 * `Scaffold(modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection))`.
 *
 * @param onBack shows the back arrow; null on top-level tabs.
 * @param count a quieter number after the title ("Documents 24", section 16); TalkBack reads "24 documents".
 * @param compact a single-row bar with the title in `headlineSmall` instead of the tall collapsing
 *  one, for a tab whose first content is itself a strong header (Settings' vault health). Wire it
 *  with [rememberDocVaultPinnedTopBarScrollBehavior].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocVaultTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    count: Int? = null,
    compact: Boolean = false,
) {
    val titleContent: @Composable () -> Unit = {
        if (count == null) {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = if (compact) MaterialTheme.typography.headlineSmall else LocalTextStyle.current,
            )
        } else {
            val spoken = pluralStringResource(R.plurals.document_count, count, count)
            Row {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                )
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(start = Dimens.space8)
                        .alignByBaseline()
                        .clearAndSetSemantics { contentDescription = spoken },
                )
            }
        }
    }
    if (compact) {
        TopAppBar(
            title = titleContent,
            navigationIcon = { if (onBack != null) BackButton(onBack) },
            actions = actions,
            scrollBehavior = scrollBehavior,
            colors = docVaultTopBarColors(),
            modifier = modifier,
        )
    } else {
        LargeTopAppBar(
            title = titleContent,
            navigationIcon = { if (onBack != null) BackButton(onBack) },
            actions = actions,
            scrollBehavior = scrollBehavior,
            colors = docVaultTopBarColors(),
            modifier = modifier,
        )
    }
}

/** Collapses on scroll up and expands again only at the top of the content (`exitUntilCollapsed`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberDocVaultTopBarScrollBehavior(): TopAppBarScrollBehavior =
    TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

/** For a `compact` [DocVaultTopBar]: stays put and only takes its scrolled color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberDocVaultPinnedTopBarScrollBehavior(): TopAppBarScrollBehavior =
    TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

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
