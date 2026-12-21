package com.example.url_checker

import android.app.Application
import androidx.work.Configuration
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.SyncScheduler
import com.example.url_checker.data.sync.SyncNotifier
import com.example.url_checker.data.sync.SyncWorkerFactory
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** Created by Android before any screen or worker. Hilt fills the fields below in super.onCreate(). */
@HiltAndroidApp
class LinkGuardApp : Application(), Configuration.Provider {

    // Lazy: building the scheduler starts WorkManager, which reads workManagerConfiguration below.
    // So it may only be built after all the fields are filled, which is the case once onCreate runs.
    @Inject lateinit var syncScheduler: Lazy<SyncScheduler>
    @Inject lateinit var repository: Lazy<LinkCheckRepository>
    @Inject lateinit var networkMonitor: Lazy<NetworkMonitor>
    @Inject lateinit var notifier: Lazy<SyncNotifier>

    override fun onCreate() {
        super.onCreate()
        syncScheduler.get().schedulePeriodicRecheck()
        // Picks up checks left queued from an earlier run. KEEP, and with an empty queue the worker just stops.
        syncScheduler.get().scheduleCloudSync()
    }

    /**
     * WorkManager can only build workers with a (Context, WorkerParameters) constructor on its own.
     * Ours need the repository, the network monitor and the notifier, so it gets them from this factory.
     * The lambdas run only when a worker starts, after Hilt filled the fields.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(SyncWorkerFactory({ repository.get() }, { networkMonitor.get() }, { notifier.get() }))
            .build()
}
