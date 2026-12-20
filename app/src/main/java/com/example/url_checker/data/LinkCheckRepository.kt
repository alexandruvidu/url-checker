package com.example.url_checker.data

import kotlinx.coroutines.flow.Flow

/**
 * The only place the app reads and writes link checks.
 * The screens watch these flows, so they update by themselves when the data changes.
 */
interface LinkCheckRepository {

    /** Every check, newest first. */
    val history: Flow<List<UrlCheck>>

    /** One check, or null if it no longer exists. */
    fun check(id: Long): Flow<UrlCheck?>

    /** Checks every link found in [text], saves the results and returns their ids in the order the links appear. */
    suspend fun submit(text: String, source: CheckSource): List<Long>

    /** The user agreed to send the stripped link to the cloud. */
    suspend fun approveCloud(id: Long)

    /** The user chose to keep the link on the phone, so the local verdict stays. */
    suspend fun declineCloud(id: Long)

    /** Sends every check that was waiting for the network. Returns false if the network failed again. */
    suspend fun retryPending(): Boolean

    /** Checks again the cloud SAFE verdicts older than [olderThanMs] and returns the ones that changed. */
    suspend fun recheckStale(olderThanMs: Long): List<UrlCheck>

    /** The user has looked at this check, so it no longer counts as a new result. */
    suspend fun markSeen(id: Long)

    suspend fun clearHistory()
}
