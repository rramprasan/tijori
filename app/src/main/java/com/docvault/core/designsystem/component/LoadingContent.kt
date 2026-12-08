package com.docvault.core.designsystem.component

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import kotlinx.coroutines.delay

/** Nothing is shown for this long, so fast loads never flash a skeleton (section 11 E). */
const val SKELETON_DELAY_MS = 200L

/** One sweep of the shimmer highlight across the screen. */
private const val SHIMMER_PERIOD_MS = 1200

/**
 * Loading without a spinner flash (section 11 E): while [loading], nothing for the first
 * [SKELETON_DELAY_MS], then [skeleton] (shapes of the real layout with a slow shimmer); when
 * loaded, [content] cross-fades in (150 ms). Content that is ready at once just shows.
 * Snaps with "Remove animations" (and the skeleton then doesn't shimmer).
 */
@Composable
fun LoadingContent(
    loading: Boolean,
    skeleton: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    skeletonColors: SkeletonColors = SkeletonDefaults.colors(),
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = loading,
        modifier = modifier,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(tween(Motion.DURATION_SHORT, easing = Motion.EmphasizedDecelerate)) togetherWith
                    fadeOut(tween(Motion.DURATION_XSHORT, easing = Motion.EmphasizedAccelerate))
            }
        },
        contentAlignment = Alignment.TopStart,
        label = "loading",
    ) { isLoading ->
        Box(Modifier.fillMaxSize()) {
            if (isLoading) {
                DelayedSkeleton(skeletonColors, skeleton)
            } else {
                content()
            }
        }
    }
}

/** The skeleton after [SKELETON_DELAY_MS]; TalkBack hears "Loading" once it shows. */
@Composable
private fun BoxScope.DelayedSkeleton(colors: SkeletonColors, skeleton: @Composable BoxScope.() -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKELETON_DELAY_MS)
        shown = true
    }
    if (!shown) return
    val description = stringResource(R.string.loading)
    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Shimmer(colors) { skeleton() }
    }
}

/** Base and highlight of skeleton shapes; low contrast on purpose. */
@Immutable
data class SkeletonColors(val base: Color, val highlight: Color)

object SkeletonDefaults {
    @Composable
    fun colors(): SkeletonColors = SkeletonColors(
        base = MaterialTheme.colorScheme.surfaceContainerHigh,
        highlight = MaterialTheme.colorScheme.surfaceContainerHighest,
    )

    /** On the viewer's true black. */
    val OnBlack = SkeletonColors(base = Color(0xFF1A1A1A), highlight = Color(0xFF262626))

    /** On a white PDF page while it renders. */
    val OnPaper = SkeletonColors(base = Color(0xFFF2F2F2), highlight = Color(0xFFFAFAFA))
}

/** The colors and the shared shimmer phase (0..1) that every [skeleton] shape below reads. */
private class ShimmerState(val colors: SkeletonColors, val phase: State<Float>?)

private val LocalShimmer = staticCompositionLocalOf<ShimmerState?> { null }

/**
 * Provides one shimmer for all skeleton shapes inside: a single highlight sweeping from start to
 * end every 1.2 s, the same phase on every shape so it reads as one light. The phase is read in
 * the draw phase only (no recomposition per frame). No shimmer with "Remove animations".
 */
@Composable
fun Shimmer(colors: SkeletonColors = SkeletonDefaults.colors(), content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    val phase = if (reduced) {
        null
    } else {
        rememberInfiniteTransition(label = "shimmer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SHIMMER_PERIOD_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmer phase",
        )
    }
    val state = remember(colors, phase) { ShimmerState(colors, phase) }
    CompositionLocalProvider(LocalShimmer provides state, content = content)
}


/** Width of the shimmer's light band. */
private val ShimmerBand = 320.dp

/**
 * A skeleton shape: [shape] filled with the base color, plus the shared shimmer highlight inside a
 * [Shimmer]. The band moves in window coordinates, so it crosses all shapes as one light.
 */
@Composable
fun Modifier.skeleton(shape: Shape = MaterialTheme.shapes.small): Modifier {
    val shimmer = LocalShimmer.current
    val colors = shimmer?.colors ?: SkeletonDefaults.colors()
    val phase = shimmer?.phase
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    val left = remember { mutableFloatStateOf(0f) }
    return this
        .onGloballyPositioned { left.floatValue = it.positionInWindow().x }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val band = ShimmerBand.toPx()
            onDrawBehind {
                drawOutline(outline, colors.base)
                if (phase != null) {
                    // From fully left of the window to fully right of it.
                    val x = -band + phase.value * (windowWidth + 2 * band) - left.floatValue
                    val brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, colors.highlight, Color.Transparent),
                        start = Offset(x, 0f),
                        end = Offset(x + band, 0f),
                    )
                    drawOutline(outline, brush)
                }
            }
        }
}

/** A block of [height] (and [width], else the full width). */
@Composable
fun SkeletonBlock(height: Dp, modifier: Modifier = Modifier, width: Dp? = null, shape: Shape = MaterialTheme.shapes.small) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .skeleton(shape),
    )
}

/** A line of text: 12 dp high, rounded. */
@Composable
fun SkeletonLine(modifier: Modifier = Modifier, widthFraction: Float = 1f, height: Dp = 12.dp) {
    Box(modifier.fillMaxWidth(widthFraction).height(height).skeleton(CircleShape))
}

// ---- Skeletons of the real layouts ----

/**
 * The Documents list (section 16, Ledger): the search field, a line of tabs, then rows with a
 * thumbnail, two lines and a short end column, hairlines between them.
 */
@Composable
fun DocumentRowsSkeleton(modifier: Modifier = Modifier, count: Int = 6) {
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding)) {
        SkeletonBlock(height = 48.dp, shape = MaterialTheme.shapes.medium)
        Row(
            modifier = Modifier.padding(top = Dimens.space24, bottom = Dimens.space16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space24),
        ) {
            repeat(3) { SkeletonBlock(height = 14.dp, width = 64.dp, shape = CircleShape) }
        }
        repeat(count) { index ->
            if (index > 0) {
                Box(Modifier.fillMaxWidth().height(Dimens.hairline).background(MaterialTheme.colorScheme.outlineVariant))
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).skeleton(MaterialTheme.shapes.small))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    SkeletonLine(widthFraction = 0.6f, height = 14.dp)
                    SkeletonLine(widthFraction = 0.35f)
                }
                SkeletonBlock(height = 12.dp, width = 48.dp, shape = CircleShape)
            }
        }
    }
}

/** Home: greeting, the hero, the search pill, a row of expiring cards and category tiles. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    // Ledger Home (section 16): the vault band, then dated rows and a two-column category index.
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
        verticalArrangement = Arrangement.spacedBy(Dimens.itemGap),
    ) {
        SkeletonBlock(height = 196.dp, shape = MaterialTheme.shapes.large)
        SkeletonLine(Modifier.padding(top = Dimens.sectionGap, bottom = Dimens.space8), widthFraction = 0.35f, height = 14.dp)
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space12), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).skeleton(MaterialTheme.shapes.small))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    SkeletonLine(widthFraction = 0.6f)
                    SkeletonLine(widthFraction = 0.4f, height = 12.dp)
                }
            }
        }
        SkeletonLine(Modifier.padding(top = Dimens.sectionGap, bottom = Dimens.space8), widthFraction = 0.3f, height = 14.dp)
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space24)) {
                repeat(2) { SkeletonLine(Modifier.weight(1f).padding(vertical = Dimens.space12), widthFraction = 1f) }
            }
        }
    }
}

/**
 * Rows with a round icon and two lines (Reminders, Categories, Settings-like lists). [grouped]
 * puts them in one rounded group, as on Categories.
 */
@Composable
fun RowsSkeleton(modifier: Modifier = Modifier, count: Int = 6, grouped: Boolean = false, header: Boolean = !grouped) {
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8)) {
        if (header) {
            SkeletonLine(Modifier.padding(vertical = Dimens.space12), widthFraction = 0.4f, height = 16.dp)
        }
        Column(
            modifier = if (grouped) {
                Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
            } else {
                Modifier
            },
        ) {
            repeat(count) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(72.dp).padding(horizontal = if (grouped) Dimens.cardPadding else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).skeleton(CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                        SkeletonLine(widthFraction = 0.6f, height = 14.dp)
                        SkeletonLine(widthFraction = 0.35f)
                    }
                }
            }
        }
    }
}

/** Add / Edit: the category badge and title, then the grouped fields. */
@Composable
fun FormSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.screenPadding, vertical = Dimens.space8),
        verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap),
    ) {
        Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large).padding(Dimens.cardPadding)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).skeleton(CircleShape))
                SkeletonLine(widthFraction = 0.7f, height = 24.dp)
            }
            Spacer(Modifier.height(Dimens.space16))
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                repeat(3) { SkeletonBlock(height = 32.dp, width = 88.dp, shape = MaterialTheme.shapes.small) }
            }
            Spacer(Modifier.height(Dimens.space16))
            SkeletonBlock(height = 56.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.itemGap)) {
            repeat(2) { SkeletonBlock(height = 160.dp, width = 120.dp, shape = MaterialTheme.shapes.medium) }
        }
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
                .padding(Dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.space16),
        ) {
            repeat(2) { SkeletonBlock(height = 56.dp) }
        }
    }
}

/** The viewer while a file opens: one page-shaped block on black. */
@Composable
fun ViewerSkeleton(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(Dimens.space24), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().aspectRatio(PAGE_ASPECT).skeleton(RectangleShape))
    }
}

/** A4 portrait. */
private const val PAGE_ASPECT = 1f / 1.414f

// ---- Previews ----

@ThemePreviews
@Composable
private fun DocumentRowsSkeletonPreview() {
    PreviewSurface { Shimmer { DocumentRowsSkeleton(count = 3) } }
}

@ThemePreviews
@Composable
private fun HomeSkeletonPreview() {
    PreviewSurface { Shimmer { HomeSkeleton() } }
}

@ThemePreviews
@Composable
private fun RowsSkeletonPreview() {
    PreviewSurface {
        Shimmer {
            Column {
                RowsSkeleton(count = 2)
                RowsSkeleton(count = 2, grouped = true)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun FormSkeletonPreview() {
    PreviewSurface { Shimmer { FormSkeleton() } }
}

@ThemePreviews
@Composable
private fun ViewerSkeletonPreview() {
    PreviewSurface {
        Box(Modifier.height(320.dp).background(Color.Black)) {
            Shimmer(SkeletonDefaults.OnBlack) { ViewerSkeleton() }
        }
    }
}
