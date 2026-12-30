package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyHealthSnapshot
import com.momentum.coach.domain.model.ExerciseLogSummary
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.WeightSample
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputeHealthSummaryUseCaseTest {

    @Test
    fun `rolling 7-day weight average handles sparse weigh-ins and computes weekly loss trend`() {
        val refDate = LocalDate.of(2027, 1, 20)
        // Previous 7-day window (Jan 7..13): avg = 289.5
        // Current 7-day window (Jan 14..20): avg = 288.0 (with duplicate reading on Jan 20 -> latest wins)
        val samples = listOf(
            WeightSample(epoch(2027, 1, 8, 8), "2027-01-08", 290.0, "com.withings.wiscale2"),
            WeightSample(epoch(2027, 1, 11, 8), "2027-01-11", 289.0, "com.withings.wiscale2"),
            WeightSample(epoch(2027, 1, 15, 8), "2027-01-15", 288.4, "com.withings.wiscale2"),
            WeightSample(epoch(2027, 1, 20, 7), "2027-01-20", 289.9, "com.withings.wiscale2"),
            WeightSample(epoch(2027, 1, 20, 8), "2027-01-20", 287.6, "com.withings.wiscale2"),
        )

        val summary = ComputeHealthSummaryUseCase.computeSummary(
            weightSamples = samples,
            dailySnapshots = emptyList(),
            rawSessions = emptyList(),
            referenceDate = refDate,
            zoneId = ZoneOffset.UTC,
        )

        assertEquals(287.6, summary.latestWeightLbs!!, 0.01)
        assertEquals("Balance Withings", summary.latestWeightSource)
        assertEquals(288.0, summary.rolling7DayWeightLbs!!, 0.05)
        assertEquals(289.5, summary.previous7DayWeightLbs!!, 0.05)
        assertEquals(-1.5, summary.weeklyWeightTrendLbs!!, 0.05)
    }

    @Test
    fun `deduplicateSessions merges overlapping Momentum and Fitbit workouts preferring wearable telemetry`() {
        val start1 = epoch(2027, 1, 19, 18)
        val momentumWorkout = ExerciseLogSummary(
            id = "m1",
            title = "Full Body Momentum",
            exerciseTypeName = "Musculation",
            startEpochMillis = start1,
            endEpochMillis = start1 + 45 * 60_000L,
            durationMinutes = 45,
            sourcePackage = "com.momentum.coach",
            isFromMomentum = true,
        )
        val fitbitWorkout = ExerciseLogSummary(
            id = "f1",
            title = "Musculation",
            exerciseTypeName = "Musculation",
            startEpochMillis = start1 + 2 * 60_000L, // Started 2 minutes later on Pixel Watch
            endEpochMillis = start1 + 46 * 60_000L,
            durationMinutes = 44,
            sourcePackage = "com.fitbit.FitbitMobile",
            isFromMomentum = false,
        )
        val morningWalk = ExerciseLogSummary(
            id = "f2",
            title = "Marche rapide",
            exerciseTypeName = "Marche",
            startEpochMillis = epoch(2027, 1, 19, 8),
            endEpochMillis = epoch(2027, 1, 19, 8) + 30 * 60_000L,
            durationMinutes = 30,
            sourcePackage = "com.fitbit.FitbitMobile",
            isFromMomentum = false,
        )

        val deduped = ComputeHealthSummaryUseCase.deduplicateSessions(
            listOf(momentumWorkout, fitbitWorkout, morningWalk),
        )

        assertEquals(2, deduped.size)
        assertTrue(deduped.any { it.id == "f1" })
        assertTrue(deduped.none { it.id == "m1" })
        assertTrue(deduped.any { it.id == "f2" })
    }

    @Test
    fun `recovery score drops to LOW on poor sleep plus elevated resting heart rate`() {
        val poorScore = ComputeHealthSummaryUseCase.computeRecoveryScore(
            lastNightSleepMinutes = 290, // 4h50
            avg7DaySleepMinutes = 430,
            latestRestingHr = 72,
            avg7DayRestingHr = 64.0, // +8 bpm above baseline
            workoutsLast3Days = 3,
        )
        val optimalScore = ComputeHealthSummaryUseCase.computeRecoveryScore(
            lastNightSleepMinutes = 470, // 7h50
            avg7DaySleepMinutes = 450,
            latestRestingHr = 61,
            avg7DayRestingHr = 64.0,
            workoutsLast3Days = 1,
        )

        assertTrue("Expected low recovery score (<50), got $poorScore", poorScore < 50)
        assertTrue("Expected optimal recovery score (>=75), got $optimalScore", optimalScore >= 75)
    }

    @Test
    fun `computeSummary aggregates observed 7-day TDEE and steps`() {
        val refDate = LocalDate.of(2027, 1, 20)
        val snapshots = listOf(
            DailyHealthSnapshot(
                dateIso = "2027-01-20",
                steps = 9200,
                activeCaloriesKcal = 620,
                totalCaloriesKcal = 3100,
                restingHeartRateBpm = 62,
                sleepDurationMinutes = 460,
            ),
            DailyHealthSnapshot(
                dateIso = "2027-01-19",
                steps = 7800,
                activeCaloriesKcal = 480,
                totalCaloriesKcal = 2900,
                restingHeartRateBpm = 63,
                sleepDurationMinutes = 440,
            ),
        )

        val summary = ComputeHealthSummaryUseCase.computeSummary(
            weightSamples = emptyList(),
            dailySnapshots = snapshots,
            rawSessions = emptyList(),
            referenceDate = refDate,
            zoneId = ZoneOffset.UTC,
        )

        assertEquals(9200L, summary.todaySteps)
        assertEquals(8500L, summary.avg7DaySteps)
        assertEquals(3000, summary.avg7DayTotalCaloriesKcal)
        assertEquals(RecoveryStatus.OPTIMAL, summary.recoveryStatus)
        assertNotNull(summary.lastSyncEpochMillis)
    }

    private fun epoch(year: Int, month: Int, day: Int, hour: Int): Long {
        return LocalDate.of(year, month, day)
            .atTime(hour, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
    }
}
