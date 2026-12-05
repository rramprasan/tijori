package com.docvault.core.designsystem.component

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Icon (on a tinted disc), title, body and an optional action, shown when a list has nothing in it.
 *
 * Entrance (section 11 E), once per appearance (not again after coming back): the disc scales in
 * from 0.9 and fades in, its icon draws in with a clockwise sweep, and the text fades in 80 ms
 * later. All in the graphics layer / draw phase; shown at once with "Remove animations".
 * @param hero true only for Home's empty vault: its disc uses `primaryContainer`; every other
 *  screen uses the quieter `secondaryContainer`, so Home's stays the one that stands out.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    hero: Boolean = false,
) {
    val discColor = if (hero) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val iconColor = if (hero) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val reduced = LocalReducedMotion.current
    var played by rememberSaveable { mutableStateOf(false) }
    val disc = remember { Animatable(if (played || reduced) 1f else 0f) }
    val sweep = remember { Animatable(if (played || reduced) 1f else 0f) }
    val text = remember { Animatable(if (played || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        played = true
        if (reduced) return@LaunchedEffect
        launch { disc.animateTo(1f, Motion.tween(false, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate)) }
        launch {
            delay(Motion.DURATION_XSHORT.toLong())
            sweep.animateTo(1f, Motion.tween(false, Motion.DURATION_LONG, Motion.Emphasized))
        }
        launch {
            delay(TEXT_DELAY_MS)
            text.animateTo(1f, Motion.tween(false, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate))
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A soft tinted disc behind the icon acts as the illustration.
        Box(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    val progress = disc.value
                    alpha = progress
                    scaleX = DISC_FROM_SCALE + (1f - DISC_FROM_SCALE) * progress
                    scaleY = scaleX
                }
                .clip(CircleShape)
                .background(discColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp).sweepReveal { sweep.value },
                tint = iconColor,
            )
        }
        Column(
            modifier = Modifier.graphicsLayer { alpha = text.value },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

/** The disc grows from this scale. */
private const val DISC_FROM_SCALE = 0.9f

/** The text follows the disc by this much. */
private const val TEXT_DELAY_MS = 80L

/**
 * Draws the content only inside a pie slice that sweeps clockwise from 12 o'clock as [progress]
 * goes 0 → 1: the icon "draws in". (Material icons are filled shapes, so a path trim would leave
 * odd chords; the sweep reads the same and works for every icon.) Read in the draw phase only.
 */
private fun Modifier.sweepReveal(progress: () -> Float): Modifier = drawWithContent {
    val value = progress()
    when {
        value >= 1f -> drawContent()
        value <= 0f -> Unit
        else -> {
            val radius = size.maxDimension
            val wedge = Path().apply {
                moveTo(center.x, center.y)
                arcTo(
                    rect = Rect(center, radius),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = 360f * value,
                    forceMoveTo = false,
                )
                close()
            }
            clipPath(wedge) { this@drawWithContent.drawContent() }
        }
    }
}

@ThemePreviews
@Composable
private fun EmptyStatePreview() {
    PreviewSurface {
        EmptyState(
            icon = Icons.Outlined.Notifications,
            title = "No reminders yet",
            body = "Documents with an expiry date get reminders automatically.",
            actionLabel = "Add document",
            onAction = {},
        )
    }
}
