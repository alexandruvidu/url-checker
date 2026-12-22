package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The settings for the whole app: used to pick the first screen, by the consent screen and by Settings.
 * One ViewModel at activity level, so every screen sees the same values and nothing loads twice.
 * It also checks links shared from other apps.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val linkCheckRepository: LinkCheckRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    /** Null until DataStore has answered, so the app never shows the consent screen by mistake. */
    val settings: StateFlow<Settings?> =
        repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Text shared from another app that is not checked yet. It waits here until consent is answered.
     * Kept in SavedStateHandle, so it survives rotation and the app being killed on the consent screen.
     */
    private val pendingShare: StateFlow<String?> = savedState.getStateFlow(SHARE_KEY, null)

    private val _openCheckId = MutableStateFlow<Long?>(null)

    /** Set when a shared link has been checked, so the activity opens its result once, then clears it. */
    val openCheckId: StateFlow<Long?> = _openCheckId.asStateFlow()

    init {
        // The check runs here and not in the activity: viewModelScope lives through a rotation, so a
        // rotation can no longer cancel it after Room saved the link and make the activity save it again.
        viewModelScope.launch {
            combine(settings.filterNotNull(), pendingShare) { s, text -> text.takeIf { s.consentAsked } }
                .filterNotNull()
                .collect { text ->
                    val ids = linkCheckRepository.submit(text, CheckSource.SHARE_SHEET)
                    // Cleared only after the save: if the app is killed in between, the link is checked
                    // again after the restart, which is better than losing it.
                    savedState[SHARE_KEY] = null
                    _openCheckId.value = ids.firstOrNull()
                }
        }
    }

    fun onShared(text: String?) {
        if (text != null) savedState[SHARE_KEY] = text
    }

    fun onCheckOpened() {
        _openCheckId.value = null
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
    }
}
