package com.example.url_checker.data.remote

import com.example.url_checker.data.ClassifierResult
import com.example.url_checker.data.CloudSignal
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.Verdict

/** Asks Google Safe Browsing whether the URL is on one of its threat lists. */
class SafeBrowsingClassifier(
    private val api: SafeBrowsingApi,
    private val apiKey: String,
) : UrlClassifier {

    override suspend fun classify(url: String): ClassifierResult {
        requireStripped(url)
        val (reply, latencyMs) = timedCall(NAME) { api.findThreatMatches(apiKey, requestFor(url)) }
        val threats = reply.matches.map { it.threatType }.distinct()
        val listed = threats.isNotEmpty()
        return ClassifierResult(
            score = null, // a threat list only says listed / not listed
            verdict = if (listed) Verdict.PHISHING else Verdict.SAFE,
            signals = listOf(
                CloudSignal(NAME, if (listed) "Listed: ${threats.joinToString()}" else "Not listed", listed),
            ),
            latencyMs = latencyMs,
        )
    }

    private fun requestFor(url: String) = ThreatMatchesRequest(
        client = ClientInfo(clientId = "url-checker", clientVersion = "1.0"),
        threatInfo = ThreatInfo(
            threatTypes = listOf("MALWARE", "SOCIAL_ENGINEERING", "UNWANTED_SOFTWARE"),
            platformTypes = listOf("ANY_PLATFORM"),
            threatEntryTypes = listOf("URL"),
            threatEntries = listOf(ThreatEntry(url)),
        ),
    )

    companion object {
        const val NAME = "Google Safe Browsing"
    }
}
