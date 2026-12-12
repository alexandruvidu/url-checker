package com.example.url_checker.data

import com.example.url_checker.data.db.UrlCheckDao
import com.example.url_checker.data.db.toEntity
import com.example.url_checker.data.db.toModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Room is the single source of truth: every result is saved first, and the screens only watch the database.
 * The network never talks to the UI directly. It only updates rows here.
 */
class RoomLinkCheckRepository(
    private val dao: UrlCheckDao,
    private val settingsRepository: SettingsRepository,
    private val localClassifier: UrlClassifier,
    private val cloudClassifier: UrlClassifier,
    private val networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler,
    private val now: () -> Long = System::currentTimeMillis,
) : LinkCheckRepository {

    override val history: Flow<List<UrlCheck>> =
        dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override fun check(id: Long): Flow<UrlCheck?> =
        dao.observe(id).map { it?.toModel() }

    override suspend fun submit(text: String, source: CheckSource): List<Long> {
        val settings = settingsRepository.settings.first()
        val checkedAt = now()
        val checks = FakeUrlChecker.extractUrls(text).map { url ->
            val local = checkOnDevice(url, source, settings, checkedAt)
            // If the user turned off "ask before each cloud check", every link counts as approved.
            if (local.escalation == EscalationReason.NONE) local
            else tryCloud(local, settings, approved = !settings.askBeforeCloud)
        }
        val ids = dao.insertAll(checks.map { it.toEntity() })
        scheduleSyncIfQueued(checks)
        return ids
    }

    override suspend fun approveCloud(id: Long) {
        val check = dao.get(id)?.toModel() ?: return
        val updated = tryCloud(check, settingsRepository.settings.first(), approved = true)
        dao.update(updated.toEntity())
        scheduleSyncIfQueued(listOf(updated))
    }

    override suspend fun declineCloud(id: Long) {
        val check = dao.get(id)?.toModel() ?: return
        dao.update(check.copy(decidedBy = DecidedBy.CLOUD_DECLINED).toEntity())
    }

    /**
     * Goes through the whole queue even if some checks fail, so one bad link does not block the others.
     * Each check that gets an answer is saved right away. Returns false if any check is still queued,
     * so the worker tries again later for those only.
     */
    override suspend fun retryPending(): Boolean {
        val settings = settingsRepository.settings.first()
        var allDone = true
        for (row in dao.pendingCloud()) {
            // Consent is checked again here, in case the user turned it off while the check was queued.
            val updated = tryCloud(row.toModel(), settings, approved = true)
            dao.update(updated.toEntity())
            if (updated.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE) allDone = false
        }
        return allDone
    }

    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> {
        val settings = settingsRepository.settings.first()
        // Re-checking sends the link again, so it needs consent like any other cloud check.
        if (!settings.cloudConsent) return emptyList()

        val time = now()
        val changed = mutableListOf<UrlCheck>()
        for (row in dao.staleCloudSafe(from = time - RECHECK_WINDOW_MS, before = time - olderThanMs)) {
            val check = row.toModel()
            val cloud = try {
                cloudClassifier.classify(check.sanitizedUrl)
            } catch (e: IOException) {
                continue // No answer this time: keep the old verdict and try again on the next run.
            }
            if (cloud.verdict != check.verdict) {
                val updated = check.withCloudResult(cloud)
                dao.update(updated.toEntity())
                changed += updated
            }
        }
        return changed
    }

    override suspend fun clearHistory() = dao.clear()

    /** Runs the on-device check and decides whether the link needs the cloud. Nothing leaves the phone here. */
    private suspend fun checkOnDevice(url: String, source: CheckSource, settings: Settings, checkedAt: Long): UrlCheck {
        val local = localClassifier.classify(url)
        val score = local.score ?: 0f
        val escalation = CheckRules.escalation(url, score, settings)
        return UrlCheck(
            id = 0, // Room picks the id when the check is inserted.
            originalUrl = url,
            sanitizedUrl = FakeUrlChecker.sanitize(url),
            localScore = score,
            cloudScore = null,
            verdict = CheckRules.localVerdict(score, escalation, settings),
            decidedBy = DecidedBy.ON_DEVICE,
            escalation = escalation,
            cloudSignals = emptyList(),
            finalUrl = null,
            localLatencyMs = local.latencyMs,
            cloudLatencyMs = null,
            source = source,
            checkedAt = checkedAt,
        )
    }

    /**
     * Sends the stripped link to the cloud if the rules allow it now. Otherwise it records why not
     * (no consent, waiting for approval, offline). If the network fails, the check is queued
     * instead of getting a made-up verdict.
     */
    private suspend fun tryCloud(check: UrlCheck, settings: Settings, approved: Boolean): UrlCheck {
        val blocked = CheckRules.blockedFromCloud(settings, approved, networkMonitor.isOnline.value)
        if (blocked != null) return check.copy(decidedBy = blocked)
        return try {
            check.withCloudResult(cloudClassifier.classify(check.sanitizedUrl))
        } catch (e: IOException) {
            check.copy(decidedBy = DecidedBy.CLOUD_PENDING_OFFLINE)
        }
    }

    private fun UrlCheck.withCloudResult(cloud: ClassifierResult) = copy(
        cloudScore = cloud.score,
        verdict = cloud.verdict,
        decidedBy = DecidedBy.CLOUD,
        cloudSignals = cloud.signals,
        finalUrl = cloud.finalUrl,
        cloudLatencyMs = cloud.latencyMs,
    )

    private fun scheduleSyncIfQueued(checks: List<UrlCheck>) {
        if (checks.any { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }) syncScheduler.scheduleCloudSync()
    }

    private companion object {
        /** Only links checked in the last 30 days are re-checked, so the daily job stays small. */
        const val RECHECK_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
    }
}
