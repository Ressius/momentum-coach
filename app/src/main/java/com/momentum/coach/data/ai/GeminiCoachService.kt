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
import com.momentum.coach.domain.model.DailyCalorieBudgetSummary
import com.momentum.coach.domain.model.DayMealPlan
import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.GroceryListItem
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.MealRecipe
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyMealPlan
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.ComputeHealthSummaryUseCase
import com.momentum.coach.domain.usecase.LocalAdaptivePlanGenerator
import com.momentum.coach.domain.usecase.LocalMealPlanGenerator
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
        weekNote: String = "",
    ): WeeklyTrainingPlan {
        if (!isCloudGeminiAvailable) {
            return LocalAdaptivePlanGenerator.generateWeeklyPlan(
                profile = profile,
                health = health,
                trajectory = trajectory,
                weekNumber = weekNumber,
                sourceLabel = "Moteur local (Firebase non configuré)",
            )
        }

        val prompt = buildWeeklyPlanPrompt(profile, health, trajectory, weekNumber, previousPlan, weekNote)
        var lastError: Throwable? = null

        for (modelName in MODEL_CANDIDATES) {
            try {
                val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
                val model = ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = weeklyPlanSchema()
                    },
                    systemInstruction = content {
                        text(COACH_SYSTEM_INSTRUCTION)
                    },
                )

                val response = model.generateContent(prompt)
                val rawJson = sanitizeJsonOutput(response.text)
                    ?: throw IllegalStateException("Réponse JSON vide de $modelName")

                val dto = json.decodeFromString<GeminiWeeklyPlanDto>(rawJson)
                if (dto.days.isEmpty()) {
                    throw IllegalStateException("Liste des jours vide dans la réponse de $modelName")
                }

                val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val mappedPlan = dto.toDomain(
                    weekNumber = weekNumber,
                    weekStartIso = monday.toString(),
                    modelLabel = "Gemini AI ($modelName)",
                )

                return SafetyGuardrailsUseCase.sanitizeWeeklyPlan(mappedPlan, profile, health, trajectory)
            } catch (e: Exception) {
                Log.w(TAG, "Gemini weekly plan attempt failed on model=$modelName", e)
                lastError = e
            }
        }

        val reason = formatFriendlyError(lastError)
        return LocalAdaptivePlanGenerator.generateWeeklyPlan(
            profile = profile,
            health = health,
            trajectory = trajectory,
            weekNumber = weekNumber,
            sourceLabel = "Secours local ($reason)",
        )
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

        val prompt = buildString {
            appendLine(buildAthleteContext(profile, health, trajectory, null))
            appendLine()
            appendLine("MISSION : Adapte UNIQUEMENT cette séance pour aujourd'hui (${originalDay.dayName}, index ${originalDay.dayIndex}).")
            appendLine("- Séance initiale : ${originalDay.title} (${originalDay.focusArea}, ${originalDay.estimatedDurationMinutes} min)")
            appendLine("- Nouvel environnement demandé : ${targetEnvironment.name} (${targetEnvironment.label})")
            appendLine("- Durée cible : $targetDurationMinutes minutes")
            appendLine("- Raison / contexte utilisateur : $userReason")
            appendLine("Pour chaque exercice, remplis executionSteps (3-4 étapes concrètes), commonMistakeToAvoid, breathingTip et videoSearchQuery.")
            appendLine("Retourne uniquement l'objet JSON WorkoutDay en français clair et motivant.")
        }

        for (modelName in MODEL_CANDIDATES) {
            try {
                val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
                val model = ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = workoutDaySchema()
                    },
                    systemInstruction = content {
                        text(COACH_SYSTEM_INSTRUCTION)
                    },
                )

                val response = model.generateContent(prompt)
                val rawJson = sanitizeJsonOutput(response.text)
                    ?: throw IllegalStateException("Empty Gemini single-day JSON")
                val dto = json.decodeFromString<GeminiWorkoutDayDto>(rawJson)
                val mapped = dto.toDomain(fallbackDayIndex = originalDay.dayIndex, fallbackDayName = originalDay.dayName)
                return SafetyGuardrailsUseCase.sanitizeSingleWorkout(mapped, profile, health)
            } catch (e: Exception) {
                Log.w(TAG, "Gemini single-day adaptation failed on model=$modelName", e)
            }
        }

        return LocalAdaptivePlanGenerator.adaptWorkoutDay(
            originalDay = originalDay,
            targetEnvironment = targetEnvironment,
            targetDurationMinutes = targetDurationMinutes,
            reason = userReason,
            profile = profile,
            health = health,
        )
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

        val contextInstruction = buildString {
            appendLine(COACH_SYSTEM_INSTRUCTION)
            appendLine()
            appendLine("DONNÉES EN DIRECT DE L'UTILISATEUR :")
            appendLine(buildAthleteContext(profile, health, trajectory, activePlan))
        }

        val chatHistory = history.takeLast(10).map { msg ->
            content(role = if (msg.isFromUser) "user" else "model") {
                text(msg.text)
            }
        }

        var lastError: Throwable? = null
        for (modelName in MODEL_CANDIDATES) {
            try {
                val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
                val model = ai.generativeModel(
                    modelName = modelName,
                    systemInstruction = content { text(contextInstruction) },
                )

                val chat = model.startChat(history = chatHistory)
                var accumulated = ""
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        accumulated += delta
                        emit(accumulated)
                    }
                }
                if (accumulated.isNotBlank()) {
                    return@flow
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gemini chat stream failed on model=$modelName", e)
                lastError = e
            }
        }

        val fallback = LocalAdaptivePlanGenerator.buildOfflineCoachReply(
            userMessage = userMessage,
            profile = profile,
            health = health,
            trajectory = trajectory,
            activePlan = activePlan,
        )
        val reason = formatFriendlyError(lastError)
        emit("$fallback\n\n_(Mode secours local : $reason)_")
    }

    private fun buildWeeklyPlanPrompt(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        weekNumber: Int,
        previousPlan: WeeklyTrainingPlan?,
        weekNote: String,
    ): String = buildString {
        val blocked = profile.unavailableDayIndices.filter { it in 1..7 }.sorted()
        val availableCount = 7 - blocked.size
        val activeSessions = profile.sessionsPerWeek.coerceIn(1, 6).coerceAtMost(availableCount)

        appendLine(buildAthleteContext(profile, health, trajectory, previousPlan))
        appendLine()
        appendLine("MISSION : Génère un plan d'entraînement complet sur 7 jours (Lundi=1 à Dimanche=7) pour la SEMAINE $weekNumber.")
        appendLine("RÈGLES IMPÉRATIVES :")
        appendLine("1. Exactement $activeSessions jours d'entraînement actif (isRestDay=false) et ${7 - activeSessions} jours de repos/récupération active (isRestDay=true).")
        if (blocked.isNotEmpty()) {
            val blockedLabels = blocked.joinToString { "${com.momentum.coach.domain.usecase.WorkoutScheduleUseCase.dayNameForIndex(it)} ($it)" }
            appendLine("2. JOURS INDISPONIBLES (OBLIGATOIREMENT isRestDay=true, aucun exercice actif) : $blockedLabels.")
        } else {
            appendLine("2. Aucun jour bloqué cette semaine — répartis les séances de façon équilibrée.")
        }
        appendLine("3. Varie les environnements uniquement parmi : ${profile.preferredEnvironments.joinToString { it.name }}.")
        appendLine("4. Respecte la durée cible de ${profile.sessionDurationMinutes} min et la progression '${profile.progressionStyle.title}'.")
        appendLine("5. Protège les articulations (pas de sauts/course à fort impact au départ à ${profile.currentWeightLbs} lb).")
        appendLine("6. Pour CHAQUE exercice actif, fournis des instructions détaillées : `executionSteps` (3 à 4 étapes concrètes position/mouvement/tempo), `commonMistakeToAvoid`, `breathingTip` et `videoSearchQuery` (requête courte YouTube pour voir la bonne technique).")
        appendLine("7. Dans adjustmentRationale, explique concrètement en français comment tu as tenu compte du poids lissé 7j, du sommeil, de la FC repos et du score de récupération (${health.recoveryScore}/100).")
        if (weekNote.isNotBlank()) {
            appendLine("8. DEMANDE SPÉCIALE DE L'UTILISATEUR CETTE SEMAINE : $weekNote")
        }
        appendLine("Tous les textes doivent être en français clair, naturel et encourageant.")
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
                        "executionSteps" to Schema.array(
                            items = Schema.string("Étape concrète d'exécution (position, mouvement, contrôle)"),
                            description = "3 à 4 étapes claires d'exécution en français",
                        ),
                        "commonMistakeToAvoid" to Schema.string("Erreur fréquente à éviter en 1 phrase"),
                        "breathingTip" to Schema.string("Conseil de respiration pendant le mouvement"),
                        "videoSearchQuery" to Schema.string("Requête courte YouTube pour voir une démo vidéo propre"),
                    ),
                ),
            ),
        ),
    )

    suspend fun generateWeeklyMealPlan(
        profile: UserProfile,
        budget: DailyCalorieBudgetSummary,
        prefs: HouseholdFoodPreferences,
    ): WeeklyMealPlan {
        if (!isCloudGeminiAvailable) {
            return LocalMealPlanGenerator.generateWeeklyMealPlan(
                profile = profile,
                budget = budget,
                prefs = prefs,
            )
        }

        val partner = prefs.partnerName.ifBlank { "Ma conjointe" }
        val prompt = buildString {
            appendLine("MISSION : Génère un plan alimentaire complet sur 7 jours (Lundi=1 à Dimanche=7) pour 2 PERSONNES au Québec (${profile.displayName} et $partner), ainsi que la LISTE D'ÉPICERIE CONSOLIDÉE pour faire la commande chez Maxi (PC Express).")
            appendLine()
            appendLine("PARAMÈTRES DU FOYER :")
            appendLine("- Budget calorique quotidien pour ${profile.displayName} : ~${budget.dailyCalorieBudgetKcal} kcal/j et ${budget.dailyProteinTargetGrams} g protéines/j (perte de poids durable à partir de ${profile.currentWeightLbs} lb)")
            appendLine("- Repère quotidien pour $partner : ~${prefs.partnerDailyCaloriesTarget} kcal/j")
            appendLine("- Cuisiner un seul plat commun avec portions ajustées pour chacun : ${prefs.cookOnceForTwo}")
            appendLine("- Style culinaire : ${prefs.preferredStyle.label}")
            appendLine("- Temps de préparation max en semaine : ${prefs.maxPrepMinutesWeekday} min")
            appendLine("- Budget épicerie hebdo visé (Maxi CAD) : ~${prefs.weeklyGroceryBudgetCad} $")
            appendLine("- Aliments à éviter / allergies : ${prefs.dislikedOrAllergicFoods.ifBlank { "Aucun" }}")
            appendLine()
            appendLine("RÈGLES :")
            appendLine("1. Utilise des ingrédients faciles à trouver chez Maxi au Québec (Choix du Président / Sans Nom / frais).")
            appendLine("2. Réutilise intelligemment les ingrédients et les restes pour éviter le gaspillage et respecter le budget.")
            appendLine("3. Pour chaque repas, précise clairement `yourPortionNote` et `partnerPortionNote`.")
            appendLine("4. Dans `groceryItems`, consolide les quantités totales pour 2 personnes et indique dans `searchQueryForMaxi` un terme court propre pour la recherche sur maxi.ca (ex: 'poitrine de poulet', 'yogourt grec 0%', 'brocoli').")
        }

        var lastError: Throwable? = null
        for (modelName in MODEL_CANDIDATES) {
            try {
                val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
                val model = ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = weeklyMealPlanSchema()
                    },
                    systemInstruction = content {
                        text(COACH_SYSTEM_INSTRUCTION)
                    },
                )

                val response = model.generateContent(prompt)
                val rawJson = sanitizeJsonOutput(response.text)
                    ?: throw IllegalStateException("Empty Gemini meal plan JSON")
                val dto = json.decodeFromString<GeminiWeeklyMealPlanDto>(rawJson)
                if (dto.days.isEmpty()) {
                    throw IllegalStateException("Empty meal plan days")
                }
                val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                return dto.toDomain(
                    weekStartIso = monday.toString(),
                    modelLabel = "Gemini AI ($modelName)",
                )
            } catch (e: Exception) {
                Log.w(TAG, "Gemini meal plan attempt failed on model=$modelName", e)
                lastError = e
            }
        }

        return LocalMealPlanGenerator.generateWeeklyMealPlan(
            profile = profile,
            budget = budget,
            prefs = prefs,
            sourceLabel = "Planificateur local (${formatFriendlyError(lastError)})",
        )
    }

    private fun sanitizeJsonOutput(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun formatFriendlyError(error: Throwable?): String {
        val msg = error?.localizedMessage.orEmpty()
        return when {
            msg.contains("API", ignoreCase = true) && msg.contains("disabled", ignoreCase = true) ->
                "active Firebase AI Logic dans Firebase Console"
            msg.contains("403", ignoreCase = true) || msg.contains("permission", ignoreCase = true) ->
                "accès refusé (vérifie Firebase AI Logic / Gemini Developer API dans la console)"
            msg.contains("401", ignoreCase = true) || msg.contains("App Check", ignoreCase = true) ->
                "vérification App Check requise dans Firebase Console"
            msg.contains("429", ignoreCase = true) || msg.contains("quota", ignoreCase = true) ->
                "quota temporairement atteint — réessaie dans 1 min"
            msg.contains("Unable to resolve host", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
                "connexion réseau indisponible"
            msg.isNotBlank() -> msg.take(90)
            else -> "secours hors-ligne"
        }
    }

    private fun weeklyMealPlanSchema(): Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Titre motivant du menu de la semaine en français"),
            "coachNote" to Schema.string("Conseil court expliquant comment le menu soutient le déficit calorique et la simplicité pour 2"),
            "householdSummary" to Schema.string("Résumé court pour 2 personnes"),
            "estimatedWeeklyCostCad" to Schema.integer("Coût estimé chez Maxi en dollars CAD pour 2 personnes"),
            "days" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dayIndex" to Schema.integer("1=Lundi à 7=Dimanche"),
                        "dayName" to Schema.string("Nom du jour en français"),
                        "meals" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "slotLabel" to Schema.string("Déjeuner, Dîner, Souper ou Collation"),
                                    "name" to Schema.string("Nom appétissant du repas"),
                                    "prepMinutes" to Schema.integer("Temps de préparation en minutes"),
                                    "yourCaloriesKcal" to Schema.integer("Calories estimées pour ta portion"),
                                    "yourProteinGrams" to Schema.integer("Protéines en grammes pour ta portion"),
                                    "yourPortionNote" to Schema.string("Détail de ta portion"),
                                    "partnerPortionNote" to Schema.string("Détail de la portion pour ta conjointe"),
                                    "keyIngredients" to Schema.array(items = Schema.string("Ingrédient principal")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            "groceryItems" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string("Nom de l'article d'épicerie"),
                        "quantityLabel" to Schema.string("Quantité consolidée pour 2 personnes, ex: 1,5 kg ou 2 pots"),
                        "category" to Schema.enumeration(
                            values = GroceryCategory.entries.map { it.name },
                            description = "Rayon Maxi",
                        ),
                        "searchQueryForMaxi" to Schema.string("Requête courte propre pour maxi.ca"),
                    ),
                ),
            ),
        ),
    )

    companion object {
        private const val TAG = "GeminiCoachService"
        const val DEFAULT_MODEL = "gemini-4-hydrogen"
        private val MODEL_CANDIDATES = listOf(
            "gemini-4-hydrogen",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-helium",
        )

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
                    executionSteps = ex.executionSteps,
                    commonMistakeToAvoid = ex.commonMistakeToAvoid,
                    breathingTip = ex.breathingTip,
                    videoSearchQuery = ex.videoSearchQuery,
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
    val executionSteps: List<String> = emptyList(),
    val commonMistakeToAvoid: String = "",
    val breathingTip: String = "",
    val videoSearchQuery: String = "",
)

@Serializable
private data class GeminiWeeklyMealPlanDto(
    val title: String = "Menu Semaine — 2 personnes",
    val coachNote: String = "",
    val householdSummary: String = "2 personnes",
    val estimatedWeeklyCostCad: Int = 180,
    val days: List<GeminiDayMealDto> = emptyList(),
    val groceryItems: List<GeminiGroceryItemDto> = emptyList(),
) {
    fun toDomain(weekStartIso: String, modelLabel: String): WeeklyMealPlan {
        val mappedDays = days.mapIndexed { idx, d ->
            val recipes = d.meals.mapIndexed { mIdx, m ->
                MealRecipe(
                    id = "gm_${idx}_$mIdx",
                    slotLabel = m.slotLabel,
                    name = m.name,
                    prepMinutes = m.prepMinutes.coerceIn(2, 90),
                    yourCaloriesKcal = m.yourCaloriesKcal.coerceIn(50, 1500),
                    yourProteinGrams = m.yourProteinGrams.coerceIn(0, 120),
                    yourPortionNote = m.yourPortionNote,
                    partnerPortionNote = m.partnerPortionNote,
                    keyIngredients = m.keyIngredients,
                )
            }
            DayMealPlan(
                dayIndex = d.dayIndex.coerceIn(1, 7).takeIf { it > 0 } ?: (idx + 1),
                dayName = d.dayName.ifBlank { "Jour ${idx + 1}" },
                totalYourCaloriesKcal = recipes.sumOf { it.yourCaloriesKcal },
                totalYourProteinGrams = recipes.sumOf { it.yourProteinGrams },
                meals = recipes,
            )
        }
        val mappedGrocery = groceryItems.mapIndexed { gIdx, g ->
            val cat = runCatching { GroceryCategory.valueOf(g.category) }
                .getOrDefault(GroceryCategory.PANTRY)
            GroceryListItem(
                id = "gg_$gIdx",
                name = g.name,
                quantityLabel = g.quantityLabel.ifBlank { "1 unité" },
                category = cat,
                searchQueryForMaxi = g.searchQueryForMaxi.ifBlank { g.name },
            )
        }
        return WeeklyMealPlan(
            id = "gmeal_${UUID.randomUUID().toString().take(8)}",
            weekStartIso = weekStartIso,
            title = title,
            coachNote = coachNote,
            householdSummary = householdSummary,
            estimatedWeeklyCostCad = estimatedWeeklyCostCad.coerceIn(80, 450),
            generatedBy = modelLabel,
            days = mappedDays,
            groceryItems = mappedGrocery,
        )
    }
}

@Serializable
private data class GeminiDayMealDto(
    val dayIndex: Int = 1,
    val dayName: String = "Lundi",
    val meals: List<GeminiMealRecipeDto> = emptyList(),
)

@Serializable
private data class GeminiMealRecipeDto(
    val slotLabel: String = "Repas",
    val name: String = "Repas équilibré",
    val prepMinutes: Int = 20,
    val yourCaloriesKcal: Int = 550,
    val yourProteinGrams: Int = 40,
    val yourPortionNote: String = "Portion complète",
    val partnerPortionNote: String = "Portion adaptée",
    val keyIngredients: List<String> = emptyList(),
)

@Serializable
private data class GeminiGroceryItemDto(
    val name: String = "Article",
    val quantityLabel: String = "1 unité",
    val category: String = GroceryCategory.PANTRY.name,
    val searchQueryForMaxi: String = "",
)

