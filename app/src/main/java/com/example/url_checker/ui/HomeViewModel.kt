package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.url_checker.LinkGuardApp
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.UrlCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the home screen shows. */
data class HomeUiState(
    val draft: String = "",
    val noUrlFound: Boolean = false,
    val isChecking: Boolean = false,
    val history: List<UrlCheck> = emptyList(),
    /** Set after a check is saved, so the screen opens its result once, then clears it. */
    val openCheckId: Long? = null,
)

class HomeViewModel(
    private val repository: LinkCheckRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    // The draft lives in SavedStateHandle, so a half typed link survives rotation and the app being killed.
    private val draft = savedState.getStateFlow(DRAFT_KEY, "")
    private val noUrlFound = MutableStateFlow(false)
    private val isChecking = MutableStateFlow(false)
    private val openCheckId = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<HomeUiState> =
        combine(draft, noUrlFound, isChecking, repository.history, openCheckId) { draft, noUrl, checking, history, open ->
            HomeUiState(draft, noUrl, checking, history, open)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(draft = draft.value))

    fun onDraftChange(text: String) {
        savedState[DRAFT_KEY] = text
        noUrlFound.value = false
    }

    fun check() {
        if (isChecking.value) return
        isChecking.value = true
        viewModelScope.launch {
            val ids = repository.submit(draft.value, CheckSource.MANUAL)
            if (ids.isEmpty()) {
                noUrlFound.value = true
            } else {
                savedState[DRAFT_KEY] = ""
                openCheckId.value = ids.first()
            }
            isChecking.value = false
        }
    }

    fun onCheckOpened() {
        openCheckId.value = null
    }

    fun retryPending() {
        viewModelScope.launch { repository.retryPending() }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    companion object {
        private const val DRAFT_KEY = "draft"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LinkGuardApp
                HomeViewModel(app.container.linkCheckRepository, createSavedStateHandle())
            }
        }
    }
}
