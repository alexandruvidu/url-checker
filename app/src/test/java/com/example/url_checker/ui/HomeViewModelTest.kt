package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.UrlCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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

    /** Pretends to save every text with "http" in it as check number 7. */
    private class FakeRepository : LinkCheckRepository {
        val submitted = mutableListOf<String>()
        override val history: Flow<List<UrlCheck>> = flowOf(emptyList())
        override fun check(id: Long): Flow<UrlCheck?> = flowOf(null)
        override suspend fun submit(text: String, source: CheckSource): List<Long> {
            submitted += text
            return if ("http" in text) listOf(7L) else emptyList()
        }
        override suspend fun approveCloud(id: Long) {}
        override suspend fun declineCloud(id: Long) {}
        override suspend fun retryPending() = true
        override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> = emptyList()
        override suspend fun markSeen(id: Long) {}
        override suspend fun clearHistory() {}
    }

    private val repository = FakeRepository()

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
