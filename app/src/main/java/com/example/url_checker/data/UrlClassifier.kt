package com.example.url_checker.data

/** What one classifier says about a URL. */
data class ClassifierResult(
    /** Phishing probability, if the classifier gives one (threat lists only say listed / not listed). */
    val score: Float?,
    val verdict: Verdict,
    /** One entry per source the classifier asked, e.g. "Google Safe Browsing: Not listed". */
    val signals: List<CloudSignal> = emptyList(),
    /** Where redirects ended up, if the classifier followed them. */
    val finalUrl: String? = null,
    val latencyMs: Int,
)

/**
 * One interface for both the on-device model and the cloud checks,
 * so the repository treats them the same way.
 */
interface UrlClassifier {
    /**
     * Classifies [url]. Cloud classifiers must only ever receive the stripped URL
     * (no query, no fragment), never the original one.
     *
     * Throws IOException when the network fails, so the caller can queue the check
     * instead of showing a made-up verdict.
     */
    suspend fun classify(url: String): ClassifierResult
}
