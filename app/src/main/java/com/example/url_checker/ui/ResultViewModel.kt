package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import com.example.url_checker.LinkGuardApp
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.UrlCheck
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ResultUiState(
    /** True until the database has answered, so the screen does not flash "not found". */
    val loading: Boolean = true,
    val check: UrlCheck? = null,
    val settings: Settings = Settings(),
)

class ResultViewModel(
    private val repository: LinkCheckRepository,
    settingsRepository: SettingsRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    // The id comes from the navigation route, which Android saves, so it survives process death too.
    private val id: Long = savedState.toRoute<ResultRoute>().id

    val uiState: StateFlow<ResultUiState> =
        combine(repository.check(id), settingsRepository.settings) { check, settings ->
            ResultUiState(loading = false, check = check, settings = settings)
        }.onEach { state ->
            // This only runs while the screen is showing, so a new answer counts as seen once it is on screen,
            // also when it arrives while the screen is already open.
            if (state.check?.seen == false) repository.markSeen(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ResultUiState())

    fun approveCloud() {
        viewModelScope.launch { repository.approveCloud(id) }
    }

    fun declineCloud() {
        viewModelScope.launch { repository.declineCloud(id) }
    }

    fun retryPending() {
        viewModelScope.launch { repository.retryPending() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LinkGuardApp
                ResultViewModel(app.container.linkCheckRepository, app.container.settingsRepository, createSavedStateHandle())
            }
        }
    }
}
