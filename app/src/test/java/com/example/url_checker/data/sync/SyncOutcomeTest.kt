package com.example.url_checker.data.sync

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncOutcomeTest {

    private fun check(id: Long, decidedBy: DecidedBy, verdict: Verdict) = UrlCheck(
        id = id, originalUrl = "https://a.com/$id", sanitizedUrl = "https://a.com/$id", localScore = 0.5f,
        cloudScore = null, verdict = verdict, decidedBy = decidedBy, escalation = EscalationReason.GREY_ZONE,
        cloudSignals = emptyList(), finalUrl = null, localLatencyMs = 1, cloudLatencyMs = null,
        source = CheckSource.MANUAL, checkedAt = id,
    )

    @Test
    fun countsOnlyTheQueuedChecksThatTheCloudAnswered() {
        val after = listOf(
            check(1, DecidedBy.CLOUD, Verdict.PHISHING),            // was queued, answered: phishing
            check(2, DecidedBy.CLOUD, Verdict.SAFE),                // was queued, answered: safe
            check(3, DecidedBy.CLOUD_PENDING_OFFLINE, Verdict.UNCERTAIN), // still queued
            check(4, DecidedBy.CLOUD, Verdict.PHISHING),            // never queued in this sync
            check(5, DecidedBy.CLOUD_SKIPPED_NO_CONSENT, Verdict.UNCERTAIN), // consent was turned off meanwhile
        )
        assertEquals(SyncOutcome(checked = 2, phishing = 1), SyncOutcome.of(setOf(1, 2, 3, 5), after))
    }

    @Test
    fun deletedChecks_areNotCounted() {
        assertEquals(SyncOutcome(0, 0), SyncOutcome.of(setOf(1, 2), emptyList()))
    }
}
