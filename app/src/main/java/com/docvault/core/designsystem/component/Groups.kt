package com.docvault.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews

/** Size of the tinted icon circle at the start of a [GroupRow]. */
private val IconCircleSize = 40.dp

/** Opacity of a disabled row (Material's disabled content alpha). */
private const val DISABLED_ALPHA = 0.38f

/**
 * A rounded group of rows on `surfaceContainerLow` (section 11, group B): Settings sections,
 * Categories, Backup, and the Add / Edit form. Spacing and tone separate the rows, never dividers.
 *
 * @param title optional quiet heading above the group ("Appearance", "Dates").
 * @param padded false for [GroupRow]s (they bring their own padding); true for free content such as
 *  form fields (16 dp inside, 12 dp between items).
 */
@Composable
fun GroupedSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    padded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        if (title != null) GroupTitle(title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(
                    vertical = if (padded) Dimens.cardPadding else Dimens.space4,
                    horizontal = if (padded) Dimens.cardPadding else 0.dp,
                ),
            verticalArrangement = if (padded) Arrangement.spacedBy(Dimens.space12) else Arrangement.Top,
            content = content,
        )
    }
}

/** The quiet heading above a [GroupedSection]; lines up with the text inside the group. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(horizontal = Dimens.space4)
            .semantics { heading() },
    )
}

/** A 40 dp circle with a tinted icon; the leading element of every [GroupRow]. */
@Composable
fun IconCircle(icon: Painter, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(IconCircleSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * One row inside a [GroupedSection]: icon circle, title, current value (or a hint) and a chevron.
 * The whole row is the touch target (≥ 56 dp).
 */
@Composable
fun GroupRow(
    title: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
) {
    GroupRowLayout(
        title = title,
        icon = icon,
        value = value,
        enabled = enabled,
        modifier = modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A [GroupRow] with a switch; the whole row toggles it, with an on / off haptic. */
@Composable
fun GroupSwitchRow(
    title: String,
    icon: Painter,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    GroupRowLayout(
        title = title,
        icon = icon,
        value = value,
        enabled = enabled,
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { on ->
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onCheckedChange(on)
            },
        ),
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A row that only shows information (no action), e.g. storage used. */
@Composable
fun GroupInfoRow(title: String, icon: Painter, value: String?, modifier: Modifier = Modifier) {
    GroupRowLayout(title = title, icon = icon, value = value, enabled = true, modifier = modifier) {}
}

@Composable
private fun GroupRowLayout(
    title: String,
    icon: Painter,
    value: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconCircle(icon, Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA))
        Spacer(Modifier.width(Dimens.space16))
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (value != null) {
                // Cross-fades when the value changes (a switch turned, a choice made; section 11 E).
                FadingText(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(Dimens.space8))
        trailing()
    }
}

/** A quiet note with a small icon, below or inside a group ("Your files are encrypted…"). */
@Composable
fun GroupNote(text: String, icon: Painter, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.space4),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = Dimens.space12)
                .size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** [rememberVectorPainter] shorthand for core Material icons in rows. */
@Composable
fun painterOf(icon: ImageVector): Painter = rememberVectorPainter(icon)

@ThemePreviews
@Composable
private fun GroupedSectionPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            GroupedSection(title = "Security") {
                GroupSwitchRow(
                    title = "Lock app",
                    icon = painterOf(Icons.Outlined.Lock),
                    value = "Ask for fingerprint or screen lock",
                    checked = true,
                    onCheckedChange = {},
                )
                GroupRow(title = "Lock after", icon = painterOf(Icons.Outlined.Lock), value = "1 minute", onClick = {})
                GroupRow(
                    title = "Disabled row",
                    icon = painterOf(Icons.Outlined.Notifications),
                    value = "Off",
                    enabled = false,
                    onClick = {},
                )
            }
            GroupNote(text = "Files and the database are encrypted on this phone.", icon = painterOf(Icons.Outlined.Lock))
        }
    }
}
