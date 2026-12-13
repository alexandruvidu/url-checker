package com.example.url_checker.data

/**
 * Stands in for the on-device model until urlbert-tiny arrives in M3.
 * Uses the prototype's keyword heuristics, but behind the same [UrlClassifier] interface the real model will use.
 */
class FakeLocalClassifier : UrlClassifier {

    override suspend fun classify(url: String): ClassifierResult {
        val start = System.nanoTime()
        val score = FakeUrlChecker.localScore(url)
        val latencyMs = ((System.nanoTime() - start) / 1_000_000).toInt()
        return ClassifierResult(
            score = score,
            // With the default thresholds. The repository decides again with the user's settings.
            verdict = CheckRules.localVerdict(score, EscalationReason.NONE, Settings()),
            latencyMs = latencyMs,
        )
    }
}
