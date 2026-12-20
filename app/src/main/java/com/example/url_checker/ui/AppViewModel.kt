package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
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
class AppViewModel(
    private val repository: SettingsRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    /** Null until DataStore has answered, so the app never shows the consent screen by mistake. */
    val settings: StateFlow<Settings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Text shared from another app that is not checked yet. It waits here until consent is answered.
     * Kept in SavedStateHandle, so it survives rotation and the app being killed on the consent screen.
     */
    val pendingShare: StateFlow<String?> = savedState.getStateFlow(SHARE_KEY, null)

    fun onShared(text: String?) {
        if (text != null) savedState[SHARE_KEY] = text
    }

    fun onShareHandled() {
        savedState[SHARE_KEY] = null
    }

    fun completeConsent(allowCloud: Boolean) {
        viewModelScope.launch { repository.completeConsent(allowCloud) }
    }

    fun setCloudConsent(enabled: Boolean) {
        viewModelScope.launch { repository.setCloudConsent(enabled) }
    }

    fun setAskBeforeCloud(enabled: Boolean) {
        viewModelScope.launch { repository.setAskBeforeCloud(enabled) }
    }

    fun onNotificationsAsked() {
        viewModelScope.launch { repository.setNotificationsAsked() }
    }

    companion object {
        private const val SHARE_KEY = "pending_share"

        val Factory = viewModelFactory {
            initializer {
                AppViewModel((this[APPLICATION_KEY] as LinkGuardApp).container.settingsRepository, createSavedStateHandle())
            }
        }
    }
}
