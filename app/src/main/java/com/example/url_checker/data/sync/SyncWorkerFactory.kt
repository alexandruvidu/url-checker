package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor

/**
 * Lets WorkManager create our workers with what they need (repository, network monitor, notifier) (WorkManager can only call a
 * (Context, WorkerParameters) constructor on its own). [repository] is only called when a
 * worker actually runs, so the database is not opened just to build the factory.
 *
 * It must be installed before WorkManager starts, otherwise the workers fail with
 * "Could not create Worker":
 * 1. In the manifest, remove WorkManager's own startup:
 *    `<provider android:name="androidx.startup.InitializationProvider" android:authorities="${applicationId}.androidx-startup" tools:node="merge">`
 *    containing `<meta-data android:name="androidx.work.WorkManagerInitializer" android:value="androidx.startup" tools:node="remove" />`
 * 2. Make the Application implement `androidx.work.Configuration.Provider`:
 *    `override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(SyncWorkerFactory(...)).build()`
 */
class SyncWorkerFactory(
    private val repository: () -> LinkCheckRepository,
    private val networkMonitor: () -> NetworkMonitor,
    private val notifier: () -> SyncNotifier,
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        CloudSyncWorker::class.java.name -> CloudSyncWorker(appContext, workerParameters, repository(), networkMonitor(), notifier())
        RecheckWorker::class.java.name -> RecheckWorker(appContext, workerParameters, repository(), notifier())
        // Not ours: let WorkManager's default factory handle it.
        else -> null
    }
}
