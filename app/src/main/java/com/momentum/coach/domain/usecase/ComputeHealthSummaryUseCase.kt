package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyHealthSnapshot
import com.momentum.coach.domain.model.ExerciseLogSummary
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.WeightSample
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Deterministic health analytics engine that computes:
 * - 7-day rolling weight averages (robust to missing scale weigh-in days)
 * - Real weekly weight trend (current 7d avg vs previous 7d avg)
 * - Observed 7-day TDEE from Pixel Watch / Fitbit total calories
 * - Recovery score (0–100) from sleep, resting HR, and recent training load
 * - Deduplication of overlapping Momentum vs Pixel Watch / Fitbit workouts
 */
object ComputeHealthSummaryUseCase {

    private const val OVERLAP_TOLERANCE_MILLIS = 10 * 60 * 1000L // 10 minutes

    fun computeSummary(
        weightSamples: List<WeightSample>,
        dailySnapshots: List<DailyHealthSnapshot>,
        rawSessions: List<ExerciseLogSummary>,
        referenceDate: LocalDate = LocalDate.now(),
        syncedAtEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): HealthDashboardSummary {
        val sortedWeights = weightSamples.sortedBy { it.epochMillis }
        val latestWeight = sortedWeights.lastOrNull()

        val rolling7DayWeight = computeRollingWeightAverage(
            samples = sortedWeights,
            windowEndInclusive = referenceDate,
            windowDays = 7,
        )
        val previous7DayWeight = computeRollingWeightAverage(
            samples = sortedWeights,
            windowEndInclusive = referenceDate.minusDays(7),
            windowDays = 7,
        )
        val weeklyTrend = if (rolling7DayWeight != null && previous7DayWeight != null) {
            ((rolling7DayWeight - previous7DayWeight) * 10.0).roundToInt() / 10.0
        } else {
            null
        }

        val dedupedSessions = deduplicateSessions(rawSessions)
        val sevenDaysAgoStart = referenceDate.minusDays(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val threeDaysAgoStart = referenceDate.minusDays(2).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val weeklyWorkouts = dedupedSessions.count { it.startEpochMillis >= sevenDaysAgoStart }
        val recent3DayWorkouts = dedupedSessions.count { it.startEpochMillis >= threeDaysAgoStart }

        val snapshotsByDate = dailySnapshots.associateBy { it.dateIso }
        val todayIso = referenceDate.toString()
        val todaySnap = snapshotsByDate[todayIso]

        val last7Days = (0L..6L).mapNotNull { offset ->
            snapshotsByDate[referenceDate.minusDays(offset).toString()]
        }
        val activeStepDays = last7Days.filter { it.steps > 0 }
        val avg7DaySteps = if (activeStepDays.isNotEmpty()) {
            activeStepDays.map { it.steps }.average().toLong()
        } else {
            0L
        }

        val validTdeeDays = last7Days.filter { it.totalCaloriesKcal > 800 }
        val avg7DayTdee = if (validTdeeDays.isNotEmpty()) {
            validTdeeDays.map { it.totalCaloriesKcal }.average().roundToInt()
        } else {
            0
        }

        val sleepDays = last7Days.filter { it.sleepDurationMinutes > 0 }
        val lastNightSleep = todaySnap?.sleepDurationMinutes?.takeIf { it > 0 }
            ?: snapshotsByDate[referenceDate.minusDays(1).toString()]?.sleepDurationMinutes
            ?: 0L
        val avg7DaySleep = if (sleepDays.isNotEmpty()) {
            sleepDays.map { it.sleepDurationMinutes }.average().toLong()
        } else {
            0L
        }

        val rhrDays = last7Days.mapNotNull { it.restingHeartRateBpm }
        val latestRhr = todaySnap?.restingHeartRateBpm ?: rhrDays.firstOrNull()
        val avgRhr = if (rhrDays.isNotEmpty()) rhrDays.average() else null

        val recoveryScore = computeRecoveryScore(
            lastNightSleepMinutes = lastNightSleep,
            avg7DaySleepMinutes = avg7DaySleep,
            latestRestingHr = latestRhr,
            avg7DayRestingHr = avgRhr,
            workoutsLast3Days = recent3DayWorkouts,
        )
        val recoveryStatus = when {
            recoveryScore >= 75 -> RecoveryStatus.OPTIMAL
            recoveryScore >= 50 -> RecoveryStatus.MODERATE
            else -> RecoveryStatus.LOW
        }

        val sortedHistory = dailySnapshots.sortedByDescending { it.dateIso }

        return HealthDashboardSummary(
            latestWeightLbs = latestWeight?.weightLbs,
            latestWeightSource = latestWeight?.sourcePackage?.let(::friendlySourceName),
            latestWeightDateIso = latestWeight?.dateIso,
            rolling7DayWeightLbs = rolling7DayWeight,
            previous7DayWeightLbs = previous7DayWeight,
            weeklyWeightTrendLbs = weeklyTrend,
            todaySteps = todaySnap?.steps ?: 0L,
            avg7DaySteps = avg7DaySteps,
            todayActiveCaloriesKcal = todaySnap?.activeCaloriesKcal ?: 0,
            todayTotalCaloriesKcal = todaySnap?.totalCaloriesKcal ?: 0,
            avg7DayTotalCaloriesKcal = avg7DayTdee,
            lastNightSleepMinutes = lastNightSleep,
            avg7DaySleepMinutes = avg7DaySleep,
            latestRestingHeartRateBpm = latestRhr,
            recoveryScore = recoveryScore,
            recoveryStatus = recoveryStatus,
            weeklyWorkoutsCompleted = weeklyWorkouts,
            recentSessions = dedupedSessions.sortedByDescending { it.startEpochMillis }.take(10),
            dailyHistory = sortedHistory,
            weightHistory = sortedWeights,
            lastSyncEpochMillis = syncedAtEpochMillis,
        )
    }

    /**
     * Computes a rolling weight average over [windowDays] ending on [windowEndInclusive].
     * Uses the latest weigh-in per day so multiple scale readings in one day don't skew the mean.
     */
    fun computeRollingWeightAverage(
        samples: List<WeightSample>,
        windowEndInclusive: LocalDate,
        windowDays: Int = 7,
    ): Double? {
        val windowStart = windowEndInclusive.minusDays((windowDays - 1).toLong())
        val perDayLatest = samples
            .filter { sample ->
                val date = runCatching { LocalDate.parse(sample.dateIso) }.getOrNull() ?: return@filter false
                !date.isBefore(windowStart) && !date.isAfter(windowEndInclusive)
            }
            .groupBy { it.dateIso }
            .mapValues { (_, daySamples) -> daySamples.maxBy { it.epochMillis }.weightLbs }

        if (perDayLatest.isEmpty()) return null
        val avg = perDayLatest.values.average()
        return (avg * 10.0).roundToInt() / 10.0
    }

    /**
     * Deduplicates overlapping workout sessions (e.g. Momentum guided workout + Pixel Watch / Fitbit
     * auto-detected workout). When two sessions overlap significantly or start within 10 minutes,
     * prefers the wearable/Fitbit session because it carries live heart-rate and calorie telemetry.
     */
    fun deduplicateSessions(sessions: List<ExerciseLogSummary>): List<ExerciseLogSummary> {
        if (sessions.size <= 1) return sessions
        val sorted = sessions.sortedBy { it.startEpochMillis }
        val result = mutableListOf<ExerciseLogSummary>()

        for (candidate in sorted) {
            val overlappingIndex = result.indexOfFirst { existing ->
                sessionsOverlap(existing, candidate)
            }
            if (overlappingIndex == -1) {
                result.add(candidate)
            } else {
                val existing = result[overlappingIndex]
                // Prefer non-Momentum (wearable/Fitbit) when both exist; otherwise keep longer one
                val candidateWins = when {
                    existing.isFromMomentum && !candidate.isFromMomentum -> true
                    !existing.isFromMomentum && candidate.isFromMomentum -> false
                    else -> candidate.durationMinutes > existing.durationMinutes
                }
                if (candidateWins) {
                    result[overlappingIndex] = candidate
                }
            }
        }
        return result
    }

    private fun sessionsOverlap(a: ExerciseLogSummary, b: ExerciseLogSummary): Boolean {
        val startDiff = abs(a.startEpochMillis - b.startEpochMillis)
        if (startDiff <= OVERLAP_TOLERANCE_MILLIS) return true

        val overlapStart = max(a.startEpochMillis, b.startEpochMillis)
        val overlapEnd = min(a.endEpochMillis, b.endEpochMillis)
        val overlapMillis = overlapEnd - overlapStart
        if (overlapMillis <= 0L) return false

        val minDuration = min(
            max(1L, a.endEpochMillis - a.startEpochMillis),
            max(1L, b.endEpochMillis - b.startEpochMillis),
        )
        return (overlapMillis.toDouble() / minDuration.toDouble()) >= 0.5
    }

    fun computeRecoveryScore(
        lastNightSleepMinutes: Long,
        avg7DaySleepMinutes: Long,
        latestRestingHr: Long?,
        avg7DayRestingHr: Double?,
        workoutsLast3Days: Int,
    ): Int {
        var score = 75

        val effectiveSleep = if (lastNightSleepMinutes > 0) lastNightSleepMinutes else avg7DaySleepMinutes
        if (effectiveSleep > 0) {
            score = when {
                effectiveSleep >= 450 -> 88 // >= 7h30
                effectiveSleep >= 420 -> 80 // 7h00–7h29
                effectiveSleep >= 360 -> 68 // 6h00–6h59
                effectiveSleep >= 300 -> 52 // 5h00–5h59
                else -> 38                  // < 5h00
            }
        }

        // Elevated resting HR vs 7-day baseline signals physiological stress or under-recovery
        if (latestRestingHr != null && avg7DayRestingHr != null && avg7DayRestingHr > 0) {
            val deltaBpm = latestRestingHr - avg7DayRestingHr
            score -= when {
                deltaBpm >= 6.0 -> 18
                deltaBpm >= 3.0 -> 9
                deltaBpm <= -2.0 -> -6 // Lower RHR than baseline -> bonus
                else -> 0
            }
        }

        // High consecutive workout density slightly lowers immediate readiness
        if (workoutsLast3Days >= 3) {
            score -= 8
        }

        return score.coerceIn(15, 100)
    }

    fun formatSleepDuration(minutes: Long): String {
        if (minutes <= 0L) return "—"
        val hours = minutes / 60
        val mins = minutes % 60
        return "${hours}h ${mins.toString().padStart(2, '0')}m"
    }

    fun friendlySourceName(packageName: String): String = when {
        packageName.contains("fitbit", ignoreCase = true) -> "Fitbit / Pixel Watch"
        packageName.contains("withings", ignoreCase = true) -> "Balance Withings"
        packageName.contains("renpho", ignoreCase = true) -> "Balance Renpho"
        packageName.contains("eufy", ignoreCase = true) -> "Balance Eufy"
        packageName.contains("wyze", ignoreCase = true) -> "Balance Wyze"
        packageName.contains("garmin", ignoreCase = true) -> "Garmin"
        packageName.contains("shealth", ignoreCase = true) -> "Samsung Health"
        packageName.contains("fitness", ignoreCase = true) -> "Google Fit"
        packageName == "com.momentum.coach" -> "Momentum"
        packageName.isBlank() -> "Health Connect"
        else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun epochToLocalDateIso(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().toString()
    }
}
