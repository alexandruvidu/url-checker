package com.example.url_checker.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.LinkCheckRepository
import kotlinx.coroutines.flow.first

/**
 * Sends the checks that were queued while offline (or whose cloud call failed).
 *
 * WorkManager only starts it when the phone has a network, and it survives the app being killed.
 * If some checks are still queued afterwards it asks to run again later, with a growing delay,
 * but at most [MAX_ATTEMPTS] times: without working API keys every attempt fails, and retrying
 * forever would only drain the battery. The checks then stay queued (never get a made-up verdict)
 * and the next [WorkManagerSyncScheduler.scheduleCloudSync] call starts a fresh round.
 *
 * When some queued checks got their answer, it tells the user with a notification, since they may
 * have left the app long ago. Checks still queued are not mentioned: they stay in the history.
 */
class CloudSyncWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: LinkCheckRepository,
    private val notifier: SyncNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val queued = repository.history.first()
            .filter { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }
            .map { it.id }
            .toSet()
        val queueEmptied = repository.retryPending()
        if (queued.isNotEmpty()) {
            notifier.syncFinished(SyncOutcome.of(queued, repository.history.first()))
        }
        if (queueEmptied) return Result.success()
        // runAttemptCount is 0 on the first run.
        return if (runAttemptCount + 1 < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }

    companion object {
        /** With the 1 minute starting delay doubling each time, 6 runs cover about half an hour. */
        const val MAX_ATTEMPTS = 6
        const val UNIQUE_NAME = "cloud-sync"
    }
}
