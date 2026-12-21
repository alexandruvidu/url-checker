package com.example.url_checker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.work.WorkManager
import com.example.url_checker.data.DataStoreSettingsRepository
import com.example.url_checker.data.FakeLocalClassifier
import com.example.url_checker.data.LinkCheckRepository
import com.example.url_checker.data.NetworkMonitor
import com.example.url_checker.data.RoomLinkCheckRepository
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.SyncScheduler
import com.example.url_checker.data.db.AppDatabase
import com.example.url_checker.data.db.MIGRATION_1_2
import com.example.url_checker.data.db.MIGRATION_2_3
import com.example.url_checker.data.remote.RemoteModule
import com.example.url_checker.data.sync.AndroidSyncNotifier
import com.example.url_checker.data.sync.ConnectivityNetworkMonitor
import com.example.url_checker.data.sync.SyncNotifier
import com.example.url_checker.data.sync.WorkManagerSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Builds the app's shared objects once and hands them out (manual dependency injection).
 * Hilt replaces this class in M3.
 */
class AppContainer(context: Context) {

    val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "linkguard.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    // Only one DataStore may be open per file, which is why it is created here, once.
    private val settingsDataStore =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(settingsDataStore)

    val networkMonitor: NetworkMonitor = ConnectivityNetworkMonitor(context)

    // WorkManager gets its setup from LinkGuardApp, so the workers are built with the repository.
    val syncScheduler: SyncScheduler = WorkManagerSyncScheduler(WorkManager.getInstance(context))

    // Tells the user what the background workers found. Shows nothing without the permission.
    val notifier: SyncNotifier = AndroidSyncNotifier(context)

    // Work that must finish even if the user leaves the screen, like saving a cloud answer.
    // SupervisorJob: one failed job does not cancel the others.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val linkCheckRepository: LinkCheckRepository = RoomLinkCheckRepository(
        dao = database.urlCheckDao(),
        settingsRepository = settingsRepository,
        localClassifier = FakeLocalClassifier(),
        cloudClassifier = RemoteModule.cloudClassifier(),
        networkMonitor = networkMonitor,
        syncScheduler = syncScheduler,
        sendScope = appScope,
    )
}
