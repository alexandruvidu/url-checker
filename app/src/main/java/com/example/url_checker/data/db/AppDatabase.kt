package com.example.url_checker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.url_checker.data.FakeUrlChecker
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The app's Room database. Created once by Hilt, in AppModule.
 *
 * If the table changes later, bump [version] and add a migration, so users keep their history.
 * The layout of every version is exported to app/schemas.
 */
@Database(entities = [UrlCheckEntity::class], version = 3)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun urlCheckDao(): UrlCheckDao
}

/**
 * Version 2 adds the seen flag. Existing checks count as seen, so nobody gets a badge for their
 * old history after the update.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE url_checks ADD COLUMN seen INTEGER NOT NULL DEFAULT 1")
    }
}

/**
 * Version 3 keeps the same table but strips every saved link again. Before it, the stripped link still
 * had the user name and password (`https://ana:secret@site.ro`), and the cloud now refuses those.
 * The rows are read first and updated after, so the cursor never reads a table that is changing.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val fixed = mutableListOf<Pair<Long, String>>()
        db.query("SELECT id, originalUrl, sanitizedUrl FROM url_checks").use { row ->
            while (row.moveToNext()) {
                val stripped = FakeUrlChecker.sanitize(row.getString(1))
                if (stripped != row.getString(2)) fixed += row.getLong(0) to stripped
            }
        }
        for ((id, stripped) in fixed) {
            db.execSQL("UPDATE url_checks SET sanitizedUrl = ? WHERE id = ?", arrayOf(stripped, id))
        }
    }
}
