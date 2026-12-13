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
    }

    /**
     * WorkManager can only build workers with a (Context, WorkerParameters) constructor on its own.
     * Ours need the repository and the network monitor, so it gets them from this factory.
     * The lambdas run only when a worker starts, after the container exists.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(SyncWorkerFactory({ container.linkCheckRepository }, { container.networkMonitor }))
            .build()
}
