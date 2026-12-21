package com.example.url_checker.data

import kotlinx.serialization.Serializable

/** Final verdict shown to the user. */
enum class Verdict { SAFE, PHISHING, UNCERTAIN }

/** Where the verdict came from. */
enum class DecidedBy {
    /** urlbert-tiny on the phone was confident enough. */
    ON_DEVICE,
    /** Escalated: checked against the cloud threat lists (Google Safe Browsing and URLhaus). */
    CLOUD,
    /** Needs the cloud; waiting for the user to approve exactly what will be sent. */
    CLOUD_AWAITING_APPROVAL,
    /** Needed the cloud, but no connection: request deferred, local answer shown. */
    CLOUD_PENDING_OFFLINE,
    /** Needed the cloud, but the user did not consent to sending URLs. */
    CLOUD_SKIPPED_NO_CONSENT,
    /** The user reviewed the stripped link and chose not to send it. */
    CLOUD_DECLINED,
}

/** Why a check was escalated (or not) to the cloud. */
enum class EscalationReason { NONE, GREY_ZONE, SHORTENER }

/** How the URL reached the app. */
enum class CheckSource { SHARE_SHEET, MANUAL }

/** One extra check that only the backend can do. Serializable so Room can store the list as JSON. */
@Serializable
data class CloudSignal(
    val name: String,       // e.g. "Google Safe Browsing"
    val result: String,     // e.g. "Not listed"
    val bad: Boolean,
)

data class UrlCheck(
    val id: Long,
    val originalUrl: String,
    /** The URL with query + fragment stripped: the only thing that ever leaves the phone. */
    val sanitizedUrl: String,
    val localScore: Float,          // phishing probability from the on-device model
    val cloudScore: Float?,         // phishing probability from the cloud model, if consulted
    val verdict: Verdict,
    val decidedBy: DecidedBy,
    val escalation: EscalationReason,
    val cloudSignals: List<CloudSignal>,
    val finalUrl: String?,          // where redirects ended up (cloud only)
    val localLatencyMs: Int,
    val cloudLatencyMs: Int?,
    val source: CheckSource,
    val checkedAt: Long,
    /**
     * False when a cloud answer arrived that the user has not looked at yet. Home shows a badge for
     * these, so the change is visible in the app even without notifications.
     */
    val seen: Boolean = true,
)

/** One piece cut from a URL before it may leave the phone. */
data class RemovedPart(
    val kind: Kind,
    val name: String,       // parameter name, "#" for the fragment, empty for the user info
    val value: String,
    /** Why this piece looks sensitive, e.g. "phone number"; null if nothing recognised. */
    val hint: String?,
) {
    enum class Kind { USER_INFO, QUERY_PARAM, FRAGMENT }
}

data class Settings(
    /** Opt-in: off until the user agrees on the consent screen. */
    val cloudConsent: Boolean = false,
    /** Whether the first-run consent screen has been answered. */
    val consentAsked: Boolean = false,
    /** Show the stripped link and wait for approval before each cloud check. */
    val askBeforeCloud: Boolean = true,
    /**
     * Whether the notification permission dialog was shown at least once. Android answers the same
     * before the first ask and after two refusals, so this is how the app tells them apart.
     */
    val notificationsAsked: Boolean = false,
    /** Below this the local model says SAFE. */
    val lowThreshold: Float = 0.15f,
    /** Above this the local model says PHISHING. */
    val highThreshold: Float = 0.85f,
)
