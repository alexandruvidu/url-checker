package com.example.url_checker.data.db

import androidx.room.TypeConverter
import com.example.url_checker.data.CloudSignal
import kotlinx.serialization.json.Json

/**
 * Room can only store simple values, so the list of cloud signals is saved as one JSON text column.
 * The signals are always read and written together with their check, so they don't need their own table.
 */
class Converters {

    @TypeConverter
    fun signalsToJson(signals: List<CloudSignal>): String = Json.encodeToString(signals)

    @TypeConverter
    fun jsonToSignals(json: String): List<CloudSignal> = Json.decodeFromString(json)
}
