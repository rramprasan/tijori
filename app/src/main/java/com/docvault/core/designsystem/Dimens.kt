package com.docvault.core.designsystem

import androidx.compose.ui.unit.dp

/**
 * Spacing tokens (section 10). More air between sections ([sectionGap]) than inside them
 * ([itemGap]); spacing and surface tone separate things instead of dividers.
 */
object Dimens {
    val space4 = 4.dp
    val space8 = 8.dp
    val space12 = 12.dp
    val space16 = 16.dp
    val space24 = 24.dp

    /** Horizontal padding of a screen's content. */
    val screenPadding = 16.dp

    /** Padding inside cards and tiles. */
    val cardPadding = 16.dp

    /** Gap between the sections of a screen. */
    val sectionGap = 24.dp

    /** Gap between items inside a section. */
    val itemGap = 8.dp

    /** Minimum touch target (accessibility). */
    val minTouchTarget = 48.dp

    /** Card and field edges (section 15): one hairline in `outlineVariant`. */
    val hairline = 1.dp
}
