package com.example.url_checker.data.db

import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.CloudSignal
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlCheckEntityTest {

    private val check = UrlCheck(
        id = 7,
        originalUrl = "https://bit.ly/abc?utm_source=sms",
        sanitizedUrl = "https://bit.ly/abc",
        localScore = 0.4f,
        cloudScore = null,
        verdict = Verdict.PHISHING,
        decidedBy = DecidedBy.CLOUD,
        escalation = EscalationReason.SHORTENER,
        cloudSignals = listOf(
            CloudSignal("Google Safe Browsing", "Listed: SOCIAL_ENGINEERING", bad = true),
            CloudSignal("URLhaus", "Unavailable", bad = false),
        ),
        finalUrl = null,
        localLatencyMs = 21,
        cloudLatencyMs = 480,
        source = CheckSource.SHARE_SHEET,
        checkedAt = 1_765_000_000_000,
    )

    @Test
    fun modelToEntityAndBack_isUnchanged() {
        assertEquals(check, check.toEntity().toModel())
    }

    @Test
    fun signalsToJsonAndBack_isUnchanged() {
        val converters = Converters()
        val json = converters.signalsToJson(check.cloudSignals)
        assertEquals(check.cloudSignals, converters.jsonToSignals(json))
    }
}
