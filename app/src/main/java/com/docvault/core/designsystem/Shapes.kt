package com.docvault.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * One corner scale for the whole app (D57). Use `MaterialTheme.shapes.*`, never ad-hoc
 * `RoundedCornerShape`s; pills (badges, chips) use `CircleShape` for full rounding.
 *
 * - extraSmall 6 dp: tiny labels
 * - small 10 dp: icon tiles, date tiles, small thumbnails
 * - medium 16 dp: cards, thumbnails, category tiles
 * - large 20 dp: the Home summary header, sheets
 * - extraLarge 28 dp: the search pill, dialogs
 */
internal val DocVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
