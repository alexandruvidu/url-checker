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
import java.net.URI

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

    override fun syncFinished(outcome: SyncOutcome) {
        if (outcome.checked == 0) return
        val res = context.resources
        val text = if (outcome.phishing > 0) {
            res.getQuantityString(R.plurals.sync_phishing, outcome.phishing, outcome.phishing)
        } else {
            context.getString(R.string.sync_none_phishing)
        }
        show(
            SYNC_NOTIFICATION_ID,
            NotificationCompat.Builder(context, SYNC_CHANNEL)
                .setContentTitle(res.getQuantityString(R.plurals.sync_title, outcome.checked, outcome.checked))
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_LOW),
        )
    }

    override fun linksFlagged(checks: List<UrlCheck>) {
        if (checks.isEmpty()) return
        // Only the domain, never the full link: notifications can show on the lock screen.
        val hosts = checks.map { host(it.sanitizedUrl) }.distinct().joinToString()
        show(
            ALERT_NOTIFICATION_ID,
            NotificationCompat.Builder(context, ALERT_CHANNEL)
                .setContentTitle(context.resources.getQuantityString(R.plurals.flagged_title, checks.size, checks.size))
                .setContentText(context.getString(R.string.flagged_text, hosts))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS),
        )
    }

    /** True if Android will actually show our notifications. */
    fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && manager.areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission") // checked in canNotify()
    private fun show(id: Int, builder: NotificationCompat.Builder) {
        if (!canNotify()) return
        val notification = builder
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    /** Tapping the notification opens the app, where the history shows the new verdicts. */
    private fun openApp(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun host(url: String): String = runCatching { URI(url).host }.getOrNull() ?: url

    companion object {
        const val SYNC_CHANNEL = "background_checks"
        const val ALERT_CHANNEL = "phishing_alerts"
        // One id each: a newer notification replaces the older one instead of piling up.
        const val SYNC_NOTIFICATION_ID = 1
        const val ALERT_NOTIFICATION_ID = 2
    }
}
