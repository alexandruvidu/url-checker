package com.example.url_checker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.example.url_checker.data.DataStoreSettingsRepository
import com.example.url_checker.data.SettingsRepository
import com.example.url_checker.data.db.AppDatabase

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
}
