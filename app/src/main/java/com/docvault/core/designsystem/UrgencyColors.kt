package com.docvault.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.docvault.feature.documents.domain.ExpiryUrgency

/**
 * Colors for expiry badges and "Expiring soon" cards. [accent] is a stronger tone for thin marks
 * and short text on cards (the days-left bar and label, the urgency strip on document cards); it
 * keeps ≥ 4.5:1 on the card surfaces. Urgency is never shown by color alone: badges and cards also
 * carry an icon and text.
 */
data class UrgencyColors(val container: Color, val content: Color, val accent: Color)

private val ExpiredLight = UrgencyColors(Color(0xFFFEE2E2), Color(0xFF7F1D1D), Color(0xFFB91C1C))
private val UrgentLight = UrgencyColors(Color(0xFFFFEDD5), Color(0xFF7C2D12), Color(0xFFB45309))
private val SoonLight = UrgencyColors(Color(0xFFFEF9C3), Color(0xFF713F12), Color(0xFFA16207))

private val ExpiredDark = UrgencyColors(Color(0xFF7F1D1D), Color(0xFFFEE2E2), Color(0xFFF87171))
private val UrgentDark = UrgencyColors(Color(0xFF7C2D12), Color(0xFFFFEDD5), Color(0xFFFB923C))
private val SoonDark = UrgencyColors(Color(0xFF713F12), Color(0xFFFEF9C3), Color(0xFFFACC15))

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
 * Urgency accent for marks on the navy ink of the Home vault card (section 15): the light accents
 * of the dark set read well on navy in both themes (≥ 4:1). Always next to an icon and words.
 */
fun urgencyAccentOnInk(urgency: ExpiryUrgency): Color = when (urgency) {
    ExpiryUrgency.EXPIRED -> ExpiredDark.accent
    ExpiryUrgency.WITHIN_7_DAYS -> UrgentDark.accent
    ExpiryUrgency.WITHIN_30_DAYS -> SoonDark.accent
    ExpiryUrgency.LATER -> Color.Unspecified
}
