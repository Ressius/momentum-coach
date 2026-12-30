package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeightUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneCalculatorTest {

    @Test
    fun `default 6ft 290lbs profile generates three progressive realistic 2027 milestones`() {
        val profile = UserProfile(
            startWeightLbs = 290.0,
            currentWeightLbs = 290.0,
            heightInches = 72,
            targetYear = 2027,
            weeklyLossRateLbs = 1.4,
        )

        val summary = MilestoneCalculator.computeTrajectory(
            profile = profile,
            referenceDate = LocalDate.of(2026, 12, 30),
        )

        assertEquals(3, summary.milestones.size)
        // Healthy reference zone for 6'0" (72 in): 185 - 205 lb
        assertEquals(185, summary.healthyZoneMinLbs)
        assertEquals(205, summary.healthyZoneMaxLbs)

        // End of 2027 realistic projection from 290 lb at 1.4 lb/week over 52 weeks -> ~215 lb
        assertEquals(215.0, summary.projectedEnd2027WeightLbs, 5.1)

        // Milestones strictly descend toward end of 2027 goal
        assertTrue(summary.milestones[0].targetWeightLbs < 290.0)
        assertTrue(summary.milestones[1].targetWeightLbs < summary.milestones[0].targetWeightLbs)
        assertTrue(summary.milestones[2].targetWeightLbs <= summary.milestones[1].targetWeightLbs)
        assertFalse(summary.milestones[0].isReached)
        assertEquals(0f, summary.overallProgressFraction, 0.001f)
    }

    @Test
    fun `safety guardrails clamp extreme weekly loss rates and calorie deficits`() {
        val extremeProfile = UserProfile(
            startWeightLbs = 290.0,
            currentWeightLbs = 290.0,
            heightInches = 72,
            weeklyLossRateLbs = 5.0, // Unsafe extreme rate
        )

        val summary = MilestoneCalculator.computeTrajectory(
            profile = extremeProfile,
            referenceDate = LocalDate.of(2026, 12, 30),
        )

        assertEquals(MilestoneCalculator.MAX_SAFE_WEEKLY_LOSS_LBS, summary.safeWeeklyRateLbs, 0.001)
        assertTrue(summary.recommendedDailyDeficitKcal <= MilestoneCalculator.MAX_SAFE_DEFICIT_KCAL)
        assertTrue(summary.minimumDailyCaloriesFloorKcal >= 1800)
    }

    @Test
    fun `progress updates correctly when weight drops past first milestone`() {
        val profile = UserProfile(
            startWeightLbs = 290.0,
            currentWeightLbs = 260.0,
            heightInches = 72,
            targetYear = 2027,
            weeklyLossRateLbs = 1.4,
        )

        val summary = MilestoneCalculator.computeTrajectory(
            profile = profile,
            referenceDate = LocalDate.of(2027, 5, 1),
        )

        assertEquals(30.0, summary.totalLostSoFarLbs, 0.001)
        assertTrue(summary.milestones[0].isReached)
        assertTrue(summary.overallProgressFraction > 0.3f)
    }

    @Test
    fun `height and weight formatting work for imperial and metric`() {
        assertEquals("6'0\" (183 cm)", MilestoneCalculator.formatHeight(72))
        assertEquals("290 lb", MilestoneCalculator.formatWeightInt(290.0, WeightUnit.LBS))
        assertEquals("132 kg", MilestoneCalculator.formatWeightInt(290.0, WeightUnit.KG))
    }
}
