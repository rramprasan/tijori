package com.docvault.core.designsystem.component

import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.pressScale

/** The heart grows to this scale and springs back when a document becomes a favorite. */
private const val FAVORITE_POP_SCALE = 1.2f

/**
 * A filter chip whose selection animates (section 11 E): the check slides and fades in, and the
 * container, border and label colors cross-fade, all with the [Motion] tokens. With
 * [leadingIcon] (e.g. a category icon) there is no check; only the colors move. Press shrinks it
 * slightly ([pressScale]). Haptics stay with the caller.
 */
@Composable
fun DocVaultFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val reduced = LocalReducedMotion.current
    val colors = MaterialTheme.colorScheme
    val spec = Motion.tween<Color>(reduced, Motion.DURATION_SHORT)
    val container by animateColorAsState(if (selected) colors.secondaryContainer else Color.Transparent, spec, label = "chip container")
    val border by animateColorAsState(if (selected) Color.Transparent else colors.outlineVariant, spec, label = "chip border")
    val content by animateColorAsState(if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant, spec, label = "chip label")
    val interaction = remember { MutableInteractionSource() }
    FilterChip(
        selected = selected,
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction),
        leadingIcon = leadingIcon,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leadingIcon == null) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = if (reduced) {
                            EnterTransition.None
                        } else {
                            expandHorizontally(Motion.tween(false, Motion.DURATION_SHORT), expandFrom = Alignment.Start) +
                                fadeIn(Motion.tween(false, Motion.DURATION_SHORT, Motion.EmphasizedDecelerate))
                        },
                        exit = if (reduced) {
                            ExitTransition.None
                        } else {
                            shrinkHorizontally(Motion.tween(false, Motion.DURATION_SHORT), shrinkTowards = Alignment.Start) +
                                fadeOut(Motion.tween(false, Motion.DURATION_XSHORT, Motion.EmphasizedAccelerate))
                        },
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.padding(end = Dimens.space8).size(FilterChipDefaults.IconSize),
                        )
                    }
                }
                Text(label)
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = container,
            selectedContainerColor = container,
            labelColor = content,
            selectedLabelColor = content,
            iconColor = content,
            selectedLeadingIconColor = content,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = border,
            selectedBorderColor = border,
        ),
    )
}

/**
 * The favorite heart (section 11 E): outline ↔ filled cross-fade with a color change, and when it
 * becomes a favorite it pops 1 → 1.2 → 1 (feedback spring). Scale is read in the graphics layer.
 * Pair it with the ToggleOn / ToggleOff haptic at the call site.
 */
@Composable
fun FavoriteIcon(
    favorite: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    favoriteTint: Color = MaterialTheme.colorScheme.tertiary,
    tint: Color = LocalContentColor.current,
) {
    val reduced = LocalReducedMotion.current
    val scale = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(favorite) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        if (favorite && !reduced) {
            scale.animateTo(FAVORITE_POP_SCALE, Motion.tween(false, Motion.DURATION_XSHORT, Motion.EmphasizedDecelerate))
            scale.animateTo(1f, Motion.feedbackSpring())
        }
    }
    val color by animateColorAsState(
        targetValue = if (favorite) favoriteTint else tint,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        label = "heart color",
    )
    Crossfade(
        targetState = favorite,
        animationSpec = Motion.tween(reduced, Motion.DURATION_SHORT),
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        label = "heart",
    ) { filled ->
        Icon(
            imageVector = if (filled) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = contentDescription,
            tint = color,
        )
    }
}

/** A chevron that turns 180° between collapsed (down) and expanded (up). */
@Composable
fun ExpandChevron(expanded: Boolean, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.tween(reduced, Motion.DURATION_MEDIUM),
        label = "chevron",
    )
    Icon(
        imageVector = Icons.Filled.KeyboardArrowDown,
        contentDescription = null,
        modifier = modifier.graphicsLayer { rotationZ = rotation },
    )
}

/** Content that expands (height + fade) and collapses with the [Motion] tokens. */
@Composable
fun ExpandableContent(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) {
            EnterTransition.None
        } else {
            expandVertically(Motion.tween(false, Motion.DURATION_MEDIUM), expandFrom = Alignment.Top) +
                fadeIn(Motion.tween(false, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate, delayMillis = Motion.DURATION_XSHORT))
        },
        exit = if (reduced) {
            ExitTransition.None
        } else {
            shrinkVertically(Motion.tween(false, Motion.DURATION_MEDIUM), shrinkTowards = Alignment.Top) +
                fadeOut(Motion.tween(false, Motion.DURATION_XSHORT, Motion.EmphasizedAccelerate))
        },
    ) {
        Column { content() }
    }
}

/**
 * Helper / error text under a field: when it appears it slides down 4 dp and fades in
 * (section 11 E), in the graphics layer. Use it as the field's `supportingText` while it is set.
 */
@Composable
fun AnimatedSupportingText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, Motion.tween(reduced, Motion.DURATION_SHORT, Motion.EmphasizedDecelerate))
    }
    Text(
        text = text,
        color = color,
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (progress.value - 1f) * SupportingTextRise.toPx()
        },
    )
}

private val SupportingTextRise = 4.dp

/**
 * Text that cross-fades when it changes (a switch row's secondary text, section 11 E); the size
 * follows with the standard tween. Snaps with "Remove animations".
 */
@Composable
fun FadingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(Motion.tween(false, Motion.DURATION_SHORT, Motion.EmphasizedDecelerate, delayMillis = Motion.DURATION_XSHORT / 2)) togetherWith
                    fadeOut(Motion.tween(false, Motion.DURATION_XSHORT, Motion.EmphasizedAccelerate)) using
                    SizeTransform { _, _ -> Motion.tween(false, Motion.DURATION_SHORT) }
            }
        },
        contentAlignment = Alignment.TopStart,
        label = "fading text",
    ) { shown ->
        Text(text = shown, style = style, color = color)
    }
}

@ThemePreviews
@Composable
private fun AnimatedControlsPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.space16), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                DocVaultFilterChip(selected = true, onClick = {}, label = "Expired")
                DocVaultFilterChip(selected = false, onClick = {}, label = "Favorites")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                FavoriteIcon(favorite = true, contentDescription = null)
                FavoriteIcon(favorite = false, contentDescription = null)
                ExpandChevron(expanded = false)
                ExpandChevron(expanded = true, modifier = Modifier.size(24.dp))
            }
        }
    }
}
