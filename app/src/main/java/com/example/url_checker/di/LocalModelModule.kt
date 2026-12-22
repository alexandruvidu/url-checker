package com.example.url_checker.di

import com.example.url_checker.data.FakeLocalClassifier
import com.example.url_checker.data.UrlClassifier
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** The model that runs on the phone. The real on-device model replaces this one line. */
@Module
@InstallIn(SingletonComponent::class)
object LocalModelModule {

    @Provides
    @Singleton
    @LocalClassifier
    fun localClassifier(): UrlClassifier = FakeLocalClassifier()
}
