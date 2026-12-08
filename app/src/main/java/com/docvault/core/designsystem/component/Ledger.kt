package com.docvault.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import java.util.Locale

/**
 * Where text starts inside a ledger form: the inner start padding of a Material [TextField], so
 * section labels, rows and the typed text all line up on one edge (section 16, Ledger).
 */
val LedgerInset = 16.dp

/**
 * A ledger section label (section 16): small letter-spaced capitals in `onSurfaceVariant`, like the
 * headings of a statement, with optional [actions] at the end ("Fill all", a close button).
 * TalkBack reads the title as written, not spelled out.
 * @param inset where the label starts: [LedgerInset] in forms (lines up with typed text), 0 above
 *  [LedgerRow]s (lines up with their icons).
 */
@Composable
fun LedgerLabel(
    title: String,
    modifier: Modifier = Modifier,
    inset: Dp = LedgerInset,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .padding(start = inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics {
                heading()
                contentDescription = title
            },
        )
        actions()
    }
}

/**
 * A ledger section: a [LedgerLabel] and its rows straight on the page — no filled box; each field's
 * underline is the rule between lines.
 */
@Composable
fun LedgerSection(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LedgerLabel(title = title, actions = actions)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), content = content)
    }
}

/**
 * Text fields written on a ledger line: no fill, a hairline `outlineVariant` underline that turns
 * into the primary color while typing.
 */
@Composable
fun ledgerFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
    unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
)

/** Opacity of a disabled ledger row (Material's disabled content alpha). */
private const val LEDGER_DISABLED_ALPHA = 0.38f

/** The widest a [LedgerRow]'s value gets before it wraps, so the title keeps most of the row. */
private val LedgerValueMaxWidth = 168.dp

/**
 * A settings-style ledger row (section 16): a small icon in `onSurfaceVariant` (no tinted circle),
 * the title with an optional [summary] under it, the current [value] on the right and [trailing]
 * (a switch) at the end — straight on the page, with a hairline above it when [divider] is set.
 * The row is clickable when [onClick] is set; ≥ 56 dp tall.
 *
 * @param summaryColor e.g. an urgency color for "Last backup 34 days ago"; the theme's quiet
 *  `onSurfaceVariant` when unspecified.
 */
@Composable
fun LedgerRow(
    title: String,
    icon: Painter,
    modifier: Modifier = Modifier,
    summary: String? = null,
    summaryColor: Color = Color.Unspecified,
    value: String? = null,
    divider: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val clickable = if (onClick != null) {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    LedgerRowLayout(
        title = title,
        icon = icon,
        summary = summary,
        summaryColor = summaryColor,
        value = value,
        divider = divider,
        enabled = enabled,
        rowModifier = clickable,
        modifier = modifier,
        trailing = trailing,
    )
}

/** A [LedgerRow] with a switch; the whole row toggles it, with an on / off haptic. */
@Composable
fun LedgerSwitchRow(
    title: String,
    icon: Painter,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    divider: Boolean = false,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    LedgerRowLayout(
        title = title,
        icon = icon,
        summary = summary,
        summaryColor = Color.Unspecified,
        value = null,
        divider = divider,
        enabled = enabled,
        rowModifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { on ->
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onCheckedChange(on)
            },
        ),
        modifier = modifier,
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun LedgerRowLayout(
    title: String,
    icon: Painter,
    summary: String?,
    summaryColor: Color,
    value: String?,
    divider: Boolean,
    enabled: Boolean,
    rowModifier: Modifier,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    val contentAlpha = if (enabled) 1f else LEDGER_DISABLED_ALPHA
    Column(modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(rowModifier)
                .heightIn(min = 56.dp)
                .padding(vertical = Dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).alpha(contentAlpha),
            )
            Spacer(Modifier.width(Dimens.space16))
            Column(
                modifier = Modifier.weight(1f).alpha(contentAlpha),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (summary != null) {
                    // Cross-fades when it changes (a switch turned, a choice made; section 11 E).
                    FadingText(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = summaryColor.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant },
                    )
                }
            }
            if (value != null) {
                FadingText(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.End),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = Dimens.space12)
                        .widthIn(max = LedgerValueMaxWidth)
                        .alpha(contentAlpha),
                )
            }
            Box(Modifier.padding(start = Dimens.space8)) { trailing() }
        }
    }
}

/**
 * A quiet closing line at the end of a ledger page ("Encrypted on this phone · nothing is
 * uploaded", "All reminders ring at 9:00 AM"): a small icon and text on a soft pill, centered.
 * Not a control.
 */
@Composable
fun LedgerFootnote(text: String, icon: Painter, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.space12, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun LedgerRowsPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            LedgerLabel(title = "Security", inset = 0.dp)
            LedgerSwitchRow(
                title = "Lock app",
                icon = painterOf(Icons.Outlined.Lock),
                summary = "Fingerprint, face or screen lock",
                checked = true,
                onCheckedChange = {},
            )
            LedgerRow(title = "Lock after", icon = painterOf(Icons.Outlined.Lock), value = "1 minute", divider = true, onClick = {})
            LedgerRow(
                title = "Remind me before",
                icon = painterOf(Icons.Outlined.Notifications),
                summary = "30 and 7 days, plus on the day",
                divider = true,
                enabled = false,
                onClick = {},
            )
            LedgerFootnote(text = "Encrypted on this phone", icon = painterOf(Icons.Outlined.Lock), modifier = Modifier.padding(top = Dimens.space24))
        }
    }
}
