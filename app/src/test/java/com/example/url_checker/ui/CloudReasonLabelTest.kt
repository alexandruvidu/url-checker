package com.example.url_checker.ui

import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudReasonLabelTest {

    @Test
    fun sentToTheCloud_saysSent() {
        assertEquals("Sent to cloud because", cloudReasonLabel(EscalationReason.SHORTENER, DecidedBy.CLOUD))
    }

    @Test
    fun keptOnThePhone_doesNotSaySent() {
        for (notSent in listOf(
            DecidedBy.CLOUD_DECLINED,
            DecidedBy.CLOUD_SKIPPED_NO_CONSENT,
            DecidedBy.CLOUD_AWAITING_APPROVAL,
            DecidedBy.CLOUD_PENDING_OFFLINE,
        )) {
            assertEquals("Needed a second opinion because", cloudReasonLabel(EscalationReason.GREY_ZONE, notSent))
        }
    }

    @Test
    fun notEscalated_keepsTheOldLabel() {
        assertEquals("Sent to cloud", cloudReasonLabel(EscalationReason.NONE, DecidedBy.ON_DEVICE))
    }
}
