package com.example.url_checker.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds an old database from app/schemas/.../N.json, migrates it, and checks that the history
 * survives the update. Room also compares the result with the next N.json, so a wrong migration fails here.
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

    @Test
    fun migrate2To3_stripsTheLoginFromSavedLinks_andKeepsTheRest() {
        helper.createDatabase(DB_NAME, 2).apply {
            for ((id, original, stripped) in listOf(
                Triple(1, "https://ana:secret@site.ro/inbox?id=7", "https://ana:secret@site.ro/inbox"),
                Triple(2, "https://example.com/?a=1", "https://example.com/"),
            )) {
                execSQL(
                    "INSERT INTO url_checks (id, originalUrl, sanitizedUrl, localScore, verdict, decidedBy, " +
                        "escalation, cloudSignals, localLatencyMs, source, checkedAt, seen) VALUES " +
                        "($id, '$original', '$stripped', 0.5, 'UNCERTAIN', 'CLOUD_PENDING_OFFLINE', " +
                        "'GREY_ZONE', '[]', 5, 'MANUAL', 1000, 1)",
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 3, true, MIGRATION_2_3)

        db.query("SELECT sanitizedUrl FROM url_checks ORDER BY id").use { row ->
            row.moveToFirst()
            assertEquals("https://site.ro/inbox", row.getString(0))
            row.moveToNext()
            assertEquals("https://example.com/", row.getString(0))
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
