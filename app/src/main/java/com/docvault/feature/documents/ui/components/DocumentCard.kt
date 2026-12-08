package com.docvault.feature.documents.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.layout.offset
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
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.pressScale
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.sharedPart
import com.docvault.core.designsystem.urgencyColors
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

private val ThumbnailSize = 56.dp
private val UrgencyStripWidth = 4.dp
private val PersonBadgeSize = 22.dp
private val PersonBadgeOffset = DpOffset(6.dp, 6.dp)

/** `shapes.medium` (D57): the corner radius the document page grows out of (D3). */
internal val DocumentCardCorner = 16.dp

/** The "just saved" highlight (section 11, D5): soft teal that fades out over 1.2 s. */
internal const val SAVED_HIGHLIGHT_MS = 1_200
private const val SAVED_HIGHLIGHT_ALPHA = 0.16f

/**
 * One document in a list: thumbnail (first attachment, else the category icon), title,
 * provider (else the category name) and expiry badge, with a heart for favorites.
 * A filled card on `surfaceContainerLow` (no outline, D57). Expired documents and ones due within
 * 7 days get a thin urgency strip on the leading edge (the badge carries the text and icon).
 *
 * @param highlight a search query: its words are highlighted in the title and subtitle, and a short
 *  excerpt is added when the match is only in the reference number or notes (Search, section 11 B).
 * @param fileText with [highlight]: the text read from one of the document's files that matched
 *  (section 12); shown as an "In file: …" excerpt when nothing on the card itself matches.
 * @param sharedElements the card grows into the document's page (container transform, D3). Only
 *  one card per document on a screen may have it.
 * @param justSaved plays the soft "saved" highlight once (D5).
 * @param person the document's family member (section 14): a small initial circle on the
 *  thumbnail's corner and the name first in the subtitle ("Riya · Star Health").
 * @param card the card details of a document in Cards (section 13): the subtitle becomes
 *  "•• 4821 · Visa credit · Expires 08/28", and the expiry badge shows only once it is near.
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
    fileText: String? = null,
    sharedElements: Boolean = true,
    justSaved: Boolean = false,
    person: Person? = null,
    card: Card? = null,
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
        modifier = modifier
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = DocumentCardCorner, enabled = sharedElements)
            .pressScale(interaction)
            .fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .savedHighlight(justSaved)
                .urgencyStrip(stripColor)
                .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                if (cover != null) {
                    AttachmentThumbnail(
                        attachment = cover,
                        modifier = Modifier
                            .sharedPart(SharedKeys.documentThumb(document.id), enabled = sharedElements)
                            .size(ThumbnailSize),
                        shape = MaterialTheme.shapes.medium,
                    )
                } else {
                    CategoryBadge(
                        iconKey = category?.iconKey ?: CategoryIcons.FALLBACK_KEY,
                        colorHex = category?.colorHex ?: "#757575",
                        size = ThumbnailSize,
                        shape = MaterialTheme.shapes.medium,
                    )
                }
                if (person != null) {
                    PersonAvatar(
                        person = person,
                        size = PersonBadgeSize,
                        ring = true,
                        contentDescription = stringResource(R.string.person_for_cd, person.name),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(PersonBadgeOffset.x, PersonBadgeOffset.y),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                Text(
                    text = highlighted(document.title, terms),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.sharedPart(SharedKeys.documentTitle(document.id), enabled = sharedElements),
                )
                val detail = if (card != null) cardListLine(card) else document.provider ?: category?.name
                val subtitle = if (person != null) {
                    detail?.let { stringResource(R.string.person_with_text, person.name, it) } ?: person.name
                } else {
                    detail
                }
                // A card's line already says "Expires 08/28": the badge only adds the warning once near.
                val expiry = document.expiryDate?.takeIf { card == null || urgency != ExpiryUrgency.LATER }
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
                val inFileFormat = stringResource(R.string.search_found_in_file)
                val snippet = remember(document, terms, subtitle, fileText, inFileFormat) {
                    val shown = listOfNotNull(document.title, subtitle)
                    matchSnippet(document, terms, shownTexts = shown)
                        ?: fileText?.takeIf { shown.none { matchRanges(it, terms).isNotEmpty() } }
                            ?.let { excerptAround(it, terms) }
                            ?.let { inFileFormat.format(it) }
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

/**
 * A soft `primary` wash behind the card's content that fades out over [SAVED_HIGHLIGHT_MS] when
 * [active] becomes true (the card of a document that was just saved, D5). Read in the draw phase,
 * so the fade never recomposes; nothing is shown when animations are off.
 */
@Composable
internal fun Modifier.savedHighlight(active: Boolean): Modifier {
    val reduced = LocalReducedMotion.current
    val level = remember { Animatable(0f) }
    LaunchedEffect(active, reduced) {
        if (active && !reduced) {
            level.snapTo(1f)
            level.animateTo(0f, tween(SAVED_HIGHLIGHT_MS, easing = Motion.EmphasizedAccelerate))
        } else {
            level.snapTo(0f)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    return drawBehind {
        val alpha = level.value * SAVED_HIGHLIGHT_ALPHA
        if (alpha > 0f) drawRect(color.copy(alpha = alpha))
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
