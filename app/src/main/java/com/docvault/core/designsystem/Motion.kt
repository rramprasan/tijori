package com.docvault.core.designsystem

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Motion tokens (section 10, v2 in section 11). Every animation in the app uses these and snaps
 * when the system "Remove animations" setting is on ([rememberReducedMotion] / [LocalReducedMotion]).
 *
 * Three motion characters only (section 11, rule 7):
 * - *Standard*: [tween] with the emphasized easings, for state changes and navigation.
 * - *Feedback*: [feedbackSpring] (no bounce) for presses, toggles, chips.
 * - *Signature*: [signatureSpring] (a tiny settle) reserved for the five signature moments.
 */
object Motion {
    const val DURATION_XSHORT = 100
    const val DURATION_SHORT = 150
    const val DURATION_MEDIUM = 300
    const val DURATION_LONG = 450

    /** The longest regular animation; only the one-time opening moment may run longer. */
    const val DURATION_XLONG = 600

    /** Default step between staggered items, and how many items get their own step. */
    const val STAGGER_STEP = 35
    const val STAGGER_MAX = 6

    /** Fade-through (tab switches): the old screen leaves fast, the new one arrives after it. */
    private const val FADE_THROUGH_OUT = 90
    private const val FADE_THROUGH_IN = 210
    private const val FADE_THROUGH_SCALE = 0.96f

    /** Shared axis X (pushed screens): a short slide plus a fade. */
    val SharedAxisOffset = 30.dp

    /** Standard emphasized easing: most transitions. */
    val Emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Things entering the screen. */
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Things leaving the screen. */
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Small UI feedback (a toggle, a heart, a press): damped enough that there is no visible bounce. */
    fun <T> feedbackSpring(reducedMotion: Boolean = false): AnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

    /**
     * The signature spring (section 11, Q3): damping 0.72 overshoots by about 3.8 % and settles
     * once, visibly but barely. **Only** for the five signature moments (section 11, group D).
     */
    fun <T> signatureSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

    /** A tween with the given token duration and easing, or a snap when motion is reduced. */
    fun <T> tween(
        reducedMotion: Boolean,
        durationMillis: Int = DURATION_MEDIUM,
        easing: Easing = Emphasized,
        delayMillis: Int = 0,
    ): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis, delayMillis, easing)

    /**
     * Delay in ms for the [index]-th item of a staggered entrance: [step] per item, capped after
     * [max] items so long lists never wait.
     */
    fun stagger(index: Int, step: Int = STAGGER_STEP, max: Int = STAGGER_MAX): Int =
        index.coerceIn(0, max - 1) * step

    /** Fade in (things appearing in place). */
    fun enterFade(reducedMotion: Boolean, delayMillis: Int = 0): EnterTransition =
        if (reducedMotion) EnterTransition.None else fadeIn(tween(DURATION_SHORT, delayMillis, EmphasizedDecelerate))

    /** Fade out (things disappearing in place). */
    fun exitFade(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) ExitTransition.None else fadeOut(tween(DURATION_XSHORT, easing = EmphasizedAccelerate))

    /**
     * Shared axis X, entering: from the end ([forward], a pushed screen) or the start (a pop),
     * [SharedAxisOffset] plus a fade, [DURATION_MEDIUM] emphasized.
     */
    fun sharedAxisXEnter(density: Density, forward: Boolean, reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return EnterTransition.None
        val offset = with(density) { SharedAxisOffset.roundToPx() }
        return slideInHorizontally(tween(DURATION_MEDIUM, easing = Emphasized)) { if (forward) offset else -offset } +
            fadeIn(tween(DURATION_MEDIUM, easing = EmphasizedDecelerate))
    }

    /** Shared axis X, leaving: the mirror of [sharedAxisXEnter]. */
    fun sharedAxisXExit(density: Density, forward: Boolean, reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return ExitTransition.None
        val offset = with(density) { SharedAxisOffset.roundToPx() }
        return slideOutHorizontally(tween(DURATION_MEDIUM, easing = Emphasized)) { if (forward) -offset else offset } +
            fadeOut(tween(DURATION_XSHORT, easing = EmphasizedAccelerate))
    }

    /** Fade through, entering (tabs): waits for the old content, then fades in and grows from 0.96. */
    fun fadeThroughEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return EnterTransition.None
        val spec = tween<Float>(FADE_THROUGH_IN, FADE_THROUGH_OUT, EmphasizedDecelerate)
        return fadeIn(spec) + scaleIn(spec, initialScale = FADE_THROUGH_SCALE)
    }

    /** Fade through, leaving: a quick fade. */
    fun fadeThroughExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) ExitTransition.None else fadeOut(tween(FADE_THROUGH_OUT, easing = EmphasizedAccelerate))

    /**
     * Bounds (and corner) spec of a container transform (a card growing into its screen,
     * section 11 D3 / D4): [DURATION_LONG] emphasized. Use for `Rect` / `Dp` / `Float` animations.
     */
    fun <T> containerTransform(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        tween(reducedMotion, DURATION_LONG, Emphasized)

    /**
     * The screen under a container transform, leaving: stays in place and fades slowly (over the
     * whole transform) so the growing container never floats over an empty background.
     */
    fun containerHoldExit(reducedMotion: Boolean): ExitTransition =
        if (reducedMotion) ExitTransition.None else fadeOut(tween(DURATION_LONG, easing = EmphasizedAccelerate))

    /** The screen under a container transform, coming back (the container shrinks into it). */
    fun containerHoldEnter(reducedMotion: Boolean): EnterTransition =
        if (reducedMotion) EnterTransition.None else fadeIn(tween(DURATION_MEDIUM, easing = EmphasizedDecelerate))

    /** A popped screen shrinks to this scale (predictive back, section 11 E). */
    const val PREDICTIVE_BACK_SCALE = 0.9f

    /** Corner radius a popped screen reaches while it shrinks. */
    val PredictiveBackCorner = 28.dp

    /**
     * A pushed screen being popped: it slides [SharedAxisOffset] towards the end and shrinks to
     * [PREDICTIVE_BACK_SCALE], staying opaque for the first two thirds and fading only in the last
     * [DURATION_XSHORT]. While a predictive back gesture seeks this transition the page follows the
     * finger as a solid card over the screen below; a back button plays it in [DURATION_MEDIUM].
     */
    fun popExit(density: Density, reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return ExitTransition.None
        val offset = with(density) { SharedAxisOffset.roundToPx() }
        return slideOutHorizontally(tween(DURATION_MEDIUM, easing = Emphasized)) { offset } +
            scaleOut(tween(DURATION_MEDIUM, easing = Emphasized), targetScale = PREDICTIVE_BACK_SCALE) +
            fadeOut(tween(DURATION_XSHORT, delayMillis = DURATION_MEDIUM - DURATION_XSHORT, easing = EmphasizedAccelerate))
    }
}

/**
 * True while something covers the whole app (the lock screen). One-time moments that should be
 * seen, like Home's stats counting up, wait until it is false.
 */
val LocalAppCovered = compositionLocalOf { false }

/**
 * Whether the system "Remove animations" setting is on, for the whole app ([DocVaultTheme]
 * provides it from [rememberReducedMotion]). Cheaper than calling [rememberReducedMotion] per component.
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * True when the system animator duration scale is 0 ("Remove animations" / "Animation scale off").
 * Updates live if the setting changes while the screen is shown.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val resolver = LocalContext.current.applicationContext.contentResolver
    var reduced by remember { mutableStateOf(readReducedMotion(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readReducedMotion(resolver)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private fun readReducedMotion(resolver: android.content.ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
