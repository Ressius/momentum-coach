package com.momentum.coach.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class WeightUnit(val label: String, val shortLabel: String) {
    LBS("Livres (lb)", "lb"),
    KG("Kilogrammes (kg)", "kg"),
}

@Serializable
enum class ProgressionStyle(val title: String, val subtitle: String) {
    GENTLE_LOW_IMPACT(
        title = "Progression douce",
        subtitle = "Impact articulaire minimal et montée en charge graduelle",
    ),
    PROGRESSIVE_MODERATE_FAST(
        title = "Reprise progressive, augmentation moyennement rapide",
        subtitle = "Démarrage sécuritaire puis hausse dynamique du volume et de l'intensité",
    ),
    PERFORMANCE_FOCUSED(
        title = "Rythme soutenu",
        subtitle = "Progression rapide orientée force, cardio et dépense énergétique",
    ),
}

@Serializable
enum class TrainingEnvironment(val label: String, val description: String) {
    HOME_WITH_EQUIPMENT("Maison (équipée)", "Haltères, élastiques, vélo ou tapis"),
    GYM("Gym", "Machines, poids libres et appareils cardio"),
    OUTDOOR("Extérieur", "Marche rapide, vélo, randonnée, natation"),
    HOME_BODYWEIGHT("Maison (sans équipement)", "Poids du corps et mobilité"),
}

@Serializable
enum class HomeEquipment(val label: String) {
    DUMBBELLS("Haltères"),
    RESISTANCE_BANDS("Bandes élastiques"),
    TREADMILL("Tapis roulant"),
    STATIONARY_BIKE("Vélo stationnaire"),
    BENCH("Banc de musculation"),
    KETTLEBELL("Kettlebell"),
    PULL_UP_BAR("Barre de traction"),
    EXERCISE_MAT("Tapis de sol"),
}

@Serializable
enum class JointConstraint(val label: String) {
    KNEES("Genoux sensibles"),
    LOWER_BACK("Bas du dos"),
    SHOULDERS("Épaules"),
    ANKLES("Chevilles"),
    AVOID_RUNNING_INITIALLY("Éviter la course au début"),
}

@Serializable
data class UserProfile(
    val displayName: String = "Athlète",
    val startWeightLbs: Double = 290.0,
    val currentWeightLbs: Double = 290.0,
    val heightInches: Int = 72, // 6'0" (183 cm)
    val targetYear: Int = 2027,
    val weeklyLossRateLbs: Double = 1.4,
    val progressionStyle: ProgressionStyle = ProgressionStyle.PROGRESSIVE_MODERATE_FAST,
    val sessionsPerWeek: Int = 4,
    val sessionDurationMinutes: Int = 45,
    val preferredEnvironments: Set<TrainingEnvironment> = setOf(
        TrainingEnvironment.HOME_WITH_EQUIPMENT,
        TrainingEnvironment.GYM,
        TrainingEnvironment.OUTDOOR,
    ),
    val homeEquipment: Set<HomeEquipment> = setOf(
        HomeEquipment.DUMBBELLS,
        HomeEquipment.RESISTANCE_BANDS,
        HomeEquipment.STATIONARY_BIKE,
        HomeEquipment.EXERCISE_MAT,
    ),
    val jointConstraints: Set<JointConstraint> = emptySet(),
    val unavailableDayIndices: Set<Int> = emptySet(), // 1=Lundi .. 7=Dimanche
    val preferredUnit: WeightUnit = WeightUnit.LBS,
    val useDynamicColor: Boolean = false,
    val weeklyReviewReminderEnabled: Boolean = true,
    val dailyWorkoutReminderEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val updatedAtEpochMillis: Long = System.currentTimeMillis(),
)

data class WeightMilestone(
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
    val targetWeightLbs: Double,
    val cumulativeLossLbs: Double,
    val estimatedDateLabel: String,
    val isReached: Boolean,
)

data class TrajectorySummary(
    val currentWeightLbs: Double,
    val startWeightLbs: Double,
    val totalLostSoFarLbs: Double,
    val currentBmi: Double,
    val healthyZoneMinLbs: Int,
    val healthyZoneMaxLbs: Int,
    val projectedEnd2027WeightLbs: Double,
    val safeWeeklyRateLbs: Double,
    val recommendedDailyDeficitKcal: Int,
    val minimumDailyCaloriesFloorKcal: Int,
    val milestones: List<WeightMilestone>,
    val overallProgressFraction: Float,
)
