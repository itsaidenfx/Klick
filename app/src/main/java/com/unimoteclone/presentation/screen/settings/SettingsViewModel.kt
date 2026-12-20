package com.unimoteclone.presentation.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unimoteclone.domain.model.AppSettings
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.domain.repository.SettingsRepository
import com.unimoteclone.domain.repository.TvRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val tvRepository: TvRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val savedTvs: StateFlow<List<SavedTv>> = tvRepository.getSavedTvs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setTheme(theme: AppSettings.Theme) {
        viewModelScope.launch {
            settingsRepository.updateSetting("theme", theme.name.lowercase())
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSetting("haptic_feedback", enabled)
        }
    }

    fun setVibrationOnClick(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSetting("vibration_on_click", enabled)
        }
    }

    fun renameTv(tv: SavedTv, newName: String) {
        val name = newName.trim()
        if (name.isEmpty() || name == tv.name) return
        viewModelScope.launch {
            tvRepository.updateTv(tv.copy(name = name))
        }
    }

    fun setAutoReconnect(tv: SavedTv, enabled: Boolean) {
        if (tv.autoReconnect == enabled) return
        viewModelScope.launch {
            tvRepository.updateTv(tv.copy(autoReconnect = enabled))
        }
    }

    fun forgetTv(tv: SavedTv) {
        if (tv.id == 0L) return
        viewModelScope.launch {
            tvRepository.deleteTv(tv.id)
        }
    }
}
