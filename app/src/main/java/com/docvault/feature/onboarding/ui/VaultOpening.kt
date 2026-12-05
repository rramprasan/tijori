package com.docvault.feature.onboarding.ui

import android.graphics.drawable.AnimatedVectorDrawable
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.docvault.R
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

/** The vector's own animation (avd_vault_opening.xml) is ≤ 650 ms; then the hand-off. */
private const val OPENING_ICON_MS = 660L

/** The icon grows a little while the overlay fades and Home enters underneath. */
private const val OPENING_EXIT_SCALE = 1.1f

/**
 * "Opening the vault" (section 11, D1), the first launch after an install or update only (D70).
 *
 * Takes over from the Android 12+ splash screen looking exactly like it (window background, teal
 * circle, launcher foreground), so [onShown] can remove the system splash without a visible cut.
 * Then the vector animates — the keyhole turns, the papers lift — and the overlay hands off to
 * Home: [onOpened] starts Home's entrance while the icon grows slightly and everything fades.
 * A tap skips ahead to the hand-off. Hidden from accessibility services (it lasts about a second).
 */
@Composable
fun VaultOpening(
    onShown: () -> Unit,
    onOpened: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shown by rememberUpdatedState(onShown)
    val opened by rememberUpdatedState(onOpened)
    val finished by rememberUpdatedState(onFinished)
    val vector = remember(context) {
        ContextCompat.getDrawable(context, R.drawable.avd_vault_opening) as AnimatedVectorDrawable
    }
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
        vector.start()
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
                    scaleX = grow.value
                    scaleY = grow.value
                }
                .clip(CircleShape)
                .background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ImageView(it).apply { setImageDrawable(vector) } },
                modifier = Modifier.requiredSize(SplashIcon),
            )
        }
    }
}
