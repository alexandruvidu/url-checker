package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor

/**
 * Builds our workers with fakes in tests. The app uses Hilt's HiltWorkerFactory instead, see LinkGuardApp.
 * [repository] is only called when a worker is created.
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
