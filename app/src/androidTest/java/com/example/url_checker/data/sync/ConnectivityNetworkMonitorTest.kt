package com.example.url_checker.data.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.url_checker.MainActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on a real device or emulator with internet, and switches airplane mode on and off,
 * the same thing that exposed the fake "Cloud" verdict in the M1 stress test.
 *
 * The app's screen is kept open during each test: newer Android versions block the network for
 * apps in the background, and the monitor (correctly) reports that as offline.
 * That screen is built by Hilt, so this is a @HiltAndroidTest, and WorkManager is the test version.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ConnectivityNetworkMonitorTest {

    @get:Rule val hilt = HiltAndroidRule(this)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var monitor: ConnectivityNetworkMonitor
    private lateinit var screen: ActivityScenario<MainActivity>

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command).close()
    }

    /** Airplane mode, plus Wi-Fi and mobile data off, since Android can keep Wi-Fi on in airplane mode. */
    private fun goOffline() {
        shell("cmd connectivity airplane-mode enable")
        shell("svc wifi disable")
        shell("svc data disable")
    }

    private fun goOnline() {
        shell("cmd connectivity airplane-mode disable")
        shell("svc wifi enable")
        shell("svc data enable")
    }

    @Before
    fun setUp(): Unit = runBlocking {
        // Without the INTERNET permission Android reports every network as blocked, so there is
        // nothing to test. The permission comes with the cloud checks (#4).
        assumeTrue(
            "needs the INTERNET permission",
            context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED,
        )
        // A previous test may have just left airplane mode: wait until Android has validated the
        // network again, so each test starts from "online".
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        screen = ActivityScenario.launch(MainActivity::class.java)
        goOnline()
        ConnectivityNetworkMonitor(context).use { waiter ->
            withTimeout(60_000) { waiter.isOnline.first { it } }
        }
        monitor = ConnectivityNetworkMonitor(context)
    }

    @After
    fun tearDown() {
        if (!::monitor.isInitialized) return // skipped
        goOnline()
        monitor.close()
        screen.close()
    }

    @Test
    fun startsOnline_goesOfflineInAirplaneMode_andComesBack(): Unit = runBlocking {
        // Already correct when created: no waiting for the first callback.
        assertTrue("the device needs internet for this test", monitor.isOnline.value)

        goOffline()
        withTimeout(20_000) { monitor.isOnline.first { !it } }

        goOnline()
        // Coming back takes longer: Android has to validate the network again.
        withTimeout(60_000) { monitor.isOnline.first { it } }
    }

    @Test
    fun aNewMonitor_inAirplaneMode_startsOffline(): Unit = runBlocking {
        goOffline()
        withTimeout(20_000) { monitor.isOnline.first { !it } }
        // Android's own answer lags the callback by a moment, so wait until it agrees too.
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        withTimeout(20_000) { while (connectivity.activeNetwork != null) delay(200) }
        ConnectivityNetworkMonitor(context).use { fresh ->
            assertTrue(!fresh.isOnline.value)
        }
    }
}
