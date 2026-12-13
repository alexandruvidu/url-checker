package com.example.url_checker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckRulesTest {

    // Thresholds 0.15 and 0.85, cloud consent on.
    private val settings = Settings(cloudConsent = true, consentAsked = true)

    @Test
    fun confidentScores_stayOnTheDevice() {
        assertEquals(EscalationReason.NONE, CheckRules.escalation("https://example.com", 0.05f, settings))
        assertEquals(EscalationReason.NONE, CheckRules.escalation("https://example.com", 0.95f, settings))
        assertEquals(Verdict.SAFE, CheckRules.localVerdict(0.05f, EscalationReason.NONE, settings))
        assertEquals(Verdict.PHISHING, CheckRules.localVerdict(0.95f, EscalationReason.NONE, settings))
    }

    @Test
    fun unsureScore_goesToTheCloud() {
        val reason = CheckRules.escalation("https://example.com", 0.5f, settings)
        assertEquals(EscalationReason.GREY_ZONE, reason)
        assertEquals(Verdict.UNCERTAIN, CheckRules.localVerdict(0.5f, reason, settings))
    }

    @Test
    fun shortenedLink_goesToTheCloud_evenWithASafeScore() {
        val reason = CheckRules.escalation("https://bit.ly/abc", 0.02f, settings)
        assertEquals(EscalationReason.SHORTENER, reason)
        assertEquals(Verdict.UNCERTAIN, CheckRules.localVerdict(0.02f, reason, settings))
    }

    @Test
    fun noConsent_neverSends_evenIfApprovedAndOnline() {
        val noConsent = settings.copy(cloudConsent = false)
        assertEquals(
            DecidedBy.CLOUD_SKIPPED_NO_CONSENT,
            CheckRules.blockedFromCloud(noConsent, approved = true, online = true),
        )
    }

    @Test
    fun notApproved_waitsForTheUser_evenIfOnline() {
        assertEquals(
            DecidedBy.CLOUD_AWAITING_APPROVAL,
            CheckRules.blockedFromCloud(settings, approved = false, online = true),
        )
    }

    @Test
    fun approvedButOffline_isQueued() {
        assertEquals(
            DecidedBy.CLOUD_PENDING_OFFLINE,
            CheckRules.blockedFromCloud(settings, approved = true, online = false),
        )
    }

    @Test
    fun approvedAndOnline_canBeSent() {
        assertNull(CheckRules.blockedFromCloud(settings, approved = true, online = true))
    }
}
