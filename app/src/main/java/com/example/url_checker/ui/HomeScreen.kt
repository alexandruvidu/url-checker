package com.example.url_checker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.url_checker.R
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.FakeUrlChecker
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import com.example.url_checker.ui.components.CheckRow
import com.example.url_checker.ui.theme.UrlCheckerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onDraftChange: (String) -> Unit,
    onCheck: () -> Unit,
    onRetry: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenCheck: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
) {
    val pending = state.history.count { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }
    val unseen = state.history.count { !it.seen }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Link Guard") },
                actions = {
                    IconButton(onClick = onOpenStats) { Icon(Icons.AutoMirrored.Filled.List, "Statistics") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Settings") }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Paste a message or a link. Only the link is checked — the message text never leaves your phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = onDraftChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Message or URL") },
                        placeholder = { Text("e.g. Coletul tău e blocat: http://...") },
                        minLines = 2,
                        maxLines = 5,
                        isError = state.noUrlFound,
                        supportingText = if (state.noUrlFound) {
                            { Text("No link found in this text") }
                        } else null,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onCheck,
                        enabled = state.draft.isNotBlank() && !state.isChecking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Search, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Check link")
                    }
                }
            }

            item { StatusCard(state.history, pending, unseen, onRetry, onOpenStats) }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Recent checks",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.history.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) { Text("Clear") }
                    }
                }
            }

            if (state.history.isEmpty()) {
                item {
                    Text(
                        "Nothing checked yet. Tip: in SMS, WhatsApp or Mail, long-press a message → Share → Link Guard.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.history, key = { it.id }) { check ->
                CheckRow(check) { onOpenCheck(check.id) }
                HorizontalDivider(Modifier.padding(start = 72.dp))
            }
        }
    }
}

@Composable
private fun StatusCard(history: List<UrlCheck>, pending: Int, unseen: Int, onRetry: () -> Unit, onOpenStats: () -> Unit) {
    val total = history.size
    val phishing = history.count { it.verdict == Verdict.PHISHING }
    val cloud = history.count { it.decidedBy == DecidedBy.CLOUD }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                Stat("$total", "checked")
                Stat("$phishing", "phishing")
                Stat(if (total == 0) "–" else "${cloud * 100 / total}%", "sent to cloud")
            }
            TextButton(onClick = onOpenStats, modifier = Modifier.align(Alignment.End)) {
                Text("See all statistics")
            }
            // Shown with or without the notification permission, so a denied permission loses nothing.
            if (unseen > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Notifications, null, Modifier.padding(end = 8.dp))
                    Text(
                        pluralStringResource(R.plurals.home_unseen, unseen, unseen),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (pending > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, null, Modifier.padding(end = 8.dp))
                    Text(
                        "$pending link(s) still need a cloud check.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    UrlCheckerTheme(dynamicColor = false) {
        HomeScreen(HomeUiState(history = FakeUrlChecker.sampleHistory()), {}, {}, {}, {}, {}, {}, {})
    }
}
