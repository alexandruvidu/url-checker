package com.example.url_checker.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationAccessTest {

    @Test
    fun granted_winsWhateverElseIsTrue() {
        assertEquals(NotificationAccess.GRANTED, notificationAccess(granted = true, askedBefore = true, showRationale = false))
    }

    @Test
    fun alertsChannelOff_isShownEvenThoughNotificationsAreOn() {
        assertEquals(
            NotificationAccess.ALERTS_OFF,
            notificationAccess(granted = true, askedBefore = true, showRationale = false, alertsOn = false),
        )
    }

    @Test
    fun alertsChannelOff_doesNotMatterWhileNotificationsAreOff() {
        assertEquals(
            NotificationAccess.CAN_ASK,
            notificationAccess(granted = false, askedBefore = false, showRationale = false, alertsOn = false),
        )
    }

    @Test
    fun neverAsked_canAsk() {
        // Android says "no rationale" here too, the saved flag is what makes this CAN_ASK.
        assertEquals(NotificationAccess.CAN_ASK, notificationAccess(granted = false, askedBefore = false, showRationale = false))
    }

    @Test
    fun refusedOnce_canAskAgain() {
        assertEquals(NotificationAccess.CAN_ASK, notificationAccess(granted = false, askedBefore = true, showRationale = true))
    }

    @Test
    fun refusedTwice_isBlocked() {
        assertEquals(NotificationAccess.BLOCKED, notificationAccess(granted = false, askedBefore = true, showRationale = false))
    }
}
