package com.example.url_checker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.url_checker.LinkGuardApp
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The settings for the whole app: used to pick the first screen, by the consent screen and by Settings.
 * One ViewModel at activity level, so every screen sees the same values and nothing loads twice.
 */
class AppViewModel(private val repository: SettingsRepository) : ViewModel() {

    /** Null until DataStore has answered, so the app never shows the consent screen by mistake. */
    val settings: StateFlow<Settings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun completeConsent(allowCloud: Boolean) {
        viewModelScope.launch { repository.completeConsent(allowCloud) }
    }

    fun setCloudConsent(enabled: Boolean) {
        viewModelScope.launch { repository.setCloudConsent(enabled) }
    }

    fun setAskBeforeCloud(enabled: Boolean) {
        viewModelScope.launch { repository.setAskBeforeCloud(enabled) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                AppViewModel((this[APPLICATION_KEY] as LinkGuardApp).container.settingsRepository)
            }
        }
    }
}
