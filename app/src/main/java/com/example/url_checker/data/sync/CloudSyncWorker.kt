package com.example.url_checker.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sends the checks that were queued while offline (or whose cloud call failed).
 *
 * WorkManager only starts it when the phone has a network, and it survives the app being killed.
 * If some checks are still queued afterwards it asks to run again later, with a growing delay,
 * but at most [MAX_ATTEMPTS] times: without working API keys every attempt fails, and retrying
 * forever would only drain the battery. The checks then stay queued (never get a made-up verdict),
 * and the next [WorkManagerSyncScheduler.scheduleCloudSync] call or the daily [RecheckWorker]
 * picks them up again.
 *
 * When some queued checks got their answer, it tells the user with a notification, since they may
 * have left the app long ago. Checks still queued are not mentioned: they stay in the history.
 */
@HiltWorker
class CloudSyncWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: LinkCheckRepository,
    private val networkMonitor: NetworkMonitor,
    private val notifier: SyncNotifier,
    /** How long to wait for the monitor to agree that we are online. Shorter in tests. */
    private val networkWaitMs: Long,
) : CoroutineWorker(context, params) {

    /**
     * The one Hilt uses. WorkManager passes the two @Assisted values when the job starts, Hilt the rest.
     * Hilt has no Long to give, so the wait is set here instead of with a default value.
     */
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        repository: LinkCheckRepository,
        networkMonitor: NetworkMonitor,
        notifier: SyncNotifier,
    ) : this(context, params, repository, networkMonitor, notifier, NETWORK_WAIT_MS)

    override suspend fun doWork(): Result {
        // WorkManager already waited for a network, but the monitor may still say "blocked": Android
        // lifts the block for a background app only when the job starts, and reports that a moment
        // later. retryPending() reads isOnline right away, so give it that moment instead of wasting
        // an attempt. If it never comes, go on anyway: the checks just stay queued.
        withTimeoutOrNull(networkWaitMs) { networkMonitor.isOnline.first { it } }

        // Every check seen in the queue during this run, so the notification covers them all.
        val queued = queuedIds().toMutableSet()
        try {
            return sendQueue(queued)
        } finally {
            // Also when WorkManager stops us midway (e.g. the network drops): answers saved in an
            // earlier round are no longer queued, so the next run would never announce them.
            withContext(NonCancellable) { announce(queued) }
        }
    }

    private suspend fun sendQueue(queued: MutableSet<Long>): Result {
        repeat(MAX_ROUNDS) {
            val queueEmptied = repository.retryPending()
            // Right away after each round, in case the process is killed before the next one.
            announce(queued)
            if (!queueEmptied) return retryOrGiveUp()
            // A check queued while we were sending is not covered by the scheduler (KEEP ignores
            // calls while this job runs), so look again before saying we are done.
            val stillQueued = queuedIds()
            if (stillQueued.isEmpty()) return Result.success()
            queued += stillQueued
        }
        return retryOrGiveUp()
    }

    private var announced: SyncOutcome? = null

    /**
     * Tells the notifier what was answered so far, only if something changed since last time
     * (Android drops notification updates that come too fast). Repeating it would be harmless anyway:
     * the summary is replaced, and each phishing alert is updated, not shown twice.
     */
    private suspend fun announce(queued: Set<Long>) {
        if (queued.isEmpty()) return
        val outcome = SyncOutcome.of(queued, repository.history.first())
        if (outcome == announced) return
        announced = outcome
        notifier.syncFinished(outcome)
    }

    private suspend fun queuedIds(): Set<Long> =
        repository.history.first().filter { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }.map { it.id }.toSet()

    // runAttemptCount is 0 on the first run.
    private fun retryOrGiveUp() = if (runAttemptCount + 1 < MAX_ATTEMPTS) Result.retry() else Result.failure()

    companion object {
        /** With the 1 minute starting delay doubling each time, 6 runs cover about half an hour. */
        const val MAX_ATTEMPTS = 6
        /** New checks keep arriving during a sync: send again at most this many times in one run. */
        const val MAX_ROUNDS = 5
        const val NETWORK_WAIT_MS = 10_000L
        const val UNIQUE_NAME = "cloud-sync"
    }
}
