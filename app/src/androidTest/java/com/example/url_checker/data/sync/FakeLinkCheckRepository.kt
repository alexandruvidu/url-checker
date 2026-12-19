package com.example.url_checker.data.sync

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Records what the workers call. By default retryPending() sends the whole queue; [onRetry] can
 * change that, e.g. to leave checks queued or to queue a new one in the middle of a sync.
 */
class FakeLinkCheckRepository(var queueEmptied: Boolean = true) : LinkCheckRepository {
    @Volatile var retryCalls = 0
    @Volatile var recheckAges = emptyList<Long>()
    val calls = mutableListOf<String>()
    val rows = MutableStateFlow<List<UrlCheck>>(emptyList())
    var onRetry: (suspend FakeLinkCheckRepository.() -> Boolean)? = null
    var recheckAnswer: List<UrlCheck> = emptyList()

    fun queue(id: Long) {
        rows.value = rows.value + check(id, DecidedBy.CLOUD_PENDING_OFFLINE)
    }

    /** The cloud answers every queued check; ids in [phishing] come back as PHISHING, the rest SAFE. */
    fun sendQueue(phishing: Set<Long> = emptySet(), only: Set<Long>? = null) {
        rows.value = rows.value.map {
            if (it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE && (only == null || it.id in only)) {
                it.copy(decidedBy = DecidedBy.CLOUD, verdict = if (it.id in phishing) Verdict.PHISHING else Verdict.SAFE)
            } else it
        }
    }

    override suspend fun retryPending(): Boolean {
        retryCalls++
        calls += "retryPending"
        onRetry?.let { return it() }
        if (queueEmptied) sendQueue()
        return queueEmptied
    }

    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> {
        recheckAges = recheckAges + olderThanMs
        calls += "recheckStale"
        return recheckAnswer
    }

    override val history: Flow<List<UrlCheck>> = rows
    override fun check(id: Long): Flow<UrlCheck?> = flowOf(null)
    override suspend fun submit(text: String, source: CheckSource): List<Long> = emptyList()
    override suspend fun approveCloud(id: Long) {}
    override suspend fun declineCloud(id: Long) {}
    override suspend fun markSeen(id: Long) {}
    override suspend fun clearHistory() {}

    companion object {
        fun check(id: Long, decidedBy: DecidedBy, verdict: Verdict = Verdict.UNCERTAIN) = UrlCheck(
            id = id, originalUrl = "https://example.com/$id", sanitizedUrl = "https://example.com/$id",
            localScore = 0.5f, cloudScore = null, verdict = verdict, decidedBy = decidedBy,
            escalation = EscalationReason.GREY_ZONE, cloudSignals = emptyList(), finalUrl = null,
            localLatencyMs = 1, cloudLatencyMs = null, source = CheckSource.MANUAL, checkedAt = id,
        )
    }
}

class FakeNetworkMonitor(online: Boolean = true) : NetworkMonitor {
    override val isOnline = MutableStateFlow(online)
}

class FakeNotifier : SyncNotifier {
    val synced: MutableList<SyncOutcome> = java.util.Collections.synchronizedList(mutableListOf())
    val flagged = mutableListOf<List<UrlCheck>>()
    override fun syncFinished(outcome: SyncOutcome) { synced += outcome }
    override fun linksFlagged(checks: List<UrlCheck>) { flagged += checks }
}
