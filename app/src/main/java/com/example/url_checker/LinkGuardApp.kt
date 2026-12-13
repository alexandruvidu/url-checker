package com.example.url_checker

import android.app.Application
import androidx.work.Configuration
import com.example.url_checker.data.sync.SyncWorkerFactory

/** Created by Android before any screen or worker, so the container exists for all of them. */
class LinkGuardApp : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.syncScheduler.schedulePeriodicRecheck()
        // Picks up checks left queued from an earlier run. KEEP, and with an empty queue the worker just stops.
        container.syncScheduler.scheduleCloudSync()
    }

    /**
     * WorkManager can only build workers with a (Context, WorkerParameters) constructor on its own.
     * Ours need the repository, the network monitor and the notifier, so it gets them from this factory.
     * The lambdas run only when a worker starts, after the container exists.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(
                SyncWorkerFactory({ container.linkCheckRepository }, { container.networkMonitor }, { container.notifier }),
            )
            .build()
}
