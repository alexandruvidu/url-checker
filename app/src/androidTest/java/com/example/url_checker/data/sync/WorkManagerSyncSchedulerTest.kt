package com.example.url_checker.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WorkManagerSyncSchedulerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = FakeLinkCheckRepository()
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: WorkManagerSyncScheduler

    @Before
    fun setUp() {
        val config = Configuration.Builder()
            .setWorkerFactory(SyncWorkerFactory({ repository }, { FakeNetworkMonitor() }, { FakeNotifier() }))
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerSyncScheduler(workManager)
    }

    private fun unique(name: String) = workManager.getWorkInfosForUniqueWork(name).get()

    /** CoroutineWorker finishes on its own thread, so wait for the state instead of reading it once. */
    private fun awaitInfo(id: UUID, until: (WorkInfo) -> Boolean): WorkInfo = runBlocking {
        withTimeout(5_000) { workManager.getWorkInfoByIdFlow(id).first { it != null && until(it) }!! }
    }

    @Test
    fun cloudSync_scheduledManyTimes_isOneJob_thatWaitsForTheNetwork() {
        repeat(3) { scheduler.scheduleCloudSync() }
        val info = unique(CloudSyncWorker.UNIQUE_NAME).single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertEquals(0, repository.retryCalls) // no network yet, so nothing ran
    }

    @Test
    fun cloudSync_runsOnceOnline_andFinishesWhenTheQueueIsSent() {
        scheduler.scheduleCloudSync()
        val id = unique(CloudSyncWorker.UNIQUE_NAME).single().id
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(id)
        awaitInfo(id) { it.state == WorkInfo.State.SUCCEEDED }
        assertEquals(1, repository.retryCalls)
    }

    @Test
    fun cloudSync_checksStillQueued_isRetriedLater() {
        repository.queueEmptied = false
        scheduler.scheduleCloudSync()
        val id = unique(CloudSyncWorker.UNIQUE_NAME).single().id
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(id)
        val info = awaitInfo(id) { it.runAttemptCount == 1 && it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, repository.retryCalls)
        // Scheduling again while it waits to retry must not reset or duplicate it.
        scheduler.scheduleCloudSync()
        assertEquals(listOf(info.id), unique(CloudSyncWorker.UNIQUE_NAME).map { it.id })
    }

    @Test
    fun recheck_isOneDailyJob_withNetworkAndBatteryConstraints_andRuns() {
        repeat(2) { scheduler.schedulePeriodicRecheck() }
        val info = unique(RecheckWorker.UNIQUE_NAME).single()
        assertEquals(24L * 60 * 60 * 1000, info.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        assertTrue(info.constraints.requiresBatteryNotLow())

        val driver = WorkManagerTestInitHelper.getTestDriver(context)!!
        driver.setAllConstraintsMet(info.id)
        driver.setPeriodDelayMet(info.id)
        awaitInfo(info.id) { it.runAttemptCount == 0 && repository.recheckAges.isNotEmpty() }
        assertEquals(listOf(RecheckWorker.RECHECK_AFTER_MS), repository.recheckAges)
    }
}
