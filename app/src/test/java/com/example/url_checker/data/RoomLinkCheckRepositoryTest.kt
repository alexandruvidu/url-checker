package com.example.url_checker.data

import com.example.url_checker.data.db.UrlCheckDao
import com.example.url_checker.data.db.UrlCheckEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CancellationException

@OptIn(ExperimentalCoroutinesApi::class)
class RoomLinkCheckRepositoryTest {

    // --- Fakes: in-memory stand-ins, so the test needs no device, database or network ---

    private class FakeDao : UrlCheckDao {
        val rows = MutableStateFlow<List<UrlCheckEntity>>(emptyList())
        private var nextId = 1L
        override fun observeAll() = rows.map { list -> list.sortedByDescending { it.checkedAt } }
        override fun observe(id: Long) = rows.map { list -> list.find { it.id == id } }
        override suspend fun get(id: Long) = rows.value.find { it.id == id }
        override suspend fun insertAll(checks: List<UrlCheckEntity>): List<Long> {
            val saved = checks.map { it.copy(id = nextId++) }
            rows.value = rows.value + saved
            return saved.map { it.id }
        }
        override suspend fun update(check: UrlCheckEntity) {
            rows.value = rows.value.map { if (it.id == check.id) check else it }
        }
        override suspend fun pendingCloud() =
            rows.value.filter { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }.sortedBy { it.checkedAt }
        override suspend fun staleCloudSafe(from: Long, before: Long) = rows.value.filter {
            it.decidedBy == DecidedBy.CLOUD && it.verdict == Verdict.SAFE && it.checkedAt >= from && it.checkedAt < before
        }
        override suspend fun markSeen(id: Long) {
            rows.value = rows.value.map { if (it.id == id) it.copy(seen = true) else it }
        }
        override suspend fun clear() { rows.value = emptyList() }
    }

    private class FakeSettings(initial: Settings) : SettingsRepository {
        val state = MutableStateFlow(initial)
        override val settings: Flow<Settings> = state
        override suspend fun completeConsent(allowCloud: Boolean) {
            state.value = state.value.copy(consentAsked = true, cloudConsent = allowCloud)
        }
        override suspend fun setCloudConsent(enabled: Boolean) { state.value = state.value.copy(cloudConsent = enabled) }
        override suspend fun setAskBeforeCloud(enabled: Boolean) { state.value = state.value.copy(askBeforeCloud = enabled) }
        override suspend fun setNotificationsAsked() { state.value = state.value.copy(notificationsAsked = true) }
    }

    /** The on-device model: returns a fixed score per URL. */
    private class FakeLocal(private val scores: Map<String, Float>) : UrlClassifier {
        override suspend fun classify(url: String) =
            ClassifierResult(score = scores.getValue(url), verdict = Verdict.UNCERTAIN, latencyMs = 5)
    }

    /** The cloud: remembers what was sent, and can be told to fail for some URLs. */
    private class FakeCloud : UrlClassifier {
        val sent = mutableListOf<String>()
        val failFor = mutableSetOf<String>()
        var verdict = Verdict.PHISHING
        var whileWaiting: suspend () -> Unit = {}
        override suspend fun classify(url: String): ClassifierResult {
            sent += url
            whileWaiting()
            if (url in failFor) throw IOException("no answer")
            return ClassifierResult(score = null, verdict = verdict, latencyMs = 300)
        }
    }

    private class FakeNetwork(online: Boolean) : NetworkMonitor {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(online)
    }

    private class FakeScheduler : SyncScheduler {
        var syncs = 0
        override fun scheduleCloudSync() { syncs++ }
        override fun schedulePeriodicRecheck() {}
    }

    // --- Test setup ---

    private val safeUrl = "https://example.com/"
    private val unsureUrl = "https://unsure.example/path?phone=0722123456"
    private val unsureStripped = "https://unsure.example/path"

    private val dao = FakeDao()
    private val cloud = FakeCloud()
    private val scheduler = FakeScheduler()
    private var time = 1_000_000_000_000L

    // Runs the background cloud call straight away, so most tests can check the result right after submit.
    private val sendNow = CoroutineScope(Dispatchers.Unconfined)

    private fun repository(
        settings: Settings,
        online: Boolean = true,
        sendScope: CoroutineScope = sendNow,
    ) = RoomLinkCheckRepository(
        dao = dao,
        settingsRepository = FakeSettings(settings),
        localClassifier = FakeLocal(mapOf(safeUrl to 0.02f, unsureUrl to 0.5f)),
        cloudClassifier = cloud,
        networkMonitor = FakeNetwork(online),
        syncScheduler = scheduler,
        sendScope = sendScope,
        now = { time },
    )

    private val consented = Settings(consentAsked = true, cloudConsent = true, askBeforeCloud = false)

    private suspend fun LinkCheckRepository.only(): UrlCheck = history.first().single()

    // --- Tests ---

    @Test
    fun confidentLink_isDecidedOnDevice_andNothingIsSent() = runBlocking {
        val repo = repository(consented)
        repo.submit("look at $safeUrl", CheckSource.MANUAL)
        assertEquals(DecidedBy.ON_DEVICE, repo.only().decidedBy)
        assertTrue(cloud.sent.isEmpty())
    }

    @Test
    fun unsureLink_waitsForApproval_thenOnlyTheStrippedUrlIsSent() = runBlocking {
        val repo = repository(consented.copy(askBeforeCloud = true))
        val id = repo.submit(unsureUrl, CheckSource.SHARE_SHEET).single()
        assertEquals(DecidedBy.CLOUD_AWAITING_APPROVAL, repo.only().decidedBy)
        assertTrue(cloud.sent.isEmpty())

        repo.approveCloud(id)
        assertEquals(DecidedBy.CLOUD, repo.only().decidedBy)
        assertEquals(listOf(unsureStripped), cloud.sent)
    }

    @Test
    fun submit_returnsBeforeTheCloudAnswers_andTheRowIsUpdatedLater() = runTest {
        val repo = repository(consented, sendScope = CoroutineScope(StandardTestDispatcher(testScheduler)))
        repo.submit(unsureUrl, CheckSource.MANUAL)
        // submit is done, but the cloud has not been asked yet: the check is already saved as queued.
        assertEquals(DecidedBy.CLOUD_PENDING_OFFLINE, repo.only().decidedBy)
        assertTrue(cloud.sent.isEmpty())

        testScheduler.advanceUntilIdle() // let the background cloud call run
        assertEquals(DecidedBy.CLOUD, repo.only().decidedBy)
    }

    @Test
    fun answeredOnline_schedulesNoSync_soTheLinkIsSentOnce() = runBlocking {
        repository(consented).submit(unsureUrl, CheckSource.MANUAL)
        assertEquals(listOf(unsureStripped), cloud.sent)
        assertEquals(0, scheduler.syncs)
    }

    @Test
    fun workerRunsWhileSubmitIsSending_theLinkIsSentOnce() = runTest {
        // Like a link shared while the app starts: submit and the sync worker both find the same queued row.
        val later = CoroutineScope(StandardTestDispatcher(testScheduler))
        val repo = repository(consented, sendScope = later)
        cloud.whileWaiting = { delay(1_000) }

        repo.submit(unsureUrl, CheckSource.MANUAL)
        val worker = async { repo.retryPending() }
        advanceUntilIdle()

        assertEquals(listOf(unsureStripped), cloud.sent)
        assertTrue(worker.await())
        assertEquals(DecidedBy.CLOUD, dao.rows.value.single().decidedBy)
    }

    @Test
    fun appKilledDuringTheCloudCall_leavesTheCheckQueued_withASyncScheduled() = runBlocking {
        // Being killed or cancelled midway shows up as a CancellationException, not an IOException.
        cloud.whileWaiting = { throw CancellationException("app killed") }
        // The cancellation only stops the background send, so submit itself returns normally.
        repository(consented).submit(unsureUrl, CheckSource.MANUAL)

        assertEquals(DecidedBy.CLOUD_PENDING_OFFLINE, dao.rows.value.single().decidedBy)
        assertEquals(1, scheduler.syncs)
    }

    @Test
    fun withoutConsent_nothingIsSent_evenAfterApproving() = runBlocking {
        val repo = repository(consented.copy(cloudConsent = false))
        val id = repo.submit(unsureUrl, CheckSource.MANUAL).single()
        repo.approveCloud(id)
        assertEquals(DecidedBy.CLOUD_SKIPPED_NO_CONSENT, repo.only().decidedBy)
        assertTrue(cloud.sent.isEmpty())
    }

    @Test
    fun declining_keepsTheLocalVerdict() = runBlocking {
        val repo = repository(consented.copy(askBeforeCloud = true))
        val id = repo.submit(unsureUrl, CheckSource.MANUAL).single()
        repo.declineCloud(id)
        assertEquals(DecidedBy.CLOUD_DECLINED, repo.only().decidedBy)
        assertEquals(Verdict.UNCERTAIN, repo.only().verdict)
        assertTrue(cloud.sent.isEmpty())
    }

    @Test
    fun offline_queuesTheCheck_andSchedulesASync() = runBlocking {
        val repo = repository(consented, online = false)
        repo.submit(unsureUrl, CheckSource.MANUAL)
        assertEquals(DecidedBy.CLOUD_PENDING_OFFLINE, repo.only().decidedBy)
        assertEquals(1, scheduler.syncs)
        assertTrue(cloud.sent.isEmpty())
    }

    @Test
    fun networkFailure_queuesTheCheck_insteadOfMakingUpAVerdict() = runBlocking {
        cloud.failFor += unsureStripped
        val repo = repository(consented)
        repo.submit(unsureUrl, CheckSource.MANUAL)
        assertEquals(DecidedBy.CLOUD_PENDING_OFFLINE, repo.only().decidedBy)
        assertEquals(Verdict.UNCERTAIN, repo.only().verdict)
        assertEquals(1, scheduler.syncs)
    }

    @Test
    fun retryPending_sendsTheQueue_whenBackOnline() = runBlocking {
        repository(consented, online = false).submit(unsureUrl, CheckSource.MANUAL)

        val online = repository(consented, online = true)
        assertTrue(online.retryPending())
        assertEquals(DecidedBy.CLOUD, online.only().decidedBy)
    }

    @Test
    fun retryPending_keepsGoing_whenOneCheckFails() = runBlocking {
        val other = "https://other.example/"
        val repo = RoomLinkCheckRepository(
            dao, FakeSettings(consented), FakeLocal(mapOf(unsureUrl to 0.5f, other to 0.5f)),
            cloud, FakeNetwork(online = false), scheduler, sendNow, now = { time },
        )
        repo.submit("$unsureUrl $other", CheckSource.MANUAL)

        cloud.failFor += unsureStripped
        val online = RoomLinkCheckRepository(
            dao, FakeSettings(consented), FakeLocal(emptyMap()), cloud, FakeNetwork(online = true), scheduler, sendNow,
        )
        assertFalse(online.retryPending())
        val byUrl = online.history.first().associateBy { it.originalUrl }
        assertEquals(DecidedBy.CLOUD_PENDING_OFFLINE, byUrl.getValue(unsureUrl).decidedBy)
        assertEquals(DecidedBy.CLOUD, byUrl.getValue(other).decidedBy)
    }

    @Test
    fun recheck_withoutConsent_sendsNothing() = runBlocking {
        cloud.verdict = Verdict.SAFE
        repository(consented).submit(unsureUrl, CheckSource.MANUAL)
        cloud.sent.clear()
        time += 2 * DAY

        val noConsent = repository(consented.copy(cloudConsent = false))
        assertTrue(noConsent.recheckStale(olderThanMs = DAY).isEmpty())
        assertTrue(cloud.sent.isEmpty())
    }

    @Test
    fun recheck_reportsAVerdictThatChanged() = runBlocking {
        cloud.verdict = Verdict.SAFE
        val repo = repository(consented)
        repo.submit(unsureUrl, CheckSource.MANUAL)
        time += 2 * DAY

        cloud.verdict = Verdict.PHISHING // the link landed on a threat list since
        val changed = repo.recheckStale(olderThanMs = DAY)
        assertEquals(Verdict.PHISHING, changed.single().verdict)
        assertEquals(Verdict.PHISHING, repo.only().verdict)
    }

    @Test
    fun aCheckDecidedOnDevice_countsAsSeen() = runBlocking {
        val repo = repository(consented)
        repo.submit(safeUrl, CheckSource.MANUAL)
        assertTrue(repo.only().seen)
    }

    @Test
    fun aQueuedCheckAnsweredLater_isUnseen_untilTheUserOpensIt() = runBlocking {
        repository(consented, online = false).submit(unsureUrl, CheckSource.MANUAL)
        val online = repository(consented, online = true)
        online.retryPending()
        assertFalse(online.only().seen)

        online.markSeen(online.only().id)
        assertTrue(online.only().seen)
    }

    @Test
    fun recheck_marksAChangedVerdictAsUnseen() = runBlocking {
        cloud.verdict = Verdict.SAFE
        val repo = repository(consented)
        repo.submit(unsureUrl, CheckSource.MANUAL)
        repo.markSeen(repo.only().id)
        time += 2 * DAY

        cloud.verdict = Verdict.PHISHING
        repo.recheckStale(olderThanMs = DAY)
        assertFalse(repo.only().seen)
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
