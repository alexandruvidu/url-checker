package com.example.url_checker.data.sync

import android.content.Context
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.Verdict
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkersTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notifier = FakeNotifier()

    private fun cloudSync(
        repository: FakeLinkCheckRepository,
        attempt: Int = 0,
        monitor: FakeNetworkMonitor = FakeNetworkMonitor(online = true),
        networkWaitMs: Long = CloudSyncWorker.NETWORK_WAIT_MS,
    ) = TestListenableWorkerBuilder<CloudSyncWorker>(context)
        .setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(c: Context, name: String, p: WorkerParameters): ListenableWorker =
                CloudSyncWorker(c, p, repository, monitor, notifier, networkWaitMs)
        })
        .setRunAttemptCount(attempt)
        .build()

    @Test
    fun queueSent_succeeds() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = true).apply { queue(1) }
        assertEquals(Result.success(), cloudSync(repository).doWork())
        assertEquals(1, repository.retryCalls)
        assertEquals(1, notifier.synced.last().checked)
        assertTrue(notifier.synced.last().phishing.isEmpty())
    }

    // --- Notifications ---

    @Test
    fun nothingQueued_noNotification() = runBlocking {
        assertEquals(Result.success(), cloudSync(FakeLinkCheckRepository()).doWork())
        assertTrue(notifier.synced.isEmpty())
    }

    @Test
    fun someAnswered_someStillQueued_notifiesAboutTheAnsweredOnes() = runBlocking {
        val repository = FakeLinkCheckRepository().apply { queue(1); queue(2); queue(3) }
        repository.onRetry = { sendQueue(phishing = setOf(2), only = setOf(1, 2)); false }
        assertEquals(Result.retry(), cloudSync(repository).doWork())
        assertEquals(2, notifier.synced.last().checked)
        assertEquals(listOf(2L), notifier.synced.last().phishing.map { it.id })
    }

    @Test
    fun nothingAnswered_saysNothingWorthNotifying() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false).apply { queue(1) }
        cloudSync(repository).doWork()
        // The notifier gets 0 checked, and AndroidSyncNotifier shows nothing for that.
        assertTrue(notifier.synced.all { it.checked == 0 })
    }

    @Test
    fun stoppedMidway_aPhishingAnswerFromAnEarlierRound_isStillAnnounced() = runBlocking {
        val repository = FakeLinkCheckRepository().apply { queue(1) }
        repository.onRetry = {
            if (retryCalls == 1) {
                sendQueue(phishing = setOf(1)) // round 1: link 1 answered as PHISHING and saved
                queue(2)                        // another check got queued meanwhile
                true
            } else {
                awaitCancellation()             // round 2 hangs until WorkManager stops the worker
            }
        }
        val run = launch(Dispatchers.Default) { cloudSync(repository).doWork() }
        withTimeout(5_000) { while (repository.retryCalls < 2) delay(20) }
        // Announced right after round 1, before the run is over (covers the process being killed).
        assertEquals(listOf(1L), notifier.synced.last().phishing.map { it.id })
        run.cancelAndJoin()
    }

    @Test
    fun stoppedWhileSending_answersAlreadySaved_areAnnouncedOnTheWayOut() = runBlocking {
        val repository = FakeLinkCheckRepository().apply { queue(1); queue(2) }
        repository.onRetry = {
            sendQueue(phishing = setOf(1), only = setOf(1)) // link 1 saved as PHISHING...
            awaitCancellation()                             // ...then stopped before retryPending() returns
        }
        val run = launch(Dispatchers.Default) { cloudSync(repository).doWork() }
        withTimeout(5_000) { while (repository.retryCalls < 1) delay(20) }
        delay(100)
        assertTrue(notifier.synced.isEmpty()) // no round finished yet
        run.cancelAndJoin()
        // Only the finally block could have said this.
        assertEquals(1, notifier.synced.last().checked)
        assertEquals(listOf(1L), notifier.synced.last().phishing.map { it.id })
    }

    @Test
    fun recheck_alertsOnlyAboutLinksThatAreNowPhishing() = runBlocking {
        val nowPhishing = FakeLinkCheckRepository.check(7, DecidedBy.CLOUD, Verdict.PHISHING)
        val repository = FakeLinkCheckRepository().apply {
            recheckAnswer = listOf(nowPhishing, FakeLinkCheckRepository.check(8, DecidedBy.CLOUD, Verdict.UNCERTAIN))
        }
        val worker = TestListenableWorkerBuilder<RecheckWorker>(context)
            .setWorkerFactory(SyncWorkerFactory({ repository }, { FakeNetworkMonitor() }, { notifier }))
            .build()
        assertEquals(Result.success(), worker.doWork())
        assertEquals(listOf(listOf(nowPhishing)), notifier.flagged)
    }

    @Test
    fun checksStillQueued_retriesLater() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false).apply { queue(1) }
        assertEquals(Result.retry(), cloudSync(repository).doWork())
    }

    @Test
    fun checksStillQueued_onLastAttempt_givesUp() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false).apply { queue(1) }
        assertEquals(Result.retry(), cloudSync(repository, attempt = CloudSyncWorker.MAX_ATTEMPTS - 2).doWork())
        assertEquals(Result.failure(), cloudSync(repository, attempt = CloudSyncWorker.MAX_ATTEMPTS - 1).doWork())
    }

    @Test
    fun checkQueuedDuringTheSync_isSentInTheSameRun() = runBlocking {
        val repository = FakeLinkCheckRepository().apply { queue(1) }
        repository.onRetry = {
            sendQueue()
            // The user submits a link whose cloud call fails while the worker is sending.
            if (retryCalls == 1) queue(2)
            true
        }
        assertEquals(Result.success(), cloudSync(repository).doWork())
        assertEquals(2, repository.retryCalls)
        assertEquals(2, notifier.synced.last().checked)
        assertTrue(repository.rows.value.all { it.decidedBy == DecidedBy.CLOUD })
    }

    @Test
    fun checksKeepArriving_stopsAfterSomeRounds_andRunsAgainLater() = runBlocking {
        val repository = FakeLinkCheckRepository().apply { queue(1) }
        var next = 2L
        repository.onRetry = { sendQueue(); queue(next++); true }
        assertEquals(Result.retry(), cloudSync(repository).doWork())
        assertEquals(CloudSyncWorker.MAX_ROUNDS, repository.retryCalls)
    }

    @Test
    fun waitsForTheMonitor_beforeSending() = runBlocking {
        val monitor = FakeNetworkMonitor(online = false)
        val repository = FakeLinkCheckRepository().apply { queue(1) }
        var onlineWhenSent: Boolean? = null
        repository.onRetry = { onlineWhenSent = monitor.isOnline.value; sendQueue(); true }
        // Android reports that the block is lifted a moment after the job starts.
        launch { delay(300); monitor.isOnline.value = true }
        assertEquals(Result.success(), cloudSync(repository, monitor = monitor).doWork())
        assertEquals(true, onlineWhenSent)
    }

    @Test
    fun monitorNeverSaysOnline_stillTriesOnce_andRetriesLater() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false).apply { queue(1) }
        val worker = cloudSync(repository, monitor = FakeNetworkMonitor(online = false), networkWaitMs = 200)
        assertEquals(Result.retry(), worker.doWork())
        assertEquals(1, repository.retryCalls)
    }

    @Test
    fun recheck_sendsTheQueueFirst_thenRechecksVerdictsOlderThanADay() = runBlocking {
        val repository = FakeLinkCheckRepository()
        val worker = TestListenableWorkerBuilder<RecheckWorker>(context)
            .setWorkerFactory(SyncWorkerFactory({ repository }, { FakeNetworkMonitor() }, { notifier }))
            .build()
        assertEquals(Result.success(), worker.doWork())
        assertEquals(listOf("retryPending", "recheckStale"), repository.calls)
        assertEquals(listOf(24L * 60 * 60 * 1000), repository.recheckAges)
    }
}
