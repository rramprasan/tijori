package com.docvault.feature.home.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.ui.CategoryBadge
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.ui.components.PreviewSamples
import com.docvault.feature.documents.ui.components.savedHighlight
import com.docvault.feature.people.domain.Person
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/*
 * Home's Favourites and Recent sections (section 16, Ledger, "shortcut tiles + timeline"). They sit
 * where they always did, after the categories index, but each has its own shape so they never read
 * as another "Expiring soon": favourites are filled shortcut tiles (what you grab), recent is a thin
 * timeline of what you added or edited (history, not deadlines).
 */

/** A favourite tile shows "•••• 4821" only when the number is long enough that hiding the rest hides something. */
private const val MIN_MASKED_LENGTH = 6
private const val ENDING_LENGTH = 4

/** A document edited within this long of being created still counts as "Added". */
private val ADDED_WINDOW: Duration = Duration.ofMinutes(1)

/** Within this many days the timeline names the weekday ("Saturday"), after that the date. */
private const val WEEKDAY_DAYS = 7L

private val TileBadgeSize = 34.dp
private val TileMinHeight = 64.dp
private val TileGap = 10.dp
private val TimelineGutter = 18.dp
private val TimelineDotRadius = 5.dp
private val TimelineDotStroke = 2.5.dp
private val TimelineLineWidth = 2.dp
private val TimelineRowMinHeight = 56.dp

/**
 * The last characters of a favourite's number, for "•••• 4821": a card's last four, else the end of
 * the document's reference number. Null when there is none, or it is too short to be worth masking.
 */
internal fun favoriteEnding(document: Document, card: Card?): String? {
    if (card != null) return card.last4.takeIf { it.isNotBlank() }
    val reference = document.referenceNumber?.filter(Char::isLetterOrDigit) ?: return null
    return if (reference.length >= MIN_MASKED_LENGTH) reference.takeLast(ENDING_LENGTH).uppercase(Locale.getDefault()) else null
}

/** True while the document hasn't been changed since it was added (allowing for a quick fix right after). */
internal fun isJustAdded(document: Document): Boolean =
    document.createdAt != Instant.EPOCH && Duration.between(document.createdAt, document.updatedAt) < ADDED_WINDOW

/**
 * Favourites as shortcut tiles: [columns] per row, each a filled tile with the category badge, the
 * title (up to two lines) and the masked number, else the provider or category. Filled tiles set
 * the section apart from the dotted categories index right above it.
 */
@Composable
internal fun FavoriteTiles(
    documents: List<Document>,
    categoriesById: Map<Long, Category>,
    cards: Map<Long, Card>,
    columns: Int,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    sharedElements: Boolean = false,
    highlightedDocumentId: Long? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TileGap)) {
        documents.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                row.forEach { document ->
                    key(document.id) {
                        FavoriteTile(
                            document = document,
                            category = categoriesById[document.categoryId],
                            card = cards[document.id],
                            onClick = { onOpen(document.id) },
                            sharedElements = sharedElements,
                            justSaved = document.id == highlightedDocumentId,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FavoriteTile(
    document: Document,
    category: Category?,
    card: Card?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sharedElements: Boolean = false,
    justSaved: Boolean = false,
) {
    val ending = favoriteEnding(document, card)
    val tileShape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            // Grows into the document's page (D3) when it is the tile that was tapped.
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = 16.dp, enabled = sharedElements)
            .clip(tileShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .savedHighlight(justSaved)
            .heightIn(min = TileMinHeight)
            .padding(horizontal = Dimens.space12, vertical = TileGap),
        horizontalArrangement = Arrangement.spacedBy(TileGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(
            iconKey = category?.iconKey ?: CategoryIcons.FALLBACK_KEY,
            colorHex = category?.colorHex ?: "#757575",
            size = TileBadgeSize,
            circle = false,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (ending != null) {
                val spoken = stringResource(R.string.home_favorite_ending_spoken, ending)
                Text(
                    text = stringResource(R.string.home_favorite_ending, ending),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            } else {
                val detail = document.provider ?: category?.name
                if (detail != null) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Recent documents as a thin timeline: a line down the left with a ring per document in its
 * category's color, the title over the category (and person), and on the right an "Added" or
 * "Edited" label over when it happened ("2:14 PM", "Yesterday", "Saturday", then the date).
 */
@Composable
internal fun RecentTimeline(
    documents: List<Document>,
    categoriesById: Map<Long, Category>,
    peopleById: Map<Long, Person>,
    today: LocalDate,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    sharedElements: Boolean = false,
    highlightedDocumentId: Long? = null,
) {
    Column(modifier) {
        documents.forEachIndexed { index, document ->
            key(document.id) {
                RecentEntry(
                    document = document,
                    category = categoriesById[document.categoryId],
                    person = document.personId?.let(peopleById::get),
                    today = today,
                    first = index == 0,
                    last = index == documents.lastIndex,
                    onClick = { onOpen(document.id) },
                    sharedElements = sharedElements,
                    justSaved = document.id == highlightedDocumentId,
                )
            }
        }
    }
}

@Composable
private fun RecentEntry(
    document: Document,
    category: Category?,
    person: Person?,
    today: LocalDate,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    sharedElements: Boolean,
    justSaved: Boolean,
) {
    val dotColor = category?.let { CategoryColors.parse(it.colorHex) } ?: MaterialTheme.colorScheme.outline
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val holeColor = MaterialTheme.colorScheme.surface
    val subtitle = when {
        person != null && category != null -> stringResource(R.string.person_with_text, person.name, category.name)
        person != null -> person.name
        else -> category?.name
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .sharedContainer(SharedKeys.documentCard(document.id), cornerRadius = 0.dp, enabled = sharedElements)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .savedHighlight(justSaved)
            .heightIn(min = TimelineRowMinHeight),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The line joins the rings; it stops at the first and last one. Decorative.
        Canvas(Modifier.width(TimelineGutter).fillMaxHeight()) {
            val x = TimelineDotRadius.toPx() + TimelineLineWidth.toPx() / 2
            val y = size.height / 2
            val line = TimelineLineWidth.toPx()
            if (!first) drawLine(lineColor, Offset(x, 0f), Offset(x, y), strokeWidth = line)
            if (!last) drawLine(lineColor, Offset(x, y), Offset(x, size.height), strokeWidth = line)
            drawCircle(holeColor, radius = TimelineDotRadius.toPx(), center = Offset(x, y))
            val stroke = TimelineDotStroke.toPx()
            drawCircle(dotColor, radius = TimelineDotRadius.toPx() - stroke / 2, center = Offset(x, y), style = Stroke(stroke))
        }
        Column(Modifier.weight(1f).padding(vertical = Dimens.space8)) {
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ActivityLabel(added = isJustAdded(document))
            Text(
                text = activityTime(document.updatedAt, today),
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** "ADDED" on soft blue or "EDITED" on a quiet grey: a small tag, never the only cue (the word says it). */
@Composable
private fun ActivityLabel(added: Boolean) {
    val brand = LocalBrandColors.current
    val background = if (added) brand.signatureSoft else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (added) brand.signature else MaterialTheme.colorScheme.onSurfaceVariant
    val text = stringResource(if (added) R.string.home_recent_added else R.string.home_recent_edited)
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
        color = content,
        maxLines = 1,
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .semantics { contentDescription = text },
    )
}

/** When something happened, as short as it can be: the time today, "Yesterday", the weekday this week, else the date. */
@Composable
private fun activityTime(instant: Instant, today: LocalDate): String {
    val context = LocalContext.current
    val date = instant.atZone(ZoneId.systemDefault()).toLocalDate()
    return when {
        date == today -> DateUtils.formatDateTime(context, instant.toEpochMilli(), DateUtils.FORMAT_SHOW_TIME)
        date == today.minusDays(1) -> stringResource(R.string.home_card_yesterday)
        date.isAfter(today.minusDays(WEEKDAY_DAYS)) -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        else -> DateFormatting.format(date)
    }
}

// ---- Previews ----

@ThemePreviews
@Composable
private fun FavoriteTilesPreview() {
    val insurance = PreviewSamples.insurance
    val now = Instant.now()
    val documents = listOf(
        Document(id = 1, title = "Aadhaar card", categoryId = insurance.id, referenceNumber = "1234 5678 4821", createdAt = now, updatedAt = now),
        Document(id = 2, title = "PAN card", categoryId = insurance.id, referenceNumber = "ABCDE1234F", createdAt = now, updatedAt = now),
        Document(id = 3, title = "Family health insurance policy", categoryId = insurance.id, provider = "CarePlus"),
    )
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            FavoriteTiles(documents, mapOf(insurance.id to insurance), emptyMap(), columns = 2, onOpen = {})
            RecentTimeline(
                documents = documents.map { it.copy(updatedAt = now.plusSeconds(if (it.id == 2L) 3600 else 0)) },
                categoriesById = mapOf(insurance.id to insurance),
                peopleById = emptyMap(),
                today = LocalDate.now(),
                onOpen = {},
            )
        }
    }
}
