package com.example.url_checker.ui

import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.Verdict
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {

    // viewModelScope runs on the Main dispatcher, which does not exist in a plain JVM test.
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun isNull_untilSomeoneWatches() {
        // Null means "still loading", so the screen never flashes "no checks yet".
        assertNull(StatsViewModel(FakeLinkCheckRepository(FakeLinkCheckRepository.check(1))).stats.value)
    }

    @Test
    fun countsTheHistory_andFollowsItsChanges() = runTest {
        val repository = FakeLinkCheckRepository(
            FakeLinkCheckRepository.check(1),
            FakeLinkCheckRepository.check(2, DecidedBy.CLOUD, Verdict.PHISHING, EscalationReason.SHORTENER),
        )
        val vm = StatsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.stats.collect {} }

        val stats = vm.stats.value!!
        assertEquals(2, stats.total)
        assertEquals(1, stats.phishing)
        assertEquals(1, stats.sentToCloud)
        assertEquals(1, stats.escalatedShortener)

        repository.clearHistory()
        assertEquals(0, vm.stats.value!!.total)
    }
}
