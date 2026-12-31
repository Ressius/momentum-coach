package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyHealthSnapshot
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeightSample
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class ChartTimeRange(val label: String, val days: Int) {
    DAYS_7("7j", 7),
    DAYS_14("14j", 14),
    DAYS_30("30j", 30),
    DAYS_90("90j", 90),
}

data class WeightChartPoint(
    val dateIso: String,
    val shortLabel: String,
    val rawWeightLbs: Double,
    val rolling7DayLbs: Double,
)

data class DailyBarPoint(
    val dateIso: String,
    val shortLabel: String,
    val value: Float,
)

data class ConsistencyMetrics(
    val activeDaysLast14: Int,
    val weeklyGoalCompletionPercent: Int,
    val currentActiveStreakDays: Int,
    val nextMilestoneTitle: String,
    val lbsRemainingToNextMilestone: Double,
    val estimatedWeeksToNextMilestone: Int?,
)

data class ProgressChartsState(
    val range: ChartTimeRange,
    val weightPoints: List<WeightChartPoint>,
    val stepBars: List<DailyBarPoint>,
    val calorieBars: List<DailyBarPoint>,
    val sleepHoursBars: List<DailyBarPoint>,
    val consistency: ConsistencyMetrics,
)

/**
 * Pure JVM analytics engine feeding Phase 5 interactive charts:
 * - Smoothed 7-day rolling weight series + raw smart-scale points (7j / 14j / 30j / 90j)
 * - Daily step, calorie burn, and sleep hour histograms
 * - Kind, sustainable consistency & streak metrics + ETA to the next 2027 milestone
 */
object ProgressAnalyticsUseCase {

    private val shortDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.CANADA_FRENCH)

    fun buildChartsState(
        profile: UserProfile,
        health: HealthDashboardSummary,
        range: ChartTimeRange,
        referenceDate: LocalDate = LocalDate.now(),
    ): ProgressChartsState {
        val trajectory = MilestoneCalculator.computeTrajectory(profile, referenceDate)
        val cutoffDate = referenceDate.minusDays((range.days - 1).toLong())

        val weightPoints = buildWeightSeries(
            samples = health.weightHistory,
            profile = profile,
            cutoffDate = cutoffDate,
            referenceDate = referenceDate,
        )

        val historyByDate = health.dailyHistory.associateBy { it.dateIso }
        val barDaysCount = minOf(range.days, 14) // Keep bar charts super legible on mobile width
        val barDates = ((barDaysCount - 1) downTo 0).map { offset ->
            referenceDate.minusDays(offset.toLong())
        }

        val stepBars = barDates.map { date ->
            val snap = historyByDate[date.toString()]
            DailyBarPoint(
                dateIso = date.toString(),
                shortLabel = date.dayOfMonth.toString(),
                value = (snap?.steps ?: 0L).toFloat(),
            )
        }

        val calorieBars = barDates.map { date ->
            val snap = historyByDate[date.toString()]
            DailyBarPoint(
                dateIso = date.toString(),
                shortLabel = date.dayOfMonth.toString(),
                value = (snap?.totalCaloriesKcal ?: 0).toFloat(),
            )
        }

        val sleepHoursBars = barDates.map { date ->
            val snap = historyByDate[date.toString()]
            val hours = ((snap?.sleepDurationMinutes ?: 0L) / 60f)
            DailyBarPoint(
                dateIso = date.toString(),
                shortLabel = date.dayOfMonth.toString(),
                value = (hours * 10f).roundToInt() / 10f,
            )
        }

        val consistency = computeConsistency(
            profile = profile,
            health = health,
            trajectory = trajectory,
            referenceDate = referenceDate,
        )

        return ProgressChartsState(
            range = range,
            weightPoints = weightPoints,
            stepBars = stepBars,
            calorieBars = calorieBars,
            sleepHoursBars = sleepHoursBars,
            consistency = consistency,
        )
    }

    private fun buildWeightSeries(
        samples: List<WeightSample>,
        profile: UserProfile,
        cutoffDate: LocalDate,
        referenceDate: LocalDate,
    ): List<WeightChartPoint> {
        // Deduplicate to latest weigh-in per date, sorted chronologically
        val sortedByDay = samples
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.maxBy { it.epochMillis } }
            .values
            .sortedBy { it.dateIso }

        val inRange = sortedByDay.filter { sample ->
            val parsed = runCatching { LocalDate.parse(sample.dateIso) }.getOrNull() ?: return@filter false
            !parsed.isBefore(cutoffDate) && !parsed.isAfter(referenceDate)
        }

        if (inRange.isEmpty()) {
            // Provide a clean baseline point from the user's current profile so the chart never appears broken
            return listOf(
                WeightChartPoint(
                    dateIso = referenceDate.toString(),
                    shortLabel = referenceDate.format(shortDateFmt),
                    rawWeightLbs = profile.currentWeightLbs,
                    rolling7DayLbs = profile.currentWeightLbs,
                ),
            )
        }

        return inRange.map { sample ->
            val date = LocalDate.parse(sample.dateIso)
            val rolling = ComputeHealthSummaryUseCase.computeRollingWeightAverage(
                samples = sortedByDay,
                windowEndInclusive = date,
                windowDays = 7,
            ) ?: sample.weightLbs
            WeightChartPoint(
                dateIso = sample.dateIso,
                shortLabel = date.format(shortDateFmt),
                rawWeightLbs = sample.weightLbs,
                rolling7DayLbs = rolling,
            )
        }
    }

    private fun computeConsistency(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: com.momentum.coach.domain.model.TrajectorySummary,
        referenceDate: LocalDate,
    ): ConsistencyMetrics {
        val historyByDate = health.dailyHistory.associateBy { it.dateIso }
        val last14Days = (0L..13L).mapNotNull { offset ->
            historyByDate[referenceDate.minusDays(offset).toString()]
        }
        val activeDays = last14Days.count { isActiveDay(it) }

        // Compassionate streak: counts consecutive days ending today (or yesterday if today hasn't ended yet)
        // where user hit >= 6,000 steps OR logged a workout
        var streak = 0
        val startOffset = if (historyByDate[referenceDate.toString()]?.let(::isActiveDay) == true) 0L else 1L
        for (offset in startOffset..29L) {
            val snap = historyByDate[referenceDate.minusDays(offset).toString()]
            if (snap != null && isActiveDay(snap)) {
                streak += 1
            } else {
                break
            }
        }

        val weeklyPct = if (profile.sessionsPerWeek > 0) {
            ((health.weeklyWorkoutsCompleted.toFloat() / profile.sessionsPerWeek.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
        } else {
            0
        }

        val nextMilestone = trajectory.milestones.firstOrNull { !it.isReached } ?: trajectory.milestones.last()
        val remainingLbs = (profile.currentWeightLbs - nextMilestone.targetWeightLbs).coerceAtLeast(0.0)
        val effectiveRate = health.weeklyWeightTrendLbs
            ?.let { if (it < -0.2) -it else null }
            ?: trajectory.safeWeeklyRateLbs
        val estWeeks = if (remainingLbs <= 0.0) {
            0
        } else if (effectiveRate > 0.1) {
            (remainingLbs / effectiveRate).roundToInt().coerceAtLeast(1)
        } else {
            null
        }

        return ConsistencyMetrics(
            activeDaysLast14 = activeDays,
            weeklyGoalCompletionPercent = weeklyPct,
            currentActiveStreakDays = streak,
            nextMilestoneTitle = nextMilestone.title,
            lbsRemainingToNextMilestone = (remainingLbs * 10.0).roundToInt() / 10.0,
            estimatedWeeksToNextMilestone = estWeeks,
        )
    }

    private fun isActiveDay(snap: DailyHealthSnapshot): Boolean {
        return snap.steps >= 6000L || snap.exerciseSessionsCount > 0 || snap.exerciseMinutes >= 20
    }
}
