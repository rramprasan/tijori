package com.docvault.feature.documents.ui.components

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.documents.domain.ExpiryStatus
import com.docvault.feature.documents.domain.ExpiryUrgency
import java.time.LocalDate

/** Size of the urgency icon inside badges. */
private val BadgeIconSize = 14.dp

/**
 * "Expired 3 days ago" / "Expired yesterday" / "Expires today" / "Expires in 5 days" / "Expires 3 Jan 2028",
 * in a pill colored by urgency. Expired and soon-due dates also get a leading icon, so urgency
 * is never shown by color alone (the icon is decorative: the text already says it).
 */
@Composable
fun ExpiryBadge(
    expiryDate: LocalDate,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val status = ExpiryStatus.of(expiryDate, today)
    val colors = urgencyColors(status.urgency)
    val icon = urgencyIcon(status.urgency)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.container)
            .padding(start = if (icon != null) 6.dp else 10.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(BadgeIconSize))
        }
        Text(
            text = expiryText(expiryDate, status),
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = colors.content,
            maxLines = 1,
        )
    }
}

/** Icon that goes with an urgency level: a warning once expired, a calendar when due within 30 days. */
fun urgencyIcon(urgency: ExpiryUrgency): ImageVector? = when (urgency) {
    ExpiryUrgency.EXPIRED -> Icons.Filled.Warning
    ExpiryUrgency.WITHIN_7_DAYS, ExpiryUrgency.WITHIN_30_DAYS -> Icons.Filled.DateRange
    ExpiryUrgency.LATER -> null
}

@Composable
fun expiryText(expiryDate: LocalDate, status: ExpiryStatus): String =
    LocalContext.current.resources.expiryText(expiryDate, status)

/** Same text outside Compose (reminder notifications). */
fun Resources.expiryText(expiryDate: LocalDate, status: ExpiryStatus): String {
    val days = status.daysLeft
    return when {
        days == -1L -> getString(R.string.expiry_yesterday)
        days < 0 -> {
            val ago = (-days).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            getQuantityString(R.plurals.expiry_expired_days_ago, ago, ago)
        }
        days == 0L -> getString(R.string.expiry_today)
        days == 1L -> getString(R.string.expiry_tomorrow)
        status.urgency != ExpiryUrgency.LATER ->
            getQuantityString(R.plurals.expiry_in_days, days.toInt(), days.toInt())
        else -> getString(R.string.expiry_on_date, DateFormatting.format(expiryDate))
    }
}

@ThemePreviews
@Composable
private fun ExpiryBadgePreview() {
    val today = LocalDate.of(2026, 12, 4)
    PreviewSurface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpiryBadge(today.minusDays(3), today = today)
            ExpiryBadge(today, today = today)
            ExpiryBadge(today.plusDays(5), today = today)
            ExpiryBadge(today.plusDays(21), today = today)
            ExpiryBadge(today.plusDays(400), today = today)
        }
    }
}
