package com.example.url_checker.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.url_checker.data.sync.AndroidSyncNotifier
import kotlinx.coroutines.delay

/** What the app may do about the notification permission right now. */
enum class NotificationAccess {
    GRANTED,
    /** Notifications are on, but the user turned off the phishing alerts channel in the system settings. */
    ALERTS_OFF,
    /** Android will still show its dialog. */
    CAN_ASK,
    /** Refused twice: Android no longer shows the dialog, only the system settings can turn it on. */
    BLOCKED,
}

/**
 * Plain function, so every case is tested without a device.
 * Before the first ask and after two refusals Android gives the same answer ([showRationale] false),
 * so [askedBefore] (saved in DataStore once the user really answered the dialog) tells the two apart.
 */
fun notificationAccess(
    granted: Boolean,
    askedBefore: Boolean,
    showRationale: Boolean,
    alertsOn: Boolean = true,
): NotificationAccess = when {
    granted && !alertsOn -> NotificationAccess.ALERTS_OFF
    granted -> NotificationAccess.GRANTED
    !askedBefore || showRationale -> NotificationAccess.CAN_ASK
    else -> NotificationAccess.BLOCKED
}

/**
 * Reads the answers from Android. "Granted" also needs notifications switched on for the app,
 * so turning them off in the system settings counts as off. Below Android 13 there is no dialog,
 * so off there always means BLOCKED (only the system settings can turn them on).
 *
 * Only the phishing alerts channel is checked: it carries the warnings, while the background checks
 * channel is low importance and the home screen marks those answers anyway. A channel that was not
 * created yet counts as on.
 */
fun notificationAccess(activity: Activity, askedBefore: Boolean): NotificationAccess {
    val manager = NotificationManagerCompat.from(activity)
    val alertsOn = manager.getNotificationChannelCompat(AndroidSyncNotifier.ALERT_CHANNEL)
        ?.importance != NotificationManagerCompat.IMPORTANCE_NONE
    val canShowDialog = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    return notificationAccess(
        granted = manager.areNotificationsEnabled(),
        askedBefore = askedBefore || !canShowDialog,
        showRationale = canShowDialog &&
            activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
        alertsOn = alertsOn,
    )
}

/**
 * The current [NotificationAccess], read again every time the app comes back to the front,
 * for example after the permission dialog or after the user changed it in the system settings.
 */
@Composable
fun notificationAccessState(askedBefore: Boolean): NotificationAccess {
    val activity = LocalActivity.current ?: return NotificationAccess.GRANTED
    var access by remember { mutableStateOf(notificationAccess(activity, askedBefore)) }
    LifecycleResumeEffect(askedBefore) {
        access = notificationAccess(activity, askedBefore)
        onPauseOrDispose { }
    }
    return access
}

/**
 * Shows Android's permission dialog and remembers that the user answered it. Does nothing below Android 13.
 *
 * Only a real answer counts. Closing the dialog (back or a tap outside) is not a refusal, and Android
 * still shows no rationale after it, so saving the flag then would read as BLOCKED after a dialog the
 * user never answered. The first refusal always turns the rationale on, so the flag is saved then.
 *
 * Known gap: someone who refused twice before this flag existed never gets it, because Android
 * no longer shows the dialog. For them Allow does nothing, and the system settings are the way back.
 */
@Composable
fun rememberNotificationRequest(onAsked: () -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted || activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true) {
            onAsked()
        }
    }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** Opens LinkGuard's notification page in the system settings, the only way back once Android blocks the dialog. */
fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

/**
 * When [needed] stays true for [ASK_DELAY_MS] (a check is still queued), first explains why in our own dialog, and only
 * on "Allow" shows Android's permission dialog. Asking at that moment makes the reason obvious.
 *
 * Asks at most once per screen visit, and never once Android has blocked the dialog. If the user says
 * no, nothing breaks: new answers are still marked on the home screen, and Settings can ask again.
 */
@Composable
fun AskForNotificationsWhen(needed: Boolean, askedBefore: Boolean, onAsked: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return // granted at install time
    val activity = LocalActivity.current ?: return
    val requestPermission = rememberNotificationRequest(onAsked)
    var shownThisVisit by rememberSaveable { mutableStateOf(false) }
    var showRationale by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(needed) {
        if (!needed) return@LaunchedEffect
        // Online the link also counts as queued while the call runs, and the answer usually comes within
        // a second. If it does, needed turns false and this effect is cancelled before asking. On slow
        // mobile data a call can take longer, and then the dialog still shows just before the answer.
        // Only a real "sending" state would fix that, and it is not worth it for this dialog.
        delay(ASK_DELAY_MS)
        if (!shownThisVisit && notificationAccess(activity, askedBefore) == NotificationAccess.CAN_ASK) {
            shownThisVisit = true
            showRationale = true
        }
    }

    if (showRationale) {
        NotificationRationaleDialog(
            onAllow = {
                showRationale = false
                requestPermission()
            },
            onNotNow = { showRationale = false },
        )
    }
}

/** How long a link has to stay queued before we ask, so an online answer does not trigger the dialog. */
private const val ASK_DELAY_MS = 3_000L

@Composable
private fun NotificationRationaleDialog(onAllow: () -> Unit, onNotNow: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNotNow,
        icon = { Icon(Icons.Filled.Notifications, null) },
        title = { Text("Get told when this link is checked?") },
        text = {
            Text(
                "This link is waiting for the cloud check. With notifications, LinkGuard tells you when " +
                    "the answer comes in, and warns you if a link you checked turns out to be phishing. " +
                    "Only the domain is shown on the lock screen.\n\n" +
                    "If you say no, new answers are still marked on the home screen.",
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow") } },
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now") } },
    )
}
