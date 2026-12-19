package com.example.url_checker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Saves the user's choices with Preferences DataStore (a small key-value file).
 *
 * A missing key means "use the default from [Settings]", so on a fresh install, or if the file
 * cannot be read, cloud consent is off. A broken file can never turn into "yes, send my links".
 */
class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private val consentAskedKey = booleanPreferencesKey("consent_asked")
    private val cloudConsentKey = booleanPreferencesKey("cloud_consent")
    private val askBeforeCloudKey = booleanPreferencesKey("ask_before_cloud")
    private val notificationsAskedKey = booleanPreferencesKey("notifications_asked")

    override val settings: Flow<Settings> = dataStore.data
        // The file could not be read: act as if nothing was saved, so the defaults apply.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { saved ->
            val defaults = Settings()
            defaults.copy(
                consentAsked = saved[consentAskedKey] ?: defaults.consentAsked,
                cloudConsent = saved[cloudConsentKey] ?: defaults.cloudConsent,
                askBeforeCloud = saved[askBeforeCloudKey] ?: defaults.askBeforeCloud,
                notificationsAsked = saved[notificationsAskedKey] ?: defaults.notificationsAsked,
            )
        }

    override suspend fun completeConsent(allowCloud: Boolean) {
        dataStore.edit {
            it[consentAskedKey] = true
            it[cloudConsentKey] = allowCloud
        }
    }

    override suspend fun setCloudConsent(enabled: Boolean) {
        dataStore.edit { it[cloudConsentKey] = enabled }
    }

    override suspend fun setAskBeforeCloud(enabled: Boolean) {
        dataStore.edit { it[askBeforeCloudKey] = enabled }
    }

    override suspend fun setNotificationsAsked() {
        dataStore.edit { it[notificationsAskedKey] = true }
    }
}
