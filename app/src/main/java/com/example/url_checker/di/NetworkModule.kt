package com.example.url_checker.di

import android.content.Context
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.remote.RemoteModule
import com.example.url_checker.data.sync.ConnectivityNetworkMonitor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Everything that depends on the internet: the cloud threat lists and whether we are online.
 * In its own module so the instrumented tests can replace it with a fake cloud that is always online.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    @CloudClassifier
    fun cloudClassifier(): UrlClassifier = RemoteModule.cloudClassifier()

    @Provides
    @Singleton
    fun networkMonitor(@ApplicationContext context: Context): NetworkMonitor = ConnectivityNetworkMonitor(context)
}
