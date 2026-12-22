package com.example.url_checker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.url_checker.data.SyncScheduler
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** Created by Android before any screen or worker. Hilt fills the fields below in super.onCreate(). */
@HiltAndroidApp
class LinkGuardApp : Application(), Configuration.Provider {

    // Lazy: building the scheduler starts WorkManager, which reads workManagerConfiguration below.
    // So it may only be built after workerFactory is filled, which is the case once onCreate runs.
    @Inject lateinit var syncScheduler: Lazy<SyncScheduler>
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        super.onCreate()
        syncScheduler.get().schedulePeriodicRecheck()
        // Picks up checks left queued from an earlier run. KEEP, and with an empty queue the worker just stops.
        syncScheduler.get().scheduleCloudSync()
    }

    /**
     * WorkManager can only build workers with a (Context, WorkerParameters) constructor on its own.
     * Ours also need the repository, the network monitor and the notifier, so Hilt's factory builds them
     * (see @HiltWorker on CloudSyncWorker and RecheckWorker).
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
