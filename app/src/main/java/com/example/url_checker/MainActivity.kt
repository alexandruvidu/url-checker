package com.example.url_checker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.ui.AppViewModel
import com.example.url_checker.ui.AskForNotificationsWhen
import com.example.url_checker.ui.ConsentRoute
import com.example.url_checker.ui.ConsentScreen
import com.example.url_checker.ui.HomeRoute
import com.example.url_checker.ui.HomeScreen
import com.example.url_checker.ui.HomeViewModel
import com.example.url_checker.ui.ResultRoute
import com.example.url_checker.ui.ResultScreen
import com.example.url_checker.ui.ResultViewModel
import com.example.url_checker.ui.SettingsRoute
import com.example.url_checker.ui.SettingsScreen
import com.example.url_checker.ui.notificationAccessState
import com.example.url_checker.ui.openNotificationSettings
import com.example.url_checker.ui.rememberNotificationRequest
import com.example.url_checker.ui.StatsRoute
import com.example.url_checker.ui.StatsScreen
import com.example.url_checker.ui.StatsViewModel
import com.example.url_checker.ui.theme.UrlCheckerTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val app: AppViewModel by viewModels()

    // Hilt fills it in super.onCreate().
    @Inject lateinit var repository: LinkCheckRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Text shared from SMS / WhatsApp / Mail via the share sheet. Only on first creation,
        // so the same share is not checked again after a rotation.
        if (savedInstanceState == null) app.onShared(intent.sharedText())
        setContent {
            UrlCheckerTheme {
                val loaded by app.settings.collectAsStateWithLifecycle()
                // DataStore answers in a few milliseconds. Until then show an empty screen,
                // so a user who already answered never sees the consent screen flash.
                val settings = loaded ?: return@UrlCheckerTheme Box(Modifier.fillMaxSize())

                val nav = rememberNavController()
                val pendingShare by app.pendingShare.collectAsStateWithLifecycle()

                // A link shared before the consent screen was answered waits until it is.
                LaunchedEffect(settings.consentAsked, pendingShare) {
                    val text = pendingShare
                    if (settings.consentAsked && text != null) {
                        val ids = repository.submit(text, CheckSource.SHARE_SHEET)
                        ids.firstOrNull()?.let { nav.navigate(ResultRoute(it)) }
                        // Cleared only at the end: clearing it changes the key above, which would
                        // cancel this effect in the middle of the check.
                        app.onShareHandled()
                    }
                }

                val start: Any = remember { if (settings.consentAsked) HomeRoute else ConsentRoute }
                NavHost(nav, startDestination = start) {
                    composable<ConsentRoute> {
                        ConsentScreen(onChoice = { allow ->
                            app.completeConsent(allow)
                            nav.navigate(HomeRoute) { popUpTo<ConsentRoute> { inclusive = true } }
                        })
                    }
                    composable<HomeRoute> {
                        val vm: HomeViewModel = hiltViewModel()
                        val home by vm.uiState.collectAsStateWithLifecycle()
                        // Open the result of a new check once, then tell the ViewModel it was handled.
                        LaunchedEffect(home.openCheckId) {
                            home.openCheckId?.let {
                                nav.navigate(ResultRoute(it))
                                vm.onCheckOpened()
                            }
                        }
                        HomeScreen(
                            state = home,
                            onDraftChange = vm::onDraftChange,
                            onCheck = vm::check,
                            onRetry = vm::retryPending,
                            onClearHistory = vm::clearHistory,
                            onOpenCheck = { nav.navigate(ResultRoute(it)) },
                            onOpenSettings = { nav.navigate(SettingsRoute) },
                            onOpenStats = { nav.navigate(StatsRoute) },
                        )
                    }
                    composable<ResultRoute> {
                        val vm: ResultViewModel = hiltViewModel()
                        val result by vm.uiState.collectAsStateWithLifecycle()
                        // A queued check will be answered in the background, so this is when a notification makes sense.
                        AskForNotificationsWhen(
                            needed = result.check?.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE,
                            askedBefore = settings.notificationsAsked,
                            onAsked = app::onNotificationsAsked,
                        )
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
                    composable<StatsRoute> {
                        val vm: StatsViewModel = hiltViewModel()
                        val stats by vm.stats.collectAsStateWithLifecycle()
                        stats?.let { StatsScreen(it, onBack = { nav.popBackStack() }) }
                    }
                    composable<SettingsRoute> {
                        val context = LocalContext.current
                        val requestNotifications = rememberNotificationRequest(app::onNotificationsAsked)
                        SettingsScreen(
                            s = settings,
                            notifications = notificationAccessState(settings.notificationsAsked),
                            onCloudConsentChange = app::setCloudConsent,
                            onAskBeforeCloudChange = app::setAskBeforeCloud,
                            onAllowNotifications = requestNotifications,
                            onOpenNotificationSettings = { openNotificationSettings(context) },
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
            }
        }
    }

    // singleTop: a share while the app is already on top arrives here instead of opening a second copy.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        app.onShared(intent.sharedText())
    }
}

private fun Intent.sharedText(): String? =
    if (action == Intent.ACTION_SEND && type?.startsWith("text/") == true)
        getStringExtra(Intent.EXTRA_TEXT)
    else null
