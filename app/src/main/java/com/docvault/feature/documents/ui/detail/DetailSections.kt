package com.docvault.feature.documents.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.pressScale
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.DateFormatting
import com.docvault.core.util.Money
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.domain.Document
import com.docvault.feature.documents.ui.CategoryFieldLabels
import com.docvault.feature.documents.ui.components.AttachmentThumbnail
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderType
import com.docvault.feature.reminders.ui.ReminderIconTile
import com.docvault.feature.reminders.ui.ReminderRow
import com.docvault.feature.reminders.ui.automaticRemindersSummary
import java.time.LocalDate

private val PreviewWidth = 120.dp
private val PreviewHeight = 160.dp

/** Font scale from which the key facts use one column instead of two (same threshold as D54). */
private const val ONE_COLUMN_FONT_SCALE = 1.3f

/** Section title on the detail screen ("Files", "Details", "Reminders"). */
@Composable
internal fun DetailSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * Horizontal strip of large previews (120×160 dp) with a page-count badge on PDFs, and an
 * "Add files" tile at the end. Edge to edge: the strip's own padding lines it up with the screen.
 */
@Composable
internal fun AttachmentStrip(
    attachments: List<Attachment>,
    onOpen: (Attachment) -> Unit,
    onAddFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
    ) {
        items(attachments, key = { it.id }) { attachment ->
            AttachmentPreview(attachment, onClick = { onOpen(attachment) })
        }
        item(key = "add_files") { AddFilesTile(onClick = onAddFiles) }
    }
}

@Composable
private fun AttachmentPreview(attachment: Attachment, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .pressScale(interaction)
            .width(PreviewWidth)
            .clip(MaterialTheme.shapes.medium)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Box {
            // The name is shown (and read) below, so the image itself is not announced again.
            AttachmentThumbnail(
                attachment = attachment,
                modifier = Modifier.size(width = PreviewWidth, height = PreviewHeight),
                shape = MaterialTheme.shapes.medium,
                contentDescription = null,
            )
            attachment.pageCount?.let { pages ->
                Text(
                    text = pluralStringResource(R.plurals.attachment_pages, pages, pages),
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            text = attachment.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddFilesTile(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction)
            .size(width = PreviewWidth, height = PreviewHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(Dimens.space8),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.edit_add_files),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One label / value pair of the key facts card. */
private data class Fact(
    val label: String,
    val value: String,
    val numeric: Boolean = false,
    val fullWidth: Boolean = false,
    val copyable: Boolean = false,
)

/**
 * The document's set fields in a 2-column grid (1 column with large text): expiry, amount,
 * reference number, provider, issue date, then notes across the full width. Labels follow the
 * category (Bills say "Due date"). Long-pressing the reference number copies it ([onCopy]).
 */
@Composable
internal fun KeyFactsCard(
    document: Document,
    onCopy: (label: String, value: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = CategoryFieldLabels.forCategory(document.categoryId)
    val facts = buildList {
        document.expiryDate?.let { add(Fact(stringResource(labels.expiryDate), DateFormatting.format(it), numeric = true)) }
        document.amount?.let { add(Fact(stringResource(labels.amount), Money.format(it, document.currency), numeric = true)) }
        document.referenceNumber?.let { add(Fact(stringResource(labels.reference), it, numeric = true, copyable = true)) }
        document.provider?.let { add(Fact(stringResource(labels.provider), it)) }
        document.issueDate?.let { add(Fact(stringResource(labels.issueDate), DateFormatting.format(it), numeric = true)) }
        document.notes?.let { add(Fact(stringResource(R.string.field_notes), it, fullWidth = true)) }
    }
    val columns = if (LocalDensity.current.fontScale >= ONE_COLUMN_FONT_SCALE) 1 else 2

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.space16),
        ) {
            if (facts.isEmpty()) {
                Text(
                    text = stringResource(R.string.detail_no_details),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            facts.filterNot { it.fullWidth }.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16)) {
                    row.forEach { fact -> FactCell(fact, onCopy, Modifier.weight(1f)) }
                    // Keeps a lone last cell in its column.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            facts.filter { it.fullWidth }.forEach { fact -> FactCell(fact, onCopy, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun FactCell(fact: Fact, onCopy: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val copyLabel = stringResource(R.string.detail_copy)
    val copy = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onCopy(fact.label, fact.value)
    }
    val interaction = if (fact.copyable) {
        Modifier
            .pointerInput(fact.value) { detectTapGestures(onLongPress = { copy() }) }
            .semantics(mergeDescendants = true) {
                onLongClick(label = copyLabel) {
                    copy()
                    true
                }
            }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    Column(modifier.then(interaction), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = fact.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = fact.value,
            style = MaterialTheme.typography.bodyLarge.let { if (fact.numeric) it.tabularNumbers() else it },
        )
    }
}

/**
 * Collapsed form of a document's automatic reminders: one row "Automatic reminders" with
 * "30, 7, 1 days before · on the day · the day after" and the next date; tapping it shows each
 * reminder (with its switch and delete) below.
 */
@Composable
internal fun AutomaticRemindersSummary(
    reminders: List<Reminder>,
    today: LocalDate,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val next = reminders.filter { it.isEnabled && !it.isFinished() && it.triggerDate >= today }.minOfOrNull { it.triggerDate }
    val offCount = reminders.count { !it.isEnabled }
    val status = buildList {
        when {
            offCount == reminders.size -> add(stringResource(R.string.reminder_status_off))
            else -> {
                // Past trigger dates that haven't notified yet go out at the next daily check.
                if (reminders.any { it.isDue(today) }) add(stringResource(R.string.reminder_due_now))
                next?.let { add(stringResource(R.string.reminder_summary_next, DateFormatting.format(it))) }
                if (offCount > 0) add(stringResource(R.string.reminder_summary_some_off, offCount))
                if (isEmpty()) add(stringResource(R.string.reminder_status_sent))
            }
        }
    }.joinToString(" · ")
    val stateText = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    ListItem(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(
                    if (expanded) R.string.reminder_automatic_collapse else R.string.reminder_automatic_expand,
                ),
                onClick = onToggleExpanded,
            )
            .semantics { stateDescription = stateText },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { ReminderIconTile(Icons.Filled.Notifications) },
        headlineContent = { Text(stringResource(R.string.reminder_automatic)) },
        supportingContent = {
            Column {
                Text(automaticRemindersSummary(reminders.mapNotNull { it.offsetDays }))
                if (status.isNotEmpty()) {
                    Text(status, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
                }
            }
        },
        trailingContent = {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        },
    )
}

/**
 * Reminder rows of the detail screen: two or more automatic reminders collapse into
 * [AutomaticRemindersSummary] (D61); custom reminders are always listed under it.
 */
@Composable
internal fun DetailReminderRows(
    reminders: List<Reminder>,
    today: LocalDate,
    automaticExpanded: Boolean,
    onToggleAutomaticExpanded: () -> Unit,
    onEdit: (Reminder) -> Unit,
    onToggle: (Reminder, Boolean) -> Unit,
    onDelete: (Reminder) -> Unit,
) {
    val automatic = reminders.filter { it.type == ReminderType.EXPIRY }
    val custom = reminders.filter { it.type == ReminderType.CUSTOM }
    val collapsible = automatic.size >= 2
    if (collapsible) {
        AutomaticRemindersSummary(
            reminders = automatic,
            today = today,
            expanded = automaticExpanded,
            onToggleExpanded = onToggleAutomaticExpanded,
        )
    }
    if (!collapsible || automaticExpanded) {
        automatic.forEach { reminder ->
            ReminderRow(
                reminder = reminder,
                today = today,
                onToggle = { onToggle(reminder, it) },
                onDelete = { onDelete(reminder) },
            )
        }
    }
    custom.forEach { reminder ->
        ReminderRow(
            reminder = reminder,
            today = today,
            onToggle = { onToggle(reminder, it) },
            onDelete = { onDelete(reminder) },
            onClick = { onEdit(reminder) },
        )
    }
}

@ThemePreviews
@Composable
private fun KeyFactsCardPreview() {
    val today = LocalDate.of(2026, 12, 4)
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.sectionGap)) {
            KeyFactsCard(
                document = Document(
                    id = 1,
                    title = "Car insurance",
                    categoryId = 2,
                    provider = "Acme General Insurance",
                    referenceNumber = "POL-2026-004512",
                    issueDate = today.minusYears(1),
                    expiryDate = today.plusDays(5),
                    amount = 1_249_900,
                    currency = "INR",
                    notes = "Covers the family hatchback. Roadside assistance included.",
                ),
                onCopy = { _, _ -> },
            )
            KeyFactsCard(document = Document(id = 2, title = "Passport", categoryId = 4), onCopy = { _, _ -> })
        }
    }
}

@ThemePreviews
@Composable
private fun DetailRemindersPreview() {
    val today = LocalDate.of(2026, 12, 4)
    val expiry = today.plusDays(20)
    val automatic = listOf(30, 7, 1, 0, -1).mapIndexed { index, offset ->
        Reminder(
            id = index + 1L,
            documentId = 1,
            type = ReminderType.EXPIRY,
            offsetDays = offset,
            triggerDate = expiry.minusDays(offset.toLong()),
            isEnabled = offset != 1,
        )
    }
    val custom = Reminder(id = 10, documentId = 1, type = ReminderType.CUSTOM, triggerDate = today.plusDays(2), message = "Call the agent")
    PreviewSurface {
        Column {
            DetailReminderRows(
                reminders = automatic + custom,
                today = today,
                automaticExpanded = false,
                onToggleAutomaticExpanded = {},
                onEdit = {},
                onToggle = { _, _ -> },
                onDelete = {},
            )
        }
    }
}

