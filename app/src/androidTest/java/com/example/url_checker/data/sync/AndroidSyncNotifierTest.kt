package com.example.url_checker.data.sync

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.Verdict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Posts real notifications and reads back what Android shows. */
@RunWith(AndroidJUnit4::class)
class AndroidSyncNotifierTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val system = context.getSystemService(NotificationManager::class.java)

    private fun shown() = system.activeNotifications.associateBy { it.id }

    private fun text(id: Int, key: String) = shown()[id]!!.notification.extras.getCharSequence(key).toString()

    @After
    fun tearDown() = system.cancelAll()

    @Test
    fun withoutPermission_nothingIsShown_thenWithPermission_bothNotificationsAre() {
        val notifier = AndroidSyncNotifier(context)
        val phishing = FakeLinkCheckRepository.check(7, DecidedBy.CLOUD, Verdict.PHISHING)
            .copy(sanitizedUrl = "https://bt-secure-login.ro-account.com/update")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifier.canNotify()) {
            // Fresh install on Android 13+: not allowed yet, so nothing may appear (and nothing crashes).
            notifier.syncFinished(SyncOutcome(checked = 3, phishing = 1))
            notifier.linksFlagged(listOf(phishing))
            assertTrue(shown().isEmpty())
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        assertTrue(notifier.canNotify())

        notifier.syncFinished(SyncOutcome(checked = 3, phishing = 1))
        notifier.linksFlagged(listOf(phishing))

        assertEquals("3 waiting links checked", text(AndroidSyncNotifier.SYNC_NOTIFICATION_ID, "android.title"))
        assertEquals("1 looks like phishing. Tap to see it.", text(AndroidSyncNotifier.SYNC_NOTIFICATION_ID, "android.text"))
        assertEquals("A link you checked is now flagged as phishing", text(AndroidSyncNotifier.ALERT_NOTIFICATION_ID, "android.title"))
        // Only the domain is shown, never the full link (it can be on the lock screen).
        assertEquals("Don't open it: bt-secure-login.ro-account.com", text(AndroidSyncNotifier.ALERT_NOTIFICATION_ID, "android.text"))
        assertEquals(AndroidSyncNotifier.SYNC_CHANNEL, shown()[AndroidSyncNotifier.SYNC_NOTIFICATION_ID]!!.notification.channelId)
        assertEquals(AndroidSyncNotifier.ALERT_CHANNEL, shown()[AndroidSyncNotifier.ALERT_NOTIFICATION_ID]!!.notification.channelId)
    }

    @Test
    fun channels_quietForSyncs_loudForAlerts() {
        AndroidSyncNotifier(context)
        assertEquals(NotificationManager.IMPORTANCE_LOW, system.getNotificationChannel(AndroidSyncNotifier.SYNC_CHANNEL).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, system.getNotificationChannel(AndroidSyncNotifier.ALERT_CHANNEL).importance)
    }

    @Test
    fun nothingChecked_orNothingFlagged_showsNothing() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val notifier = AndroidSyncNotifier(context)
        notifier.syncFinished(SyncOutcome(checked = 0, phishing = 0))
        notifier.linksFlagged(emptyList())
        assertFalse(shown().containsKey(AndroidSyncNotifier.SYNC_NOTIFICATION_ID))
        assertFalse(shown().containsKey(AndroidSyncNotifier.ALERT_NOTIFICATION_ID))
    }
}
