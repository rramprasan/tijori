package com.docvault.feature.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docvault.core.datastore.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Whether Money is turned on (section 17, D138): the app shell shows the Money tab only then. */
@HiltViewModel
class MoneyAvailabilityViewModel @Inject constructor(settingsRepository: SettingsRepository) : ViewModel() {

    val enabled: StateFlow<Boolean> = settingsRepository.settings
        .map { it.moneyEnabled }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
}
