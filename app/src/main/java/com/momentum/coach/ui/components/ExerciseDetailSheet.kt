package com.momentum.coach.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.ExercisePrescription
import com.momentum.coach.domain.usecase.ExerciseGuideLibrary
import com.momentum.coach.domain.usecase.MovementPattern
import com.momentum.coach.ui.theme.MomentumAmber
import com.momentum.coach.ui.theme.MomentumBorder
import com.momentum.coach.ui.theme.MomentumMauve
import com.momentum.coach.ui.theme.MomentumMauveSoft
import com.momentum.coach.ui.theme.MomentumSurface
import com.momentum.coach.ui.theme.MomentumTextPrimary
import com.momentum.coach.ui.theme.MomentumTurquoise

/**
 * Rich bottom sheet displayed when tapping any exercise in the Weekly Plan or Live Workout mode.
 * Shows a custom Turquoise & Mauve biomechanical movement diagram, step-by-step instructions,
 * breathing tip, common mistake to avoid, and a 1-tap YouTube video demonstration launcher.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailSheet(
    exercise: ExercisePrescription,
    onDismiss: () -> Unit,
    onWatchVideo: (youtubeUrl: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val guide = remember(exercise) { ExerciseGuideLibrary.resolveGuide(exercise) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MomentumSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${exercise.muscleGroup} · ${guide.pattern.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MomentumMauveSoft,
                )
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${exercise.sets} séries × ${exercise.repsOrDuration} · ${exercise.suggestedLoad} · Repos ${exercise.restSeconds}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = MomentumTurquoise,
                )
            }

            // Biomechanical Movement Diagram
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MovementPatternDiagram(
                        pattern = guide.pattern,
                        exerciseName = exercise.name,
                    )
                    Text(
                        text = exercise.coachingCue,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Step-by-step execution
            Text(
                text = "Exécution étape par étape",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                guide.steps.forEachIndexed { idx, stepText ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(MomentumTurquoise.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MomentumTurquoise,
                            )
                        }
                        Text(
                            text = stepText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Breathing & Common Mistake Strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Air,
                            contentDescription = null,
                            tint = MomentumTurquoise,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Respiration",
                                style = MaterialTheme.typography.labelLarge,
                                color = MomentumTurquoise,
                            )
                            Text(
                                text = guide.breathingTip,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(color = MomentumBorder.copy(alpha = 0.5f))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MomentumAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Erreur à éviter",
                                style = MaterialTheme.typography.labelLarge,
                                color = MomentumAmber,
                            )
                            Text(
                                text = guide.commonMistake,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Primary YouTube Video Demo Action
            Button(
                onClick = { onWatchVideo(guide.youtubeUrl) },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.padding(4.dp))
                Text("Voir une vidéo explicative (YouTube)")
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Fermer")
            }
        }
    }
}

/**
 * Clean 2-phase biomechanical posture schematic rendered natively in Compose Canvas
 * (Phase 1 Start -> Phase 2 Active Effort) in Momentum's Turquoise & Mauve palette.
 */
@Composable
private fun MovementPatternDiagram(
    pattern: MovementPattern,
    exerciseName: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Schéma postural en deux étapes pour $exerciseName (${pattern.label})"
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp),
        ) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.86f
            val strokeMain = 3.2.dp.toPx()
            val strokeGhost = 2.4.dp.toPx()

            // Floor line
            drawLine(
                color = MomentumBorder,
                start = Offset(w * 0.06f, floorY),
                end = Offset(w * 0.94f, floorY),
                strokeWidth = 1.5.dp.toPx(),
            )

            // Center transition arrow
            drawLine(
                color = MomentumMauveSoft.copy(alpha = 0.7f),
                start = Offset(w * 0.44f, h * 0.46f),
                end = Offset(w * 0.56f, h * 0.46f),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
            )
            drawCircle(
                color = MomentumTurquoise,
                radius = 3.5.dp.toPx(),
                center = Offset(w * 0.56f, h * 0.46f),
            )

            val leftCenter = w * 0.26f
            val rightCenter = w * 0.74f

            when (pattern) {
                MovementPattern.SQUAT -> {
                    // Phase 1: Standing tall
                    drawFigure(
                        head = Offset(leftCenter, h * 0.20f),
                        shoulder = Offset(leftCenter, h * 0.32f),
                        hip = Offset(leftCenter, h * 0.54f),
                        knee = Offset(leftCenter + 4f, h * 0.70f),
                        foot = Offset(leftCenter, floorY),
                        hand = Offset(leftCenter + 14f, h * 0.40f),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter, h * 0.54f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Controlled squat
                    drawFigure(
                        head = Offset(rightCenter - 6f, h * 0.36f),
                        shoulder = Offset(rightCenter - 10f, h * 0.46f),
                        hip = Offset(rightCenter - 26f, h * 0.64f),
                        knee = Offset(rightCenter + 12f, h * 0.67f),
                        foot = Offset(rightCenter + 4f, floorY),
                        hand = Offset(rightCenter + 12f, h * 0.48f),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter - 26f, h * 0.64f),
                        strokeWidth = strokeMain,
                    )
                }

                MovementPattern.HINGE -> {
                    // Phase 1: Bridge/hinge start
                    drawFigure(
                        head = Offset(leftCenter - 32f, floorY - 8f),
                        shoulder = Offset(leftCenter - 18f, floorY - 6f),
                        hip = Offset(leftCenter + 2f, floorY - 6f),
                        knee = Offset(leftCenter + 18f, floorY - 26f),
                        foot = Offset(leftCenter + 30f, floorY),
                        hand = Offset(leftCenter + 4f, floorY - 4f),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter + 2f, floorY - 6f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Elevated hips
                    drawFigure(
                        head = Offset(rightCenter - 32f, floorY - 8f),
                        shoulder = Offset(rightCenter - 18f, floorY - 8f),
                        hip = Offset(rightCenter + 2f, floorY - 34f),
                        knee = Offset(rightCenter + 20f, floorY - 34f),
                        foot = Offset(rightCenter + 28f, floorY),
                        hand = Offset(rightCenter - 2f, floorY - 4f),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter + 2f, floorY - 34f),
                        strokeWidth = strokeMain,
                    )
                }

                MovementPattern.PUSH -> {
                    // Phase 1: Ready arms tucked
                    drawFigure(
                        head = Offset(leftCenter - 6f, h * 0.22f),
                        shoulder = Offset(leftCenter - 6f, h * 0.34f),
                        hip = Offset(leftCenter - 6f, h * 0.58f),
                        knee = Offset(leftCenter + 16f, h * 0.62f),
                        foot = Offset(leftCenter + 18f, floorY),
                        hand = Offset(leftCenter + 10f, h * 0.38f),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter + 10f, h * 0.38f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Controlled press extension
                    drawFigure(
                        head = Offset(rightCenter - 10f, h * 0.22f),
                        shoulder = Offset(rightCenter - 10f, h * 0.34f),
                        hip = Offset(rightCenter - 10f, h * 0.58f),
                        knee = Offset(rightCenter + 12f, h * 0.62f),
                        foot = Offset(rightCenter + 14f, floorY),
                        hand = Offset(rightCenter + 28f, h * 0.30f),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter + 28f, h * 0.30f),
                        strokeWidth = strokeMain,
                    )
                }

                MovementPattern.PULL -> {
                    // Phase 1: Extended reach
                    drawFigure(
                        head = Offset(leftCenter - 10f, h * 0.24f),
                        shoulder = Offset(leftCenter - 8f, h * 0.36f),
                        hip = Offset(leftCenter - 12f, h * 0.60f),
                        knee = Offset(leftCenter + 12f, h * 0.64f),
                        foot = Offset(leftCenter + 16f, floorY),
                        hand = Offset(leftCenter + 26f, h * 0.34f),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter - 8f, h * 0.36f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Elbow pulled to hip / scapula squeeze
                    drawFigure(
                        head = Offset(rightCenter - 6f, h * 0.24f),
                        shoulder = Offset(rightCenter - 6f, h * 0.36f),
                        hip = Offset(rightCenter - 8f, h * 0.60f),
                        knee = Offset(rightCenter + 14f, h * 0.64f),
                        foot = Offset(rightCenter + 18f, floorY),
                        hand = Offset(rightCenter - 18f, h * 0.48f),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter - 18f, h * 0.48f),
                        strokeWidth = strokeMain,
                    )
                }

                MovementPattern.CORE -> {
                    // Phase 1: Neutral plank / brace
                    drawFigure(
                        head = Offset(leftCenter - 28f, h * 0.44f),
                        shoulder = Offset(leftCenter - 16f, h * 0.50f),
                        hip = Offset(leftCenter + 6f, h * 0.60f),
                        knee = Offset(leftCenter + 20f, h * 0.72f),
                        foot = Offset(leftCenter + 30f, floorY),
                        hand = Offset(leftCenter - 18f, floorY),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter + 6f, h * 0.60f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Engaged aligned core
                    drawFigure(
                        head = Offset(rightCenter - 28f, h * 0.42f),
                        shoulder = Offset(rightCenter - 16f, h * 0.48f),
                        hip = Offset(rightCenter + 6f, h * 0.56f),
                        knee = Offset(rightCenter + 20f, h * 0.70f),
                        foot = Offset(rightCenter + 30f, floorY),
                        hand = Offset(rightCenter - 16f, floorY),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter + 6f, h * 0.56f),
                        strokeWidth = strokeMain,
                    )
                }

                MovementPattern.CARDIO, MovementPattern.MOBILITY -> {
                    // Phase 1: Stride / upright posture
                    drawFigure(
                        head = Offset(leftCenter, h * 0.20f),
                        shoulder = Offset(leftCenter, h * 0.32f),
                        hip = Offset(leftCenter - 2f, h * 0.54f),
                        knee = Offset(leftCenter + 12f, h * 0.69f),
                        foot = Offset(leftCenter + 18f, floorY),
                        hand = Offset(leftCenter - 14f, h * 0.46f),
                        color = MomentumTextPrimary.copy(alpha = 0.78f),
                        accentJoint = Offset(leftCenter, h * 0.32f),
                        strokeWidth = strokeGhost,
                    )
                    // Phase 2: Active Zone 2 stride / incline
                    drawFigure(
                        head = Offset(rightCenter + 4f, h * 0.18f),
                        shoulder = Offset(rightCenter + 2f, h * 0.30f),
                        hip = Offset(rightCenter - 2f, h * 0.52f),
                        knee = Offset(rightCenter + 16f, h * 0.66f),
                        foot = Offset(rightCenter + 22f, floorY - 6f),
                        hand = Offset(rightCenter + 16f, h * 0.42f),
                        color = MomentumTurquoise,
                        accentJoint = Offset(rightCenter + 16f, h * 0.42f),
                        strokeWidth = strokeMain,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            Text(
                text = "1. Position de départ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "2. Phase active contrôlée",
                style = MaterialTheme.typography.labelSmall,
                color = MomentumTurquoise,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun DrawScope.drawFigure(
    head: Offset,
    shoulder: Offset,
    hip: Offset,
    knee: Offset,
    foot: Offset,
    hand: Offset,
    color: Color,
    accentJoint: Offset,
    strokeWidth: Float,
) {
    // Head
    drawCircle(color = color, radius = 7.dp.toPx(), center = head)
    // Spine
    drawLine(color = color, start = shoulder, end = hip, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    // Arm
    drawLine(color = color, start = shoulder, end = hand, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    // Upper leg
    drawLine(color = color, start = hip, end = knee, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    // Lower leg
    drawLine(color = color, start = knee, end = foot, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    // Focus joint highlight
    drawCircle(color = MomentumMauve, radius = 4.5.dp.toPx(), center = accentJoint)
}
