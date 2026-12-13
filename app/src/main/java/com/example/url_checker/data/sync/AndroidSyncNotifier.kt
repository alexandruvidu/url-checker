package com.example.url_checker.data.sync

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.url_checker.R
import com.example.url_checker.data.UrlCheck

/**
 * Shows the background results as notifications, in two channels so the user can turn them off separately:
 * "Background checks" (quiet) for finished syncs, and "Phishing alerts" (pops up) for links flagged later.
 *
 * If the user has not allowed notifications (Android 13+) or turned them off, nothing is shown and the
 * result is still saved: the history shows it the next time the app is opened.
 */
class AndroidSyncNotifier(context: Context) : SyncNotifier {

    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    init {
        // Creating a channel that already exists does nothing, so this is safe on every start.
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(SYNC_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(this.context.getString(R.string.channel_sync_name))
                    .setDescription(this.context.getString(R.string.channel_sync_description))
                    .build(),
                NotificationChannelCompat.Builder(ALERT_CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(this.context.getString(R.string.channel_alert_name))
                    .setDescription(this.context.getString(R.string.channel_alert_description))
                    .build(),
            ),
        )
    }

    /**
     * The summary has one fixed id, so a newer sync replaces the older summary. That is fine because
     * it never carries the only warning: each phishing link also gets its own alert, see [alert].
     */
    override fun syncFinished(outcome: SyncOutcome) {
        if (outcome.checked == 0) return
        val res = context.resources
        val text = if (outcome.phishing.isNotEmpty()) {
            res.getQuantityString(R.plurals.sync_phishing, outcome.phishing.size, outcome.phishing.size)
        } else {
            context.getString(R.string.sync_none_phishing)
        }
        show(
            null,
            SYNC_NOTIFICATION_ID,
            NotificationCompat.Builder(context, SYNC_CHANNEL)
                .setContentTitle(res.getQuantityString(R.plurals.sync_title, outcome.checked, outcome.checked))
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true),
        )
        outcome.phishing.forEach { alert(it, R.string.alert_sync_title) }
    }

    override fun linksFlagged(checks: List<UrlCheck>) {
        checks.forEach { alert(it, R.string.alert_flagged_title) }
    }

    /**
     * One alert per check (tagged with its id), so a new alert never replaces an older one the user
     * has not seen. Posting again for the same check only updates it, silently.
     */
    private fun alert(check: UrlCheck, title: Int) {
        val domain = domainOf(check.sanitizedUrl)
        val text = if (domain != null) context.getString(R.string.alert_text, domain)
        else context.getString(R.string.alert_text_no_domain)
        show(
            ALERT_TAG_PREFIX + check.id,
            ALERT_NOTIFICATION_ID,
            NotificationCompat.Builder(context, ALERT_CHANNEL)
                .setContentTitle(context.getString(title))
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setOnlyAlertOnce(true),
        )
    }

    /** True if Android will actually show our notifications. */
    fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && manager.areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission") // checked in canNotify()
    private fun show(tag: String?, id: Int, builder: NotificationCompat.Builder) {
        if (!canNotify()) return
        val notification = builder
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        manager.notify(tag, id, notification)
    }

    /** Tapping the notification opens the app, where the history shows the new verdicts. */
    private fun openApp(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val SYNC_CHANNEL = "background_checks"
        const val ALERT_CHANNEL = "phishing_alerts"
        /** The sync summary: a newer one replaces the older one instead of piling up. */
        const val SYNC_NOTIFICATION_ID = 1
        /** Alerts are told apart by their tag ([ALERT_TAG_PREFIX] + check id), so they never replace each other. */
        const val ALERT_NOTIFICATION_ID = 2
        const val ALERT_TAG_PREFIX = "phishing-"
    }
}
