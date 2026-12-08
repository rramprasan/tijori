package com.docvault.feature.onboarding.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android 12+ splash geometry with an icon background: a 160 dp circle in the middle of the window
 * showing the middle of a 240 dp icon (the 72 of 108 units an adaptive icon shows).
 */
private val SplashCircle = 160.dp
private val SplashIcon = 240.dp

/** How long the icon shows before the hand-off; it settles (a small pulse) meanwhile. */
private const val OPENING_ICON_MS = 560L

/** The settle pulse: up to this scale and back, inside [OPENING_ICON_MS]. */
private const val OPENING_PULSE_SCALE = 1.04f
private const val OPENING_PULSE_MS = 240

/** The icon grows a little while the overlay fades and Home enters underneath. */
private const val OPENING_EXIT_SCALE = 1.1f

/**
 * "Opening the vault" (section 11, D1), the first launch after an install or update only (D70).
 *
 * Takes over from the Android 12+ splash screen looking exactly like it (window background, sapphire
 * circle, launcher foreground), so [onShown] can remove the system splash without a visible cut.
 * Then the icon (the D137 artwork, a bitmap) settles with a small pulse — none with "Remove
 * animations" — and the overlay hands off to Home: [onOpened] starts Home's entrance while the icon
 * grows slightly and everything fades.
 * A tap skips ahead to the hand-off. Hidden from accessibility services (it lasts about a second).
 */
@Composable
fun VaultOpening(
    onShown: () -> Unit,
    onOpened: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown by rememberUpdatedState(onShown)
    val opened by rememberUpdatedState(onOpened)
    val finished by rememberUpdatedState(onFinished)
    val reduced = LocalReducedMotion.current
    val pulse = remember { Animatable(1f) }
    // The splash used the window background of the configuration's light / dark mode.
    val background = colorResource(if (isSystemInDarkTheme()) R.color.window_background_dark else R.color.window_background_light)
    val fade = remember { Animatable(1f) }
    val grow = remember { Animatable(1f) }
    var skipped by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Our identical first frame is on screen: the system splash can go.
        withFrameNanos {}
        withFrameNanos {}
        shown()
        if (!reduced) {
            launch {
                pulse.animateTo(OPENING_PULSE_SCALE, tween(OPENING_PULSE_MS / 2, easing = Motion.EmphasizedDecelerate))
                pulse.animateTo(1f, tween(OPENING_PULSE_MS / 2, easing = Motion.EmphasizedAccelerate))
            }
        }
        withTimeoutOrNull(OPENING_ICON_MS) { snapshotFlow { skipped }.first { it } }
        opened()
        launch { grow.animateTo(OPENING_EXIT_SCALE, tween(Motion.DURATION_MEDIUM, easing = Motion.EmphasizedAccelerate)) }
        fade.animateTo(0f, tween(Motion.DURATION_MEDIUM, easing = Motion.EmphasizedAccelerate))
        finished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(background)
            .pointerInput(Unit) { detectTapGestures { skipped = true } }
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(SplashCircle)
                .graphicsLayer {
                    scaleX = grow.value * pulse.value
                    scaleY = grow.value * pulse.value
                }
                .clip(CircleShape)
                .background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_app_icon_large),
                contentDescription = null,
                modifier = Modifier.requiredSize(SplashIcon),
            )
        }
    }
}
