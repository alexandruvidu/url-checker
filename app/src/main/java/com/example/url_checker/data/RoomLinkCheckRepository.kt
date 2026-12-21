package com.example.url_checker.data

import com.example.url_checker.data.db.UrlCheckDao
import com.example.url_checker.data.db.toEntity
import com.example.url_checker.data.db.toModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Room is the single source of truth: every result is saved first, and the screens only watch the database.
 * The network never talks to the UI directly. A cloud answer only updates a row that is already saved.
 */
class RoomLinkCheckRepository(
    private val dao: UrlCheckDao,
    private val settingsRepository: SettingsRepository,
    private val localClassifier: UrlClassifier,
    private val cloudClassifier: UrlClassifier,
    private val networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler,
    /** Lives as long as the app, so a cloud answer is still saved after the user leaves the screen. */
    private val sendScope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : LinkCheckRepository {

    private val sendLock = Mutex()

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
            else queueForCloud(local, settings, approved = !settings.askBeforeCloud)
        }
        // 1. Save first: the history shows every link right away, and nothing is lost if the app is killed.
        val ids = dao.insertAll(checks.map { it.toEntity() })
        // 2. Return right away so the result opens. The cloud answer updates the saved row when it arrives.
        val saved = checks.zip(ids) { check, id -> check.copy(id = id) }
        sendScope.launch { sendQueued(saved) }
        return ids
    }

    override suspend fun approveCloud(id: Long) {
        val check = dao.get(id)?.toModel() ?: return
        val queued = queueForCloud(check, settingsRepository.settings.first(), approved = true)
        dao.update(queued.toEntity())
        sendQueued(listOf(queued))
    }

    override suspend fun declineCloud(id: Long) {
        val check = dao.get(id)?.toModel() ?: return
        dao.update(check.copy(decidedBy = DecidedBy.CLOUD_DECLINED).toEntity())
    }

    /**
     * Goes through the whole queue even if some checks fail, so one bad link does not block the others.
     * Returns false if any check is still queued, so the worker tries again later for those only.
     */
    override suspend fun retryPending(): Boolean {
        val settings = settingsRepository.settings.first()
        val queue = dao.pendingCloud().map { row ->
            // Consent is checked again, in case the user turned it off while the check was queued.
            val check = queueForCloud(row.toModel(), settings, approved = true)
            if (check.decidedBy != DecidedBy.CLOUD_PENDING_OFFLINE) dao.update(check.toEntity())
            check
        }
        return sendQueued(queue)
    }

    override suspend fun recheckStale(olderThanMs: Long): List<UrlCheck> {
        val settings = settingsRepository.settings.first()
        // Re-checking sends the link again, so it needs consent like any other cloud check.
        if (!settings.cloudConsent) return emptyList()

        val time = now()
        val changed = mutableListOf<UrlCheck>()
        for (row in dao.staleCloudSafe(from = time - RECHECK_WINDOW_MS, before = time - olderThanMs)) {
            val check = row.toModel()
            // No answer this time: keep the old verdict and try again on the next run.
            val cloud = askCloud(check) ?: continue
            if (cloud.verdict != check.verdict) {
                val updated = check.withCloudResult(cloud)
                dao.update(updated.toEntity())
                changed += updated
            }
        }
        return changed
    }

    override suspend fun markSeen(id: Long) = dao.markSeen(id)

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
     * Marks a check that needs the cloud: either the reason it cannot be sent (no consent, waiting for the
     * user's approval) or queued, which means it goes out as soon as the cloud can be reached.
     */
    private fun queueForCloud(check: UrlCheck, settings: Settings, approved: Boolean): UrlCheck =
        check.copy(
            decidedBy = CheckRules.blockedFromCloud(settings, approved, networkMonitor.isOnline.value)
                ?: DecidedBy.CLOUD_PENDING_OFFLINE,
        )

    /**
     * Asks the cloud for every queued check and saves each answer right away. Checks without an answer
     * (offline or the call failed) stay queued for the sync worker. Returns true if nothing is left.
     *
     * The screens and the sync worker share this repository, so the lock lets only one of them send at a
     * time. Each check is read again inside it and skipped if the other one already got its answer.
     * Without it, a link shared while the app starts was sent by both submit and the worker.
     */
    private suspend fun sendQueued(checks: List<UrlCheck>): Boolean = sendLock.withLock {
        val queued = checks.filter { it.decidedBy == DecidedBy.CLOUD_PENDING_OFFLINE }
        var done = 0
        try {
            for (check in queued) {
                val current = dao.get(check.id)?.toModel()
                if (current?.decidedBy != DecidedBy.CLOUD_PENDING_OFFLINE) {
                    done++ // already answered or no longer queued, so nothing to send
                    continue
                }
                val cloud = if (networkMonitor.isOnline.value) askCloud(current) else null
                if (cloud != null) {
                    dao.update(current.withCloudResult(cloud).toEntity())
                    done++
                }
            }
        } finally {
            // Only if something is left, also when the call is cancelled halfway. Scheduling before
            // sending made WorkManager start the worker at once when online, and it sent the same link
            // a second time. If the app is killed, the sync scheduled at every app start sends it.
            if (done < queued.size) syncScheduler.scheduleCloudSync()
        }
        done == queued.size
    }

    /** Sends only the stripped link. Null means no answer, so the caller never shows a made-up verdict. */
    private suspend fun askCloud(check: UrlCheck): ClassifierResult? =
        try {
            cloudClassifier.classify(check.sanitizedUrl)
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            // The cloud refused a link that is not stripped. Nothing was sent, and one bad row
            // must not crash the app or stop the worker from sending the rows after it.
            null
        }

    private fun UrlCheck.withCloudResult(cloud: ClassifierResult) = copy(
        cloudScore = cloud.score,
        verdict = cloud.verdict,
        decidedBy = DecidedBy.CLOUD,
        cloudSignals = cloud.signals,
        finalUrl = cloud.finalUrl,
        cloudLatencyMs = cloud.latencyMs,
        // A new answer is unseen until the result screen shows it. If it is already open, it marks it seen.
        seen = false,
    )

    private companion object {
        /** Only links checked in the last 30 days are re-checked, so the daily job stays small. */
        const val RECHECK_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
    }
}
