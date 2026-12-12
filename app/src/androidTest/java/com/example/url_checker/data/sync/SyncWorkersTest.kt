package com.example.url_checker.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkersTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun cloudSync(repository: FakeLinkCheckRepository, attempt: Int = 0) =
        TestListenableWorkerBuilder<CloudSyncWorker>(context)
            .setWorkerFactory(SyncWorkerFactory { repository })
            .setRunAttemptCount(attempt)
            .build()

    @Test
    fun queueSent_succeeds() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = true)
        assertEquals(Result.success(), cloudSync(repository).doWork())
        assertEquals(1, repository.retryCalls)
    }

    @Test
    fun checksStillQueued_retriesLater() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false)
        assertEquals(Result.retry(), cloudSync(repository).doWork())
    }

    @Test
    fun checksStillQueued_onLastAttempt_givesUp() = runBlocking {
        val repository = FakeLinkCheckRepository(queueEmptied = false)
        assertEquals(Result.retry(), cloudSync(repository, attempt = CloudSyncWorker.MAX_ATTEMPTS - 2).doWork())
        assertEquals(Result.failure(), cloudSync(repository, attempt = CloudSyncWorker.MAX_ATTEMPTS - 1).doWork())
    }

    @Test
    fun recheck_asksForVerdictsOlderThanADay_andSucceeds() = runBlocking {
        val repository = FakeLinkCheckRepository()
        val worker = TestListenableWorkerBuilder<RecheckWorker>(context)
            .setWorkerFactory(SyncWorkerFactory { repository })
            .build()
        assertEquals(Result.success(), worker.doWork())
        assertEquals(listOf(24L * 60 * 60 * 1000), repository.recheckAges)
    }
}
