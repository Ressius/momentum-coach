package com.momentum.coach.ui.plan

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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.momentum.coach.ui.MomentumUiState
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeeklyPlanScreen(
    uiState: MomentumUiState,
    onGeneratePlan: (Boolean) -> Unit,
    onAdaptDay: (dayIndex: Int, env: TrainingEnvironment, durationMinutes: Int, reason: String) -> Unit,
    onMarkDayCompleted: (dayIndex: Int, rpe: Int, notes: String) -> Unit,
    onStartGuidedWorkout: (WorkoutDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = uiState.activePlan
    val todayDayIndex = remember { LocalDate.now().dayOfWeek.value } // 1 = Monday .. 7 = Sunday
    var selectedDayIndex by rememberSaveable { mutableIntStateOf(todayDayIndex) }
    var adaptDialogDay by remember { mutableStateOf<WorkoutDay?>(null) }
    var completeDialogDay by remember { mutableStateOf<WorkoutDay?>(null) }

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
                        "Propulsé par Gemini (gemini-helium)"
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
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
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
                        text = "Momentum va bâtir un plan sur 7 jours adapté à ton profil (${uiState.profile.sessionsPerWeek}x ${uiState.profile.sessionDurationMinutes} min), à tes lieux (Maison, Gym, Extérieur) et à tes données Health Connect.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { onGeneratePlan(false) },
                        enabled = !uiState.isGeneratingPlan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text(if (uiState.isGeneratingPlan) "Génération en cours..." else "Générer la Semaine 1")
                    }
                }
            }
            return@Column
        }

        // Adaptation Summary Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                    AssistChip(
                        onClick = {},
                        label = { Text("Sem. ${plan.weekNumber}") },
                    )
                }

                Text(
                    text = plan.adjustmentRationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(onClick = {}, label = { Text(plan.targetIntensityLevel) })
                    AssistChip(onClick = {}, label = { Text("${plan.recommendedDailySteps} pas/j") })
                    AssistChip(onClick = {}, label = { Text("~${plan.recommendedDailyCaloriesKcal} kcal/j") })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { onGeneratePlan(false) },
                        enabled = !uiState.isGeneratingPlan,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(3.dp))
                        Text("Réajuster")
                    }
                    Button(
                        onClick = { onGeneratePlan(true) },
                        enabled = !uiState.isGeneratingPlan,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(3.dp))
                        Text("Sem. ${plan.weekNumber + 1}")
                    }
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
                    else if (day.isRestDay) append(" •")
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
                onMarkCompleteClick = { completeDialogDay = selectedDay },
            )
        }

        Text(
            text = "Source du plan : ${plan.generatedBy}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDayDetailCard(
    day: WorkoutDay,
    isAdapting: Boolean,
    onStartGuidedClick: () -> Unit,
    onAdaptClick: () -> Unit,
    onMarkCompleteClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${day.dayName.uppercase()} • ${day.focusArea.uppercase()}",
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = onAdaptClick,
                    leadingIcon = { Icon(Icons.Default.FitnessCenter, null, Modifier.size(16.dp)) },
                    label = { Text(day.environment.label) },
                )
                AssistChip(
                    onClick = {},
                    leadingIcon = { Icon(Icons.Default.Schedule, null, Modifier.size(16.dp)) },
                    label = { Text("${day.estimatedDurationMinutes} min") },
                )
                AssistChip(
                    onClick = {},
                    label = { Text("RPE cible ${day.intensityRpeTarget}/10") },
                )
            }

            Text(
                text = "Échauffement : ${day.warmupSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            day.exercises.forEachIndexed { idx, exercise ->
                ExerciseItemRow(index = idx + 1, exercise = exercise)
                if (idx < day.exercises.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }

            HorizontalDivider()

            Text(
                text = "Retour au calme : ${day.cooldownSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (day.isCompleted) {
                Text(
                    text = "Séance validée • RPE ressenti : ${day.completedRpe ?: day.intensityRpeTarget}/10" +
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onAdaptClick,
                    enabled = !isAdapting,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isAdapting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.padding(3.dp))
                    Text(if (isAdapting) "Adaptation..." else "Adapter")
                }
                OutlinedButton(
                    onClick = onMarkCompleteClick,
                    enabled = !isAdapting,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text(if (day.isCompleted) "Modifier RPE" else "Valider RPE")
                }
            }
        }
    }
}

@Composable
private fun ExerciseItemRow(index: Int, exercise: ExercisePrescription) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                text = "${exercise.sets} x ${exercise.repsOrDuration}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = "${exercise.muscleGroup} • ${exercise.suggestedLoad} • Repos ${exercise.restSeconds}s",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = exercise.coachingCue,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
    var reason by remember { mutableStateOf("Changement d'environnement") }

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
            Button(onClick = { onConfirm(selectedEnv, duration, reason) }) {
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
            Button(onClick = { onConfirm(rpe, notes) }) {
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
