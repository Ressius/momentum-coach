package com.momentum.coach.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.WorkoutScheduleUseCase
import com.momentum.coach.ui.MomentumUiState
import com.momentum.coach.ui.components.ExerciseDetailSheet
import com.momentum.coach.ui.components.MomentumCard
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeeklyPlanScreen(
    uiState: MomentumUiState,
    onGeneratePlan: (advanceWeek: Boolean, unavailableDays: Set<Int>, sessionsPerWeek: Int, weekNote: String) -> Unit,
    onSwapWorkoutDays: (fromDayIndex: Int, toDayIndex: Int) -> Unit,
    onAdaptDay: (dayIndex: Int, env: TrainingEnvironment, durationMinutes: Int, reason: String) -> Unit,
    onMarkDayCompleted: (dayIndex: Int, rpe: Int, notes: String) -> Unit,
    onStartGuidedWorkout: (WorkoutDay) -> Unit,
    onOpenExerciseVideo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = uiState.activePlan
    val todayDayIndex = remember { LocalDate.now().dayOfWeek.value } // 1 = Monday .. 7 = Sunday
    var selectedDayIndex by rememberSaveable { mutableIntStateOf(todayDayIndex) }
    var adaptDialogDay by remember { mutableStateOf<WorkoutDay?>(null) }
    var completeDialogDay by remember { mutableStateOf<WorkoutDay?>(null) }
    var moveDialogDay by remember { mutableStateOf<WorkoutDay?>(null) }
    var selectedExerciseForDetail by remember { mutableStateOf<ExercisePrescription?>(null) }
    var pendingGenerateAdvanceWeek by remember { mutableStateOf<Boolean?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Plan d'entraînement",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (uiState.isCloudGeminiAvailable) {
                        "Propulsé par Gemini AI (gemini-4-hydrogen)"
                    } else {
                        "Moteur adaptatif local (prêt pour Gemini Cloud)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            if (uiState.isGeneratingPlan) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }

        if (plan == null) {
            MomentumCard(cornerRadius = 24.dp, contentPadding = 22.dp) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Crée ta première semaine adaptative",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Choisis tes jours indisponibles et laisse Momentum bâtir un plan sur 7 jours adapté à ton profil (${uiState.profile.sessionsPerWeek}× ${uiState.profile.sessionDurationMinutes} min), à tes lieux et à tes données Health Connect.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { pendingGenerateAdvanceWeek = false },
                    enabled = !uiState.isGeneratingPlan,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text(if (uiState.isGeneratingPlan) "Génération en cours..." else "Configurer & Générer Semaine 1")
                }
            }
            return@Column
        }

        // Adaptation Summary Card
        MomentumCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = plan.themeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Semaine ${plan.weekNumber}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            Text(
                text = plan.adjustmentRationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = "${plan.targetIntensityLevel} · ${plan.recommendedDailySteps} pas/j · ~${plan.recommendedDailyCaloriesKcal} kcal/j",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            if (uiState.profile.unavailableDayIndices.isNotEmpty()) {
                val blockedText = uiState.profile.unavailableDayIndices
                    .sorted()
                    .joinToString(", ") { WorkoutScheduleUseCase.shortDayLabel(it) }
                Text(
                    text = "Jours indisponibles bloqués : $blockedText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "Source : ${plan.generatedBy}",
                style = MaterialTheme.typography.labelSmall,
                color = if (plan.generatedBy.startsWith("Gemini")) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondary
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { pendingGenerateAdvanceWeek = false },
                    enabled = !uiState.isGeneratingPlan,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Réajuster")
                }
                Button(
                    onClick = { pendingGenerateAdvanceWeek = true },
                    enabled = !uiState.isGeneratingPlan,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Sem. ${plan.weekNumber + 1}")
                }
            }
        }

        // Day Selector Strip (Lun .. Dim)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            plan.days.sortedBy { it.dayIndex }.forEach { day ->
                val isSelected = day.dayIndex == selectedDayIndex
                val label = buildString {
                    append(day.dayName.take(3))
                    if (day.isCompleted) append(" ✓")
                    else if (day.isRestDay) append(" ·")
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedDayIndex = day.dayIndex },
                    label = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                )
            }
        }

        // Selected Workout Day Detail
        val selectedDay = plan.days.find { it.dayIndex == selectedDayIndex } ?: plan.days.firstOrNull()
        if (selectedDay != null) {
            val isAdaptingThisDay = uiState.isAdaptingDayIndex == selectedDay.dayIndex
            WorkoutDayDetailCard(
                day = selectedDay,
                isAdapting = isAdaptingThisDay,
                onStartGuidedClick = { onStartGuidedWorkout(selectedDay) },
                onAdaptClick = { adaptDialogDay = selectedDay },
                onMoveDayClick = { moveDialogDay = selectedDay },
                onMarkCompleteClick = { completeDialogDay = selectedDay },
                onExerciseClick = { selectedExerciseForDetail = it },
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    pendingGenerateAdvanceWeek?.let { advanceWeek ->
        GenerateWeekDialog(
            targetWeekNumber = when {
                plan == null -> 1
                advanceWeek -> plan.weekNumber + 1
                else -> plan.weekNumber
            },
            initialUnavailableDays = uiState.profile.unavailableDayIndices,
            initialSessionsPerWeek = uiState.profile.sessionsPerWeek,
            isCloudGemini = uiState.isCloudGeminiAvailable,
            onDismiss = { pendingGenerateAdvanceWeek = null },
            onConfirm = { unavailableDays, sessionsCount, note ->
                onGeneratePlan(advanceWeek, unavailableDays, sessionsCount, note)
                pendingGenerateAdvanceWeek = null
            },
        )
    }

    moveDialogDay?.let { sourceDay ->
        val allDays = plan?.days?.sortedBy { it.dayIndex }.orEmpty()
        MoveWorkoutDayDialog(
            sourceDay = sourceDay,
            allDays = allDays,
            onDismiss = { moveDialogDay = null },
            onSelectTargetDay = { targetDayIndex ->
                onSwapWorkoutDays(sourceDay.dayIndex, targetDayIndex)
                selectedDayIndex = targetDayIndex
                moveDialogDay = null
            },
        )
    }

    adaptDialogDay?.let { targetDay ->
        AdaptWorkoutDialog(
            day = targetDay,
            onDismiss = { adaptDialogDay = null },
            onConfirm = { env, duration, reason ->
                onAdaptDay(targetDay.dayIndex, env, duration, reason)
                adaptDialogDay = null
            },
        )
    }

    completeDialogDay?.let { targetDay ->
        CompleteWorkoutDialog(
            day = targetDay,
            onDismiss = { completeDialogDay = null },
            onConfirm = { rpe, notes ->
                onMarkDayCompleted(targetDay.dayIndex, rpe, notes)
                completeDialogDay = null
            },
        )
    }

    selectedExerciseForDetail?.let { exercise ->
        ExerciseDetailSheet(
            exercise = exercise,
            onDismiss = { selectedExerciseForDetail = null },
            onWatchVideo = onOpenExerciseVideo,
        )
    }
}

@Composable
private fun WorkoutDayDetailCard(
    day: WorkoutDay,
    isAdapting: Boolean,
    onStartGuidedClick: () -> Unit,
    onAdaptClick: () -> Unit,
    onMoveDayClick: () -> Unit,
    onMarkCompleteClick: () -> Unit,
    onExerciseClick: (ExercisePrescription) -> Unit,
) {
    MomentumCard(cornerRadius = 22.dp, contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${day.dayName} · ${day.focusArea}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = day.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (day.isCompleted) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Séance complétée",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (day.isRestDay && day.estimatedDurationMinutes == 0) {
                    "Repos complet"
                } else {
                    "${day.estimatedDurationMinutes} min · RPE cible ${day.intensityRpeTarget}/10"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!day.isRestDay) {
                AssistChip(
                    onClick = onAdaptClick,
                    leadingIcon = { Icon(Icons.Default.FitnessCenter, null, Modifier.size(16.dp)) },
                    label = { Text(day.environment.label) },
                )
            }
        }

        Text(
            text = "Échauffement : ${day.warmupSummary}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (day.exercises.isNotEmpty()) {
            HorizontalDivider()
            Text(
                text = "Touche un exercice pour voir les étapes, le schéma et la vidéo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )

            day.exercises.forEachIndexed { idx, exercise ->
                ExerciseItemRow(
                    index = idx + 1,
                    exercise = exercise,
                    onClick = { onExerciseClick(exercise) },
                )
                if (idx < day.exercises.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }
            HorizontalDivider()
        }

        Text(
            text = "Retour au calme : ${day.cooldownSummary}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (day.isCompleted) {
            Text(
                text = "Séance validée · RPE ressenti : ${day.completedRpe ?: day.intensityRpeTarget}/10" +
                    (day.completionNotes?.let { " — \"$it\"" }.orEmpty()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (!day.isRestDay && day.exercises.isNotEmpty()) {
            Button(
                onClick = onStartGuidedClick,
                enabled = !isAdapting,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Default.FitnessCenter, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.padding(4.dp))
                Text("Démarrer la séance guidée")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onMoveDayClick,
                enabled = !isAdapting,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.padding(2.dp))
                Text("Déplacer", maxLines = 1)
            }
            OutlinedButton(
                onClick = onAdaptClick,
                enabled = !isAdapting,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                if (isAdapting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.padding(2.dp))
                Text(if (isAdapting) "..." else "Adapter", maxLines = 1)
            }
        }

        if (!day.isRestDay) {
            OutlinedButton(
                onClick = onMarkCompleteClick,
                enabled = !isAdapting,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.padding(3.dp))
                Text(if (day.isCompleted) "Modifier RPE & notes" else "Valider la séance (RPE)")
            }
        }
    }
}

@Composable
private fun ExerciseItemRow(
    index: Int,
    exercise: ExercisePrescription,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$index. ${exercise.name}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${exercise.sets} × ${exercise.repsOrDuration}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = "${exercise.muscleGroup} · ${exercise.suggestedLoad} · Repos ${exercise.restSeconds}s",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = exercise.coachingCue,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Détails, schéma & vidéo",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerateWeekDialog(
    targetWeekNumber: Int,
    initialUnavailableDays: Set<Int>,
    initialSessionsPerWeek: Int,
    isCloudGemini: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (unavailableDays: Set<Int>, sessionsPerWeek: Int, weekNote: String) -> Unit,
) {
    var unavailableDays by remember { mutableStateOf(initialUnavailableDays) }
    val maxAvailableSessions = (7 - unavailableDays.size).coerceIn(1, 6)
    var sessionsPerWeek by remember { mutableIntStateOf(initialSessionsPerWeek.coerceAtMost(maxAvailableSessions)) }
    var weekNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Générer la Semaine $targetWeekNumber") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Sélectionne les jours où tu es INDISPONIBLE pour t'entraîner cette semaine :",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { dayIdx ->
                        val isBlocked = dayIdx in unavailableDays
                        FilterChip(
                            selected = isBlocked,
                            onClick = {
                                val next = if (isBlocked) {
                                    unavailableDays - dayIdx
                                } else if (unavailableDays.size < 6) {
                                    unavailableDays + dayIdx
                                } else {
                                    unavailableDays
                                }
                                unavailableDays = next
                                val newMax = (7 - next.size).coerceIn(1, 6)
                                if (sessionsPerWeek > newMax) sessionsPerWeek = newMax
                            },
                            label = {
                                Text(
                                    if (isBlocked) "${WorkoutScheduleUseCase.shortDayLabel(dayIdx)} (Indispo)"
                                    else WorkoutScheduleUseCase.shortDayLabel(dayIdx),
                                )
                            },
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Séances actives", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "$sessionsPerWeek / $maxAvailableSessions jours dispo",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (maxAvailableSessions > 1) {
                    Slider(
                        value = sessionsPerWeek.toFloat().coerceIn(1f, maxAvailableSessions.toFloat()),
                        onValueChange = { sessionsPerWeek = it.roundToInt().coerceIn(1, maxAvailableSessions) },
                        valueRange = 1f..maxAvailableSessions.toFloat(),
                        steps = (maxAvailableSessions - 2).coerceAtLeast(0),
                    )
                }

                OutlinedTextField(
                    value = weekNote,
                    onValueChange = { weekNote = it },
                    label = { Text("Consigne pour Gemini (optionnel)") },
                    placeholder = { Text("Ex : Plus de cardio, épaules un peu fatiguées") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(unavailableDays, sessionsPerWeek, weekNote.trim()) },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(if (isCloudGemini) "Générer avec Gemini" else "Générer la semaine")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@Composable
private fun MoveWorkoutDayDialog(
    sourceDay: WorkoutDay,
    allDays: List<WorkoutDay>,
    onDismiss: () -> Unit,
    onSelectTargetDay: (targetDayIndex: Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Déplacer ${sourceDay.dayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Choisis la journée avec laquelle échanger « ${sourceDay.title} » :",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                allDays.filter { it.dayIndex != sourceDay.dayIndex }.forEach { candidate ->
                    Surface(
                        onClick = { onSelectTargetDay(candidate.dayIndex) },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.dayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Échanger avec ${candidate.dayName}",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptWorkoutDialog(
    day: WorkoutDay,
    onDismiss: () -> Unit,
    onConfirm: (TrainingEnvironment, Int, String) -> Unit,
) {
    var selectedEnv by remember { mutableStateOf(day.environment) }
    var duration by remember { mutableIntStateOf(day.estimatedDurationMinutes.coerceIn(20, 75)) }
    var reason by remember { mutableStateOf("Changement de lieu") }

    val quickReasons = listOf(
        "Changement de lieu",
        "Je suis fatigué / peu dormi",
        "Manque de temps (express)",
        "Genoux ou dos sensibles",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adapter ${day.dayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nouveau lieu", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TrainingEnvironment.entries.forEach { env ->
                        FilterChip(
                            selected = selectedEnv == env,
                            onClick = { selectedEnv = env },
                            label = { Text(env.label) },
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Durée disponible")
                    Text("$duration min", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { duration = ((it / 5f).roundToInt() * 5).coerceIn(20, 75) },
                    valueRange = 20f..75f,
                    steps = 10,
                )

                Text("Contexte rapide", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quickReasons.forEach { r ->
                        FilterChip(
                            selected = reason == r,
                            onClick = {
                                reason = r
                                if (r.contains("express")) duration = 25
                            },
                            label = { Text(r) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedEnv, duration, reason) },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Adapter avec IA")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        },
    )
}

@Composable
private fun CompleteWorkoutDialog(
    day: WorkoutDay,
    onDismiss: () -> Unit,
    onConfirm: (Int, String) -> Unit,
) {
    var rpe by remember { mutableIntStateOf(day.completedRpe ?: day.intensityRpeTarget) }
    var notes by remember { mutableStateOf(day.completionNotes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Valider ${day.dayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Effort ressenti (RPE) : $rpe / 10",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = rpe.toFloat(),
                    onValueChange = { rpe = it.roundToInt() },
                    valueRange = 1f..10f,
                    steps = 8,
                )
                Text(
                    text = "Gemini utilisera ce ressenti pour ajuster la charge de la semaine suivante.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note pour Gemini (optionnel)") },
                    placeholder = { Text("Ex : Super énergie, haltères un peu légers") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(rpe, notes) },
                shape = RoundedCornerShape(999.dp),
            ) {
                Text("Valider")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        },
    )
}
