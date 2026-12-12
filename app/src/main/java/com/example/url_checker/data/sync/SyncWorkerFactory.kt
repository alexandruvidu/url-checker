package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.url_checker.data.LinkCheckRepository

/**
 * Lets WorkManager create our workers with the repository they need (WorkManager can only call
 * a (Context, WorkerParameters) constructor on its own). [repository] is only called when a
 * worker actually runs, so the database is not opened just to build the factory.
 */
class SyncWorkerFactory(private val repository: () -> LinkCheckRepository) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        CloudSyncWorker::class.java.name -> CloudSyncWorker(appContext, workerParameters, repository())
        RecheckWorker::class.java.name -> RecheckWorker(appContext, workerParameters, repository())
        // Not ours: let WorkManager's default factory handle it.
        else -> null
    }
}
