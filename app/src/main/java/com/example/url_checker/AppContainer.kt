package com.example.url_checker

import android.content.Context
import androidx.room.Room
import com.example.url_checker.data.db.AppDatabase

/**
 * Builds the app's shared objects once and hands them out (manual dependency injection).
 * Hilt replaces this class in M3.
 */
class AppContainer(context: Context) {

    val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "linkguard.db").build()
}
