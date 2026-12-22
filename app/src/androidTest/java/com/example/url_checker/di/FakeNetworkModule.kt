package com.example.url_checker.di

import com.example.url_checker.data.ClassifierResult
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.Verdict
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Collections
import javax.inject.Singleton

/** Says PHISHING to every link and remembers exactly what it was sent. */
class FakeCloud : UrlClassifier {
    val sent: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override suspend fun classify(url: String): ClassifierResult {
        sent += url
        return ClassifierResult(score = null, verdict = Verdict.PHISHING, latencyMs = 1)
    }
}

/** In every @HiltAndroidTest the real NetworkModule is replaced: no internet, and always "online". */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [NetworkModule::class])
object FakeNetworkModule {

    @Provides
    @Singleton
    fun fakeCloud(): FakeCloud = FakeCloud()

    @Provides
    @CloudClassifier
    fun cloudClassifier(fake: FakeCloud): UrlClassifier = fake

    @Provides
    @Singleton
    fun networkMonitor(): NetworkMonitor = object : NetworkMonitor {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
    }
}
