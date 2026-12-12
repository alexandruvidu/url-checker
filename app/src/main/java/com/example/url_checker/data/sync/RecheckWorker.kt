package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.url_checker.data.LinkCheckRepository

/**
 * Runs once a day and asks the cloud again about links it called SAFE at least a day ago,
 * because a phishing page often lands on a threat list only hours or days after it goes up.
 * The repository saves any verdict that changed.
 */
class RecheckWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: LinkCheckRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Links with no answer this time keep their old verdict and are tried again tomorrow,
        // so there is nothing to retry here.
        repository.recheckStale(olderThanMs = RECHECK_AFTER_MS)
        return Result.success()
    }

    companion object {
        const val RECHECK_AFTER_MS = 24L * 60 * 60 * 1000
        const val UNIQUE_NAME = "recheck-safe"
    }
}
