package com.example.url_checker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.url_checker.data.Settings
import com.example.url_checker.ui.theme.UrlCheckerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    s: Settings,
    notifications: NotificationAccess,
    onCloudConsentChange: (Boolean) -> Unit,
    onAskBeforeCloudChange: (Boolean) -> Unit,
    onAllowNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionHeader("Privacy")
            ListItem(
                headlineContent = { Text("Cloud second opinion") },
                supportingContent = {
                    Text(
                        "When the on-device model is unsure, or the link is shortened, send the link " +
                            "(without parameters) to our server. Message text is never sent.",
                    )
                },
                trailingContent = {
                    Switch(checked = s.cloudConsent, onCheckedChange = onCloudConsentChange)
                },
            )
            ListItem(
                headlineContent = { Text("Ask before each cloud check") },
                supportingContent = {
                    Text("Show exactly what was cut from the link and what would be sent, and wait for your OK.")
                },
                trailingContent = {
                    Switch(
                        checked = s.askBeforeCloud,
                        enabled = s.cloudConsent,
                        onCheckedChange = onAskBeforeCloudChange,
                    )
                },
            )
            HorizontalDivider()

            // The way back after saying no to the notification permission.
            SectionHeader("Notifications")
            ListItem(
                headlineContent = { Text("Allow notifications") },
                supportingContent = {
                    Text(
                        when (notifications) {
                            NotificationAccess.GRANTED ->
                                "On. LinkGuard tells you when a waiting link is checked, and warns you if a " +
                                    "link you checked turns out to be phishing."
                            NotificationAccess.ALERTS_OFF ->
                                "On, but phishing alerts are off in the system settings, so LinkGuard can't " +
                                    "warn you if a link you checked turns out to be phishing."
                            NotificationAccess.CAN_ASK ->
                                "Off. Turn them on to hear when a waiting link is checked, and when a link " +
                                    "you checked turns out to be phishing. New answers are always marked on " +
                                    "the home screen."
                            NotificationAccess.BLOCKED ->
                                // Also the text below Android 13, where the app never had a dialog to show.
                                "Off. You can turn them on in the system settings. New answers are still " +
                                    "marked on the home screen."
                        },
                    )
                },
                trailingContent = {
                    when (notifications) {
                        NotificationAccess.GRANTED -> {}
                        NotificationAccess.CAN_ASK -> TextButton(onClick = onAllowNotifications) { Text("Allow") }
                        NotificationAccess.ALERTS_OFF, NotificationAccess.BLOCKED ->
                            TextButton(onClick = onOpenNotificationSettings) { Text("Open settings") }
                    }
                },
            )
            HorizontalDivider()

            SectionHeader("Detection")
            ListItem(
                headlineContent = { Text("On-device model") },
                supportingContent = { Text("urlbert-tiny · ONNX Runtime") },
            )
            ListItem(
                headlineContent = { Text("Confidence thresholds") },
                supportingContent = {
                    Text(
                        "Safe below ${(s.lowThreshold * 100).toInt()}%, phishing above " +
                            "${(s.highThreshold * 100).toInt()}%. Everything in between goes to the cloud. " +
                            "Chosen on a validation set to keep the on-device error under 1%.",
                    )
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    UrlCheckerTheme(dynamicColor = false) { SettingsScreen(Settings(), NotificationAccess.BLOCKED, {}, {}, {}, {}, {}) }
}
