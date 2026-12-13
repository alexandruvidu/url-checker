package com.example.url_checker.data.sync

import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict

/** What the background workers tell the user. An interface so the workers can be tested without Android. */
interface SyncNotifier {
    /** Some queued checks got their cloud answer in the background. */
    fun syncFinished(outcome: SyncOutcome)

    /** The daily re-check found that links the cloud had called SAFE are now listed. */
    fun linksFlagged(checks: List<UrlCheck>)
}

/** How many of the queued checks were answered in one sync, and how many of those look like phishing. */
data class SyncOutcome(val checked: Int, val phishing: Int) {
    companion object {
        /** Compares the checks that were queued ([queuedIds]) with the history after the sync. */
        fun of(queuedIds: Set<Long>, after: List<UrlCheck>): SyncOutcome {
            val answered = after.filter { it.id in queuedIds && it.decidedBy == DecidedBy.CLOUD }
            return SyncOutcome(checked = answered.size, phishing = answered.count { it.verdict == Verdict.PHISHING })
        }
    }
}
