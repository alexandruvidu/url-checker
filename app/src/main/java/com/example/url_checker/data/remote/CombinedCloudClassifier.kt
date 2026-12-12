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
 * - PHISHING if any source lists the URL, otherwise SAFE.
 * - Each source keeps its own signal, so we can later compare "Safe Browsing alone" against all of them.
 * - latencyMs is the wall time, which is the slowest source since they run in parallel.
 * - If one source fails, the others still decide and the failed one shows as "Unavailable".
 *   A SAFE verdict reached that way is re-checked later by the periodic re-check.
 * - If every source fails, it throws IOException so the repository queues the check.
 */
class CombinedCloudClassifier(
    /** Source name to classifier, in the order their signals are shown. */
    private val sources: Map<String, UrlClassifier>,
) : UrlClassifier {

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
        if (answers.isEmpty()) {
            throw IOException("No cloud source answered", outcomes.firstOrNull()?.second?.exceptionOrNull())
        }
        return ClassifierResult(
            score = null,
            verdict = if (answers.any { it.verdict == Verdict.PHISHING }) Verdict.PHISHING else Verdict.SAFE,
            signals = outcomes.flatMap { (name, outcome) ->
                outcome.getOrNull()?.signals ?: listOf(CloudSignal(name, "Unavailable", bad = false))
            },
            latencyMs = latencyMs,
        )
    }
}
