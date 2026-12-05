package com.docvault.core.designsystem

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/** How far rows rise during a screen's first appearance. */
private val ListEntranceRise = 8.dp

/**
 * A screen's first appearance (section 11 E): its rows rise [ListEntranceRise] and fade in, one
 * [Motion.stagger] step apart (at most [Motion.STAGGER_MAX] steps; later rows share the last one).
 * Plays once per screen visit: not on recomposition, and not when coming back to the screen
 * (the "played" flag is saved with the screen's state). Standard motion, not the signature spring.
 */
@Stable
class ListEntrance internal constructor(played: Boolean) {
    private val steps = List(Motion.STAGGER_MAX) { Animatable(if (played) 1f else 0f) }

    /** 0 = hidden, 1 = in place. */
    fun progress(index: Int): Float = steps[index.coerceIn(0, steps.lastIndex)].value

    internal suspend fun play(reducedMotion: Boolean) = coroutineScope {
        if (reducedMotion) {
            steps.forEach { it.snapTo(1f) }
            return@coroutineScope
        }
        steps.forEachIndexed { index, step ->
            launch {
                delay(Motion.stagger(index).toLong())
                step.animateTo(1f, Motion.tween(false, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate))
            }
        }
    }
}

/**
 * The entrance of a list that shows once [ready] (its data is loaded). Rows use [riseIn].
 */
@Composable
fun rememberListEntrance(ready: Boolean): ListEntrance {
    var played by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val entrance = remember { ListEntrance(played = played || reduced) }
    LaunchedEffect(ready) {
        if (ready && !played) {
            played = true
            entrance.play(reduced)
        }
    }
    return entrance
}

/** Row [index] of a list rises into place with [entrance]; read in the graphics layer only. */
fun Modifier.riseIn(entrance: ListEntrance, index: Int): Modifier = graphicsLayer {
    val progress = entrance.progress(index)
    alpha = progress
    translationY = (1f - progress) * ListEntranceRise.toPx()
}
