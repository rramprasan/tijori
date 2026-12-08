package com.docvault.feature.documents.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.pressScale

/** Width of a file preview in the Detail and Add / Edit file strips. */
val FileTileWidth = 120.dp

/** Height of a file preview in the Detail and Add / Edit file strips (a page's 3:4). */
val FileTileHeight = 160.dp

/**
 * The "Add files" tile at the end of a file strip (Detail, Add / Edit). The colors can be changed
 * for a strip on the navy ink header (Add / Edit), with an optional hairline [borderColor].
 */
@Composable
fun AddFilesTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = Color.Transparent,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .size(width = FileTileWidth, height = FileTileHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(containerColor)
            .border(Dimens.hairline, borderColor, MaterialTheme.shapes.medium)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(Dimens.space8),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.edit_add_files),
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun AddFilesTilePreview() {
    PreviewSurface {
        Row(Modifier.padding(Dimens.screenPadding)) { AddFilesTile(onClick = {}) }
    }
}
