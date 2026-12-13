package com.example.url_checker.data

/**
 * The placement rules: when a link is decided on the phone and when it needs the cloud.
 * Plain functions with no Android, Room or network code, so they can be unit tested directly.
 */
object CheckRules {

    /** Why the link needs a cloud check, or NONE if the phone can decide on its own. */
    fun escalation(url: String, localScore: Float, settings: Settings): EscalationReason = when {
        // A shortened link hides where it leads, so the phone cannot judge it.
        FakeUrlChecker.isShortener(url) -> EscalationReason.SHORTENER
        // The model is unsure: the score is between the two thresholds.
        localScore > settings.lowThreshold && localScore < settings.highThreshold -> EscalationReason.GREY_ZONE
        else -> EscalationReason.NONE
    }

    /** The verdict from the phone alone, shown before (or instead of) a cloud check. */
    fun localVerdict(localScore: Float, escalation: EscalationReason, settings: Settings): Verdict = when {
        escalation == EscalationReason.SHORTENER -> Verdict.UNCERTAIN
        localScore >= settings.highThreshold -> Verdict.PHISHING
        localScore <= settings.lowThreshold -> Verdict.SAFE
        else -> Verdict.UNCERTAIN
    }

    /**
     * For a link that needs the cloud: the reason it cannot be sent yet, or null if it can go now.
     * Checked in this order: the user's consent, their approval of this link, then the network.
     */
    fun blockedFromCloud(settings: Settings, approved: Boolean, online: Boolean): DecidedBy? = when {
        !settings.cloudConsent -> DecidedBy.CLOUD_SKIPPED_NO_CONSENT
        !approved -> DecidedBy.CLOUD_AWAITING_APPROVAL
        !online -> DecidedBy.CLOUD_PENDING_OFFLINE
        else -> null
    }
}
