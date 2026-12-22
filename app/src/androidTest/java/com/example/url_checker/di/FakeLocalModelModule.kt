package com.example.url_checker.di

import com.example.url_checker.data.ClassifierResult
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.Verdict
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/**
 * In every @HiltAndroidTest the on-device model gives every link a 2% phishing score, so a test knows the
 * verdict in advance, whatever the real model says. Shortened links still go to the cloud, that rule
 * does not depend on the score.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [LocalModelModule::class])
object FakeLocalModelModule {

    @Provides
    @Singleton
    @LocalClassifier
    fun localClassifier(): UrlClassifier = object : UrlClassifier {
        override suspend fun classify(url: String) = ClassifierResult(score = 0.02f, verdict = Verdict.SAFE, latencyMs = 1)
    }
}
