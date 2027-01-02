package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay

/**
 * Pure JVM scheduling helpers for Momentum:
 * - Respects user unavailable days (1=Lundi .. 7=Dimanche) when generating a week
 * - Swaps/moves any workout day cleanly to another day of the week
 * - Enforces unavailable days deterministically even on AI-generated plans
 */
object WorkoutScheduleUseCase {

    val FRENCH_DAYS: List<String> = listOf(
        "Lundi",
        "Mardi",
        "Mercredi",
        "Jeudi",
        "Vendredi",
        "Samedi",
        "Dimanche",
    )

    fun dayNameForIndex(dayIndex: Int): String =
        FRENCH_DAYS[(dayIndex - 1).coerceIn(0, FRENCH_DAYS.lastIndex)]

    fun shortDayLabel(dayIndex: Int): String = dayNameForIndex(dayIndex).take(3)

    /**
     * Picks up to [sessionsPerWeek] active workout day indices (1..7) strictly excluding [unavailableDays],
     * spreading workouts as evenly as possible across available days.
     */
    fun pickActiveDayIndices(
        sessionsPerWeek: Int,
        unavailableDays: Set<Int> = emptySet(),
    ): Set<Int> {
        val cleanUnavailable = unavailableDays.filter { it in 1..7 }.toSet()
        val available = (1..7).filter { it !in cleanUnavailable }
        if (available.isEmpty()) return emptySet()

        val targetCount = sessionsPerWeek.coerceIn(1, 6).coerceAtMost(available.size)

        // Default balanced patterns when no days are blocked
        if (cleanUnavailable.isEmpty()) {
            return when (targetCount) {
                1 -> setOf(1)
                2 -> setOf(1, 4)
                3 -> setOf(1, 3, 5)
                4 -> setOf(1, 2, 4, 6)
                5 -> setOf(1, 2, 3, 5, 6)
                else -> setOf(1, 2, 3, 4, 5, 6)
            }
        }

        if (targetCount == available.size) return available.toSet()
        if (targetCount == 1) return setOf(available.first())

        // Evenly distribute indices across the ordered available days
        val chosen = linkedSetOf<Int>()
        val lastIdx = available.lastIndex.toDouble()
        for (k in 0 until targetCount) {
            val pos = ((k * lastIdx) / (targetCount - 1)).toInt().coerceIn(0, available.lastIndex)
            chosen.add(available[pos])
        }
        // Fill any rounding collisions with remaining available days
        for (day in available) {
            if (chosen.size >= targetCount) break
            chosen.add(day)
        }
        return chosen
    }

    /**
     * Swaps the workout payload of [fromDayIndex] and [toDayIndex] while keeping each day's
     * calendar slot (`dayIndex` and `dayName`) intact and sorted Monday..Sunday.
     */
    fun swapDays(
        plan: WeeklyTrainingPlan,
        fromDayIndex: Int,
        toDayIndex: Int,
    ): WeeklyTrainingPlan {
        if (fromDayIndex == toDayIndex) return plan
        val fromDay = plan.days.find { it.dayIndex == fromDayIndex } ?: return plan
        val toDay = plan.days.find { it.dayIndex == toDayIndex } ?: return plan

        val updatedDays = plan.days.map { day ->
            when (day.dayIndex) {
                fromDayIndex -> toDay.copy(
                    dayIndex = fromDay.dayIndex,
                    dayName = dayNameForIndex(fromDay.dayIndex),
                )
                toDayIndex -> fromDay.copy(
                    dayIndex = toDay.dayIndex,
                    dayName = dayNameForIndex(toDay.dayIndex),
                )
                else -> day
            }
        }.sortedBy { it.dayIndex }

        return plan.copy(days = updatedDays)
    }

    /**
     * Guarantees that no active workout lands on any day in [unavailableDays].
     * If a workout was placed on an unavailable day, it is relocated to an available rest day
     * when possible, or converted into an unavailable rest day.
     */
    fun enforceUnavailableDays(
        plan: WeeklyTrainingPlan,
        unavailableDays: Set<Int>,
    ): WeeklyTrainingPlan {
        val blocked = unavailableDays.filter { it in 1..7 }.toSet()
        if (blocked.isEmpty()) return plan

        var working = plan
        val availableRestSlots = working.days
            .filter { it.dayIndex !in blocked && it.isRestDay }
            .map { it.dayIndex }
            .toMutableList()

        for (blockedIdx in blocked.sorted()) {
            val day = working.days.find { it.dayIndex == blockedIdx } ?: continue
            if (!day.isRestDay) {
                val targetSlot = availableRestSlots.removeFirstOrNull()
                if (targetSlot != null) {
                    working = swapDays(working, blockedIdx, targetSlot)
                }
            }
        }

        val cleanedDays = working.days.map { day ->
            if (day.dayIndex in blocked) {
                buildUnavailableRestDay(day.dayIndex)
            } else {
                day
            }
        }.sortedBy { it.dayIndex }

        return working.copy(days = cleanedDays)
    }

    fun buildUnavailableRestDay(dayIndex: Int): WorkoutDay = WorkoutDay(
        dayIndex = dayIndex,
        dayName = dayNameForIndex(dayIndex),
        title = "Repos — Journée indisponible",
        isRestDay = true,
        environment = TrainingEnvironment.HOME_BODYWEIGHT,
        estimatedDurationMinutes = 0,
        focusArea = "Repos complet",
        intensityRpeTarget = 1,
        warmupSummary = "Journée marquée comme indisponible dans ton horaire.",
        cooldownSummary = "Profite de ton repos pour bien dormir et récupérer.",
        exercises = emptyList(),
    )
}
