package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderDecisionUseCaseTest {

    private fun samplePlan(
        mondayCompleted: Boolean = false,
        mondayRest: Boolean = false,
    ): WeeklyTrainingPlan {
        return WeeklyTrainingPlan(
            id = "test-plan",
            weekNumber = 1,
            weekStartIso = "2027-01-04",
            themeTitle = "Semaine test",
            adjustmentRationale = "Test",
            targetIntensityLevel = "Modérée",
            recommendedDailySteps = 7500,
            recommendedDailyCaloriesKcal = 2250,
            generatedBy = "Test",
            days = listOf(
                WorkoutDay(
                    dayIndex = 1, // Monday
                    dayName = "Lundi",
                    title = "Full Body Maison",
                    focusArea = "Force",
                    environment = TrainingEnvironment.HOME_WITH_EQUIPMENT,
                    estimatedDurationMinutes = 45,
                    intensityRpeTarget = 7,
                    isRestDay = mondayRest,
                    warmupSummary = "5 min",
                    cooldownSummary = "5 min",
                    exercises = emptyList(),
                    isCompleted = mondayCompleted,
                ),
            ),
        )
    }

    @Test
    fun `fires weekly review reminder on Sunday evening when not sent today`() {
        val profile = UserProfile(
            onboardingCompleted = true,
            weeklyReviewReminderEnabled = true,
            dailyWorkoutReminderEnabled = false,
        )
        // 2027-01-10 is Sunday
        val sundayEvening = LocalDateTime.of(2027, 1, 10, 19, 30)

        val reminder = ReminderDecisionUseCase.evaluate(
            profile = profile,
            activePlan = samplePlan(),
            now = sundayEvening,
            lastWeeklyReviewDateIso = "2027-01-03",
            lastDailyWorkoutDateIso = null,
        )

        assertNotNull(reminder)
        assertEquals(ReminderType.WEEKLY_REVIEW, reminder!!.type)
    }

    @Test
    fun `does not duplicate weekly review reminder on the same Sunday`() {
        val profile = UserProfile(
            onboardingCompleted = true,
            weeklyReviewReminderEnabled = true,
        )
        val sundayEvening = LocalDateTime.of(2027, 1, 10, 20, 0)

        val reminder = ReminderDecisionUseCase.evaluate(
            profile = profile,
            activePlan = samplePlan(),
            now = sundayEvening,
            lastWeeklyReviewDateIso = "2027-01-10",
            lastDailyWorkoutDateIso = null,
        )

        assertNull(reminder)
    }

    @Test
    fun `fires daily workout reminder on incomplete active workout day at 18h`() {
        val profile = UserProfile(
            onboardingCompleted = true,
            weeklyReviewReminderEnabled = true,
            dailyWorkoutReminderEnabled = true,
        )
        // 2027-01-04 is Monday
        val mondayEvening = LocalDateTime.of(2027, 1, 4, 18, 0)

        val reminder = ReminderDecisionUseCase.evaluate(
            profile = profile,
            activePlan = samplePlan(mondayCompleted = false, mondayRest = false),
            now = mondayEvening,
            lastWeeklyReviewDateIso = null,
            lastDailyWorkoutDateIso = null,
        )

        assertNotNull(reminder)
        assertEquals(ReminderType.DAILY_WORKOUT, reminder!!.type)
    }

    @Test
    fun `suppresses daily workout reminder when workout is already completed or rest day`() {
        val profile = UserProfile(
            onboardingCompleted = true,
            dailyWorkoutReminderEnabled = true,
        )
        val mondayEvening = LocalDateTime.of(2027, 1, 4, 18, 0)

        assertNull(
            ReminderDecisionUseCase.evaluate(
                profile = profile,
                activePlan = samplePlan(mondayCompleted = true, mondayRest = false),
                now = mondayEvening,
                lastWeeklyReviewDateIso = null,
                lastDailyWorkoutDateIso = null,
            ),
        )

        assertNull(
            ReminderDecisionUseCase.evaluate(
                profile = profile,
                activePlan = samplePlan(mondayCompleted = false, mondayRest = true),
                now = mondayEvening,
                lastWeeklyReviewDateIso = null,
                lastDailyWorkoutDateIso = null,
            ),
        )
    }
}
