package com.docvault.feature.people.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.component.DocVaultBottomSheet
import com.docvault.core.designsystem.component.IconCircle
import com.docvault.core.designsystem.component.SheetPadding
import com.docvault.core.designsystem.component.painterOf
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.people.domain.Person

/** A family member being added ([id] == 0) or edited in [PersonEditorSheet]. */
data class PersonDraft(
    val id: Long = 0,
    val name: String = "",
    val colorHex: String = CategoryColors.palette.first(),
    val error: PersonDraftError? = null,
    /** Offer "Me" as the name (nobody has been added yet, D104). */
    val suggestMe: Boolean = false,
) {
    val isNew: Boolean get() = id == 0L

    companion object {
        /** A new draft with the first color nobody uses yet. */
        fun new(people: List<Person>): PersonDraft {
            val used = people.map { it.colorHex.uppercase() }.toSet()
            val color = CategoryColors.palette.firstOrNull { it.uppercase() !in used }
                ?: CategoryColors.palette[people.size % CategoryColors.palette.size]
            return PersonDraft(colorHex = color, suggestMe = people.isEmpty())
        }

        fun of(person: Person) = PersonDraft(id = person.id, name = person.name, colorHex = person.colorHex)
    }
}

enum class PersonDraftError { NAME_BLANK, NAME_TAKEN }

/** Name and color of a family member, in a bottom sheet (Settings → Family members, the "For" sheet). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonEditorSheet(
    draft: PersonDraft,
    onChange: ((PersonDraft) -> PersonDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(if (draft.isNew) R.string.people_add else R.string.people_edit_title),
    ) {
        val sheet = this
        Column(
            modifier = Modifier.padding(horizontal = SheetPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.space12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(
                    person = Person(name = draft.name.ifBlank { "?" }, colorHex = draft.colorHex),
                    size = 48.dp,
                )
                Spacer(Modifier.width(Dimens.space16))
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { value -> onChange { it.copy(name = value) } },
                    label = { Text(stringResource(R.string.people_name)) },
                    singleLine = true,
                    isError = draft.error != null,
                    supportingText = draft.error?.let { error ->
                        {
                            Text(
                                stringResource(
                                    when (error) {
                                        PersonDraftError.NAME_BLANK -> R.string.people_error_blank
                                        PersonDraftError.NAME_TAKEN -> R.string.people_error_taken
                                    },
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            if (draft.suggestMe && draft.name.isBlank()) {
                val me = stringResource(R.string.people_name_suggestion_me)
                AssistChip(onClick = { onChange { it.copy(name = me) } }, label = { Text(me) })
            }
            Text(stringResource(R.string.people_color), style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.selectableGroup()) {
                CategoryColors.palette.forEachIndexed { index, hex ->
                    val selected = hex.equals(draft.colorHex, ignoreCase = true)
                    val label = stringResource(R.string.categories_color_option, index + 1, CategoryColors.palette.size)
                    // 48 dp touch target around the 32 dp swatch.
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = label }
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onChange { it.copy(colorHex = hex) } }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(CategoryColors.parse(hex)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.space8),
                horizontalArrangement = Arrangement.spacedBy(Dimens.space8, Alignment.End),
            ) {
                TextButton(onClick = { sheet.closeThen() }) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = onSave) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}

/**
 * "Whose document is it?": Everyone (no one set), each family member, then "Add family member".
 * Picking slides the sheet away, then calls [onSelect] (null = Everyone).
 */
@Composable
fun PersonPickerSheet(
    people: List<Person>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onAddPerson: () -> Unit,
    onDismiss: () -> Unit,
) {
    DocVaultBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.person_picker_title)) {
        val sheet = this
        Column(Modifier.selectableGroup()) {
            PickerRow(
                text = stringResource(R.string.person_filter_everyone),
                supportingText = stringResource(R.string.person_picker_everyone_hint),
                selected = selectedId == null,
                leading = { IconCircle(painterResource(R.drawable.ic_group)) },
                onClick = { sheet.closeThen { if (selectedId != null) onSelect(null) } },
            )
            people.forEach { person ->
                PickerRow(
                    text = person.name,
                    selected = person.id == selectedId,
                    leading = { PersonAvatar(person) },
                    onClick = { sheet.closeThen { if (person.id != selectedId) onSelect(person.id) } },
                )
            }
        }
        PickerRow(
            text = stringResource(R.string.people_add),
            selected = null,
            leading = { IconCircle(painterOf(Icons.Filled.Add)) },
            onClick = { sheet.closeThen(onAddPerson) },
        )
    }
}

/** A large sheet row with a composable leading element; [selected] null = an action row. */
@Composable
private fun PickerRow(
    text: String,
    selected: Boolean?,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    supportingText: String? = null,
) {
    val interaction = if (selected != null) {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(interaction)
            .padding(horizontal = SheetPadding, vertical = Dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(Dimens.space16))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected == true) {
            Spacer(Modifier.width(Dimens.space8))
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        }
    }
}
