package com.example.url_checker.data.sync

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.Verdict
import org.junit.After
import org.junit.Before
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

    private fun phishing(id: Long, url: String) =
        FakeLinkCheckRepository.check(id, DecidedBy.CLOUD, Verdict.PHISHING).copy(sanitizedUrl = url)

    private fun summary(): StatusBarNotification? =
        system.activeNotifications.singleOrNull { it.id == AndroidSyncNotifier.SYNC_NOTIFICATION_ID && it.tag == null }

    /** Alert texts by check id. */
    private fun alerts(): Map<Long, String> = system.activeNotifications
        .filter { it.tag?.startsWith(AndroidSyncNotifier.ALERT_TAG_PREFIX) == true }
        .associate { it.tag.removePrefix(AndroidSyncNotifier.ALERT_TAG_PREFIX).toLong() to it.text() }

    private fun StatusBarNotification.text() = notification.extras.getCharSequence("android.text").toString()
    private fun StatusBarNotification.title() = notification.extras.getCharSequence("android.title").toString()

    private fun grant() = InstrumentationRegistry.getInstrumentation().uiAutomation
        .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)

    /** Posting is asynchronous: Android shows a notification a moment after notify(), so wait for it. */
    private fun <T> eventually(expected: T, actual: () -> T) {
        val end = System.currentTimeMillis() + 5_000
        while (actual() != expected && System.currentTimeMillis() < end) Thread.sleep(50)
        assertEquals(expected, actual())
    }

    @Before
    fun setUp() {
        system.cancelAll()
        eventually(0) { system.activeNotifications.size }
    }

    @After
    fun tearDown() = system.cancelAll()

    @Test
    fun withoutPermission_nothingIsShown_thenWithPermission_summaryAndAlertAre() {
        val notifier = AndroidSyncNotifier(context)
        val outcome = SyncOutcome(checked = 3, phishing = listOf(phishing(7, "https://bt-secure-login.ro-account.com/update")))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifier.canNotify()) {
            // Fresh install on Android 13+: not allowed yet, so nothing may appear (and nothing crashes).
            notifier.syncFinished(outcome)
            Thread.sleep(1_000) // give Android time to show something, if it (wrongly) would
            assertTrue(system.activeNotifications.isEmpty())
            grant()
        }
        assertTrue(notifier.canNotify())

        notifier.syncFinished(outcome)
        eventually(mapOf(7L to "Don't open it: bt-secure-login.ro-account.com")) { alerts() }
        eventually("3 waiting links checked") { summary()?.title() }
        assertEquals("1 looks like phishing. Tap to see it.", summary()!!.text())
        assertEquals(AndroidSyncNotifier.SYNC_CHANNEL, summary()!!.notification.channelId)
        // Only the domain is shown, never the full link (it can be on the lock screen): checked above.
        val alert = system.activeNotifications.single { it.tag == AndroidSyncNotifier.ALERT_TAG_PREFIX + 7 }
        assertEquals("A link you checked looks like phishing", alert.title())
        assertEquals(AndroidSyncNotifier.ALERT_CHANNEL, alert.notification.channelId)
    }

    @Test
    fun aPhishingAlert_survivesALaterSummaryWithoutPhishing() {
        grant()
        val notifier = AndroidSyncNotifier(context)
        // Run 1: link A is phishing, B failed. Run 2: B is safe.
        notifier.syncFinished(SyncOutcome(checked = 1, phishing = listOf(phishing(1, "https://a-phish.com/x"))))
        eventually("1 looks like phishing. Tap to see it.") { summary()?.text() }
        notifier.syncFinished(SyncOutcome(checked = 1, phishing = emptyList()))
        eventually("None of them look like phishing.") { summary()?.text() }
        eventually(mapOf(1L to "Don't open it: a-phish.com")) { alerts() }
    }

    @Test
    fun aNewFlaggedLink_doesNotEraseAnOlderUnreadAlert() {
        grant()
        val notifier = AndroidSyncNotifier(context)
        notifier.linksFlagged(listOf(phishing(1, "https://a.com/1")))   // day 1
        eventually(mapOf(1L to "Don't open it: a.com")) { alerts() }
        notifier.linksFlagged(listOf(phishing(2, "https://b.com/2")))   // day 2
        eventually(mapOf(1L to "Don't open it: a.com", 2L to "Don't open it: b.com")) { alerts() }
        assertTrue(system.activeNotifications.all {
            it.tag == null || it.title() == "A link you checked is now flagged as phishing"
        })
        // The same check again only updates its alert, it does not add a second one.
        notifier.linksFlagged(listOf(phishing(2, "https://b.com/2")))
        Thread.sleep(500)
        assertEquals(2, alerts().size)
    }

    @Test
    fun theAlert_neverShowsThePathOrToken() {
        grant()
        val notifier = AndroidSyncNotifier(context)
        notifier.linksFlagged(
            listOf(
                phishing(1, "https://my_bank-login.com/reset/7f3a9c-user-token"),
                phishing(2, "https:///only/a/path/token123"),
            ),
        )
        eventually(mapOf(1L to "Don't open it: my_bank-login.com", 2L to "Don't open it. Tap to see which link.")) { alerts() }
    }

    @Test
    fun channels_quietForSyncs_loudForAlerts() {
        AndroidSyncNotifier(context)
        assertEquals(NotificationManager.IMPORTANCE_LOW, system.getNotificationChannel(AndroidSyncNotifier.SYNC_CHANNEL).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, system.getNotificationChannel(AndroidSyncNotifier.ALERT_CHANNEL).importance)
    }

    @Test
    fun nothingChecked_orNothingFlagged_showsNothing() {
        grant()
        val notifier = AndroidSyncNotifier(context)
        notifier.syncFinished(SyncOutcome(checked = 0, phishing = emptyList()))
        notifier.linksFlagged(emptyList())
        Thread.sleep(1_000)
        assertFalse(system.activeNotifications.any())
    }
}
