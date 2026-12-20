package com.example.url_checker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The app's Room database. Created once in AppContainer.
 *
 * If the table changes later, bump [version] and add a migration, so users keep their history.
 * The layout of every version is exported to app/schemas.
 */
@Database(entities = [UrlCheckEntity::class], version = 2)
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
