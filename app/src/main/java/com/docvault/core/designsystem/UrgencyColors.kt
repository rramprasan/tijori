package com.docvault.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.docvault.feature.documents.domain.ExpiryUrgency

/**
 * Colors for expiry badges and "Expiring soon" cards. [accent] is a stronger tone for thin marks
 * (the urgency strip on document cards). Urgency is never shown by color alone: badges and cards
 * also carry an icon and text.
 */
data class UrgencyColors(val container: Color, val content: Color, val accent: Color)

private val ExpiredLight = UrgencyColors(Color(0xFFFFDAD6), Color(0xFF8C1D18), Color(0xFFBA1A1A))
private val UrgentLight = UrgencyColors(Color(0xFFFFDCC2), Color(0xFF6E3900), Color(0xFFB35C00))
private val SoonLight = UrgencyColors(Color(0xFFFFF0B3), Color(0xFF594700), Color(0xFF8A7000))

private val ExpiredDark = UrgencyColors(Color(0xFF8C1D18), Color(0xFFFFDAD6), Color(0xFFFFB4AB))
private val UrgentDark = UrgencyColors(Color(0xFF7A3F00), Color(0xFFFFDCC2), Color(0xFFFFB77A))
private val SoonDark = UrgencyColors(Color(0xFF5C4A00), Color(0xFFFFF0B3), Color(0xFFE6C449))

/** Red for expired, orange for ≤ 7 days, yellow for ≤ 30 days, neutral otherwise. Light/dark aware. */
@Composable
fun urgencyColors(urgency: ExpiryUrgency): UrgencyColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (urgency) {
        ExpiryUrgency.EXPIRED -> if (dark) ExpiredDark else ExpiredLight
        ExpiryUrgency.WITHIN_7_DAYS -> if (dark) UrgentDark else UrgentLight
        ExpiryUrgency.WITHIN_30_DAYS -> if (dark) SoonDark else SoonLight
        ExpiryUrgency.LATER -> UrgencyColors(
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            accent = MaterialTheme.colorScheme.outline,
        )
    }
}

/**
 * Urgency accent for marks on the deep teal "ink" of the Home hero (section 11): the light
 * accents of the dark set read well on deep teal in both themes. Always next to an icon and words.
 */
fun urgencyAccentOnInk(urgency: ExpiryUrgency): Color = when (urgency) {
    ExpiryUrgency.EXPIRED -> ExpiredDark.accent
    ExpiryUrgency.WITHIN_7_DAYS -> UrgentDark.accent
    ExpiryUrgency.WITHIN_30_DAYS -> SoonDark.accent
    ExpiryUrgency.LATER -> Color.Unspecified
}
