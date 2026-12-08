package com.docvault.feature.documents.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.sharedPart
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.core.util.DateFormatting
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.ui.cardListLine
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.documents.domain.expiryStatus
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.ui.PersonAvatar
import java.time.LocalDate

private val RowThumbnailSize = 44.dp
private val RowPersonBadgeSize = 20.dp

/** From this font scale the expiry sits under the title instead of in an end column. */
private const val STACK_FONT_SCALE = 1.5f

/**
 * One document as a ledger row (section 16): no card, just the row on the page with a hairline
 * above it ([divider]). Thumbnail (first attachment, else the category icon) with the person's
 * initial on its corner, title and subtitle (person · provider, or the card's line), and an end
 * column for the expiry (under the title with large text): the date over "Expires", or — once it is within 30 days or past — the
 * urgency icon and words ("6 days left", "Expired") in the urgency color over the date. Urgency is
 * never color only.
 *
 * Keeps what [DocumentCard] does on Home: it grows into the document's page ([sharedElements], D3)
 * and plays the "saved" highlight ([justSaved], D5).
 *
 * @param showFavorite a heart after the title for favorites (off in a list of only favorites).
 */
@Composable
fun DocumentRow(
    document: Document,
    category: Category?,
    cover: Attachment?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    divider: Boolean = false,
    sharedElements: Boolean = true,
    justSaved: Boolean = false,
    showFavorite: Boolean = true,
    person: Person? = null,
    card: Card? = null,
) {
    val status = document.expiryStatus(today)
    // With large text the end column would squeeze the title to a few letters: it moves under it.
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    val expiry = document.expiryDate
    // A card's line already says "Expires 08/28": the expiry only adds the warning once near.
    val shownStatus = status?.takeIf { expiry != null && (card == null || it.urgency != ExpiryUrgency.LATER) }
    Column(
        modifier = modifier
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = 0.dp, enabled = sharedElements)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .savedHighlight(justSaved)
                .heightIn(min = 64.dp)
                .padding(vertical = Dimens.space8),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                if (cover != null) {
                    AttachmentThumbnail(
                        attachment = cover,
                        modifier = Modifier
                            .sharedPart(SharedKeys.documentThumb(document.id), enabled = sharedElements)
                            .size(RowThumbnailSize),
                        shape = MaterialTheme.shapes.small,
                    )
                } else {
                    CategoryBadge(
                        iconKey = category?.iconKey ?: CategoryIcons.FALLBACK_KEY,
                        colorHex = category?.colorHex ?: "#757575",
                        size = RowThumbnailSize,
                        shape = MaterialTheme.shapes.small,
                    )
                }
                if (person != null) {
                    PersonAvatar(
                        person = person,
                        size = RowPersonBadgeSize,
                        ring = true,
                        contentDescription = stringResource(R.string.person_for_cd, person.name),
                        modifier = Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .sharedPart(SharedKeys.documentTitle(document.id), enabled = sharedElements),
                    )
                    if (showFavorite && document.isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = stringResource(R.string.document_favorite),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                val detail = if (card != null) cardListLine(card) else document.provider ?: category?.name
                val subtitle = if (person != null) {
                    detail?.let { stringResource(R.string.person_with_text, person.name, it) } ?: person.name
                } else {
                    detail
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (stacked && expiry != null && shownStatus != null) {
                    if (shownStatus.urgency == ExpiryUrgency.LATER) {
                        Text(
                            text = stringResource(R.string.expiry_on_date, DateFormatting.format(expiry)),
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        UrgencyWords(shownStatus.urgency, shownStatus.daysLeft)
                        Text(
                            text = DateFormatting.format(expiry),
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!stacked && expiry != null && shownStatus != null) {
                Column(horizontalAlignment = Alignment.End) {
                    if (shownStatus.urgency == ExpiryUrgency.LATER) {
                        Text(
                            text = DateFormatting.format(expiry),
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.home_row_expires),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    } else {
                        UrgencyWords(shownStatus.urgency, shownStatus.daysLeft)
                        Text(
                            text = DateFormatting.format(expiry),
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The urgency icon and words ("6 days left") in the urgency color. */
@Composable
private fun UrgencyWords(urgency: ExpiryUrgency, daysLeft: Long) {
    val accent = urgencyColors(urgency).accent
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4), verticalAlignment = Alignment.CenterVertically) {
        urgencyIcon(urgency)?.let {
            Icon(it, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        }
        Text(
            text = expiryWords(daysLeft),
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            maxLines = 1,
        )
    }
}

/** "6 days left", "Today" or "Expired" for a document [daysLeft] days from its expiry. */
@Composable
fun expiryWords(daysLeft: Long): String {
    val days = daysLeft.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    return when {
        days > 0 -> pluralStringResource(R.plurals.home_card_days_left, days, days)
        days == 0 -> stringResource(R.string.home_card_today)
        else -> stringResource(R.string.home_card_expired)
    }
}

@ThemePreviews
@Composable
private fun DocumentRowPreview() {
    PreviewSurface {
        Column(Modifier.padding(16.dp)) {
            listOf(PreviewSamples.carInsurance, PreviewSamples.passport, PreviewSamples.warranty).forEachIndexed { index, document ->
                DocumentRow(
                    document = document,
                    category = PreviewSamples.insurance,
                    cover = null,
                    onClick = {},
                    today = PreviewSamples.today,
                    divider = index > 0,
                )
            }
        }
    }
}
