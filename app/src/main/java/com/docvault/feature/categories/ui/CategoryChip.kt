package com.docvault.feature.categories.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docvault.core.designsystem.pressScale
import com.docvault.feature.categories.domain.Category

/** A small chip with the category's icon (in its color) and name. */
@Composable
fun CategoryChip(
    category: Category,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    AssistChip(
        onClick = onClick,
        label = { Text(category.name) },
        interactionSource = interaction,
        leadingIcon = {
            Icon(
                imageVector = CategoryIcons.icon(category.iconKey),
                contentDescription = null,
                tint = CategoryColors.parse(category.colorHex),
                modifier = Modifier.size(AssistChipDefaults.IconSize),
            )
        },
        modifier = modifier.pressScale(interaction),
    )
}

/** The category icon on a soft tinted background; used in grids, lists and as a document fallback thumbnail. */
@Composable
fun CategoryBadge(
    iconKey: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    circle: Boolean = true,
    shape: Shape = if (circle) CircleShape else MaterialTheme.shapes.small,
) {
    val color = CategoryColors.parse(colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CategoryIcons.icon(iconKey),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}
