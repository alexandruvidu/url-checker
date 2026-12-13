package com.example.url_checker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's Room database. Created once in AppContainer.
 *
 * If the table changes later, bump [version] and add a migration, so users keep their history.
 * The layout of every version is exported to app/schemas.
 */
@Database(entities = [UrlCheckEntity::class], version = 1)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun urlCheckDao(): UrlCheckDao
}
