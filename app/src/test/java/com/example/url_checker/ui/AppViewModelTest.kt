package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import com.example.url_checker.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val links = FakeLinkCheckRepository()
    private val answered = Settings(consentAsked = true)

    // viewModelScope runs on the Main dispatcher, which does not exist in a plain JVM test.
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun sharedLink_isCheckedOnce_andItsResultOpens() {
        val handle = SavedStateHandle()
        val vm = AppViewModel(FakeSettingsRepository(answered), links, handle)

        vm.onShared("look at https://example.com")

        assertEquals(listOf("look at https://example.com"), links.submitted)
        assertEquals(7L, vm.openCheckId.value)
        assertNull(handle.get<String>("pending_share")) // so a new ViewModel would not check it again
        vm.onCheckOpened()
        assertNull(vm.openCheckId.value)
    }

    @Test
    fun sharedLink_waitsForTheConsentAnswer() {
        val settings = FakeSettingsRepository(Settings(consentAsked = false))
        val vm = AppViewModel(settings, links, SavedStateHandle())

        vm.onShared("https://example.com")
        assertEquals(emptyList<String>(), links.submitted)

        vm.completeConsent(allowCloud = true)
        assertEquals(listOf("https://example.com"), links.submitted)
    }

    @Test
    fun shareNotCheckedBeforeTheAppWasKilled_isCheckedAfterTheRestart() {
        // The handle Android rebuilds after process death still holds the share.
        val restored = SavedStateHandle(mapOf("pending_share" to "https://example.com"))
        AppViewModel(FakeSettingsRepository(answered), links, restored)
        assertEquals(listOf("https://example.com"), links.submitted)
    }
}
