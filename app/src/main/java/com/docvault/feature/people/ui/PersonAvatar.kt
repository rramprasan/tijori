package com.docvault.feature.people.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.docvault.core.designsystem.pressScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.DocVaultFilterChip
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter

/**
 * A family member's initial in a circle, tinted like category badges (their color at 16 % behind,
 * the letter in their color), so it reads in light and dark themes.
 *
 * @param ring draws a ring in the surface color around it (when it sits on a thumbnail's corner).
 * @param contentDescription "For Riya" where the circle is the only sign of the person; null =
 *  decorative (the name is written next to it).
 */
@Composable
fun PersonAvatar(
    person: Person,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    ring: Boolean = false,
    contentDescription: String? = null,
) {
    val color = CategoryColors.parse(person.colorHex)
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    // The letter keeps its size in dp: the circle doesn't grow with the font scale.
    val fontSize = with(LocalDensity.current) { (size * 0.46f).toSp() }
    Box(
        modifier = modifier
            .size(size)
            .then(if (ring) Modifier.border(2.dp, surface, CircleShape) else Modifier)
            .clip(CircleShape)
            .background(surface)
            .background(color.copy(alpha = 0.16f))
            .then(
                if (contentDescription != null) {
                    Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = person.initial,
            color = color,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** "For Riya" next to the category chip on a document's page; opens that person's documents. */
@Composable
fun PersonChip(person: Person, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(R.string.person_for_cd, person.name)
    AssistChip(
        onClick = onClick,
        label = { Text(person.name) },
        interactionSource = interaction,
        leadingIcon = { PersonAvatar(person, size = AssistChipDefaults.IconSize + 4.dp) },
        modifier = modifier
            .pressScale(interaction)
            .semantics { contentDescription = description },
    )
}

/**
 * Everyone · each family member · Shared, as filter chips that scroll sideways (Home, Documents,
 * Reminders; D102, D103). Shown only when there is at least one person.
 */
@Composable
fun PersonFilterRow(
    people: List<Person>,
    selected: PersonFilter,
    onSelect: (PersonFilter) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.screenPadding),
) {
    if (people.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.person_filter_label)
    fun pick(filter: PersonFilter) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onSelect(filter)
    }
    Row(
        modifier = modifier
            .semantics { contentDescription = label }
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DocVaultFilterChip(
            selected = selected == PersonFilter.Everyone,
            onClick = { pick(PersonFilter.Everyone) },
            label = stringResource(R.string.person_filter_everyone),
        )
        people.forEach { person ->
            DocVaultFilterChip(
                selected = selected == PersonFilter.Of(person.id),
                onClick = { pick(PersonFilter.Of(person.id)) },
                label = person.name,
                leadingIcon = { PersonAvatar(person, size = FilterChipDefaults.IconSize + 4.dp) },
            )
        }
        DocVaultFilterChip(
            selected = selected == PersonFilter.Shared,
            onClick = { pick(PersonFilter.Shared) },
            label = stringResource(R.string.person_filter_shared),
        )
    }
}

@ThemePreviews
@Composable
private fun PersonAvatarPreview() {
    val riya = Person(id = 1, name = "Riya", colorHex = "#D81B60")
    val amma = Person(id = 2, name = "Amma", colorHex = "#00897B")
    PreviewSurface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PersonAvatar(riya)
                PersonAvatar(amma, size = 24.dp)
                PersonAvatar(riya, size = 20.dp, ring = true)
            }
            PersonFilterRow(people = listOf(riya, amma), selected = PersonFilter.Of(1), onSelect = {})
        }
    }
}
