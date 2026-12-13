package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Verdict

/**
 * Runs once a day and asks the cloud again about links it called SAFE at least a day ago,
 * because a phishing page often lands on a threat list only hours or days after it goes up.
 * The repository saves any verdict that changed, and the user gets an alert for links that are now
 * flagged, because they may already have opened them.
 */
class RecheckWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: LinkCheckRepository,
    private val notifier: SyncNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Links with no answer this time keep their old verdict and are tried again tomorrow,
        // so there is nothing to retry here.
        val changed = repository.recheckStale(olderThanMs = RECHECK_AFTER_MS)
        notifier.linksFlagged(changed.filter { it.verdict == Verdict.PHISHING })
        return Result.success()
    }

    companion object {
        const val RECHECK_AFTER_MS = 24L * 60 * 60 * 1000
        const val UNIQUE_NAME = "recheck-safe"
    }
}
