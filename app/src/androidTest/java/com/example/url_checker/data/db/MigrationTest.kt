package com.example.url_checker.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a version 1 database from app/schemas/.../1.json, migrates it, and checks that the history
 * survives the update. Room also compares the result with 2.json, so a wrong migration fails here.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To2_keepsTheHistory_andMarksItSeen() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(
                "INSERT INTO url_checks (originalUrl, sanitizedUrl, localScore, verdict, decidedBy, " +
                    "escalation, cloudSignals, localLatencyMs, source, checkedAt) VALUES " +
                    "('https://example.com/?a=1', 'https://example.com/', 0.02, 'SAFE', 'ON_DEVICE', " +
                    "'NONE', '[]', 5, 'MANUAL', 1000)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 2, true, MIGRATION_1_2)

        db.query("SELECT originalUrl, seen FROM url_checks").use { row ->
            assertEquals(1, row.count)
            row.moveToFirst()
            assertEquals("https://example.com/?a=1", row.getString(0))
            assertEquals(1, row.getInt(1)) // old checks count as seen, so no badge after the update
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
