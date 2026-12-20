package com.unimoteclone.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.domain.model.AppSettings
import com.unimoteclone.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * App-wide settings used by the shell: theme, touch feedback and whether the
 * first-run onboarding has been seen. Null until the first read finishes.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = settingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Records that onboarding is done so it never replays on later launches. */
    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.updateSetting("onboarding_complete", true)
        }
    }
}
