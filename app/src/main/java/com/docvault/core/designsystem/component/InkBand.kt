package com.docvault.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalBrandColors

/** ≤ 8 % white light in the band's top corner. */
private const val INK_LIGHT_ALPHA = 0.08f

/** The gold rule under the band. */
private const val INK_RULE_ALPHA = 0.6f

/** Hairlines on the ink: button rings and the lines between stats. */
const val INK_LINE_ALPHA = 0.16f

/**
 * Paints the onyx "ink" band of the Ledger look (section 16) behind the content: two close tones,
 * a very soft light in the top-end corner and a thin gold rule along the bottom — a statement
 * header, not a floating card. Home's vault band and the Reminders band use it. The colors come
 * from [LocalBrandColors], so wallpaper colors never change them; put text on it in `onInk`.
 */
@Composable
fun Modifier.inkBand(): Modifier {
    val brand = LocalBrandColors.current
    val ink = brand.ink
    val inkDeep = brand.inkDeep
    val rule = brand.signatureOnInk.copy(alpha = INK_RULE_ALPHA)
    return drawWithCache {
        val tones = Brush.linearGradient(listOf(ink, inkDeep), start = Offset.Zero, end = Offset(size.width, size.height))
        val light = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = INK_LIGHT_ALPHA), Color.Transparent),
            center = Offset(size.width, 0f),
            radius = size.maxDimension * 0.75f,
        )
        val ruleHeight = Dimens.hairline.toPx()
        onDrawBehind {
            drawRect(tones)
            drawRect(light)
            drawRect(rule, topLeft = Offset(0f, size.height - ruleHeight), size = Size(size.width, ruleHeight))
        }
    }
}
