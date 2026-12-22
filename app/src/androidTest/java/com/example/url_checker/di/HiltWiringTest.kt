package com.example.url_checker.di

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.Verdict
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * The app's real Hilt graph (Room, DataStore, repository, scheduler) with only the internet swapped
 * for [FakeNetworkModule]. Checks that the pieces are wired together and that the cloud gets only
 * the stripped link.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class HiltWiringTest {

    @get:Rule val hilt = HiltAndroidRule(this)

    @Inject lateinit var repository: LinkCheckRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var cloud: FakeCloud

    @Before
    fun setUp() {
        // The repository needs the scheduler, which needs WorkManager. LinkGuardApp sets it up in the
        // app, here the test version does, and it runs no real background work.
        WorkManagerTestInitHelper.initializeTestWorkManager(InstrumentationRegistry.getInstrumentation().targetContext)
        hilt.inject()
    }

    @After
    fun tearDown() = runBlocking {
        repository.clearHistory()
        settings.setCloudConsent(false)
    }

    @Test
    fun approvedLink_goesThroughTheRealRepository_andOnlyTheStrippedLinkReachesTheCloud() = runBlocking {
        settings.completeConsent(allowCloud = true)
        settings.setAskBeforeCloud(false)

        val id = repository.submit("Your parcel: https://bit.ly/abc?phone=0722123456", CheckSource.SHARE_SHEET).single()
        val answered = withTimeout(5_000) {
            repository.check(id).filterNotNull().first { it.decidedBy == DecidedBy.CLOUD }
        }

        assertEquals(listOf("https://bit.ly/abc"), cloud.sent)
        assertEquals(Verdict.PHISHING, answered.verdict)
    }
}
