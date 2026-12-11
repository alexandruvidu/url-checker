package com.example.url_checker.data

import kotlinx.coroutines.flow.StateFlow

/** Whether the phone can actually reach the internet right now. */
interface NetworkMonitor {
    /** True only when the current network is validated (it really reaches the internet). */
    val isOnline: StateFlow<Boolean>
}
