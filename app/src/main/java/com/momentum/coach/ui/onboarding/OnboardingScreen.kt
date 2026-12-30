package com.momentum.coach.ui.onboarding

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.HomeEquipment
import com.momentum.coach.domain.model.JointConstraint
import com.momentum.coach.domain.model.ProgressionStyle
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.usecase.MilestoneCalculator
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(
    initialProfile: UserProfile,
    onFinish: (UserProfile) -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(initialProfile) }
    val totalSteps = 3
    val trajectory = remember(draft) { MilestoneCalculator.computeTrajectory(draft) }

    Scaffold(
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Retour")
                    }
                }
                Button(
                    onClick = {
                        if (step < totalSteps - 1) {
                            step += 1
                        } else {
                            onFinish(draft)
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp),
                ) {
                    Text(if (step < totalSteps - 1) "Continuer" else "Lancer Momentum")
                    Spacer(Modifier.padding(4.dp))
                    Icon(
                        imageVector = if (step < totalSteps - 1) {
                            Icons.AutoMirrored.Filled.ArrowForward
                        } else {
                            Icons.Default.Check
                        },
                        contentDescription = null,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "MOMENTUM",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Étape ${step + 1}/$totalSteps",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )

            when (step) {
                0 -> StepBiometricsAndMilestones(
                    draft = draft,
                    trajectory = trajectory,
                    onChange = { draft = it },
                )
                1 -> StepEnvironmentsAndEquipment(
                    draft = draft,
                    onChange = { draft = it },
                )
                else -> StepCadenceAndProgression(
                    draft = draft,
                    trajectory = trajectory,
                    onChange = { draft = it },
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StepBiometricsAndMilestones(
    draft: UserProfile,
    trajectory: com.momentum.coach.domain.model.TrajectorySummary,
    onChange: (UserProfile) -> Unit,
) {
    Text(
        text = "Ton point de départ et tes paliers 2027",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = "Plutôt qu'un chiffre rigide, Momentum calcule des paliers réalistes adaptés à ta taille (${MilestoneCalculator.formatHeight(draft.heightInches)}) et ajuste tes séances au fil du temps.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
        value = draft.displayName,
        onValueChange = { onChange(draft.copy(displayName = it)) },
        label = { Text("Ton prénom ou surnom") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Poids actuel", fontWeight = FontWeight.SemiBold)
                Text(
                    text = MilestoneCalculator.formatWeight(draft.currentWeightLbs, draft.preferredUnit),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = draft.currentWeightLbs.toFloat(),
                onValueChange = { value ->
                    val rounded = (value * 2).roundToInt() / 2.0
                    onChange(draft.copy(startWeightLbs = rounded, currentWeightLbs = rounded))
                },
                valueRange = 160f..360f,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Taille", fontWeight = FontWeight.SemiBold)
                Text(
                    text = MilestoneCalculator.formatHeight(draft.heightInches),
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = draft.heightInches.toFloat(),
                onValueChange = { onChange(draft.copy(heightInches = it.roundToInt())) },
                valueRange = 60f..80f,
                steps = 19,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Rythme visé", fontWeight = FontWeight.SemiBold)
                Text(
                    text = String.format("%.1f lb / semaine", trajectory.safeWeeklyRateLbs),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = draft.weeklyLossRateLbs.toFloat(),
                onValueChange = {
                    val stepVal = (it * 10).roundToInt() / 10.0
                    onChange(draft.copy(weeklyLossRateLbs = stepVal))
                },
                valueRange = 0.8f..2.0f,
                steps = 11,
            )
            Text(
                text = "Déficit conseillé : ~${trajectory.recommendedDailyDeficitKcal} kcal/jour (plancher sécurité ${trajectory.minimumDailyCaloriesFloorKcal} kcal/j)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Paliers envisageables pour 2027",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            trajectory.milestones.forEach { milestone ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(milestone.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = milestone.estimatedDateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = MilestoneCalculator.formatWeightInt(milestone.targetWeightLbs, draft.preferredUnit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = "Zone santé long terme pour ${MilestoneCalculator.formatHeight(draft.heightInches)} : ${trajectory.healthyZoneMinLbs} – ${trajectory.healthyZoneMaxLbs} lb (selon ta masse musculaire).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepEnvironmentsAndEquipment(
    draft: UserProfile,
    onChange: (UserProfile) -> Unit,
) {
    Text(
        text = "Tes lieux d'entraînement & équipement",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = "Gemini adaptera tes séances selon l'endroit où tu t'entraînes (maison, gym ou extérieur) et respectera tes articulations.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Text("Lieux disponibles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TrainingEnvironment.entries.forEach { env ->
            val selected = env in draft.preferredEnvironments
            FilterChip(
                selected = selected,
                onClick = {
                    val updated = if (selected && draft.preferredEnvironments.size > 1) {
                        draft.preferredEnvironments - env
                    } else {
                        draft.preferredEnvironments + env
                    }
                    onChange(draft.copy(preferredEnvironments = updated))
                },
                label = { Text(env.label) },
            )
        }
    }

    if (TrainingEnvironment.HOME_WITH_EQUIPMENT in draft.preferredEnvironments) {
        Text(
            text = "Équipement à la maison",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HomeEquipment.entries.forEach { item ->
                val selected = item in draft.homeEquipment
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updated = if (selected) draft.homeEquipment - item else draft.homeEquipment + item
                        onChange(draft.copy(homeEquipment = updated))
                    },
                    label = { Text(item.label) },
                )
            }
        }
    }

    Text(
        text = "Points à ménager (optionnel)",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JointConstraint.entries.forEach { constraint ->
            val selected = constraint in draft.jointConstraints
            FilterChip(
                selected = selected,
                onClick = {
                    val updated = if (selected) {
                        draft.jointConstraints - constraint
                    } else {
                        draft.jointConstraints + constraint
                    }
                    onChange(draft.copy(jointConstraints = updated))
                },
                label = { Text(constraint.label) },
            )
        }
    }
}

@Composable
private fun StepCadenceAndProgression(
    draft: UserProfile,
    trajectory: com.momentum.coach.domain.model.TrajectorySummary,
    onChange: (UserProfile) -> Unit,
) {
    Text(
        text = "Cadence et style de progression",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Séances par semaine", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${draft.sessionsPerWeek} jours / sem.",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = draft.sessionsPerWeek.toFloat(),
                onValueChange = { onChange(draft.copy(sessionsPerWeek = it.roundToInt())) },
                valueRange = 2f..6f,
                steps = 3,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Durée cible par séance", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${draft.sessionDurationMinutes} min",
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = draft.sessionDurationMinutes.toFloat(),
                onValueChange = {
                    val stepped = ((it / 5f).roundToInt() * 5).coerceIn(20, 90)
                    onChange(draft.copy(sessionDurationMinutes = stepped))
                },
                valueRange = 20f..75f,
                steps = 10,
            )
        }
    }

    Text(
        text = "Courbe de progression",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    ProgressionStyle.entries.forEach { style ->
        val selected = draft.progressionStyle == style
        Card(
            onClick = { onChange(draft.copy(progressionStyle = style)) },
            colors = CardDefaults.cardColors(
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = style.title,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = style.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Résumé prêt pour Gemini & Health Connect", fontWeight = FontWeight.Bold)
            Text(
                text = "• Départ : ${MilestoneCalculator.formatWeight(draft.currentWeightLbs, draft.preferredUnit)} (${MilestoneCalculator.formatHeight(draft.heightInches)})\n" +
                    "• Cap 2027 envisagé : ${MilestoneCalculator.formatWeightInt(trajectory.projectedEnd2027WeightLbs, draft.preferredUnit)}\n" +
                    "• Plan : ${draft.sessionsPerWeek}x ${draft.sessionDurationMinutes} min / semaine\n" +
                    "• Déficit cible : ~${trajectory.recommendedDailyDeficitKcal} kcal/j (ajusté via Pixel Watch)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
