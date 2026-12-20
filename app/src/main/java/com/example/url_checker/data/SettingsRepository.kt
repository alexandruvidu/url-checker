package com.example.url_checker.data

import kotlinx.coroutines.flow.Flow

/**
 * The user's choices, saved on the phone.
 * If nothing is saved yet, the defaults in [Settings] apply, so cloud consent starts as "no".
 */
interface SettingsRepository {

    val settings: Flow<Settings>

    /** The answer from the first-run consent screen. */
    suspend fun completeConsent(allowCloud: Boolean)

    suspend fun setCloudConsent(enabled: Boolean)

    suspend fun setAskBeforeCloud(enabled: Boolean)

    /** The notification permission dialog has been shown. */
    suspend fun setNotificationsAsked()
}
