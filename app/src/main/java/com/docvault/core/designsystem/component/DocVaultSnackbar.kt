package com.docvault.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews

/** What a snackbar is about; picks its leading icon. */
enum class SnackbarKind {
    /** Neutral information ("Copied", "Thumbnails cleared"). */
    INFO,

    /** Something finished well ("Backup saved"). */
    SUCCESS,

    /** Something was removed and can be brought back ("Deleted · Undo"). */
    UNDO,

    /** Something went wrong or needs attention ("Couldn't open the camera"). */
    WARNING,
}

/** [SnackbarVisuals] that carry a [SnackbarKind]. */
class DocVaultSnackbarVisuals(
    override val message: String,
    val kind: SnackbarKind,
    override val actionLabel: String? = null,
    override val withDismissAction: Boolean = false,
    override val duration: SnackbarDuration =
        if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Indefinite,
) : SnackbarVisuals

/** Shows a snackbar in the app style with the icon for [kind]. */
suspend fun SnackbarHostState.showSnackbar(
    message: String,
    kind: SnackbarKind,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Indefinite,
): SnackbarResult = showSnackbar(DocVaultSnackbarVisuals(message, kind, actionLabel, withDismissAction, duration))

/**
 * The one snackbar host of the app (section 11, group B): every screen uses it instead of
 * `SnackbarHost`, so all snackbars look and move the same.
 */
@Composable
fun DocVaultSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data -> DocVaultSnackbar(data) }
}

/**
 * Inverse surface, `shapes.large`, a leading icon for the kind (plain snackbars get the info icon),
 * the action in `inversePrimary`. It slides up 16 dp as the host fades it in (graphics layer only;
 * snaps with "Remove animations").
 */
@Composable
fun DocVaultSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val visuals = data.visuals
    val kind = (visuals as? DocVaultSnackbarVisuals)?.kind ?: SnackbarKind.INFO
    val reducedMotion = LocalReducedMotion.current
    val rise = remember(data) { Animatable(if (reducedMotion) 0f else 1f) }
    LaunchedEffect(data) {
        rise.animateTo(0f, Motion.tween(reducedMotion, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate))
    }
    SnackbarContent(
        message = visuals.message,
        icon = kindIcon(kind),
        actionLabel = visuals.actionLabel,
        onAction = data::performAction,
        onDismiss = if (visuals.withDismissAction) data::dismiss else null,
        modifier = modifier.graphicsLayer { translationY = rise.value * 16.dp.toPx() },
    )
}

@Composable
private fun kindIcon(kind: SnackbarKind): Painter = when (kind) {
    SnackbarKind.INFO -> rememberVectorPainter(Icons.Outlined.Info)
    SnackbarKind.SUCCESS -> rememberVectorPainter(Icons.Outlined.CheckCircle)
    SnackbarKind.UNDO -> painterResource(R.drawable.ic_undo)
    SnackbarKind.WARNING -> rememberVectorPainter(Icons.Outlined.Warning)
}

@Composable
private fun SnackbarContent(
    message: String,
    icon: Painter,
    actionLabel: String?,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        modifier = modifier.padding(Dimens.space12),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        action = actionLabel?.let {
            {
                TextButton(
                    onClick = onAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary),
                ) { Text(it) }
            }
        },
        dismissAction = onDismiss?.let {
            {
                IconButton(onClick = it) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                    )
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space12)) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.size(20.dp),
            )
            Text(message)
        }
    }
}

@ThemePreviews
@Composable
private fun DocVaultSnackbarPreview() {
    PreviewSurface {
        Column(Modifier.padding(vertical = Dimens.space8)) {
            SnackbarContent("“Car insurance” deleted", painterResource(R.drawable.ic_undo), "Undo", {}, null)
            SnackbarContent("Copied", rememberVectorPainter(Icons.Outlined.CheckCircle), null, {}, null)
            SnackbarContent("Couldn't start the scanner", rememberVectorPainter(Icons.Outlined.Warning), "Take photo", {}, {})
        }
    }
}
