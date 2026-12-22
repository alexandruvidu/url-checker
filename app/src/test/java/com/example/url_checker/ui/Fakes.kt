package com.example.url_checker.ui

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.UrlCheck
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Pretends to save every text with "http" in it as check number 7. Remembers what was submitted. */
class FakeLinkCheckRepository : LinkCheckRepository {
    val submitted = mutableListOf<String>()
    override val history: Flow<List<UrlCheck>> = flowOf(emptyList())
    override fun check(id: Long): Flow<UrlCheck?> = flowOf(null)
    override suspend fun submit(text: String, source: CheckSource): List<Long> {
        submitted += text
        return if ("http" in text) listOf(7L) else emptyList()
    }
    override suspend fun approveCloud(id: Long) {}
    override suspend fun declineCloud(id: Long) {}
    override suspend fun retryPending() = true
    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> = emptyList()
    override suspend fun markSeen(id: Long) {}
    override suspend fun clearHistory() {}
}

/** Settings kept in memory. */
class FakeSettingsRepository(initial: Settings = Settings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state
    override suspend fun completeConsent(allowCloud: Boolean) {
        state.value = state.value.copy(consentAsked = true, cloudConsent = allowCloud)
    }
    override suspend fun setCloudConsent(enabled: Boolean) { state.value = state.value.copy(cloudConsent = enabled) }
    override suspend fun setAskBeforeCloud(enabled: Boolean) { state.value = state.value.copy(askBeforeCloud = enabled) }
    override suspend fun setNotificationsAsked() { state.value = state.value.copy(notificationsAsked = true) }
}
