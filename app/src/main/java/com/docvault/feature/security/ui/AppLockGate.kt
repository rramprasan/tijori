package com.docvault.feature.security.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion

/** The keyhole turns a quarter turn on unlock (section 11, D2). */
const val KEYHOLE_OPEN_DEGREES = 90f

/** Unlock: the keyhole turns first, then the lock screen grows to 1.06 and fades (≈ 400 ms in all). */
private const val KEYHOLE_TURN_MS = 220
private const val UNLOCK_FADE_DELAY_MS = 100
private const val UNLOCK_FADE_MS = Motion.DURATION_MEDIUM
private const val UNLOCK_SCALE_MS = 400
private const val LOCK_SCREEN_EXIT_SCALE = 1.06f

/** The app underneath grows from this scale as it is revealed. */
private const val CONTENT_COVERED_SCALE = 0.96f

/** Locking again plays the reverse, quickly (200 ms), behind an already opaque lock screen. */
private const val LOCK_MS = 200

/**
 * The app lock's signature moment (section 11, D2), around the whole app ([content]).
 *
 * - **Unlock**: the lock badge's emerald keyhole turns a quarter turn, then the lock screen grows to
 *   1.06 and fades while the app underneath grows in from 0.96 with the signature spring.
 * - **Lock** (timeout / "Immediately"): the lock screen is opaque at once — locking only happens
 *   while the app goes to or comes from the background, so nothing of the app may show — and its
 *   content plays the reverse quickly (shrinks from 1.06, keyhole turns back).
 *
 * While it fades out the lock screen ignores touches and is hidden from accessibility services.
 * Everything snaps with "Remove animations". Animated values are read in graphics layers only.
 *
 * @param lockScreen the lock screen; gets the keyhole's turn in degrees and whether it is
 *  interactive (false while it fades out).
 */
@Composable
fun AppLockGate(
    locked: Boolean,
    lockScreen: @Composable (keyholeTurn: () -> Float, interactive: Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val transition = updateTransition(targetState = locked, label = "appLock")
    val keyhole = transition.animateFloat(
        transitionSpec = {
            if (targetState) Motion.tween(reduced, LOCK_MS) else Motion.tween(reduced, KEYHOLE_TURN_MS)
        },
        label = "keyhole",
    ) { isLocked -> if (isLocked) 0f else KEYHOLE_OPEN_DEGREES }
    val lockAlpha = transition.animateFloat(
        transitionSpec = {
            if (targetState) snap() else Motion.tween(reduced, UNLOCK_FADE_MS, Motion.Emphasized, UNLOCK_FADE_DELAY_MS)
        },
        label = "lockAlpha",
    ) { isLocked -> if (isLocked) 1f else 0f }
    val lockScale = transition.animateFloat(
        transitionSpec = {
            if (targetState) Motion.tween(reduced, LOCK_MS) else Motion.tween(reduced, UNLOCK_SCALE_MS)
        },
        label = "lockScale",
    ) { isLocked -> if (isLocked) 1f else LOCK_SCREEN_EXIT_SCALE }
    val contentScale = transition.animateFloat(
        transitionSpec = { if (targetState) snap() else Motion.signatureSpring(reduced) },
        label = "contentScale",
    ) { isLocked -> if (isLocked) CONTENT_COVERED_SCALE else 1f }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = contentScale.value
                    scaleY = contentScale.value
                },
        ) { content() }
        if (transition.currentState || transition.targetState) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = lockAlpha.value
                        scaleX = lockScale.value
                        scaleY = lockScale.value
                    }
                    .then(if (locked) Modifier else Modifier.fadingOut()),
            ) {
                lockScreen({ keyhole.value }, locked)
            }
        }
    }
}

/** The lock screen on its way out: no touches, nothing for TalkBack (the app is already in charge). */
private fun Modifier.fadingOut(): Modifier =
    clearAndSetSemantics {}
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
