package com.docvault.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SealSize = 96.dp
private val SealStroke = 3.dp
private const val SCRIM_ALPHA = 0.72f

/** Ring draws in, then the check: 300 + 200 = 500 ms (section 11, D5), then a short hold. */
private const val RING_MS = Motion.DURATION_MEDIUM
private const val CHECK_MS = 200
private const val HOLD_MS = 250

/**
 * The "saved" seal (section 11, D5 — a signature moment): over a soft scrim, a emerald-soft disc
 * settles in with the signature spring while a emerald ring and then a check are drawn in
 * (path trim, 500 ms); after a short hold [onFinished] closes the screen. Blocks touches while
 * shown; TalkBack hears "Saved". Callers skip it (and close at once) when animations are off.
 */
@Composable
fun SavedSeal(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val finished = rememberUpdatedState(onFinished)
    val scrim = remember { Animatable(0f) }
    val disc = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { scrim.animateTo(1f, tween(Motion.DURATION_SHORT, easing = Motion.EmphasizedDecelerate)) }
            launch { disc.animateTo(1f, Motion.signatureSpring()) }
            ring.animateTo(1f, tween(RING_MS, easing = Motion.Emphasized))
            check.animateTo(1f, tween(CHECK_MS, easing = Motion.EmphasizedDecelerate))
        }
        delay(HOLD_MS.toLong())
        finished.value()
    }
    val scrimColor = MaterialTheme.colorScheme.surface
    val label = stringResource(R.string.edit_saved)
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrim.value }
            .background(scrimColor.copy(alpha = SCRIM_ALPHA))
            // The form underneath must not react while the screen is closing.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
            .semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = Alignment.Center,
    ) {
        SealMark(disc = { disc.value }, ring = { ring.value }, check = { check.value })
    }
}

/**
 * The seal itself: a [SealSize] emerald-soft disc (scaled by [disc]) with a emerald ring and check
 * trimmed to [ring] / [check] (0..1). All three are read while drawing, so nothing recomposes.
 */
@Composable
private fun SealMark(disc: () -> Float, ring: () -> Float, check: () -> Float, modifier: Modifier = Modifier) {
    val brand = LocalBrandColors.current
    Box(
        modifier = modifier
            .size(SealSize)
            .graphicsLayer {
                val scale = 0.6f + 0.4f * disc()
                scaleX = scale
                scaleY = scale
                alpha = disc().coerceIn(0f, 1f)
            }
            .background(brand.signatureSoft, CircleShape)
            .drawWithCache {
                val stroke = SealStroke.toPx()
                val inset = stroke * 2.5f
                val ringPath = Path().apply {
                    addOval(Rect(inset, inset, size.width - inset, size.height - inset))
                }
                val w = size.width
                val h = size.height
                val checkPath = Path().apply {
                    moveTo(w * 0.32f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.65f)
                    lineTo(w * 0.69f, h * 0.38f)
                }
                val measure = PathMeasure()
                measure.setPath(ringPath, false)
                val ringLength = measure.length
                measure.setPath(checkPath, false)
                val checkLength = measure.length
                val ringPart = Path()
                val checkPart = Path()
                val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    ringPart.reset()
                    measure.setPath(ringPath, false)
                    measure.getSegment(0f, ringLength * ring().coerceIn(0f, 1f), ringPart, true)
                    drawPath(ringPart, brand.signature, style = style)
                    checkPart.reset()
                    measure.setPath(checkPath, false)
                    measure.getSegment(0f, checkLength * check().coerceIn(0f, 1f), checkPart, true)
                    drawPath(checkPart, brand.signature, style = style)
                }
            },
    )
}

@ThemePreviews
@Composable
private fun SavedSealPreview() {
    PreviewSurface {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            SealMark(disc = { 1f }, ring = { 1f }, check = { 1f })
        }
    }
}

@Preview(name = "Half drawn", showBackground = true)
@Composable
private fun SavedSealHalfDrawnPreview() {
    PreviewSurface {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            SealMark(disc = { 1f }, ring = { 0.6f }, check = { 0f })
        }
    }
}
