package com.example.url_checker.data.sync

import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import java.net.URI

/** What the background workers tell the user. An interface so the workers can be tested without Android. */
interface SyncNotifier {
    /**
     * Some queued checks got their cloud answer in the background. Called again with the updated
     * outcome during the same run, so it must be safe to call many times with the same checks.
     */
    fun syncFinished(outcome: SyncOutcome)

    /** The daily re-check found that links the cloud had called SAFE are now listed. */
    fun linksFlagged(checks: List<UrlCheck>)
}

/** The queued checks the cloud answered in one sync, and which of them look like phishing. */
data class SyncOutcome(val checked: Int, val phishing: List<UrlCheck>) {
    companion object {
        /** Compares the checks that were queued ([queuedIds]) with the history after the sync. */
        fun of(queuedIds: Set<Long>, after: List<UrlCheck>): SyncOutcome {
            val answered = after.filter { it.id in queuedIds && it.decidedBy == DecidedBy.CLOUD }
            return SyncOutcome(checked = answered.size, phishing = answered.filter { it.verdict == Verdict.PHISHING })
        }
    }
}

/**
 * Only the domain of [url], for notifications (they can be shown on the lock screen, and the path
 * can hold personal data). Null if no domain can be found, so the caller shows a generic text
 * instead of ever falling back to the whole link.
 */
fun domainOf(url: String): String? {
    val parsed = runCatching { URI(url).host }.getOrNull()
    // URI gives no host for e.g. an underscore in the name, so cut it out by hand:
    // after the scheme, before the path / query / fragment, without user info and port.
    val host = parsed ?: url.substringAfter("://", missingDelimiterValue = url)
        .substringBefore('/').substringBefore('?').substringBefore('#').substringBefore('\\')
        .substringAfterLast('@')
        .substringBefore(':')
    return host.trim().takeIf { it.isNotEmpty() && it.none { c -> c.isWhitespace() } && '.' in it }
}
