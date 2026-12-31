package com.momentum.coach.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.domain.model.CoachChatMessage
import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.ComputeHealthSummaryUseCase
import com.momentum.coach.domain.usecase.LocalAdaptivePlanGenerator
import com.momentum.coach.domain.usecase.MilestoneCalculator
import com.momentum.coach.domain.usecase.SafetyGuardrailsUseCase
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Gemini AI Coach powered by Firebase AI Logic (`gemini-helium`).
 * - Generates strict JSON structured weekly plans grounded in Health Connect telemetry
 * - Adapts individual workout days on demand (Gym / Home / Outdoor, fatigue, short time)
 * - Streams real-time multi-turn coaching chat
 * - Gracefully falls back to LocalAdaptivePlanGenerator when offline or before google-services.json is configured
 */
class GeminiCoachService(
    private val firebaseProvider: MomentumFirebaseProvider,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    val isCloudGeminiAvailable: Boolean
        get() = firebaseProvider.state.value.isConfigured

    suspend fun generateWeeklyPlan(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        weekNumber: Int,
        previousPlan: WeeklyTrainingPlan? = null,
    ): WeeklyTrainingPlan {
        if (!isCloudGeminiAvailable) {
            return LocalAdaptivePlanGenerator.generateWeeklyPlan(
                profile = profile,
                health = health,
                trajectory = trajectory,
                weekNumber = weekNumber,
            )
        }

        return try {
            val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
            val model = ai.generativeModel(
                modelName = DEFAULT_MODEL,
                generationConfig = generationConfig {
                    temperature = 0.4f
                    responseMimeType = "application/json"
                    responseSchema = weeklyPlanSchema()
                },
                systemInstruction = content {
                    text(COACH_SYSTEM_INSTRUCTION)
                },
            )

            val prompt = buildWeeklyPlanPrompt(profile, health, trajectory, weekNumber, previousPlan)
            val response = model.generateContent(prompt)
            val rawJson = response.text?.trim()
                ?: throw IllegalStateException("Empty Gemini JSON response")

            val dto = json.decodeFromString<GeminiWeeklyPlanDto>(rawJson)
            val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val mappedPlan = dto.toDomain(
                weekNumber = weekNumber,
                weekStartIso = monday.toString(),
                modelLabel = "Gemini ($DEFAULT_MODEL)",
            )

            SafetyGuardrailsUseCase.sanitizeWeeklyPlan(mappedPlan, profile, health, trajectory)
        } catch (e: Exception) {
            Log.w(TAG, "Gemini weekly plan fallback to local adaptive generator", e)
            LocalAdaptivePlanGenerator.generateWeeklyPlan(
                profile = profile,
                health = health,
                trajectory = trajectory,
                weekNumber = weekNumber,
                sourceLabel = "Moteur local (secours hors-ligne)",
            )
        }
    }

    suspend fun adaptSingleWorkout(
        originalDay: WorkoutDay,
        targetEnvironment: TrainingEnvironment,
        targetDurationMinutes: Int,
        userReason: String,
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
    ): WorkoutDay {
        if (!isCloudGeminiAvailable) {
            return LocalAdaptivePlanGenerator.adaptWorkoutDay(
                originalDay = originalDay,
                targetEnvironment = targetEnvironment,
                targetDurationMinutes = targetDurationMinutes,
                reason = userReason,
                profile = profile,
                health = health,
            )
        }

        return try {
            val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
            val model = ai.generativeModel(
                modelName = DEFAULT_MODEL,
                generationConfig = generationConfig {
                    temperature = 0.4f
                    responseMimeType = "application/json"
                    responseSchema = workoutDaySchema()
                },
                systemInstruction = content {
                    text(COACH_SYSTEM_INSTRUCTION)
                },
            )

            val prompt = buildString {
                appendLine(buildAthleteContext(profile, health, trajectory, null))
                appendLine()
                appendLine("MISSION : Adapte UNIQUEMENT cette séance pour aujourd'hui (${originalDay.dayName}, index ${originalDay.dayIndex}).")
                appendLine("- Séance initiale : ${originalDay.title} (${originalDay.focusArea}, ${originalDay.estimatedDurationMinutes} min)")
                appendLine("- Nouvel environnement demandé : ${targetEnvironment.name} (${targetEnvironment.label})")
                appendLine("- Durée cible : $targetDurationMinutes minutes")
                appendLine("- Raison / contexte utilisateur : $userReason")
                appendLine("Retourne uniquement l'objet JSON WorkoutDay en français québécois/standard clair et motivant.")
            }

            val response = model.generateContent(prompt)
            val rawJson = response.text?.trim()
                ?: throw IllegalStateException("Empty Gemini single-day JSON")
            val dto = json.decodeFromString<GeminiWorkoutDayDto>(rawJson)
            val mapped = dto.toDomain(fallbackDayIndex = originalDay.dayIndex, fallbackDayName = originalDay.dayName)
            SafetyGuardrailsUseCase.sanitizeSingleWorkout(mapped, profile, health)
        } catch (e: Exception) {
            Log.w(TAG, "Gemini single-day adaptation fallback to local engine", e)
            LocalAdaptivePlanGenerator.adaptWorkoutDay(
                originalDay = originalDay,
                targetEnvironment = targetEnvironment,
                targetDurationMinutes = targetDurationMinutes,
                reason = userReason,
                profile = profile,
                health = health,
            )
        }
    }

    fun streamCoachReply(
        userMessage: String,
        history: List<CoachChatMessage>,
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        activePlan: WeeklyTrainingPlan?,
    ): Flow<String> = flow {
        if (!isCloudGeminiAvailable) {
            emit(
                LocalAdaptivePlanGenerator.buildOfflineCoachReply(
                    userMessage = userMessage,
                    profile = profile,
                    health = health,
                    trajectory = trajectory,
                    activePlan = activePlan,
                ),
            )
            return@flow
        }

        try {
            val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
            val contextInstruction = buildString {
                appendLine(COACH_SYSTEM_INSTRUCTION)
                appendLine()
                appendLine("DONNÉES EN DIRECT DE L'UTILISATEUR :")
                appendLine(buildAthleteContext(profile, health, trajectory, activePlan))
            }

            val model = ai.generativeModel(
                modelName = DEFAULT_MODEL,
                systemInstruction = content { text(contextInstruction) },
            )

            val chatHistory = history.takeLast(10).map { msg ->
                content(role = if (msg.isFromUser) "user" else "model") {
                    text(msg.text)
                }
            }

            val chat = model.startChat(history = chatHistory)
            var accumulated = ""
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text.orEmpty()
                if (delta.isNotEmpty()) {
                    accumulated += delta
                    emit(accumulated)
                }
            }
            if (accumulated.isBlank()) {
                emit("Je n'ai pas reçu de réponse complète. Réessaie dans un instant.")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Gemini chat stream fallback to local reply", e)
            val fallback = LocalAdaptivePlanGenerator.buildOfflineCoachReply(
                userMessage = userMessage,
                profile = profile,
                health = health,
                trajectory = trajectory,
                activePlan = activePlan,
            )
            emit("$fallback\n\n_(Mode secours local : vérifie ta connexion réseau ou Firebase App Check.)_")
        }
    }

    private fun buildWeeklyPlanPrompt(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        weekNumber: Int,
        previousPlan: WeeklyTrainingPlan?,
    ): String = buildString {
        appendLine(buildAthleteContext(profile, health, trajectory, previousPlan))
        appendLine()
        appendLine("MISSION : Génère un plan d'entraînement complet sur 7 jours (Lundi=1 à Dimanche=7) pour la SEMAINE $weekNumber.")
        appendLine("RÈGLES IMPÉRATIVES :")
        appendLine("1. Exactement ${profile.sessionsPerWeek} jours d'entraînement actif (isRestDay=false) et ${7 - profile.sessionsPerWeek} jours de repos/récupération active (isRestDay=true).")
        appendLine("2. Varie les environnements uniquement parmi : ${profile.preferredEnvironments.joinToString { it.name }}.")
        appendLine("3. Respecte la durée cible de ${profile.sessionDurationMinutes} min et la progression '${profile.progressionStyle.title}'.")
        appendLine("4. Protège les articulations (pas de sauts/course à fort impact au départ à ${profile.currentWeightLbs} lb).")
        appendLine("5. Dans adjustmentRationale, explique concrètement en français comment tu as tenu compte du poids lissé 7j, du sommeil, de la FC repos et du score de récupération (${health.recoveryScore}/100).")
        appendLine("6. Tous les textes doivent être en français clair, naturel et encourageant.")
    }

    private fun buildAthleteContext(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        activePlan: WeeklyTrainingPlan?,
    ): String = buildString {
        appendLine("- Prénom : ${profile.displayName}, Taille : ${MilestoneCalculator.formatHeight(profile.heightInches)}")
        appendLine("- Poids départ : ${profile.startWeightLbs} lb | Poids actuel : ${profile.currentWeightLbs} lb | Moyenne mobile 7j : ${health.rolling7DayWeightLbs ?: "N/A"} lb | Tendance hebdo : ${health.weeklyWeightTrendLbs ?: "N/A"} lb/sem.")
        appendLine("- Trajectoire 2027 envisageable : fin ${profile.targetYear} à ~${trajectory.projectedEnd2027WeightLbs.toInt()} lb (zone santé long terme ${trajectory.healthyZoneMinLbs}-${trajectory.healthyZoneMaxLbs} lb)")
        appendLine("- Déficit calorique cible : ~${trajectory.recommendedDailyDeficitKcal} kcal/j (plancher sécurité ${trajectory.minimumDailyCaloriesFloorKcal} kcal/j)")
        appendLine("- Progression : ${profile.progressionStyle.title} | ${profile.sessionsPerWeek} séances/sem. de ${profile.sessionDurationMinutes} min")
        appendLine("- Lieux : ${profile.preferredEnvironments.joinToString { it.label }}")
        appendLine("- Équipement maison : ${profile.homeEquipment.joinToString { it.label }.ifBlank { "Aucun" }}")
        appendLine("- Contraintes articulaires : ${profile.jointConstraints.joinToString { it.label }.ifBlank { "Aucune déclarée (privilégier faible impact au départ)" }}")
        appendLine("- Health Connect (Pixel Watch / Fitbit) : pas aujourd'hui=${health.todaySteps}, moy 7j=${health.avg7DaySteps}, TDEE moy 7j=${health.avg7DayTotalCaloriesKcal} kcal, sommeil=${ComputeHealthSummaryUseCase.formatSleepDuration(health.lastNightSleepMinutes)}, FC repos=${health.latestRestingHeartRateBpm ?: "N/A"} bpm, séances 7j=${health.weeklyWorkoutsCompleted}")
        appendLine("- Score récupération : ${health.recoveryScore}/100 (${health.recoveryStatus.label})")
        activePlan?.let { plan ->
            val completedCount = plan.days.count { !it.isRestDay && it.isCompleted }
            val rpeAvg = plan.days.mapNotNull { it.completedRpe }.takeIf { it.isNotEmpty() }?.average()
            appendLine("- Plan en cours : ${plan.themeTitle} (Semaine ${plan.weekNumber}), séances complétées=$completedCount, RPE moyen ressenti=${rpeAvg?.let { String.format("%.1f", it) } ?: "N/A"}")
        }
    }

    private fun weeklyPlanSchema(): Schema = Schema.obj(
        properties = mapOf(
            "themeTitle" to Schema.string("Titre motivant de la semaine en français"),
            "adjustmentRationale" to Schema.string("Explication pédagogique de l'adaptation selon le poids, la récupération et les stats Health Connect"),
            "targetIntensityLevel" to Schema.string("Niveau d'intensité court, ex: Reprise progressive dynamique (RPE 7/10)"),
            "recommendedDailySteps" to Schema.integer("Objectif de pas quotidiens entre 6000 et 12000"),
            "recommendedDailyCaloriesKcal" to Schema.integer("Budget calorique quotidien sécuritaire en kcal"),
            "days" to Schema.array(
                items = workoutDaySchema(),
                description = "Exactement 7 jours du lundi (1) au dimanche (7)",
            ),
        ),
    )

    private fun workoutDaySchema(): Schema = Schema.obj(
        properties = mapOf(
            "dayIndex" to Schema.integer("Numéro du jour 1=Lundi à 7=Dimanche"),
            "dayName" to Schema.string("Nom du jour en français"),
            "title" to Schema.string("Titre court de la séance"),
            "isRestDay" to Schema.boolean("true si jour de repos ou récupération active"),
            "environment" to Schema.enumeration(
                values = TrainingEnvironment.entries.map { it.name },
                description = "Environnement de la séance",
            ),
            "estimatedDurationMinutes" to Schema.integer("Durée totale en minutes"),
            "focusArea" to Schema.string("Focus principal, ex: Musculation Haut + Zone 2"),
            "intensityRpeTarget" to Schema.integer("RPE cible de 1 à 10"),
            "warmupSummary" to Schema.string("Résumé de l'échauffement en 1 phrase"),
            "cooldownSummary" to Schema.string("Résumé du retour au calme en 1 phrase"),
            "exercises" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string("Nom de l'exercice en français"),
                        "muscleGroup" to Schema.string("Groupe musculaire ou filière cardio"),
                        "sets" to Schema.integer("Nombre de séries (1 à 5)"),
                        "repsOrDuration" to Schema.string("Répétitions ou durée, ex: 10-12 reps ou 15 min Zone 2"),
                        "restSeconds" to Schema.integer("Repos en secondes entre les séries"),
                        "suggestedLoad" to Schema.string("Charge ou intensité conseillée"),
                        "coachingCue" to Schema.string("Consigne technique courte et sécuritaire"),
                        "isLowImpact" to Schema.boolean("true si faible impact articulaire"),
                    ),
                ),
            ),
        ),
    )

    companion object {
        private const val TAG = "GeminiCoachService"
        const val DEFAULT_MODEL = "gemini-helium"

        private const val COACH_SYSTEM_INSTRUCTION = """
Tu es Momentum, un coach sportif certifié bienveillant, pragmatique et basé sur la science.
Tu accompagnes un utilisateur Android (Pixel 10 + Pixel Watch/Fitbit + balance connectée) qui vise une perte de poids durable et progressive tout au long de 2027.
Principes clés :
- Réponds toujours en français clair, direct et motivant (sans jargon inutile).
- Priorise la constance, la préservation musculaire (musculation progressive) et la dépense énergétique durable (cardio Zone 2, pas quotidiens).
- Protège toujours les articulations en évitant les exercices pliométriques ou la course à fort impact au départ.
- Ne recommande jamais de déficit calorique extrême ni de conseils médicaux cliniques.
"""
    }
}

@Serializable
private data class GeminiWeeklyPlanDto(
    val themeTitle: String = "Semaine adaptative Momentum",
    val adjustmentRationale: String = "",
    val targetIntensityLevel: String = "Progressive",
    val recommendedDailySteps: Int = 8000,
    val recommendedDailyCaloriesKcal: Int = 2200,
    val days: List<GeminiWorkoutDayDto> = emptyList(),
) {
    fun toDomain(weekNumber: Int, weekStartIso: String, modelLabel: String): WeeklyTrainingPlan {
        return WeeklyTrainingPlan(
            id = "gemini_w${weekNumber}_${UUID.randomUUID().toString().take(8)}",
            weekNumber = weekNumber,
            weekStartIso = weekStartIso,
            themeTitle = themeTitle,
            adjustmentRationale = adjustmentRationale,
            targetIntensityLevel = targetIntensityLevel,
            recommendedDailySteps = recommendedDailySteps,
            recommendedDailyCaloriesKcal = recommendedDailyCaloriesKcal,
            generatedBy = modelLabel,
            days = days.mapIndexed { idx, d ->
                d.toDomain(fallbackDayIndex = idx + 1, fallbackDayName = "Jour ${idx + 1}")
            },
        )
    }
}

@Serializable
private data class GeminiWorkoutDayDto(
    val dayIndex: Int = 1,
    val dayName: String = "Lundi",
    val title: String = "Séance Momentum",
    val isRestDay: Boolean = false,
    val environment: String = TrainingEnvironment.HOME_WITH_EQUIPMENT.name,
    val estimatedDurationMinutes: Int = 45,
    val focusArea: String = "Full Body",
    val intensityRpeTarget: Int = 7,
    val warmupSummary: String = "5 min d'échauffement articulaire.",
    val cooldownSummary: String = "5 min de retour au calme.",
    val exercises: List<GeminiExerciseDto> = emptyList(),
) {
    fun toDomain(fallbackDayIndex: Int, fallbackDayName: String): WorkoutDay {
        val env = runCatching { TrainingEnvironment.valueOf(environment) }
            .getOrDefault(TrainingEnvironment.HOME_WITH_EQUIPMENT)
        return WorkoutDay(
            dayIndex = dayIndex.coerceIn(1, 7).takeIf { it > 0 } ?: fallbackDayIndex,
            dayName = dayName.ifBlank { fallbackDayName },
            title = title,
            isRestDay = isRestDay,
            environment = env,
            estimatedDurationMinutes = estimatedDurationMinutes,
            focusArea = focusArea,
            intensityRpeTarget = intensityRpeTarget,
            warmupSummary = warmupSummary,
            cooldownSummary = cooldownSummary,
            exercises = exercises.mapIndexed { i, ex ->
                ExercisePrescription(
                    id = "ex_${dayIndex}_$i",
                    name = ex.name,
                    muscleGroup = ex.muscleGroup,
                    sets = ex.sets,
                    repsOrDuration = ex.repsOrDuration,
                    restSeconds = ex.restSeconds,
                    suggestedLoad = ex.suggestedLoad,
                    coachingCue = ex.coachingCue,
                    isLowImpact = ex.isLowImpact,
                )
            },
        )
    }
}

@Serializable
private data class GeminiExerciseDto(
    val name: String = "Exercice",
    val muscleGroup: String = "Général",
    val sets: Int = 3,
    val repsOrDuration: String = "10-12 reps",
    val restSeconds: Int = 60,
    val suggestedLoad: String = "Modéré",
    val coachingCue: String = "Exécution contrôlée",
    val isLowImpact: Boolean = true,
)
