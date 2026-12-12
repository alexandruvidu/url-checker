package com.example.url_checker.data.sync

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.UrlCheck
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Records what the workers call, and answers retryPending() with [queueEmptied]. */
class FakeLinkCheckRepository(var queueEmptied: Boolean = true) : LinkCheckRepository {
    @Volatile var retryCalls = 0
    @Volatile var recheckAges = emptyList<Long>()

    override suspend fun retryPending(): Boolean {
        retryCalls++
        return queueEmptied
    }

    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> {
        recheckAges = recheckAges + olderThanMs
        return emptyList()
    }

    override val history: Flow<List<UrlCheck>> = flowOf(emptyList())
    override fun check(id: Long): Flow<UrlCheck?> = flowOf(null)
    override suspend fun submit(text: String, source: CheckSource): List<Long> = emptyList()
    override suspend fun approveCloud(id: Long) {}
    override suspend fun declineCloud(id: Long) {}
    override suspend fun clearHistory() {}
}
