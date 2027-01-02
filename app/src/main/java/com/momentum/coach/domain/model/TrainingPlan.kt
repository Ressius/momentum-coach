package com.momentum.coach.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ExercisePrescription(
    val id: String,
    val name: String,
    val muscleGroup: String,
    val sets: Int,
    val repsOrDuration: String,
    val restSeconds: Int,
    val suggestedLoad: String,
    val coachingCue: String,
    val isLowImpact: Boolean = true,
    val executionSteps: List<String> = emptyList(),
    val commonMistakeToAvoid: String = "",
    val breathingTip: String = "",
    val videoSearchQuery: String = "",
)

@Serializable
data class WorkoutDay(
    val dayIndex: Int, // 1 = Lundi .. 7 = Dimanche
    val dayName: String,
    val title: String,
    val isRestDay: Boolean,
    val environment: TrainingEnvironment,
    val estimatedDurationMinutes: Int,
    val focusArea: String,
    val intensityRpeTarget: Int,
    val warmupSummary: String,
    val cooldownSummary: String,
    val exercises: List<ExercisePrescription> = emptyList(),
    val isCompleted: Boolean = false,
    val completedRpe: Int? = null,
    val completionNotes: String? = null,
    val completedAtEpochMillis: Long? = null,
)

@Serializable
data class WeeklyTrainingPlan(
    val id: String,
    val weekNumber: Int,
    val weekStartIso: String,
    val themeTitle: String,
    val adjustmentRationale: String,
    val targetIntensityLevel: String,
    val recommendedDailySteps: Int,
    val recommendedDailyCaloriesKcal: Int,
    val generatedBy: String,
    val generatedAtEpochMillis: Long = System.currentTimeMillis(),
    val days: List<WorkoutDay> = emptyList(),
)

@Serializable
data class CoachChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
)
