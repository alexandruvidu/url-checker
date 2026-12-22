package com.example.url_checker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.Settings
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * An instrumented test because the ViewModel reads its id with toRoute(), which needs Android's Bundle.
 * On the device the Main dispatcher is real, so viewModelScope works without any test setup.
 */
@RunWith(AndroidJUnit4::class)
class ResultViewModelTest {

    /** Holds the checks in memory and remembers what the ViewModel asked for. */
    private class FakeRepository(check: UrlCheck) : LinkCheckRepository {
        val rows = MutableStateFlow(listOf(check))
        val calls = mutableListOf<String>()
        override val history: Flow<List<UrlCheck>> = rows
        override fun check(id: Long): Flow<UrlCheck?> = rows.map { list -> list.find { it.id == id } }
        override suspend fun submit(text: String, source: CheckSource): List<Long> = emptyList()
        override suspend fun approveCloud(id: Long) { calls += "approve $id" }
        override suspend fun declineCloud(id: Long) { calls += "decline $id" }
        override suspend fun retryPending(): Boolean { calls += "retry"; return true }
        override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> = emptyList()
        override suspend fun markSeen(id: Long) {
            rows.value = rows.value.map { if (it.id == id) it.copy(seen = true) else it }
        }
        override suspend fun clearHistory() {}
    }

    private class FakeSettings : SettingsRepository {
        override val settings: Flow<Settings> = flowOf(Settings())
        override suspend fun completeConsent(allowCloud: Boolean) {}
        override suspend fun setCloudConsent(enabled: Boolean) {}
        override suspend fun setAskBeforeCloud(enabled: Boolean) {}
        override suspend fun setNotificationsAsked() {}
    }

    private val waiting = UrlCheck(
        id = 3, originalUrl = "https://bit.ly/abc", sanitizedUrl = "https://bit.ly/abc", localScore = 0.1f,
        cloudScore = null, verdict = Verdict.UNCERTAIN, decidedBy = DecidedBy.CLOUD_AWAITING_APPROVAL,
        escalation = EscalationReason.SHORTENER, cloudSignals = emptyList(), finalUrl = null,
        localLatencyMs = 1, cloudLatencyMs = null, source = CheckSource.MANUAL, checkedAt = 1,
    )
    private val repository = FakeRepository(waiting)

    // Like the NavHost: the route's id is in the SavedStateHandle. ViewModels are made on the main thread.
    private fun viewModel(id: Long = 3) = runBlocking(Dispatchers.Main) {
        ResultViewModel(repository, FakeSettings(), SavedStateHandle(mapOf("id" to id)))
    }

    @Test
    fun showsTheCheckFromTheRoute() = runBlocking {
        val state = withTimeout(5_000) { viewModel().uiState.first { !it.loading } }
        assertEquals(waiting, state.check)
    }

    @Test
    fun aDeletedCheck_isNotFound_andStopsLoading() = runBlocking {
        val state = withTimeout(5_000) { viewModel(id = 99).uiState.first { !it.loading } }
        assertNull(state.check)
    }

    @Test
    fun approveDeclineAndRetry_goToTheRepositoryForThisCheck() = runBlocking {
        val vm = viewModel()
        withContext(Dispatchers.Main) {
            vm.approveCloud()
            vm.declineCloud()
            vm.retryPending()
        }
        withTimeout(5_000) { while (repository.calls.size < 3) delay(10) }
        assertEquals(listOf("approve 3", "decline 3", "retry"), repository.calls)
    }

    @Test
    fun aNewCloudAnswer_isMarkedSeenOnceItIsOnScreen() = runBlocking {
        repository.rows.value = listOf(waiting.copy(decidedBy = DecidedBy.CLOUD, seen = false))
        val vm = viewModel()
        // Nobody watches the screen yet, so it stays unseen and Home keeps its badge.
        delay(200)
        assertEquals(false, repository.rows.value.single().seen)

        // Once the screen watches it, the ViewModel marks it seen.
        withTimeout(5_000) { vm.uiState.first { it.check != null } }
        withTimeout(5_000) { while (!repository.rows.value.single().seen) delay(10) }
    }
}
