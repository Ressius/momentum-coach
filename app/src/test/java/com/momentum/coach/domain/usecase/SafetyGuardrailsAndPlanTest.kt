package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.JointConstraint
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGuardrailsAndPlanTest {

    @Test
    fun `guardrails cap RPE, enforce calorie floor, and swap high-impact knee exercises`() {
        val profile = UserProfile(
            startWeightLbs = 290.0,
            currentWeightLbs = 285.0,
            heightInches = 72,
            jointConstraints = setOf(JointConstraint.KNEES),
        )
        val lowRecoveryHealth = HealthDashboardSummary(
            recoveryScore = 38,
            recoveryStatus = RecoveryStatus.LOW,
            avg7DayTotalCaloriesKcal = 3000,
        )
        val trajectory = MilestoneCalculator.computeTrajectory(profile, LocalDate.of(2027, 1, 15))

        val unsafePlan = WeeklyTrainingPlan(
            id = "test_unsafe",
            weekNumber = 1,
            weekStartIso = "2027-01-11",
            themeTitle = "Extreme Week",
            adjustmentRationale = "Initial draft.",
            targetIntensityLevel = "Max",
            recommendedDailySteps = 25_000,
            recommendedDailyCaloriesKcal = 1200, // Unsafe below floor!
            generatedBy = "Test",
            days = listOf(
                WorkoutDay(
                    dayIndex = 1,
                    dayName = "Lundi",
                    title = "HIIT Extreme",
                    isRestDay = false,
                    environment = TrainingEnvironment.GYM,
                    estimatedDurationMinutes = 140, // Too long!
                    focusArea = "Cardio",
                    intensityRpeTarget = 10, // Too high for LOW recovery!
                    warmupSummary = "Warmup",
                    cooldownSummary = "Cooldown",
                    exercises = listOf(
                        ExercisePrescription(
                            id = "e1",
                            name = "Box Jump explosif",
                            muscleGroup = "Jambes",
                            sets = 8,
                            repsOrDuration = "15 reps",
                            restSeconds = 10,
                            suggestedLoad = "Poids du corps",
                            coachingCue = "Jump high",
                            isLowImpact = false,
                        ),
                    ),
                ),
            ),
        )

        val safePlan = SafetyGuardrailsUseCase.sanitizeWeeklyPlan(
            plan = unsafePlan,
            profile = profile,
            health = lowRecoveryHealth,
            trajectory = trajectory,
        )

        assertTrue(safePlan.recommendedDailyCaloriesKcal >= trajectory.minimumDailyCaloriesFloorKcal)
        assertTrue(safePlan.recommendedDailySteps <= 14_000)
        val day = safePlan.days.first()
        assertEquals(90, day.estimatedDurationMinutes)
        assertTrue("Expected RPE <= 6 on LOW recovery, got ${day.intensityRpeTarget}", day.intensityRpeTarget <= 6)
        val ex = day.exercises.first()
        assertTrue("Expected high-impact box jump swapped to low impact", ex.isLowImpact)
        assertFalse(ex.name.contains("Box Jump", ignoreCase = true))
        assertTrue(ex.sets in 1..6)
        assertTrue(ex.restSeconds in 20..240)
    }

    @Test
    fun `local adaptive plan generates 7 days matching requested sessions and environments`() {
        val profile = UserProfile(
            startWeightLbs = 290.0,
            currentWeightLbs = 286.0,
            heightInches = 72,
            sessionsPerWeek = 4,
            sessionDurationMinutes = 45,
            preferredEnvironments = setOf(
                TrainingEnvironment.GYM,
                TrainingEnvironment.HOME_WITH_EQUIPMENT,
                TrainingEnvironment.OUTDOOR,
            ),
        )
        val health = HealthDashboardSummary(
            rolling7DayWeightLbs = 286.5,
            weeklyWeightTrendLbs = -1.4,
            recoveryScore = 84,
            recoveryStatus = RecoveryStatus.OPTIMAL,
        )
        val trajectory = MilestoneCalculator.computeTrajectory(profile, LocalDate.of(2027, 1, 20))

        val plan = LocalAdaptivePlanGenerator.generateWeeklyPlan(
            profile = profile,
            health = health,
            trajectory = trajectory,
            weekNumber = 2,
            referenceDate = LocalDate.of(2027, 1, 20),
        )

        assertEquals(7, plan.days.size)
        assertEquals(4, plan.days.count { !it.isRestDay })
        assertEquals(3, plan.days.count { it.isRestDay })
        assertTrue(plan.adjustmentRationale.contains("286"))
    }

    @Test
    fun `adapting single workout switches environment and lowers RPE on fatigue`() {
        val profile = UserProfile()
        val health = HealthDashboardSummary(recoveryScore = 60, recoveryStatus = RecoveryStatus.MODERATE)
        val trajectory = MilestoneCalculator.computeTrajectory(profile, LocalDate.of(2027, 1, 20))
        val plan = LocalAdaptivePlanGenerator.generateWeeklyPlan(profile, health, trajectory)
        val monday = plan.days.first { !it.isRestDay }

        val adapted = LocalAdaptivePlanGenerator.adaptWorkoutDay(
            originalDay = monday,
            targetEnvironment = TrainingEnvironment.OUTDOOR,
            targetDurationMinutes = 25,
            reason = "Je suis fatigué / peu dormi",
            profile = profile,
            health = health,
        )

        assertEquals(TrainingEnvironment.OUTDOOR, adapted.environment)
        assertEquals(25, adapted.estimatedDurationMinutes)
        assertTrue(adapted.intensityRpeTarget <= 6)
    }
}
