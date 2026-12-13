package com.example.url_checker.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkersTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun cloudSync(
        repository: FakeLinkCheckRepository,
        attempt: Int = 0,
        monitor: FakeNetworkMonitor = FakeNetworkMonitor(online = true),
        networkWaitMs: Long = CloudSyncWorker.NETWORK_WAIT_MS,
    ) = TestListenableWorkerBuilder<CloudSyncWorker>(context)
        .setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(c: Context, name: String, p: WorkerParameters): ListenableWorker =
                CloudSyncWorker(c, p, repository, monitor, networkWaitMs)
        })
        .setRunAttemptCount(attempt)
        .build()

    @Test
    fun queueSent_succeeds() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = true).apply { queue(1) }
        assertEquals(Result.success(), cloudSync(repository).doWork())
        assertEquals(1, repository.retryCalls)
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
        assertTrue(repository.rows.value.all { it.decidedBy == com.example.url_checker.data.DecidedBy.CLOUD })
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
            .setWorkerFactory(SyncWorkerFactory({ repository }, { FakeNetworkMonitor() }))
            .build()
        assertEquals(Result.success(), worker.doWork())
        assertEquals(listOf("retryPending", "recheckStale"), repository.calls)
        assertEquals(listOf(24L * 60 * 60 * 1000), repository.recheckAges)
    }
}
