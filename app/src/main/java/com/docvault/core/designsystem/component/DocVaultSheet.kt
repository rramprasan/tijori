package com.docvault.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import kotlinx.coroutines.launch

/** Horizontal padding inside a sheet (Material's sheet margin). */
val SheetPadding = 24.dp

/** Lets sheet content close the sheet with its slide-down animation before acting. */
class DocVaultSheetScope internal constructor(
    columnScope: ColumnScope,
    private val close: (after: () -> Unit) -> Unit,
) : ColumnScope by columnScope {
    /** Slides the sheet away, then runs [after] (e.g. applies the picked option). */
    fun closeThen(after: () -> Unit = {}) = close(after)
}

/**
 * The app's bottom sheet (section 11, group B): a drag handle, an optional Outfit title and
 * large rows. Used where a choice reads better than a dialog — sort order, theme, "Add files",
 * reminder add / edit. Confirmations stay [ConfirmDialog]s. Inherits FLAG_SECURE from the activity.
 *
 * @param onDismiss called once the sheet is gone (swiped away, scrim tap, back, or [DocVaultSheetScope.closeThen]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocVaultBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable DocVaultSheetScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = Dimens.space16)) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = SheetPadding)
                        .padding(bottom = Dimens.space12)
                        .semantics { heading() },
                )
            }
            val sheetScope = remember(this, sheetState) {
                DocVaultSheetScope(this) { after ->
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        after()
                        currentOnDismiss()
                    }
                }
            }
            sheetScope.content()
        }
    }
}

/**
 * A large row in a [DocVaultBottomSheet]: optional icon, label (and hint), and a check when it is
 * the [selected] option. [selected] null = an action row (no selection state).
 */
@Composable
fun SheetOption(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    supportingText: String? = null,
    selected: Boolean? = null,
) {
    val interaction = if (selected != null) {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(interaction)
            .padding(horizontal = SheetPadding, vertical = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconCircle(icon)
            Spacer(Modifier.width(Dimens.space16))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected == true) {
            Spacer(Modifier.width(Dimens.space8))
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * A single-choice sheet: picking an option slides the sheet away, then calls [onSelect].
 */
@Composable
fun <T> SingleChoiceSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    icon: (@Composable (T) -> Painter)? = null,
) {
    DocVaultBottomSheet(onDismiss = onDismiss, title = title) {
        val sheet = this
        // Scrolls: the money categories are more than fit on a phone.
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            options.forEach { option ->
                SheetOption(
                    text = label(option),
                    icon = icon?.invoke(option),
                    selected = option == selected,
                    onClick = { sheet.closeThen { if (option != selected) onSelect(option) } },
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun SheetOptionsPreview() {
    PreviewSurface {
        Column(Modifier.padding(vertical = Dimens.space16)) {
            Text(
                "Theme",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = SheetPadding, vertical = Dimens.space8),
            )
            SheetOption(text = "System default", selected = true, onClick = {})
            SheetOption(text = "Light", selected = false, onClick = {})
            SheetOption(text = "Dark", selected = false, supportingText = "Midnight vault", onClick = {})
        }
    }
}
