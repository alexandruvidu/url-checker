package com.example.url_checker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.url_checker.data.CheckSource
import com.example.url_checker.ui.AppViewModel
import com.example.url_checker.ui.ConsentScreen
import com.example.url_checker.ui.HomeScreen
import com.example.url_checker.ui.HomeViewModel
import com.example.url_checker.ui.ResultScreen
import com.example.url_checker.ui.ResultViewModel
import com.example.url_checker.ui.SettingsScreen
import com.example.url_checker.ui.StatsScreen
import com.example.url_checker.ui.StatsViewModel
import com.example.url_checker.ui.theme.UrlCheckerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Text shared from SMS / WhatsApp / Mail via the share sheet (only on first creation).
        val sharedText = if (savedInstanceState == null) intent.sharedText() else null
        val repository = (application as LinkGuardApp).container.linkCheckRepository

        setContent {
            UrlCheckerTheme {
                val app: AppViewModel = viewModel(factory = AppViewModel.Factory)
                val loaded by app.settings.collectAsStateWithLifecycle()
                // DataStore answers in a few milliseconds. Until then show an empty screen,
                // so a user who already answered never sees the consent screen flash.
                val settings = loaded ?: return@UrlCheckerTheme Box(Modifier.fillMaxSize())

                val nav = rememberNavController()
                // A link shared before the consent screen was answered waits until it is.
                // rememberSaveable, so it is not lost if the phone is rotated on the consent screen.
                var pendingShare by rememberSaveable { mutableStateOf(sharedText) }

                LaunchedEffect(settings.consentAsked) {
                    val text = pendingShare
                    if (settings.consentAsked && text != null) {
                        pendingShare = null
                        val ids = repository.submit(text, CheckSource.SHARE_SHEET)
                        ids.firstOrNull()?.let { nav.navigate("result/$it") }
                    }
                }

                val start = remember { if (settings.consentAsked) "home" else "consent" }
                NavHost(nav, startDestination = start) {
                    composable("consent") {
                        ConsentScreen(onChoice = { allow ->
                            app.completeConsent(allow)
                            nav.navigate("home") { popUpTo("consent") { inclusive = true } }
                        })
                    }
                    composable("home") {
                        val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
                        val home by vm.uiState.collectAsStateWithLifecycle()
                        // Open the result of a new check once, then tell the ViewModel it was handled.
                        LaunchedEffect(home.openCheckId) {
                            home.openCheckId?.let {
                                nav.navigate("result/$it")
                                vm.onCheckOpened()
                            }
                        }
                        HomeScreen(
                            state = home,
                            onDraftChange = vm::onDraftChange,
                            onCheck = vm::check,
                            onRetry = vm::retryPending,
                            onClearHistory = vm::clearHistory,
                            onOpenCheck = { nav.navigate("result/$it") },
                            onOpenSettings = { nav.navigate("settings") },
                            onOpenStats = { nav.navigate("stats") },
                        )
                    }
                    composable("result/{id}") {
                        val vm: ResultViewModel = viewModel(factory = ResultViewModel.Factory)
                        val result by vm.uiState.collectAsStateWithLifecycle()
                        if (result.loading) {
                            Box(Modifier.fillMaxSize()) // Room answers in a few milliseconds.
                        } else {
                            ResultScreen(
                                check = result.check,
                                settings = result.settings,
                                onBack = { nav.popBackStack() },
                                onRetry = vm::retryPending,
                                onApproveCloud = vm::approveCloud,
                                onDeclineCloud = vm::declineCloud,
                            )
                        }
                    }
                    composable("stats") {
                        val vm: StatsViewModel = viewModel(factory = StatsViewModel.Factory)
                        val stats by vm.stats.collectAsStateWithLifecycle()
                        stats?.let { StatsScreen(it, onBack = { nav.popBackStack() }) }
                    }
                    composable("settings") {
                        SettingsScreen(
                            s = settings,
                            onCloudConsentChange = app::setCloudConsent,
                            onAskBeforeCloudChange = app::setAskBeforeCloud,
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}

private fun Intent.sharedText(): String? =
    if (action == Intent.ACTION_SEND && type?.startsWith("text/") == true)
        getStringExtra(Intent.EXTRA_TEXT)
    else null
