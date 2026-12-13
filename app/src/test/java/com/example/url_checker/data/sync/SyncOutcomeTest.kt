package com.example.url_checker.data.sync

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            check(1, DecidedBy.CLOUD, Verdict.PHISHING),                      // was queued, answered: phishing
            check(2, DecidedBy.CLOUD, Verdict.SAFE),                          // was queued, answered: safe
            check(3, DecidedBy.CLOUD_PENDING_OFFLINE, Verdict.UNCERTAIN),     // still queued
            check(4, DecidedBy.CLOUD, Verdict.PHISHING),                      // never queued in this sync
            check(5, DecidedBy.CLOUD_SKIPPED_NO_CONSENT, Verdict.UNCERTAIN),  // consent was turned off meanwhile
        )
        val outcome = SyncOutcome.of(setOf(1, 2, 3, 5), after)
        assertEquals(2, outcome.checked)
        assertEquals(listOf(1L), outcome.phishing.map { it.id })
    }

    @Test
    fun deletedChecks_areNotCounted() {
        assertEquals(SyncOutcome(0, emptyList()), SyncOutcome.of(setOf(1, 2), emptyList()))
    }

    // --- domainOf: what a notification may show ---

    @Test
    fun normalLink_onlyTheDomain() {
        assertEquals("bt-secure-login.ro-account.com", domainOf("https://bt-secure-login.ro-account.com/update"))
    }

    @Test
    fun underscoreInTheHost_stillOnlyTheDomain_neverThePathOrToken() {
        // java.net.URI gives no host here, which used to show the whole link.
        assertEquals("my_bank-login.com", domainOf("https://my_bank-login.com/reset/7f3a9c-user-token"))
    }

    @Test
    fun unicodeDomain_userInfoAndPort_areHandled() {
        assertEquals("bancă-login.ro", domainOf("https://bancă-login.ro/cont/123"))
        assertEquals("evil.com", domainOf("https://user:pass@evil.com:8443/a/b"))
        assertEquals("example.com", domainOf("example.com/path/secret"))
    }

    @Test
    fun noDomainToShow_givesNull_soTheCallerShowsAGenericText() {
        assertNull(domainOf("https:///only/a/path/token123"))
        assertNull(domainOf("not a link at all"))
        assertNull(domainOf(""))
    }
}
