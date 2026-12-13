package com.example.url_checker.data

/**
 * Stands in for the cloud until Iulian's Safe Browsing and URLhaus classifier (PR #4) is wired in.
 * Uses the prototype's made-up cloud answer, but behind the same [UrlClassifier] interface.
 */
class FakeCloudClassifier : UrlClassifier {

    // Thresholds of 0 and 1 put every link in the grey zone, so the prototype always runs its fake cloud part.
    private val alwaysCloud = Settings(
        cloudConsent = true, consentAsked = true, askBeforeCloud = false, lowThreshold = 0f, highThreshold = 1f,
    )

    override suspend fun classify(url: String): ClassifierResult {
        val fake = FakeUrlChecker.check(url, alwaysCloud, CheckSource.MANUAL, id = 0)
        return ClassifierResult(
            score = fake.cloudScore,
            verdict = fake.verdict,
            signals = fake.cloudSignals,
            finalUrl = fake.finalUrl,
            latencyMs = fake.cloudLatencyMs ?: 0,
        )
    }
}
