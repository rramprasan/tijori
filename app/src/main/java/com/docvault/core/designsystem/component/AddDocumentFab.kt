package com.docvault.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.res.stringResource
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.FabCornerRadius
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.sharedContainer

/** Scrolls smaller than this (px per frame) leave the button as it is. */
private const val FAB_SCROLL_THRESHOLD = 1f

/**
 * "Add document" (section 16): solid primary (navy in light, blue in dark), the screen's one
 * primary action. Extended on top and while scrolling up, just the icon while scrolling down; the
 * label fades and the width follows ([Motion] tokens; snaps with "Remove animations").
 * Add document grows out of it and shrinks back into it (D4).
 */
@Composable
fun AddDocumentFab(expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val label = stringResource(R.string.action_add_document)
    FloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.sharedContainer(SharedKeys.ADD_DOCUMENT, cornerRadius = FabCornerRadius),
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
 * Whether [AddDocumentFab] shows its label: false while scrolling down, true again on scroll up.
 * Attach [connection] with `Modifier.nestedScroll` on the screen's Scaffold.
 */
@Stable
class FabScrollExpansion(initial: Boolean = true) {
    var expanded by mutableStateOf(initial)
        private set

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -FAB_SCROLL_THRESHOLD) {
                expanded = false
            } else if (available.y > FAB_SCROLL_THRESHOLD) {
                expanded = true
            }
            return Offset.Zero
        }
    }

    companion object {
        val Saver: Saver<FabScrollExpansion, Boolean> = Saver(save = { it.expanded }, restore = { FabScrollExpansion(it) })
    }
}

/** A [FabScrollExpansion] that survives rotation. */
@Composable
fun rememberFabScrollExpansion(): FabScrollExpansion = rememberSaveable(saver = FabScrollExpansion.Saver) { FabScrollExpansion() }
