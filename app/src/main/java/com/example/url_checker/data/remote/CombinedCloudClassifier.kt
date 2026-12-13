package com.example.url_checker.data.remote

import com.example.url_checker.data.ClassifierResult
import com.example.url_checker.data.CloudSignal
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.Verdict
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

/**
 * The cloud check: asks every source in parallel and combines the answers.
 *
 * - PHISHING if any source lists the URL. A listing is real evidence, so it counts even if
 *   another source failed (that one shows as "Unavailable").
 * - SAFE only when every source answered "not listed". The sources cover different things
 *   (URLhaus only lists malware links, so most phishing pages are never on it), so one
 *   "not listed" on its own is not enough to call a link safe.
 * - Otherwise (nobody listed it and at least one source failed) it throws IOException,
 *   so the repository queues the check instead of showing a SAFE we did not earn.
 * - Malware listings (URLhaus, Safe Browsing's MALWARE / UNWANTED_SOFTWARE) also count as
 *   PHISHING: the app has no separate "malware" verdict, and either way the link should not
 *   be opened. The signal text still says what the listing was.
 * - Each source keeps its own signal, so we can later compare "Safe Browsing alone" against all of them.
 * - latencyMs is the wall time, which is the slowest source since they run in parallel.
 */
class CombinedCloudClassifier(
    /** Source name to classifier, in the order their signals are shown. */
    private val sources: Map<String, UrlClassifier>,
) : UrlClassifier {

    init {
        require(sources.isNotEmpty()) { "Need at least one cloud source" }
    }

    override suspend fun classify(url: String): ClassifierResult {
        requireStripped(url)
        val start = System.nanoTime()
        val outcomes = coroutineScope {
            sources.map { (name, source) ->
                async {
                    name to try {
                        Result.success(source.classify(url))
                    } catch (e: IOException) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
        }
        val latencyMs = ((System.nanoTime() - start) / 1_000_000).toInt()

        val answers = outcomes.mapNotNull { (_, outcome) -> outcome.getOrNull() }
        val listed = answers.any { it.verdict == Verdict.PHISHING }
        val failure = outcomes.firstNotNullOfOrNull { (_, outcome) -> outcome.exceptionOrNull() }
        if (!listed && failure != null) {
            val failed = outcomes.filter { (_, outcome) -> outcome.isFailure }.joinToString { it.first }
            throw IOException("Not listed so far, but no answer from: $failed", failure)
        }
        return ClassifierResult(
            score = null,
            verdict = if (listed) Verdict.PHISHING else Verdict.SAFE,
            signals = outcomes.flatMap { (name, outcome) ->
                outcome.getOrNull()?.signals ?: listOf(CloudSignal(name, "Unavailable", bad = false))
            },
            latencyMs = latencyMs,
        )
    }
}
