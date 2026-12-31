package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import java.time.DayOfWeek
import java.time.LocalDateTime

enum class ReminderType {
    WEEKLY_REVIEW,
    DAILY_WORKOUT,
}

data class CoachingReminder(
    val type: ReminderType,
    val notificationId: Int,
    val title: String,
    val body: String,
)

/**
 * Pure JVM decision engine for smart local coaching notifications:
 * 1. Sunday evening (18:00-22:59) weekly review + next-week Gemini regeneration nudge.
 * 2. Active workout day afternoon/evening (17:00-20:59) gentle reminder if today's session is not yet completed.
 * Prevents duplicate reminders on the same calendar day.
 */
object ReminderDecisionUseCase {

    const val WEEKLY_REVIEW_NOTIFICATION_ID = 2001
    const val DAILY_WORKOUT_NOTIFICATION_ID = 2002

    fun evaluate(
        profile: UserProfile,
        activePlan: WeeklyTrainingPlan?,
        now: LocalDateTime,
        lastWeeklyReviewDateIso: String?,
        lastDailyWorkoutDateIso: String?,
    ): CoachingReminder? {
        if (!profile.onboardingCompleted) return null

        val todayIso = now.toLocalDate().toString()

        // Priority 1: Sunday evening weekly review nudge
        if (
            profile.weeklyReviewReminderEnabled &&
            now.dayOfWeek == DayOfWeek.SUNDAY &&
            now.hour in 18..22 &&
            lastWeeklyReviewDateIso != todayIso
        ) {
            return CoachingReminder(
                type = ReminderType.WEEKLY_REVIEW,
                notificationId = WEEKLY_REVIEW_NOTIFICATION_ID,
                title = "Bilan hebdo Momentum prêt",
                body = "Consulte ta tendance 7 jours et laisse Gemini adapter ta prochaine semaine.",
            )
        }

        // Priority 2: Gentle reminder on an active training day if not yet completed
        if (
            profile.dailyWorkoutReminderEnabled &&
            now.hour in 17..20 &&
            lastDailyWorkoutDateIso != todayIso
        ) {
            val todayDayIndex = now.dayOfWeek.value // 1 = Monday .. 7 = Sunday
            val todayWorkout = activePlan?.days?.find { it.dayIndex == todayDayIndex }
            if (todayWorkout != null && !todayWorkout.isRestDay && !todayWorkout.isCompleted) {
                return CoachingReminder(
                    type = ReminderType.DAILY_WORKOUT,
                    notificationId = DAILY_WORKOUT_NOTIFICATION_ID,
                    title = "Séance du jour : ${todayWorkout.title}",
                    body = "${todayWorkout.environment.label} • ${todayWorkout.estimatedDurationMinutes} min • Garde ton élan !",
                )
            }
        }

        return null
    }
}
