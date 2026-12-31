package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyHealthSnapshot
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeightSample
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressAnalyticsUseCaseTest {

    @Test
    fun `weight chart series computes rolling 7d averages across 30-day range`() {
        val refDate = LocalDate.of(2027, 2, 10)
        val samples = listOf(
            WeightSample(epoch(2027, 1, 15), "2027-01-15", 290.0),
            WeightSample(epoch(2027, 1, 22), "2027-01-22", 288.5),
            WeightSample(epoch(2027, 2, 1), "2027-02-01", 286.2),
            WeightSample(epoch(2027, 2, 8), "2027-02-08", 284.8),
            WeightSample(epoch(2027, 2, 10), "2027-02-10", 284.0),
        )
        val profile = UserProfile(startWeightLbs = 290.0, currentWeightLbs = 284.0, heightInches = 72)
        val health = HealthDashboardSummary(
            latestWeightLbs = 284.0,
            weeklyWeightTrendLbs = -1.5,
            weightHistory = samples,
        )

        val state30 = ProgressAnalyticsUseCase.buildChartsState(
            profile = profile,
            health = health,
            range = ChartTimeRange.DAYS_30,
            referenceDate = refDate,
        )

        assertEquals(5, state30.weightPoints.size)
        assertTrue(state30.weightPoints.last().rolling7DayLbs < state30.weightPoints.first().rolling7DayLbs)
        // Next milestone from 284 lb toward 265 lb = 19 lb left (~13 weeks at 1.5 lb/wk)
        assertEquals(19.0, state30.consistency.lbsRemainingToNextMilestone, 0.1)
        assertTrue((state30.consistency.estimatedWeeksToNextMilestone ?: 0) in 10..16)
    }

    @Test
    fun `consistency counts active days and compassionate streak from daily snapshots`() {
        val refDate = LocalDate.of(2027, 2, 10)
        val snapshots = listOf(
            DailyHealthSnapshot(dateIso = "2027-02-10", steps = 8200, totalCaloriesKcal = 3100, sleepDurationMinutes = 450),
            DailyHealthSnapshot(dateIso = "2027-02-09", steps = 4100, exerciseSessionsCount = 1, exerciseMinutes = 45),
            DailyHealthSnapshot(dateIso = "2027-02-08", steps = 7100, totalCaloriesKcal = 2950, sleepDurationMinutes = 420),
            DailyHealthSnapshot(dateIso = "2027-02-07", steps = 2500, exerciseSessionsCount = 0), // Rest day breaking streak
            DailyHealthSnapshot(dateIso = "2027-02-06", steps = 9500),
        )
        val profile = UserProfile(sessionsPerWeek = 4)
        val health = HealthDashboardSummary(
            weeklyWorkoutsCompleted = 3,
            dailyHistory = snapshots,
        )

        val state = ProgressAnalyticsUseCase.buildChartsState(
            profile = profile,
            health = health,
            range = ChartTimeRange.DAYS_14,
            referenceDate = refDate,
        )

        assertEquals(4, state.consistency.activeDaysLast14)
        assertEquals(3, state.consistency.currentActiveStreakDays)
        assertEquals(75, state.consistency.weeklyGoalCompletionPercent)
        assertEquals(14, state.stepBars.size)
        assertEquals(7.5f, state.sleepHoursBars.last().value, 0.05f)
    }

    private fun epoch(year: Int, month: Int, day: Int): Long {
        return LocalDate.of(year, month, day).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}
