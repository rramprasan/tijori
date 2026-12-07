package com.docvault.feature.people.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonNameTakenException
import com.docvault.feature.people.domain.PersonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleUiState(
    val isLoading: Boolean = true,
    val people: List<Person> = emptyList(),
    val draft: PersonDraft? = null,
    val pendingDelete: Person? = null,
)

/** Settings → Family members (section 14): add, rename, recolor, reorder, delete. */
@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val personRepository: PersonRepository,
) : ViewModel() {

    private val draft = MutableStateFlow<PersonDraft?>(null)
    private val pendingDelete = MutableStateFlow<Person?>(null)

    val uiState: StateFlow<PeopleUiState> = combine(
        personRepository.observeAll(),
        draft,
        pendingDelete,
    ) { people, draft, pendingDelete ->
        PeopleUiState(isLoading = false, people = people, draft = draft, pendingDelete = pendingDelete)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeopleUiState())

    fun startAdd() {
        draft.value = PersonDraft.new(uiState.value.people)
    }

    fun startEdit(person: Person) {
        draft.value = PersonDraft.of(person)
    }

    fun updateDraft(transform: (PersonDraft) -> PersonDraft) {
        draft.update { current -> current?.let(transform)?.copy(error = null) }
    }

    fun dismissDraft() {
        draft.value = null
    }

    fun saveDraft() {
        val current = draft.value ?: return
        if (current.name.isBlank()) {
            draft.value = current.copy(error = PersonDraftError.NAME_BLANK)
            return
        }
        viewModelScope.launch {
            try {
                if (current.isNew) {
                    personRepository.add(current.name, current.colorHex)
                } else {
                    val stored = uiState.value.people.firstOrNull { it.id == current.id } ?: return@launch
                    personRepository.update(stored.copy(name = current.name, colorHex = current.colorHex))
                }
                draft.value = null
            } catch (_: PersonNameTakenException) {
                draft.value = current.copy(error = PersonDraftError.NAME_TAKEN)
            }
        }
    }

    /** Moves [person] one place up (-1) or down (+1) and saves the new order. */
    fun move(person: Person, offset: Int) {
        val ids = uiState.value.people.map { it.id }.toMutableList()
        val from = ids.indexOf(person.id)
        val to = from + offset
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { personRepository.reorder(ids) }
    }

    fun requestDelete(person: Person) {
        pendingDelete.value = person
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    /** Their documents stay, with no one set (D105). */
    fun confirmDelete() {
        val person = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { personRepository.delete(person.id) }
    }
}
