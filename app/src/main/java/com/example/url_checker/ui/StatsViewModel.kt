package com.example.url_checker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.url_checker.LinkGuardApp
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Stats
import com.example.url_checker.data.computeStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class StatsViewModel(repository: LinkCheckRepository) : ViewModel() {

    /** Recomputed every time the history changes. Null until Room answers, so "no checks yet" never flashes. */
    val stats: StateFlow<Stats?> =
        repository.history.map(::computeStats).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                StatsViewModel((this[APPLICATION_KEY] as LinkGuardApp).container.linkCheckRepository)
            }
        }
    }
}
