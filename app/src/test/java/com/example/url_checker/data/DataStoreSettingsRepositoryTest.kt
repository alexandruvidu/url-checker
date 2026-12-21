package com.example.url_checker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Opens the settings file like the app does, runs [block], then closes it (like the app being killed). */
    private fun <T> withRepository(file: File, block: suspend (SettingsRepository) -> T): T {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
            return runBlocking { block(DataStoreSettingsRepository(dataStore)) }
        } finally {
            // Wait until the old DataStore has really closed the file. cancel() alone returns at once,
            // and on a slow machine the next one opened the same file too early and DataStore refused it.
            runBlocking { job.cancelAndJoin() }
        }
    }

    @Test
    fun freshInstall_hasNoConsent() {
        val settings = withRepository(File(tmp.root, "settings.preferences_pb")) { it.settings.first() }
        assertFalse(settings.consentAsked)
        assertFalse(settings.cloudConsent)
        assertTrue(settings.askBeforeCloud)
    }

    @Test
    fun consentSurvivesARestart() {
        val file = File(tmp.root, "settings.preferences_pb")
        withRepository(file) { it.completeConsent(allowCloud = true) }

        val afterRestart = withRepository(file) { it.settings.first() }
        assertTrue(afterRestart.consentAsked)
        assertTrue(afterRestart.cloudConsent)
    }

    @Test
    fun notificationsAsked_survivesARestart() {
        val file = File(tmp.root, "settings.preferences_pb")
        assertFalse(withRepository(file) { it.settings.first() }.notificationsAsked)
        withRepository(file) { it.setNotificationsAsked() }

        assertTrue(withRepository(file) { it.settings.first() }.notificationsAsked)
    }

    @Test
    fun unreadableFile_fallsBackToNoConsent() {
        val file = File(tmp.root, "settings.preferences_pb")
        file.writeText("this is not a DataStore file")

        val settings = withRepository(file) { it.settings.first() }
        assertEquals(Settings(), settings)
        assertFalse(settings.cloudConsent)
    }
}
