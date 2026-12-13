package com.example.url_checker.data.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.url_checker.data.SyncScheduler
import java.util.concurrent.TimeUnit

/** Schedules the background work with WorkManager, which keeps it across app kills and reboots. */
class WorkManagerSyncScheduler(private val workManager: WorkManager) : SyncScheduler {

    /**
     * KEEP: if a sync is already waiting or running, this call does nothing. That makes it safe to
     * call after every queued check, and from inside the running worker, without cancelling it.
     */
    override fun scheduleCloudSync() {
        val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniqueWork(CloudSyncWorker.UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /** Once a day, only with a network and not on low battery. KEEP so app starts don't reset the timer. */
    override fun schedulePeriodicRecheck() {
        val request = PeriodicWorkRequestBuilder<RecheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        workManager.enqueueUniquePeriodicWork(RecheckWorker.UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
