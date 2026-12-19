package com.example.url_checker.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** What the app may do about the notification permission right now. */
enum class NotificationAccess {
    GRANTED,
    /** Android will still show its dialog. */
    CAN_ASK,
    /** Refused twice: Android no longer shows the dialog, only the system settings can turn it on. */
    BLOCKED,
}

/**
 * Plain function, so every case is tested without a device.
 * Before the first ask and after two refusals Android gives the same answer ([showRationale] false),
 * so [askedBefore] (saved in DataStore) tells the two apart.
 */
fun notificationAccess(granted: Boolean, askedBefore: Boolean, showRationale: Boolean): NotificationAccess = when {
    granted -> NotificationAccess.GRANTED
    !askedBefore || showRationale -> NotificationAccess.CAN_ASK
    else -> NotificationAccess.BLOCKED
}

/** Reads the three answers from Android. Below Android 13 the permission is granted at install time. */
fun notificationAccess(activity: Activity, askedBefore: Boolean): NotificationAccess =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) NotificationAccess.GRANTED
    else notificationAccess(
        granted = hasNotificationPermission(activity),
        askedBefore = askedBefore,
        showRationale = activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
    )

/**
 * When [needed] becomes true (a check got queued), first explains why in our own dialog, and only
 * on "Allow" shows Android's permission dialog. Asking at that moment makes the reason obvious.
 *
 * Asks at most once per screen visit, and never once Android has blocked the dialog. If the user says
 * no, nothing breaks: new answers are still marked on the home screen, and Settings can ask again.
 */
@Composable
fun AskForNotificationsWhen(needed: Boolean, askedBefore: Boolean, onAsked: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return // granted at install time
    val activity = LocalActivity.current ?: return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var shownThisVisit by rememberSaveable { mutableStateOf(false) }
    var showRationale by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(needed) {
        if (needed && !shownThisVisit && notificationAccess(activity, askedBefore) == NotificationAccess.CAN_ASK) {
            shownThisVisit = true
            showRationale = true
        }
    }

    if (showRationale) {
        NotificationRationaleDialog(
            onAllow = {
                showRationale = false
                onAsked()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onNotNow = { showRationale = false },
        )
    }
}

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

fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
