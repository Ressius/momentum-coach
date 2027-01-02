package com.momentum.coach.ui.workout

import android.app.Activity
import android.view.WindowManager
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.ui.components.ExerciseDetailSheet
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Full-screen Guided Workout mode for Pixel 10:
 * - Keeps screen awake during the workout
 * - Live workout stopwatch + Pause/Resume
 * - Interactive set-by-set checkmarks that automatically trigger the rest countdown timer
 * - Tap info icon on any exercise to view posture diagram, steps, and YouTube demo
 * - Haptic pulse when rest completes
 * - Post-workout RPE + notes + Health Connect export toggle (to avoid Pixel Watch duplicates)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActiveWorkoutScreen(
    workoutDay: WorkoutDay,
    hasWriteExercisePermission: Boolean,
    onCancel: () -> Unit,
    onFinishWorkout: (
        dayIndex: Int,
        durationSeconds: Long,
        rpe: Int,
        notes: String,
        exportToHealthConnect: Boolean,
    ) -> Unit,
    onOpenExerciseVideo: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    // Keep Pixel 10 screen awake while actively training
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var isPaused by remember { mutableStateOf(false) }
    var restRemainingSeconds by remember { mutableIntStateOf(0) }
    var restTotalSeconds by remember { mutableIntStateOf(60) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var selectedExerciseForDetail by remember { mutableStateOf<ExercisePrescription?>(null) }

    // Track completed sets per exercise ID
    val completedSetsByExercise = remember(workoutDay.dayIndex) {
        mutableStateMapOf<String, Set<Int>>()
    }

    val totalSets = remember(workoutDay) {
        workoutDay.exercises.sumOf { it.sets.coerceAtLeast(1) }.coerceAtLeast(1)
    }
    val completedSetsCount = completedSetsByExercise.values.sumOf { it.size }
    val workoutProgress = (completedSetsCount.toFloat() / totalSets.toFloat()).coerceIn(0f, 1f)

    // Main workout stopwatch
    LaunchedEffect(isPaused) {
        while (!isPaused) {
            delay(1000L)
            elapsedSeconds += 1L
        }
    }

    // Integrated rest countdown timer
    LaunchedEffect(restRemainingSeconds) {
        if (restRemainingSeconds > 0) {
            delay(1000L)
            val next = restRemainingSeconds - 1
            restRemainingSeconds = next
            if (next == 0) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = workoutDay.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = "${workoutDay.environment.label} • RPE cible ${workoutDay.intensityRpeTarget}/10",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quitter")
                    }
                },
                actions = {
                    IconButton(onClick = { isPaused = !isPaused }) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isPaused) "Reprendre" else "Pause",
                        )
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chrono",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatClock(elapsedSeconds),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Button(
                    onClick = { showFinishDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("Terminer")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Overall Set Progress Bar
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "Progression : $completedSetsCount / $totalSets séries",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${(workoutProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { workoutProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
            )

            // Active Rest Countdown Banner
            if (restRemainingSeconds > 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "REPOS EN COURS",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Text(
                                text = formatClock(restRemainingSeconds.toLong()),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        LinearProgressIndicator(
                            progress = {
                                (restRemainingSeconds.toFloat() / restTotalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { restRemainingSeconds = (restRemainingSeconds - 15).coerceAtLeast(0) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("-15s")
                            }
                            OutlinedButton(
                                onClick = {
                                    restRemainingSeconds += 15
                                    restTotalSeconds = maxOf(restTotalSeconds, restRemainingSeconds)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("+15s")
                            }
                            Button(
                                onClick = { restRemainingSeconds = 0 },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Passer")
                            }
                        }
                    }
                }
            }

            // Warmup Reminder
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Échauffement", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    Text(workoutDay.warmupSummary, style = MaterialTheme.typography.bodySmall)
                }
            }

            // Exercises with Set-by-Set Interactive Checkboxes
            workoutDay.exercises.forEachIndexed { idx, exercise ->
                GuidedExerciseCard(
                    index = idx + 1,
                    exercise = exercise,
                    completedSets = completedSetsByExercise[exercise.id].orEmpty(),
                    onShowDetails = { selectedExerciseForDetail = exercise },
                    onToggleSet = { setNumber ->
                        val current = completedSetsByExercise[exercise.id].orEmpty()
                        val wasDone = setNumber in current
                        val next = if (wasDone) current - setNumber else current + setNumber
                        completedSetsByExercise[exercise.id] = next
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (!wasDone && exercise.restSeconds > 0) {
                            restTotalSeconds = exercise.restSeconds
                            restRemainingSeconds = exercise.restSeconds
                        }
                    },
                )
            }

            // Cooldown Reminder
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Retour au calme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    Text(workoutDay.cooldownSummary, style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    selectedExerciseForDetail?.let { exercise ->
        ExerciseDetailSheet(
            exercise = exercise,
            onDismiss = { selectedExerciseForDetail = null },
            onWatchVideo = onOpenExerciseVideo,
        )
    }

    if (showFinishDialog) {
        var rpe by remember { mutableIntStateOf(workoutDay.intensityRpeTarget) }
        var notes by remember { mutableStateOf("") }
        // Default false if user already tracks on Pixel Watch, or let user toggle clearly
        var exportToHealthConnect by remember { mutableStateOf(hasWriteExercisePermission) }

        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text("Bravo ! Séance terminée") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Durée : ${formatClock(elapsedSeconds)} · $completedSetsCount/$totalSets séries complétées",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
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
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Note pour Gemini (optionnel)") },
                        placeholder = { Text("Ex : Charges faciles, bonne énergie") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exporter vers Health Connect", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Désactive si ta Pixel Watch / Fitbit enregistre déjà cette séance (évite tout doublon).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = exportToHealthConnect,
                            onCheckedChange = { exportToHealthConnect = it },
                            enabled = hasWriteExercisePermission,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishDialog = false
                        onFinishWorkout(
                            workoutDay.dayIndex,
                            elapsedSeconds.coerceAtLeast(60L),
                            rpe,
                            notes,
                            exportToHealthConnect,
                        )
                    },
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Enregistrer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishDialog = false }) {
                    Text("Continuer la séance")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuidedExerciseCard(
    index: Int,
    exercise: ExercisePrescription,
    completedSets: Set<Int>,
    onShowDetails: () -> Unit,
    onToggleSet: (Int) -> Unit,
) {
    val allDone = completedSets.size >= exercise.sets
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (allDone) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$index. ${exercise.name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onShowDetails, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Détails et vidéo pour ${exercise.name}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (allDone) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Exercice complété",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = "${exercise.sets} x ${exercise.repsOrDuration} • ${exercise.suggestedLoad} • Repos ${exercise.restSeconds}s",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = exercise.coachingCue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..exercise.sets.coerceAtLeast(1)).forEach { setNum ->
                    val done = setNum in completedSets
                    FilterChip(
                        selected = done,
                        onClick = { onToggleSet(setNum) },
                        leadingIcon = if (done) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        label = { Text("Série $setNum") },
                    )
                }
            }
        }
    }
}

private fun formatClock(totalSeconds: Long): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}
