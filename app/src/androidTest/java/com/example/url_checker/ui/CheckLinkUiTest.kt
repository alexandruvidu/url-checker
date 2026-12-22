package com.example.url_checker.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.url_checker.MainActivity
import com.example.url_checker.data.LinkCheckRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/** The whole app on screen, like a user: paste a link on Home, tap Check link, read the verdict. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class CheckLinkUiTest {

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    // Empty: the activity is started in setUp, after WorkManager is ready.
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var repository: LinkCheckRepository
    private lateinit var screen: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(InstrumentationRegistry.getInstrumentation().targetContext)
        hilt.inject()
        screen = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        screen.close()
        runBlocking { repository.clearHistory() }
    }

    @Test
    fun pastedLink_isChecked_andItsVerdictShows() {
        // The settings survive between tests, so the consent screen may or may not come first.
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Check link")).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("On-device only")).fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodes(hasText("On-device only")).fetchSemanticsNodes().isNotEmpty()) {
            // The buttons are below the fold, and a test click only lands on what is on screen.
            compose.onNodeWithText("On-device only").performScrollTo().performClick()
        }

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Message or URL")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Message or URL").performTextInput("Your account: https://example.com/")
        compose.onNodeWithText("Check link").performClick()

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Looks safe")).fetchSemanticsNodes().isNotEmpty() }
        // The result screen shows the link that was found in the message.
        assertTrue(compose.onAllNodes(hasText("https://example.com/")).fetchSemanticsNodes().isNotEmpty())
    }
}
