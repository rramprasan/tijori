package com.docvault.core.designsystem

import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset

/**
 * `animateItem()` with the [Motion] tokens: a removed item fades out while the rest close the gap
 * (a deleted card "collapses"), an inserted one fades in while the others make room (Undo brings
 * it back in place), and moved items slide. Nothing animates when "Remove animations" is on.
 */
@Composable
fun LazyItemScope.animateListItem(modifier: Modifier = Modifier): Modifier =
    if (LocalReducedMotion.current) {
        modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
    } else {
        modifier.animateItem(
            fadeInSpec = tween(Motion.DURATION_MEDIUM, Motion.DURATION_XSHORT, Motion.EmphasizedDecelerate),
            placementSpec = tween<IntOffset>(Motion.DURATION_MEDIUM, easing = Motion.Emphasized),
            fadeOutSpec = tween(Motion.DURATION_SHORT, easing = Motion.EmphasizedAccelerate),
        )
    }
