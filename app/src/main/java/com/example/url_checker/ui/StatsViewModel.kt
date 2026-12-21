package com.example.url_checker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Stats
import com.example.url_checker.data.computeStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(repository: LinkCheckRepository) : ViewModel() {

    /** Recomputed every time the history changes. Null until Room answers, so "no checks yet" never flashes. */
    val stats: StateFlow<Stats?> =
        repository.history.map(::computeStats).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
