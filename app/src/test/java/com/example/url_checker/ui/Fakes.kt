package com.example.url_checker.ui

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Pretends to save every text with "http" in it as check number 7. Holds the history in memory and
 * remembers what was submitted.
 */
class FakeLinkCheckRepository(vararg checks: UrlCheck) : LinkCheckRepository {
    val rows = MutableStateFlow(checks.toList())
    val submitted = mutableListOf<String>()

    override val history: Flow<List<UrlCheck>> = rows
    override fun check(id: Long): Flow<UrlCheck?> = rows.map { list -> list.find { it.id == id } }
    override suspend fun submit(text: String, source: CheckSource): List<Long> {
        submitted += text
        return if ("http" in text) listOf(7L) else emptyList()
    }
    override suspend fun approveCloud(id: Long) {}
    override suspend fun declineCloud(id: Long) {}
    override suspend fun retryPending() = true
    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> = emptyList()
    override suspend fun markSeen(id: Long) {
        rows.value = rows.value.map { if (it.id == id) it.copy(seen = true) else it }
    }
    override suspend fun clearHistory() { rows.value = emptyList() }

    companion object {
        /** A check with plain values, only the parts a test cares about can be changed. */
        fun check(
            id: Long,
            decidedBy: DecidedBy = DecidedBy.ON_DEVICE,
            verdict: Verdict = Verdict.SAFE,
            escalation: EscalationReason = EscalationReason.NONE,
            seen: Boolean = true,
        ) = UrlCheck(
            id = id, originalUrl = "https://example.com/$id", sanitizedUrl = "https://example.com/$id",
            localScore = 0.1f, cloudScore = null, verdict = verdict, decidedBy = decidedBy,
            escalation = escalation, cloudSignals = emptyList(), finalUrl = null,
            localLatencyMs = 1, cloudLatencyMs = null, source = CheckSource.MANUAL, checkedAt = id, seen = seen,
        )
    }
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
