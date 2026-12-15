package com.docvault.navigation

import androidx.compose.runtime.getValue
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews

/** A newly selected tab icon grows from this scale. */
private const val SELECT_FROM_SCALE = 0.85f

/** The blue dot under the selected tab's label (section 11, rule 1). */
private val DotRadius = 2.dp
private val DotGap = 5.dp

/**
 * The tabs ([destinations]: four, or five with Money). The selected icon cross-fades outlined → filled and grows in slightly; a blue
 * dot appears under its label (section 11 E). All of it in the graphics layer / draw phase.
 */
@Composable
fun DocVaultBottomBar(
    currentDestination: NavDestination?,
    onNavigate: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<TopLevelDestination> = visibleTabs(moneyEnabled = false),
) {
    NavigationBar(modifier = modifier) {
        destinations.forEach { destination ->
            val selected = currentDestination.isOnTab(destination)
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigate(destination) },
                icon = { TabIconView(destination, selected) },
                // One line; with very large text the label shrinks to fit instead of breaking mid-word.
                label = { TabLabel(stringResource(destination.labelRes), selected) },
            )
        }
    }
}

@Composable
private fun TabIconView(destination: TopLevelDestination, selected: Boolean) {
    val reduced = LocalReducedMotion.current
    val scale = remember { Animatable(1f) }
    // Skip the first composition: only a change of tab pops the icon.
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(selected) {
        if (firstRun[0]) {
            firstRun[0] = false
            return@LaunchedEffect
        }
        if (selected && !reduced) {
            scale.snapTo(SELECT_FROM_SCALE)
            scale.animateTo(1f, Motion.feedbackSpring())
        }
    }
    Crossfade(
        targetState = selected,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        label = "tab icon",
    ) { filled ->
        Icon(
            imageVector = (if (filled) destination.selectedIcon else destination.unselectedIcon).toImageVector(),
            contentDescription = null,
        )
    }
}

@Composable
private fun TabLabel(text: String, selected: Boolean) {
    val reduced = LocalReducedMotion.current
    val signature = LocalBrandColors.current.signature
    val dot by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = Motion.tween(reduced, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate),
        label = "tab dot",
    )
    BasicText(
        text = text,
        style = LocalTextStyle.current.copy(color = LocalContentColor.current),
        maxLines = 1,
        // The smallest size doesn't grow with the font scale, so five tabs fit at 2.0 too.
        autoSize = TextAutoSize.StepBased(minFontSize = (8 / LocalDensity.current.fontScale).sp, maxFontSize = LocalTextStyle.current.fontSize),
        // Drawn below the label, outside its bounds, so the bar's layout never changes.
        modifier = Modifier.drawBehind {
            if (dot > 0f) {
                drawCircle(
                    color = signature,
                    radius = DotRadius.toPx() * dot,
                    center = Offset(size.width / 2, size.height + DotGap.toPx()),
                    alpha = dot,
                )
            }
        },
    )
}

/** True if this destination (or any parent graph) belongs to the given tab. */
internal fun NavDestination?.isOnTab(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

@ThemePreviews
@Composable
private fun BottomBarPreview() {
    PreviewSurface { DocVaultBottomBar(currentDestination = null, onNavigate = {}) }
}
