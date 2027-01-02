package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HomeEquipment
import com.momentum.coach.domain.model.ProgressionStyle
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

/**
 * Deterministic adaptive workout generator used both offline (gym/outdoors without signal)
 * and when Firebase google-services.json is not yet linked.
 * Mirrors the same progression rules, multi-environment awareness, and Health Connect
 * feedback loops as the cloud Gemini prompt.
 */
object LocalAdaptivePlanGenerator {

    private val FRENCH_DAYS = listOf(
        "Lundi",
        "Mardi",
        "Mercredi",
        "Jeudi",
        "Vendredi",
        "Samedi",
        "Dimanche",
    )

    fun generateWeeklyPlan(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        weekNumber: Int = 1,
        referenceDate: LocalDate = LocalDate.now(),
        sourceLabel: String = "Moteur adaptatif local Momentum",
        unavailableDayIndices: Set<Int> = profile.unavailableDayIndices,
    ): WeeklyTrainingPlan {
        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val activeDaysIndices = WorkoutScheduleUseCase.pickActiveDayIndices(
            sessionsPerWeek = profile.sessionsPerWeek.coerceIn(1, 6),
            unavailableDays = unavailableDayIndices,
        )
        val envList = profile.preferredEnvironments.ifEmpty {
            setOf(TrainingEnvironment.HOME_WITH_EQUIPMENT)
        }.toList()

        val baseRpe = when {
            health.recoveryStatus == RecoveryStatus.LOW -> 6
            profile.progressionStyle == ProgressionStyle.GENTLE_LOW_IMPACT -> 6 + (weekNumber / 4).coerceAtMost(1)
            profile.progressionStyle == ProgressionStyle.PROGRESSIVE_MODERATE_FAST ->
                (6 + (weekNumber / 2)).coerceAtMost(8)
            else -> 8
        }

        val volumeSets = when {
            health.recoveryStatus == RecoveryStatus.LOW -> 3
            weekNumber >= 3 && profile.progressionStyle != ProgressionStyle.GENTLE_LOW_IMPACT -> 4
            else -> 3
        }

        var workoutCounter = 0
        val days = (1..7).map { dayIdx ->
            val dayName = FRENCH_DAYS[dayIdx - 1]
            if (dayIdx in unavailableDayIndices) {
                WorkoutScheduleUseCase.buildUnavailableRestDay(dayIdx)
            } else if (dayIdx !in activeDaysIndices) {
                WorkoutDay(
                    dayIndex = dayIdx,
                    dayName = dayName,
                    title = "Récupération active & Marche",
                    isRestDay = true,
                    environment = TrainingEnvironment.OUTDOOR,
                    estimatedDurationMinutes = 25,
                    focusArea = "Mobilité & NEAT",
                    intensityRpeTarget = 3,
                    warmupSummary = "5 min de mobilité hanches, chevilles et épaules.",
                    cooldownSummary = "Respiration nasale lente 3 min.",
                    exercises = listOf(
                        ExercisePrescription(
                            id = "rest_$dayIdx",
                            name = "Marche légère extérieure ou étirements",
                            muscleGroup = "Récupération",
                            sets = 1,
                            repsOrDuration = "20-30 min",
                            restSeconds = 30,
                            suggestedLoad = "Allure conversationnelle (Zone 1-2)",
                            coachingCue = "Favorise la circulation sanguine et maintiens ta dépense quotidienne sans fatigue.",
                            isLowImpact = true,
                        ),
                    ),
                )
            } else {
                val env = envList[workoutCounter % envList.size]
                val focusSlot = workoutCounter % 4
                workoutCounter += 1
                buildWorkoutForEnvironment(
                    dayIndex = dayIdx,
                    dayName = dayName,
                    environment = env,
                    focusSlot = focusSlot,
                    durationMinutes = profile.sessionDurationMinutes,
                    targetRpe = baseRpe,
                    sets = volumeSets,
                    homeEquipment = profile.homeEquipment,
                )
            }
        }

        val observedTdee = health.avg7DayTotalCaloriesKcal.takeIf { it > 1600 } ?: 2950
        val targetCalories = (observedTdee - trajectory.recommendedDailyDeficitKcal)
            .coerceAtLeast(trajectory.minimumDailyCaloriesFloorKcal)

        val recommendedSteps = when {
            health.weeklyWeightTrendLbs != null && health.weeklyWeightTrendLbs > -0.4 ->
                ((health.avg7DaySteps.takeIf { it > 3500 } ?: 7000L) + 1200L).toInt().coerceIn(7500, 11500)
            health.recoveryStatus == RecoveryStatus.LOW -> 6500
            else -> ((health.avg7DaySteps.takeIf { it > 3500 } ?: 7000L) + 500L).toInt().coerceIn(7500, 10500)
        }

        val rationale = buildRationale(profile, health, trajectory, weekNumber)
        val intensityLabel = when {
            health.recoveryStatus == RecoveryStatus.LOW -> "Décharge contrôlée (RPE ≤ 6)"
            baseRpe >= 8 -> "Progressive soutenue (RPE $baseRpe/10)"
            else -> "Reprise progressive dynamique (RPE $baseRpe/10)"
        }

        val rawPlan = WeeklyTrainingPlan(
            id = "week_${weekNumber}_${UUID.randomUUID().toString().take(8)}",
            weekNumber = weekNumber,
            weekStartIso = monday.toString(),
            themeTitle = "Semaine $weekNumber — Élan Métabolique & Force",
            adjustmentRationale = rationale,
            targetIntensityLevel = intensityLabel,
            recommendedDailySteps = recommendedSteps,
            recommendedDailyCaloriesKcal = targetCalories,
            generatedBy = sourceLabel,
            days = days,
        )

        return SafetyGuardrailsUseCase.sanitizeWeeklyPlan(rawPlan, profile, health, trajectory)
    }

    fun adaptWorkoutDay(
        originalDay: WorkoutDay,
        targetEnvironment: TrainingEnvironment,
        targetDurationMinutes: Int,
        reason: String,
        profile: UserProfile,
        health: HealthDashboardSummary,
    ): WorkoutDay {
        val isFatigue = reason.contains("fatig", ignoreCase = true) ||
            reason.contains("sommeil", ignoreCase = true) ||
            health.recoveryStatus == RecoveryStatus.LOW
        val adjustedRpe = if (isFatigue) 5 else originalDay.intensityRpeTarget.coerceAtMost(8)
        val adjustedSets = if (targetDurationMinutes <= 30 || isFatigue) 3 else 4

        val rebuilt = buildWorkoutForEnvironment(
            dayIndex = originalDay.dayIndex,
            dayName = originalDay.dayName,
            environment = targetEnvironment,
            focusSlot = (originalDay.dayIndex - 1) % 4,
            durationMinutes = targetDurationMinutes,
            targetRpe = adjustedRpe,
            sets = adjustedSets,
            homeEquipment = profile.homeEquipment,
        ).copy(
            title = "${targetEnvironment.label} — Séance adaptée (${targetDurationMinutes}m)",
            warmupSummary = "Adaptation ($reason) : 5 min d'échauffement articulaire ciblé.",
        )

        return SafetyGuardrailsUseCase.sanitizeSingleWorkout(rebuilt, profile, health)
    }

    fun buildOfflineCoachReply(
        userMessage: String,
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        activePlan: WeeklyTrainingPlan?,
    ): String {
        val lower = userMessage.lowercase()
        val weightStr = MilestoneCalculator.formatWeight(profile.currentWeightLbs, profile.preferredUnit)
        val rollingStr = health.rolling7DayWeightLbs?.let {
            MilestoneCalculator.formatWeight(it, profile.preferredUnit)
        } ?: weightStr

        return when {
            "fatig" in lower || "sommeil" in lower || "mal dormi" in lower ->
                "Bien reçu ! Ton score de récupération actuel est de ${health.recoveryScore}/100. " +
                    "Je te conseille de passer en mode faible impact aujourd'hui (RPE 5-6/10) : 25-30 min de marche inclinée ou vélo Zone 2 + 2 circuits légers de mobilité. " +
                    "Tu peux aussi utiliser le bouton « Adapter » sur la séance du jour dans l'onglet Plan."

            "gym" in lower || "maison" in lower || "dehors" in lower || "extérieur" in lower ->
                "Aucun souci pour changer d'environnement ! Va dans l'onglet **Plan** et touche « Adapter » sur ta séance du jour pour basculer instantanément entre Gym, Maison et Extérieur avec tes équipements enregistrés."

            "poids" in lower || "stagne" in lower || "plateau" in lower || "calorie" in lower ->
                "Ton poids actuel est de $weightStr (moyenne lissée 7j : $rollingStr) avec un cap 2027 réaliste à ${MilestoneCalculator.formatWeightInt(trajectory.projectedEnd2027WeightLbs, profile.preferredUnit)}. " +
                    "Repère calorique visé : déficit d'environ ${trajectory.recommendedDailyDeficitKcal} kcal/j (plancher sécurité ${trajectory.minimumDailyCaloriesFloorKcal} kcal/j). " +
                    "Si le poids stagne plus de 14 jours, on augmentera tes pas quotidiens de +1 000 pas avant de réduire les calories."

            else -> {
                val planInfo = activePlan?.let {
                    "Ton plan actif est « ${it.themeTitle} » (${it.recommendedDailySteps} pas/j, ~${it.recommendedDailyCaloriesKcal} kcal/j). "
                }.orEmpty()
                "Je fonctionne présentement en mode local hors-ligne (ajoute `app/google-services.json` pour activer le coaching complet avec Gemini `gemini-helium` en streaming). " +
                    planInfo +
                    "Avec ton profil (${MilestoneCalculator.formatHeight(profile.heightInches)}, $weightStr, récupération ${health.recoveryScore}/100), concentre-toi aujourd'hui sur la constance, la technique propre et une marche active en Zone 2."
            }
        }
    }

    private fun buildRationale(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        weekNumber: Int,
    ): String {
        val parts = mutableListOf<String>()
        health.rolling7DayWeightLbs?.let { avg7 ->
            val trendPart = health.weeklyWeightTrendLbs?.let { trend ->
                val sign = if (trend > 0) "+" else ""
                " (tendance $sign${String.format(Locale.CANADA_FRENCH, "%.1f", trend)} lb/sem.)"
            }.orEmpty()
            parts.add("Poids lissé 7j à ${MilestoneCalculator.formatWeight(avg7, profile.preferredUnit)}$trendPart.")
        } ?: parts.add("Base de départ à ${MilestoneCalculator.formatWeight(profile.currentWeightLbs, profile.preferredUnit)} vers ton cap ${profile.targetYear} (${MilestoneCalculator.formatWeightInt(trajectory.projectedEnd2027WeightLbs, profile.preferredUnit)}).")

        parts.add(
            when (health.recoveryStatus) {
                RecoveryStatus.OPTIMAL ->
                    "Récupération optimale (${health.recoveryScore}/100) : semaine $weekNumber calibrée en progression moyennement rapide avec surcharge contrôlée."
                RecoveryStatus.MODERATE ->
                    "Récupération modérée (${health.recoveryScore}/100) : volume maintenu avec intensité maîtrisée pour soutenir ta perte de poids sans surmenage."
                RecoveryStatus.LOW ->
                    "Fatigue détectée (${health.recoveryScore}/100) : intensité allégée et accent sur le cardio faible impact Zone 2 pour relancer la récupération."
            },
        )
        return parts.joinToString(" ")
    }

    private fun buildWorkoutForEnvironment(
        dayIndex: Int,
        dayName: String,
        environment: TrainingEnvironment,
        focusSlot: Int,
        durationMinutes: Int,
        targetRpe: Int,
        sets: Int,
        homeEquipment: Set<HomeEquipment>,
    ): WorkoutDay {
        return when (environment) {
            TrainingEnvironment.GYM -> buildGymWorkout(dayIndex, dayName, focusSlot, durationMinutes, targetRpe, sets)
            TrainingEnvironment.OUTDOOR -> buildOutdoorWorkout(dayIndex, dayName, durationMinutes, targetRpe)
            TrainingEnvironment.HOME_WITH_EQUIPMENT -> buildHomeEquippedWorkout(
                dayIndex,
                dayName,
                focusSlot,
                durationMinutes,
                targetRpe,
                sets,
                homeEquipment,
            )
            TrainingEnvironment.HOME_BODYWEIGHT -> buildHomeBodyweightWorkout(
                dayIndex,
                dayName,
                durationMinutes,
                targetRpe,
                sets,
            )
        }
    }

    private fun buildGymWorkout(
        dayIndex: Int,
        dayName: String,
        focusSlot: Int,
        durationMinutes: Int,
        targetRpe: Int,
        sets: Int,
    ): WorkoutDay {
        val isUpper = focusSlot % 2 == 0
        val title = if (isUpper) "Gym — Haut du corps & Cardio incliné" else "Gym — Bas du corps, Gainage & Vélo"
        val exercises = if (isUpper) {
            listOf(
                ExercisePrescription(
                    id = "gym_u1_$dayIndex",
                    name = "Développé poitrine machine (Chest Press)",
                    muscleGroup = "Pectoraux / Triceps",
                    sets = sets,
                    repsOrDuration = "10-12 reps",
                    restSeconds = 75,
                    suggestedLoad = "Charge modérée (RPE $targetRpe)",
                    coachingCue = "Omoplates serrées contre le banc, contrôle la phase retour 2 secondes.",
                ),
                ExercisePrescription(
                    id = "gym_u2_$dayIndex",
                    name = "Tirage assis à la poulie (Seated Cable Row)",
                    muscleGroup = "Dos / Biceps",
                    sets = sets,
                    repsOrDuration = "10-12 reps",
                    restSeconds = 75,
                    suggestedLoad = "Charge modérée",
                    coachingCue = "Tire les coudes vers l'arrière sans balancer le buste.",
                ),
                ExercisePrescription(
                    id = "gym_u3_$dayIndex",
                    name = "Tirage vertical poitrine (Lat Pulldown)",
                    muscleGroup = "Grand dorsal",
                    sets = sets,
                    repsOrDuration = "10-12 reps",
                    restSeconds = 60,
                    suggestedLoad = "Charge contrôlée",
                    coachingCue = "Descends la barre vers le haut de la poitrine en gardant les épaules basses.",
                ),
                ExercisePrescription(
                    id = "gym_u4_$dayIndex",
                    name = "Marche inclinée sur tapis roulant (Zone 2)",
                    muscleGroup = "Cardio brûle-graisse",
                    sets = 1,
                    repsOrDuration = "${(durationMinutes / 3).coerceIn(12, 20)} min",
                    restSeconds = 30,
                    suggestedLoad = "Inclinaison 6-9%, vitesse 2.8-3.3 mph",
                    coachingCue = "Sans tenir les poignées si possible ; garde une respiration soutenue mais contrôlée.",
                ),
            )
        } else {
            listOf(
                ExercisePrescription(
                    id = "gym_l1_$dayIndex",
                    name = "Presse à cuisses (Leg Press)",
                    muscleGroup = "Quadriceps / Fessiers",
                    sets = sets,
                    repsOrDuration = "10-12 reps",
                    restSeconds = 90,
                    suggestedLoad = "Charge progressive, genoux alignés",
                    coachingCue = "Ne verrouille pas complètement les genoux en haut, pousse par tout le pied.",
                ),
                ExercisePrescription(
                    id = "gym_l2_$dayIndex",
                    name = "Leg Curl assis (Ischio-jambiers)",
                    muscleGroup = "Ischio-jambiers",
                    sets = sets,
                    repsOrDuration = "12 reps",
                    restSeconds = 60,
                    suggestedLoad = "Charge modérée",
                    coachingCue = "Pause 1 seconde en contraction complète.",
                ),
                ExercisePrescription(
                    id = "gym_l3_$dayIndex",
                    name = "Pallof Press à la poulie (Anti-rotation)",
                    muscleGroup = "Ceinture abdominale",
                    sets = 3,
                    repsOrDuration = "10 reps / côté",
                    restSeconds = 45,
                    suggestedLoad = "Poulie légère à moyenne",
                    coachingCue = "Gaine les abdos et résiste à la torsion du tronc.",
                ),
                ExercisePrescription(
                    id = "gym_l4_$dayIndex",
                    name = "Vélo elliptique ou vélo assis (Intervalles doux)",
                    muscleGroup = "Cardio faible impact",
                    sets = 1,
                    repsOrDuration = "${(durationMinutes / 3).coerceIn(12, 18)} min",
                    restSeconds = 30,
                    suggestedLoad = "Alternance 2 min facile / 1 min soutenu",
                    coachingCue = "Zéro impact sur les articulations, cadence fluide.",
                ),
            )
        }

        return WorkoutDay(
            dayIndex = dayIndex,
            dayName = dayName,
            title = title,
            isRestDay = false,
            environment = TrainingEnvironment.GYM,
            estimatedDurationMinutes = durationMinutes,
            focusArea = if (isUpper) "Force Haut + Zone 2" else "Force Bas + Cardio",
            intensityRpeTarget = targetRpe,
            warmupSummary = "5 min vélo ou tapis léger + rotations épaules/hanches.",
            cooldownSummary = "5 min retour au calme et étirements doux.",
            exercises = exercises,
        )
    }

    private fun buildHomeEquippedWorkout(
        dayIndex: Int,
        dayName: String,
        focusSlot: Int,
        durationMinutes: Int,
        targetRpe: Int,
        sets: Int,
        homeEquipment: Set<HomeEquipment>,
    ): WorkoutDay {
        val hasBike = HomeEquipment.STATIONARY_BIKE in homeEquipment
        val hasTreadmill = HomeEquipment.TREADMILL in homeEquipment
        val hasDumbbells = HomeEquipment.DUMBBELLS in homeEquipment

        val cardioName = when {
            hasBike -> "Vélo stationnaire (Zone 2 + accélérations)"
            hasTreadmill -> "Tapis roulant en marche inclinée"
            else -> "Marche active ou montées de genoux contrôlées"
        }

        val exercises = listOf(
            ExercisePrescription(
                id = "home_1_$dayIndex",
                name = if (hasDumbbells) "Goblet Squat haltère (sur banc ou box)" else "Squat contrôlé au poids du corps",
                muscleGroup = "Jambes / Fessiers",
                sets = sets,
                repsOrDuration = "10-12 reps",
                restSeconds = 75,
                suggestedLoad = if (hasDumbbells) "1 haltère 15-30 lb" else "Poids du corps",
                coachingCue = "Descends en contrôle en poussant les hanches vers l'arrière, genoux alignés.",
            ),
            ExercisePrescription(
                id = "home_2_$dayIndex",
                name = if (hasDumbbells) "Rowing haltère unilatéral en appui" else "Tirage horizontal aux bandes élastiques",
                muscleGroup = "Dos",
                sets = sets,
                repsOrDuration = "10-12 reps / côté",
                restSeconds = 60,
                suggestedLoad = if (hasDumbbells) "Haltère 20-30 lb" else "Élastique tension moyenne",
                coachingCue = "Dos plat, tire vers la hanche en serrant l'omoplate.",
            ),
            ExercisePrescription(
                id = "home_3_$dayIndex",
                name = if (hasDumbbells) "Développé épaules haltères assis" else "Pompes inclinées (mains sur comptoir/banc)",
                muscleGroup = "Épaules / Pectoraux",
                sets = sets,
                repsOrDuration = "10-12 reps",
                restSeconds = 60,
                suggestedLoad = if (hasDumbbells) "2 haltères 12-20 lb" else "Inclinaison adaptée",
                coachingCue = "Abdos engagés, évite de cambrer le bas du dos.",
            ),
            ExercisePrescription(
                id = "home_4_$dayIndex",
                name = "Planche inclinée ou Dead Bug",
                muscleGroup = "Gainage",
                sets = 3,
                repsOrDuration = "30-45 sec",
                restSeconds = 45,
                suggestedLoad = "Poids du corps",
                coachingCue = "Respire calmement tout en gardant le tronc gainé.",
            ),
            ExercisePrescription(
                id = "home_5_$dayIndex",
                name = cardioName,
                muscleGroup = "Cardio métabolique",
                sets = 1,
                repsOrDuration = "${(durationMinutes / 3).coerceIn(12, 20)} min",
                restSeconds = 30,
                suggestedLoad = "Zone 2 (65-75 % FC max)",
                coachingCue = "Maintiens un rythme régulier pour maximiser l'oxydation des graisses.",
            ),
        )

        return WorkoutDay(
            dayIndex = dayIndex,
            dayName = dayName,
            title = if (focusSlot % 2 == 0) "Maison — Circuit Full Body & Cardio" else "Maison — Force Métabolique",
            isRestDay = false,
            environment = TrainingEnvironment.HOME_WITH_EQUIPMENT,
            estimatedDurationMinutes = durationMinutes,
            focusArea = "Full Body Maison",
            intensityRpeTarget = targetRpe,
            warmupSummary = "5 min mobilité articulaire complète + 1 série légère d'échauffement.",
            cooldownSummary = "5 min étirements hanches, dos et mollets.",
            exercises = exercises,
        )
    }

    private fun buildOutdoorWorkout(
        dayIndex: Int,
        dayName: String,
        durationMinutes: Int,
        targetRpe: Int,
    ): WorkoutDay {
        return WorkoutDay(
            dayIndex = dayIndex,
            dayName = dayName,
            title = "Extérieur — Endurance Zone 2 & Côtes",
            isRestDay = false,
            environment = TrainingEnvironment.OUTDOOR,
            estimatedDurationMinutes = durationMinutes,
            focusArea = "Cardio Extérieur",
            intensityRpeTarget = targetRpe,
            warmupSummary = "5 min marche progressive pour monter doucement la fréquence cardiaque.",
            cooldownSummary = "5 min marche lente + étirements mollets et quadriceps.",
            exercises = listOf(
                ExercisePrescription(
                    id = "out_1_$dayIndex",
                    name = "Marche rapide ou vélo extérieur en Zone 2",
                    muscleGroup = "Endurance fondamentale",
                    sets = 1,
                    repsOrDuration = "${(durationMinutes * 0.65).toInt().coerceAtLeast(20)} min",
                    restSeconds = 30,
                    suggestedLoad = "Allure dynamique (tu peux parler en phrases courtes)",
                    coachingCue = "Pousse fort avec les bras, foulée régulière et posture haute.",
                ),
                ExercisePrescription(
                    id = "out_2_$dayIndex",
                    name = "Blocs d'accélération en côte légère ou cadence rapide",
                    muscleGroup = "Cardio métabolique",
                    sets = 5,
                    repsOrDuration = "90 sec soutenu / 90 sec facile",
                    restSeconds = 90,
                    suggestedLoad = "RPE $targetRpe/10 sans courir",
                    coachingCue = "Fais monter le cardio sur ta Pixel Watch tout en restant à faible impact.",
                ),
            ),
        )
    }

    private fun buildHomeBodyweightWorkout(
        dayIndex: Int,
        dayName: String,
        durationMinutes: Int,
        targetRpe: Int,
        sets: Int,
    ): WorkoutDay {
        return WorkoutDay(
            dayIndex = dayIndex,
            dayName = dayName,
            title = "Maison — Poids du corps & Mobilité",
            isRestDay = false,
            environment = TrainingEnvironment.HOME_BODYWEIGHT,
            estimatedDurationMinutes = durationMinutes,
            focusArea = "Poids du corps",
            intensityRpeTarget = targetRpe,
            warmupSummary = "5 min mobilité épaules, colonne et hanches.",
            cooldownSummary = "5 min respiration et étirements doux.",
            exercises = listOf(
                ExercisePrescription(
                    id = "bw_1_$dayIndex",
                    name = "Squat chaise contrôlé",
                    muscleGroup = "Jambes",
                    sets = sets,
                    repsOrDuration = "12 reps",
                    restSeconds = 60,
                    suggestedLoad = "Poids du corps",
                    coachingCue = "Effleure la chaise sans t'écraser puis remonte dynamiquement.",
                ),
                ExercisePrescription(
                    id = "bw_2_$dayIndex",
                    name = "Pompes inclinées (table ou mur)",
                    muscleGroup = "Haut du corps",
                    sets = sets,
                    repsOrDuration = "10-12 reps",
                    restSeconds = 60,
                    suggestedLoad = "Inclinaison adaptée",
                    coachingCue = "Corps bien aligné des épaules aux talons.",
                ),
                ExercisePrescription(
                    id = "bw_3_$dayIndex",
                    name = "Pont fessier au sol (Glute Bridge)",
                    muscleGroup = "Chaîne postérieure",
                    sets = sets,
                    repsOrDuration = "12-15 reps",
                    restSeconds = 45,
                    suggestedLoad = "Poids du corps",
                    coachingCue = "Contracte fort les fessiers 2 secondes en haut du mouvement.",
                ),
                ExercisePrescription(
                    id = "bw_4_$dayIndex",
                    name = "Bird-Dog contrôlé",
                    muscleGroup = "Gainage / Dos",
                    sets = 3,
                    repsOrDuration = "8 reps / côté",
                    restSeconds = 45,
                    suggestedLoad = "Poids du corps",
                    coachingCue = "Allonge bras et jambe opposés sans basculer le bassin.",
                ),
            ),
        )
    }
}
