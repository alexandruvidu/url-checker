package com.example.url_checker.di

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
import com.example.url_checker.data.UrlClassifier
import com.example.url_checker.data.db.AppDatabase
import com.example.url_checker.data.db.MIGRATION_1_2
import com.example.url_checker.data.db.MIGRATION_2_3
import com.example.url_checker.data.db.UrlCheckDao
import com.example.url_checker.data.remote.RemoteModule
import com.example.url_checker.data.sync.AndroidSyncNotifier
import com.example.url_checker.data.sync.ConnectivityNetworkMonitor
import com.example.url_checker.data.sync.SyncNotifier
import com.example.url_checker.data.sync.WorkManagerSyncScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/**
 * Tells Hilt how to build the app's shared objects. Everything is @Singleton: one instance for the
 * whole app, like the old AppContainer. The database and DataStore must not be opened twice, and the
 * screens and workers must share one repository, because its lock is what stops a link being sent twice.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "linkguard.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides
    fun urlCheckDao(database: AppDatabase): UrlCheckDao = database.urlCheckDao()

    // Only one DataStore may be open per file, so this must stay @Singleton.
    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") })

    @Provides
    @Singleton
    fun networkMonitor(@ApplicationContext context: Context): NetworkMonitor = ConnectivityNetworkMonitor(context)

    // WorkManager gets its setup from LinkGuardApp, so the workers are built with the repository.
    @Provides
    @Singleton
    fun syncScheduler(@ApplicationContext context: Context): SyncScheduler =
        WorkManagerSyncScheduler(WorkManager.getInstance(context))

    // Tells the user what the background workers found. Shows nothing without the permission.
    @Provides
    @Singleton
    fun notifier(@ApplicationContext context: Context): SyncNotifier = AndroidSyncNotifier(context)

    @Provides
    @Singleton
    @LocalClassifier
    fun localClassifier(): UrlClassifier = FakeLocalClassifier()

    @Provides
    @Singleton
    @CloudClassifier
    fun cloudClassifier(): UrlClassifier = RemoteModule.cloudClassifier()

    @Provides
    @Singleton
    fun linkCheckRepository(
        dao: UrlCheckDao,
        settingsRepository: SettingsRepository,
        @LocalClassifier localClassifier: UrlClassifier,
        @CloudClassifier cloudClassifier: UrlClassifier,
        networkMonitor: NetworkMonitor,
        syncScheduler: SyncScheduler,
    ): LinkCheckRepository = RoomLinkCheckRepository(
        dao = dao,
        settingsRepository = settingsRepository,
        localClassifier = localClassifier,
        cloudClassifier = cloudClassifier,
        networkMonitor = networkMonitor,
        syncScheduler = syncScheduler,
        // Work that must finish even if the user leaves the screen, like saving a cloud answer.
        // SupervisorJob: one failed job does not cancel the others. Made once, since this is @Singleton.
        sendScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )
}
