package com.example.url_checker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** The queries Room runs on the url_checks table. Room writes the code for them at build time. */
@Dao
interface UrlCheckDao {

    /** Every check, newest first. Emits again whenever the table changes, so the screens update by themselves. */
    @Query("SELECT * FROM url_checks ORDER BY checkedAt DESC")
    fun observeAll(): Flow<List<UrlCheckEntity>>

    /** One check, or null once it is deleted. Emits again whenever the table changes. */
    @Query("SELECT * FROM url_checks WHERE id = :id")
    fun observe(id: Long): Flow<UrlCheckEntity?>

    /** One check, read once (for the repository before it changes a check). */
    @Query("SELECT * FROM url_checks WHERE id = :id")
    suspend fun get(id: Long): UrlCheckEntity?

    /** Saves new checks and returns the ids Room gave them, in the same order. */
    @Insert
    suspend fun insertAll(checks: List<UrlCheckEntity>): List<Long>

    /** Replaces the row with the same id (cloud answered, user declined, queued for later). */
    @Update
    suspend fun update(check: UrlCheckEntity)

    /**
     * The offline queue: checks that need the cloud but could not reach it yet, oldest first.
     * It is just a status, so the queue and the result screen can never disagree.
     */
    @Query("SELECT * FROM url_checks WHERE decidedBy = 'CLOUD_PENDING_OFFLINE' ORDER BY checkedAt")
    suspend fun pendingCloud(): List<UrlCheckEntity>

    /**
     * Cloud SAFE verdicts checked between [from] and [before] (timestamps in milliseconds), for the periodic
     * re-check. The [from] limit stops the daily job from growing with the whole history.
     */
    @Query(
        "SELECT * FROM url_checks WHERE decidedBy = 'CLOUD' AND verdict = 'SAFE' " +
            "AND checkedAt >= :from AND checkedAt < :before",
    )
    suspend fun staleCloudSafe(from: Long, before: Long): List<UrlCheckEntity>

    /** The user opened this check, so its badge goes away. */
    @Query("UPDATE url_checks SET seen = 1 WHERE id = :id")
    suspend fun markSeen(id: Long)

    @Query("DELETE FROM url_checks")
    suspend fun clear()
}
