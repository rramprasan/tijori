package com.docvault.feature.reminders.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.util.CalendarPeriods
import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonFilter
import com.docvault.feature.people.domain.PersonRepository
import com.docvault.feature.reminders.domain.Reminder
import com.docvault.feature.reminders.domain.ReminderPreferencesRepository
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderRepository
import com.docvault.feature.reminders.domain.UpcomingReminder
import com.docvault.feature.reminders.work.ReminderWorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** Calendar-based groups of the Reminders tab (the week follows the locale's first day). */
enum class ReminderPeriod { THIS_WEEK, THIS_MONTH, LATER }

data class ReminderSection(val period: ReminderPeriod, val items: List<UpcomingReminder>)

data class RemindersUiState(
    val isLoading: Boolean = true,
    val sections: List<ReminderSection> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    /** Null while loading (see [ReminderPreferencesRepository.notificationPermissionAsked]). */
    val permissionAsked: Boolean? = null,
    val isCheckRunning: Boolean = false,
    /** Family members (section 14); the person chips show only when there is at least one. */
    val people: List<Person> = emptyList(),
    val personFilter: PersonFilter = PersonFilter.Everyone,
) {
    val peopleById: Map<Long, Person> = people.associateBy { it.id }

    val hasEnabledReminders: Boolean get() = sections.any { section -> section.items.any { it.reminder.isEnabled } }
}

sealed interface RemindersEvent {
    data class Deleted(val reminder: Reminder) : RemindersEvent

    /** Debug check finished; [posted] is null if it failed. */
    data class CheckFinished(val posted: Int?) : RemindersEvent
}

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val reminderRepository: ReminderRepository,
    private val preferences: ReminderPreferencesRepository,
    private val workScheduler: ReminderWorkScheduler,
    personRepository: PersonRepository,
) : ViewModel() {

    private val isCheckRunning = MutableStateFlow(false)

    /** Whose reminders the tab shows (D102: this screen only, not saved). */
    private val personFilter = MutableStateFlow<PersonFilter>(PersonFilter.Everyone)

    private val people: Flow<Pair<List<Person>, PersonFilter>> =
        combine(personRepository.observeAll(), personFilter) { people, filter -> people to filter.validIn(people) }

    val uiState: StateFlow<RemindersUiState> = combine(
        reminderRepository.observeUpcoming(),
        preferences.notificationPermissionAsked,
        isCheckRunning,
        people,
    ) { upcoming, asked, checking, (people, filter) ->
        val today = LocalDate.now()
        RemindersUiState(
            isLoading = false,
            sections = groupByPeriod(upcoming.filter { filter.matches(it.personId) }, today),
            today = today,
            permissionAsked = asked,
            isCheckRunning = checking,
            people = people,
            personFilter = filter,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())

    private val _events = Channel<RemindersEvent>(Channel.BUFFERED)
    val events: Flow<RemindersEvent> = _events.receiveAsFlow()

    fun setPersonFilter(filter: PersonFilter) {
        personFilter.value = filter
    }

    fun setEnabled(reminder: Reminder, enabled: Boolean) {
        viewModelScope.launch { reminderRepository.setEnabled(reminder.id, enabled) }
    }

    fun delete(reminder: Reminder) {
        viewModelScope.launch {
            reminderRepository.delete(reminder)
            _events.send(RemindersEvent.Deleted(reminder))
        }
    }

    fun undoDelete(reminder: Reminder) {
        viewModelScope.launch { reminderRepository.restore(reminder) }
    }

    fun onNotificationPermissionAsked() {
        viewModelScope.launch { preferences.setNotificationPermissionAsked() }
    }

    /** Debug builds only: run the daily check now instead of waiting for it. */
    fun runCheckNow() {
        if (isCheckRunning.value) return
        isCheckRunning.value = true
        viewModelScope.launch {
            try {
                _events.send(RemindersEvent.CheckFinished(workScheduler.runNow()))
            } finally {
                isCheckRunning.value = false
            }
        }
    }

    companion object {
        /**
         * Groups by calendar: this week (anything due already counts here), the rest of this
         * month, later. Past one-time reminders that are switched off are left out: they would
         * never fire and only clutter the list (they still show on the document's page).
         */
        internal fun groupByPeriod(
            items: List<UpcomingReminder>,
            today: LocalDate,
            locale: Locale = Locale.getDefault(),
        ): List<ReminderSection> {
            val weekEnd = CalendarPeriods.endOfWeek(today, locale)
            val monthEnd = CalendarPeriods.endOfMonth(today)
            return items
                .filterNot { item ->
                    val r = item.reminder
                    !r.isEnabled && r.repeat == ReminderRepeat.NONE && r.triggerDate < today
                }
                .groupBy { item ->
                    val date = item.reminder.triggerDate
                    when {
                        date <= weekEnd -> ReminderPeriod.THIS_WEEK
                        date <= monthEnd -> ReminderPeriod.THIS_MONTH
                        else -> ReminderPeriod.LATER
                    }
                }
                .map { (period, list) -> ReminderSection(period, list) }
                .sortedBy { it.period.ordinal }
        }
    }
}
