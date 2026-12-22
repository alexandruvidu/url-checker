package com.example.url_checker.data.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real SQL of every query against a database that lives only in memory, so each test starts empty
 * and nothing is left on the device.
 */
@RunWith(AndroidJUnit4::class)
class UrlCheckDaoTest {

    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        AppDatabase::class.java,
    ).build()
    private val dao = db.urlCheckDao()

    @After fun close() = db.close()

    private fun row(
        checkedAt: Long,
        decidedBy: DecidedBy = DecidedBy.ON_DEVICE,
        verdict: Verdict = Verdict.SAFE,
    ) = UrlCheck(
        id = 0, originalUrl = "https://example.com/$checkedAt", sanitizedUrl = "https://example.com/$checkedAt",
        localScore = 0.1f, cloudScore = null, verdict = verdict, decidedBy = decidedBy,
        escalation = EscalationReason.NONE, cloudSignals = emptyList(), finalUrl = null, localLatencyMs = 1,
        cloudLatencyMs = null, source = CheckSource.MANUAL, checkedAt = checkedAt,
    ).toEntity()

    @Test
    fun insertAll_returnsTheIdsInOrder_andTheHistoryIsNewestFirst() = runBlocking {
        val ids = dao.insertAll(listOf(row(checkedAt = 1), row(checkedAt = 3), row(checkedAt = 2)))

        assertEquals(3, ids.toSet().size)
        assertEquals(listOf(3L, 2L, 1L), dao.observeAll().first().map { it.checkedAt })
        assertEquals(3L, dao.get(ids[1])!!.checkedAt)
    }

    @Test
    fun pendingCloud_isOnlyTheQueue_oldestFirst() = runBlocking {
        dao.insertAll(
            listOf(
                row(checkedAt = 5, decidedBy = DecidedBy.CLOUD_PENDING_OFFLINE),
                row(checkedAt = 1, decidedBy = DecidedBy.CLOUD_AWAITING_APPROVAL),
                row(checkedAt = 2, decidedBy = DecidedBy.CLOUD_PENDING_OFFLINE),
            ),
        )
        assertEquals(listOf(2L, 5L), dao.pendingCloud().map { it.checkedAt })
    }

    @Test
    fun staleCloudSafe_isOnlyCloudSafe_fromIncluded_beforeExcluded() = runBlocking {
        dao.insertAll(
            listOf(
                row(checkedAt = 10, decidedBy = DecidedBy.CLOUD),                            // the start, kept
                row(checkedAt = 15, decidedBy = DecidedBy.CLOUD),                            // kept
                row(checkedAt = 20, decidedBy = DecidedBy.CLOUD),                            // the end, left out
                row(checkedAt = 9, decidedBy = DecidedBy.CLOUD),                             // too old
                row(checkedAt = 12, decidedBy = DecidedBy.CLOUD, verdict = Verdict.PHISHING), // not SAFE
                row(checkedAt = 13, decidedBy = DecidedBy.ON_DEVICE),                        // never sent
            ),
        )
        assertEquals(listOf(10L, 15L), dao.staleCloudSafe(from = 10, before = 20).map { it.checkedAt }.sorted())
    }

    @Test
    fun update_markSeen_andClear() = runBlocking {
        val id = dao.insertAll(listOf(row(checkedAt = 1))).single()

        dao.update(dao.get(id)!!.copy(decidedBy = DecidedBy.CLOUD, seen = false))
        assertFalse(dao.observe(id).first()!!.seen)
        dao.markSeen(id)
        assertTrue(dao.observe(id).first()!!.seen)

        dao.clear()
        assertNull(dao.observe(id).first())
        assertTrue(dao.observeAll().first().isEmpty())
    }
}
