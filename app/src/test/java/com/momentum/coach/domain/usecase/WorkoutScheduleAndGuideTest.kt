package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutScheduleAndGuideTest {

    @Test
    fun `pickActiveDayIndices strictly excludes unavailable days and caps to available slots`() {
        val unavailable = setOf(1, 3, 5, 7) // Only Tue(2), Thu(4), Sat(6) available
        val picked = WorkoutScheduleUseCase.pickActiveDayIndices(
            sessionsPerWeek = 4,
            unavailableDays = unavailable,
        )

        assertEquals(setOf(2, 4, 6), picked)
        assertTrue(picked.none { it in unavailable })
    }

    @Test
    fun `enforceUnavailableDays relocates active workout off blocked days`() {
        val profile = UserProfile(sessionsPerWeek = 4, unavailableDayIndices = setOf(1, 4))
        val health = HealthDashboardSummary()
        val trajectory = MilestoneCalculator.computeTrajectory(profile)

        // Generate without unavailable days first (Monday=1 and Thursday=4 would normally be active)
        val raw = LocalAdaptivePlanGenerator.generateWeeklyPlan(
            profile = profile.copy(unavailableDayIndices = emptySet()),
            health = health,
            trajectory = trajectory,
            unavailableDayIndices = emptySet(),
        )
        val enforced = WorkoutScheduleUseCase.enforceUnavailableDays(raw, setOf(1, 4))

        val monday = enforced.days.first { it.dayIndex == 1 }
        val thursday = enforced.days.first { it.dayIndex == 4 }
        assertTrue(monday.isRestDay)
        assertTrue(thursday.isRestDay)
        assertEquals(4, enforced.days.count { !it.isRestDay })
    }

    @Test
    fun `swapDays exchanges workout payloads while preserving calendar day indices and names`() {
        val profile = UserProfile(sessionsPerWeek = 4)
        val plan = LocalAdaptivePlanGenerator.generateWeeklyPlan(
            profile = profile,
            health = HealthDashboardSummary(),
            trajectory = MilestoneCalculator.computeTrajectory(profile),
        )
        val originalMonTitle = plan.days.first { it.dayIndex == 1 }.title
        val originalWedTitle = plan.days.first { it.dayIndex == 3 }.title

        val swapped = WorkoutScheduleUseCase.swapDays(plan, fromDayIndex = 1, toDayIndex = 3)
        val newMon = swapped.days.first { it.dayIndex == 1 }
        val newWed = swapped.days.first { it.dayIndex == 3 }

        assertEquals("Lundi", newMon.dayName)
        assertEquals("Mercredi", newWed.dayName)
        assertEquals(originalWedTitle, newMon.title)
        assertEquals(originalMonTitle, newWed.title)
    }

    @Test
    fun `ExerciseGuideLibrary resolves steps, pattern, mistake warning, and YouTube URL`() {
        val squat = ExercisePrescription(
            id = "ex1",
            name = "Goblet Squat haltère",
            muscleGroup = "Jambes / Fessiers",
            sets = 4,
            repsOrDuration = "10-12 reps",
            restSeconds = 75,
            suggestedLoad = "25 lb",
            coachingCue = "Dos neutre",
        )

        val guide = ExerciseGuideLibrary.resolveGuide(squat)
        assertEquals(MovementPattern.SQUAT, guide.pattern)
        assertTrue(guide.steps.size >= 3)
        assertFalse(guide.commonMistake.isBlank())
        assertFalse(guide.breathingTip.isBlank())
        assertTrue(guide.youtubeUrl.startsWith("https://www.youtube.com/results?search_query="))
    }
}
