package com.example.url_checker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.example.url_checker.data.DataStoreSettingsRepository
import com.example.url_checker.data.FakeLocalClassifier
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.RoomLinkCheckRepository
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.SyncScheduler
import com.example.url_checker.data.db.AppDatabase
import com.example.url_checker.data.remote.RemoteModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Builds the app's shared objects once and hands them out (manual dependency injection).
 * Hilt replaces this class in M3.
 */
class AppContainer(context: Context) {

    val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "linkguard.db").build()

    // Only one DataStore may be open per file, which is why it is created here, once.
    private val settingsDataStore =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(settingsDataStore)

    // Stand-ins until Iulian's real network monitor and WorkManager scheduler are merged.
    private val alwaysOnline = object : NetworkMonitor {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
    }
    private val noSync = object : SyncScheduler {
        override fun scheduleCloudSync() {}
        override fun schedulePeriodicRecheck() {}
    }

    // Work that must finish even if the user leaves the screen, like saving a cloud answer.
    // SupervisorJob: one failed job does not cancel the others.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val linkCheckRepository: LinkCheckRepository = RoomLinkCheckRepository(
        dao = database.urlCheckDao(),
        settingsRepository = settingsRepository,
        localClassifier = FakeLocalClassifier(),
        cloudClassifier = RemoteModule.cloudClassifier(),
        networkMonitor = alwaysOnline,
        syncScheduler = noSync,
        sendScope = appScope,
    )
}
