package com.example.url_checker.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.url_checker.data.CheckSource
import com.example.url_checker.data.CloudSignal
import com.example.url_checker.data.DecidedBy
import com.example.url_checker.data.EscalationReason
import com.example.url_checker.data.UrlCheck
import com.example.url_checker.data.Verdict

/**
 * One row of the url_checks table.
 *
 * Only the data layer sees this class. The screens use [UrlCheck], and the two functions
 * at the bottom convert between them. Enums are stored by name (e.g. "SAFE"), and
 * [cloudSignals] is stored as JSON by [Converters].
 */
@Entity(tableName = "url_checks")
data class UrlCheckEntity(
    /** 0 means "new row": Room then picks the next free id when it is inserted. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalUrl: String,
    val sanitizedUrl: String,
    val localScore: Float,
    val cloudScore: Float?,
    val verdict: Verdict,
    val decidedBy: DecidedBy,
    val escalation: EscalationReason,
    val cloudSignals: List<CloudSignal>,
    val finalUrl: String?,
    val localLatencyMs: Int,
    val cloudLatencyMs: Int?,
    val source: CheckSource,
    val checkedAt: Long,
)

fun UrlCheckEntity.toModel() = UrlCheck(
    id = id,
    originalUrl = originalUrl,
    sanitizedUrl = sanitizedUrl,
    localScore = localScore,
    cloudScore = cloudScore,
    verdict = verdict,
    decidedBy = decidedBy,
    escalation = escalation,
    cloudSignals = cloudSignals,
    finalUrl = finalUrl,
    localLatencyMs = localLatencyMs,
    cloudLatencyMs = cloudLatencyMs,
    source = source,
    checkedAt = checkedAt,
)

fun UrlCheck.toEntity() = UrlCheckEntity(
    id = id,
    originalUrl = originalUrl,
    sanitizedUrl = sanitizedUrl,
    localScore = localScore,
    cloudScore = cloudScore,
    verdict = verdict,
    decidedBy = decidedBy,
    escalation = escalation,
    cloudSignals = cloudSignals,
    finalUrl = finalUrl,
    localLatencyMs = localLatencyMs,
    cloudLatencyMs = cloudLatencyMs,
    source = source,
    checkedAt = checkedAt,
)
