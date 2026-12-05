package com.docvault.core.designsystem

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Container transforms between screens (section 11, D3 / D4), built on Compose's
 * `SharedTransitionLayout` (around the NavHost) and each destination's `AnimatedVisibilityScope`.
 *
 * Both are provided as CompositionLocals so screens and cards don't pass them around; without
 * them (previews, a screen shown outside the NavHost) and with "Remove animations" on, every
 * modifier here does nothing and navigation falls back to the plain screen transitions.
 *
 * Only element pairs with the same key on the leaving and the arriving screen move; a key must
 * be on screen **once** per screen (see [SharedKeys]).
 */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The NavHost destination's enter / exit scope (set per destination by the NavHost). */
val LocalNavAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Keys of the shared elements (section 11, D3 / D4). */
object SharedKeys {
    /** A document's card ↔ its whole detail screen. */
    fun documentCard(documentId: Long) = "doc-card-$documentId"

    /** The card's thumbnail ↔ the first attachment preview on the detail screen. */
    fun documentThumb(documentId: Long) = "doc-thumb-$documentId"

    /** The card's title ↔ the detail screen's large title. */
    fun documentTitle(documentId: Long) = "doc-title-$documentId"

    /** An attachment preview on the detail screen ↔ the viewer. */
    fun attachment(attachmentId: Long) = "attachment-$attachmentId"

    /** The "Add document" FAB ↔ the Add document screen. */
    const val ADD_DOCUMENT = "fab-add-document"
}

/** Corner radius of the "Add document" FAB (`shapes.large`, D57): Add document grows out of it (D4). */
val FabCornerRadius = 20.dp

/** Bounds of every shared element: the container-transform spec (450 ms emphasized). */
private val ContainerBounds = BoundsTransform { _, _ -> tween(Motion.DURATION_LONG, easing = Motion.Emphasized) }

/**
 * A container that grows into (or shrinks back from) the matching container on the other screen:
 * bounds and corner radius morph, the two contents cross-fade (the old one fades out fast, the new
 * one fades in after it). The content is scaled to the moving bounds (graphics layer only, no
 * relayout per frame), pinned to the top so titles line up.
 *
 * @param cornerRadius this container's own corner radius.
 * @param otherCornerRadius the corner radius of the matching container on the other screen.
 */
@Composable
fun Modifier.sharedContainer(
    key: String,
    cornerRadius: Dp,
    otherCornerRadius: Dp = 0.dp,
    enabled: Boolean = true,
): Modifier {
    val shared = LocalSharedTransitionScope.current
    val visibility = LocalNavAnimatedVisibilityScope.current
    if (!enabled || shared == null || visibility == null || LocalReducedMotion.current) return this
    val corner = visibility.transition.animateDp(
        transitionSpec = { tween(Motion.DURATION_LONG, easing = Motion.Emphasized) },
        label = "sharedContainerCorner",
    ) { state -> if (state == EnterExitState.Visible) cornerRadius else otherCornerRadius }
    val clip = remember(shared, corner) { shared.OverlayClip(RoundedCornerShape(AnimatedCornerSize(corner))) }
    return with(shared) {
        this@sharedContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            enter = fadeIn(tween(Motion.DURATION_MEDIUM, Motion.DURATION_XSHORT, Motion.EmphasizedDecelerate)),
            exit = fadeOut(tween(Motion.DURATION_SHORT, easing = Motion.EmphasizedAccelerate)),
            boundsTransform = ContainerBounds,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = clip,
        )
    }
}

/**
 * A part inside a [sharedContainer] (thumbnail, title) that travels on its own to its match,
 * drawn above the containers while it moves; the two versions cross-fade.
 */
@Composable
fun Modifier.sharedPart(key: String, enabled: Boolean = true): Modifier {
    val shared = LocalSharedTransitionScope.current
    val visibility = LocalNavAnimatedVisibilityScope.current
    if (!enabled || shared == null || visibility == null || LocalReducedMotion.current) return this
    return with(shared) {
        this@sharedPart.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            enter = fadeIn(tween(Motion.DURATION_MEDIUM, easing = Motion.EmphasizedDecelerate)),
            exit = fadeOut(tween(Motion.DURATION_SHORT, easing = Motion.EmphasizedAccelerate)),
            boundsTransform = ContainerBounds,
            zIndexInOverlay = 1f,
        )
    }
}

/** A corner size read from [radius] whenever the shape is drawn, so animating it never recomposes. */
private class AnimatedCornerSize(private val radius: State<Dp>) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float = with(density) { radius.value.toPx() }
}
