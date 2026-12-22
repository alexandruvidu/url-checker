package com.example.url_checker.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Verdict
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Runs once a day and asks the cloud again about links it called SAFE at least a day ago,
 * because a phishing page often lands on a threat list only hours or days after it goes up.
 * The repository saves any verdict that changed, and the user gets an alert for links that are now
 * flagged, because they may already have opened them.
 *
 * It also sends whatever is still queued first: after [CloudSyncWorker] gives up (e.g. a cloud
 * source was down for its whole half hour), nothing else would start a sync on its own.
 */
@HiltWorker
class RecheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: LinkCheckRepository,
    private val notifier: SyncNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val queued = repository.history.first()
            .filter { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }
            .map { it.id }
            .toSet()
        repository.retryPending()
        if (queued.isNotEmpty()) notifier.syncFinished(SyncOutcome.of(queued, repository.history.first()))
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
