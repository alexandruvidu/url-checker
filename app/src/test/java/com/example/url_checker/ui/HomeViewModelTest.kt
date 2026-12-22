package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val repository = FakeLinkCheckRepository()

    // viewModelScope runs on the Main dispatcher, which does not exist in a plain JVM test.
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun draft_survivesProcessDeath() {
        val handle = SavedStateHandle()
        HomeViewModel(repository, handle).onDraftChange("half typed https://exa")

        // After process death Android rebuilds the handle from the saved values, and a new ViewModel is created.
        val restored = SavedStateHandle(mapOf("draft" to handle.get<String>("draft")))
        assertEquals("half typed https://exa", HomeViewModel(repository, restored).uiState.value.draft)
    }

    @Test
    fun check_withALink_opensTheResult_andClearsTheDraft() = runTest {
        val vm = HomeViewModel(repository, SavedStateHandle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.onDraftChange("look at https://example.com")
        vm.check()

        assertEquals(7L, vm.uiState.value.openCheckId)
        assertEquals("", vm.uiState.value.draft)

        vm.onCheckOpened()
        assertNull(vm.uiState.value.openCheckId)
    }

    @Test
    fun check_withoutALink_showsAnError_andKeepsTheText() = runTest {
        val vm = HomeViewModel(repository, SavedStateHandle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.onDraftChange("no link here")
        vm.check()

        assertTrue(vm.uiState.value.noUrlFound)
        assertEquals("no link here", vm.uiState.value.draft)
        assertNull(vm.uiState.value.openCheckId)
    }
}
