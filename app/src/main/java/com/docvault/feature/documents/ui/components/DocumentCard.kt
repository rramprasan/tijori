package com.docvault.feature.documents.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.pressScale
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.documents.domain.expiryStatus
import java.time.LocalDate

private val ThumbnailSize = 56.dp
private val UrgencyStripWidth = 4.dp

/**
 * One document in a list: thumbnail (first attachment, else the category icon), title,
 * provider (else the category name) and expiry badge, with a heart for favorites.
 * A filled card on `surfaceContainerLow` (no outline, D57). Expired documents and ones due within
 * 7 days get a thin urgency strip on the leading edge (the badge carries the text and icon).
 *
 * @param highlight a search query: its words are highlighted in the title and subtitle, and a short
 *  excerpt is added when the match is only in the reference number or notes (Search, section 11 B).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentCard(
    document: Document,
    category: Category?,
    cover: Attachment?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    highlight: String? = null,
) {
    val terms = remember(highlight) { searchTerms(highlight) }
    val urgency = document.expiryStatus(today)?.urgency
    val stripColor = when (urgency) {
        ExpiryUrgency.EXPIRED, ExpiryUrgency.WITHIN_7_DAYS -> urgencyColors(urgency).accent
        else -> Color.Unspecified
    }
    val interaction = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction).fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .urgencyStrip(stripColor)
                .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cover != null) {
                AttachmentThumbnail(cover, Modifier.size(ThumbnailSize), shape = MaterialTheme.shapes.medium)
            } else {
                CategoryBadge(
                    iconKey = category?.iconKey ?: CategoryIcons.FALLBACK_KEY,
                    colorHex = category?.colorHex ?: "#757575",
                    size = ThumbnailSize,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                Text(
                    text = highlighted(document.title, terms),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = document.provider ?: category?.name
                val expiry = document.expiryDate
                if (subtitle != null || expiry != null) {
                    // Subtitle and badge share a line when they fit; the badge wraps below otherwise.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
                        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (subtitle != null) {
                            Text(
                                text = highlighted(subtitle, terms),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (expiry != null) ExpiryBadge(expiry, today = today)
                    }
                }
                val snippet = remember(document, terms, subtitle) {
                    matchSnippet(document, terms, shownTexts = listOfNotNull(document.title, subtitle))
                }
                if (snippet != null) {
                    Text(
                        text = highlighted(snippet, terms),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (document.isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = stringResource(R.string.document_favorite),
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Draws a [UrgencyStripWidth] bar along the leading edge (no-op for [Color.Unspecified]). */
private fun Modifier.urgencyStrip(color: Color): Modifier =
    if (color == Color.Unspecified) {
        this
    } else {
        drawBehind {
            val width = UrgencyStripWidth.toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
            drawRect(color = color, topLeft = Offset(x, 0f), size = Size(width, size.height))
        }
    }

internal object PreviewSamples {
    val today: LocalDate = LocalDate.of(2026, 12, 4)
    val insurance = Category(id = 2, name = "Insurance", iconKey = "shield", colorHex = "#1E88E5", documentCount = 3)
    val bills = Category(id = 1, name = "Bills", iconKey = "receipt", colorHex = "#F57C00", documentCount = 0)
    val carInsurance = Document(
        id = 1,
        title = "Car insurance — comprehensive policy for the family hatchback",
        categoryId = 2,
        provider = "Acme General Insurance",
        expiryDate = today.plusDays(5),
        isFavorite = true,
    )
    val passport = Document(id = 2, title = "Passport", categoryId = 2, expiryDate = today.minusDays(3))
    val warranty = Document(id = 3, title = "Fridge warranty", categoryId = 2, provider = "CoolCo", expiryDate = today.plusDays(400))
}

@ThemePreviews
@Composable
private fun DocumentCardPreview() {
    PreviewSurface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(PreviewSamples.carInsurance, PreviewSamples.passport, PreviewSamples.warranty).forEach {
                DocumentCard(
                    document = it,
                    category = PreviewSamples.insurance,
                    cover = null,
                    onClick = {},
                    today = PreviewSamples.today,
                )
            }
        }
    }
}
