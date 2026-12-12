package com.example.url_checker.data.remote

import com.example.url_checker.data.ClassifierResult
import com.example.url_checker.data.CloudSignal
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.Verdict
import java.io.IOException

/** Asks abuse.ch URLhaus whether the URL is a known malware link. */
class UrlhausClassifier(
    private val api: UrlhausApi,
    private val authKey: String,
) : UrlClassifier {

    override suspend fun classify(url: String): ClassifierResult {
        requireStripped(url)
        val (reply, latencyMs) = timedCall(NAME) { api.lookupUrl(authKey, url) }
        val listed = when (reply.queryStatus) {
            "ok" -> true
            // "invalid_url": URLhaus cannot even parse it, so it is certainly not on the list.
            "no_results", "invalid_url" -> false
            // Anything else (e.g. a bad Auth-Key) means we did not get an answer.
            else -> throw IOException("$NAME answered ${reply.queryStatus}")
        }
        return ClassifierResult(
            score = null,
            verdict = if (listed) Verdict.PHISHING else Verdict.SAFE,
            signals = listOf(
                CloudSignal(NAME, if (listed) "Listed: ${reply.threat ?: "malware"}" else "Not listed", listed),
            ),
            latencyMs = latencyMs,
        )
    }

    companion object {
        const val NAME = "URLhaus"
    }
}
