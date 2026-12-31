package com.momentum.coach.ui.dashboard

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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.HealthConnectAvailability
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.ComputeHealthSummaryUseCase
import com.momentum.coach.domain.usecase.MilestoneCalculator
import com.momentum.coach.ui.MomentumUiState
import com.momentum.coach.ui.theme.MomentumAmber
import com.momentum.coach.ui.theme.MomentumEmerald
import com.momentum.coach.ui.theme.MomentumTeal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: MomentumUiState,
    onRecordManualWeight: (Double) -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onSyncHealthNow: () -> Unit,
    onStartGuidedWorkout: (WorkoutDay) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenNutrition: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = uiState.profile
    val trajectory = uiState.trajectory
    val health = uiState.healthSummary
    val perms = uiState.healthPermissions
    var showWeightDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Greeting & Cloud Status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Bonjour ${profile.displayName}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Cap santé ${profile.targetYear} • ${MilestoneCalculator.formatHeight(profile.heightInches)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AssistChip(
                onClick = onOpenSettings,
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.firebaseState.isConfigured) {
                            Icons.Default.CloudDone
                        } else {
                            Icons.Default.CloudOff
                        },
                        contentDescription = null,
                    )
                },
                label = {
                    Text(if (uiState.firebaseState.isConfigured) "Firebase" else "Local")
                },
            )
        }

        // Hero Card: Current Weight, 7-day Rolling Average & 2027 Trajectory
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = if (health.latestWeightSource != null) {
                                "POIDS ACTUEL • ${health.latestWeightSource.uppercase()}"
                            } else {
                                "POIDS ACTUEL"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = MilestoneCalculator.formatWeight(
                                trajectory.currentWeightLbs,
                                profile.preferredUnit,
                            ),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        health.rolling7DayWeightLbs?.let { avg7 ->
                            val trendSuffix = health.weeklyWeightTrendLbs?.let { trend ->
                                val sign = if (trend > 0) "+" else ""
                                "  ($sign${String.format(Locale.CANADA_FRENCH, "%.1f", trend)} lb/sem.)"
                            }.orEmpty()
                            Text(
                                text = "Moy. 7j : ${MilestoneCalculator.formatWeight(avg7, profile.preferredUnit)}$trendSuffix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    OutlinedButton(onClick = { showWeightDialog = true }) {
                        Icon(Icons.Default.Scale, contentDescription = null)
                        Spacer(Modifier.padding(3.dp))
                        Text("Pesée")
                    }
                }

                LinearProgressIndicator(
                    progress = { trajectory.overallProgressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Départ : ${MilestoneCalculator.formatWeightInt(trajectory.startWeightLbs, profile.preferredUnit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Cap ${profile.targetYear} : ${MilestoneCalculator.formatWeightInt(trajectory.projectedEnd2027WeightLbs, profile.preferredUnit)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricPill(
                        label = "Perdu",
                        value = "-${MilestoneCalculator.formatWeight(trajectory.totalLostSoFarLbs, profile.preferredUnit)}",
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "Déficit cible",
                        value = "~${trajectory.recommendedDailyDeficitKcal} kcal/j",
                        modifier = Modifier.weight(1f),
                    )
                    MetricPill(
                        label = "Séances",
                        value = "${health.weeklyWorkoutsCompleted}/${profile.sessionsPerWeek} sem.",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Google Health Connect Live Card (Pixel Watch / Fitbit + Smart Scale)
        if (!perms.hasCorePermissions) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonitorHeart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Connecter Google Health Connect",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = when (perms.availability) {
                            HealthConnectAvailability.AVAILABLE ->
                                "Autorise Momentum à lire automatiquement ta Pixel Watch / Fitbit (pas, calories, sommeil, FC, séances) et ta balance connectée."
                            else -> perms.availability.label
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                    )
                    Button(
                        onClick = onRequestHealthPermissions,
                        enabled = perms.availability == HealthConnectAvailability.AVAILABLE,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Autoriser Health Connect")
                    }
                }
            }
        } else {
            // Recovery Score & Live Pixel Watch / Fitbit Grid
            val recoveryColor = when (health.recoveryStatus) {
                RecoveryStatus.OPTIMAL -> MomentumEmerald
                RecoveryStatus.MODERATE -> MomentumAmber
                RecoveryStatus.LOW -> Color(0xFFFF6E6E)
            }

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.MonitorHeart, contentDescription = null, tint = MomentumTeal)
                            Column {
                                Text(
                                    text = "Health Connect • Pixel Watch & Balance",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = health.lastSyncEpochMillis?.let {
                                        "Synchro : ${formatShortDateTime(it)}"
                                    } ?: "Prêt à synchroniser",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (uiState.isSyncingHealth) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            IconButton(onClick = onSyncHealthNow) {
                                Icon(Icons.Default.Refresh, contentDescription = "Synchroniser Health Connect")
                            }
                        }
                    }

                    // Recovery Readiness Banner
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = health.recoveryStatus.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = recoveryColor,
                                )
                                Text(
                                    text = health.recoveryStatus.guidance,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${health.recoveryScore}/100",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = recoveryColor,
                            )
                        }
                    }

                    // 2x2 Live Telemetry Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatTile(
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                            label = "Pas aujourd'hui",
                            value = formatCount(health.todaySteps),
                            subtext = "Moy. 7j : ${formatCount(health.avg7DaySteps)}",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            icon = Icons.Default.LocalFireDepartment,
                            label = "Calories brûlées",
                            value = if (health.todayTotalCaloriesKcal > 0) {
                                "${health.todayTotalCaloriesKcal} kcal"
                            } else {
                                "${health.todayActiveCaloriesKcal} act."
                            },
                            subtext = if (health.avg7DayTotalCaloriesKcal > 0) {
                                "TDEE 7j : ${health.avg7DayTotalCaloriesKcal}"
                            } else {
                                "Actives : ${health.todayActiveCaloriesKcal} kcal"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatTile(
                            icon = Icons.Default.Bedtime,
                            label = "Sommeil",
                            value = ComputeHealthSummaryUseCase.formatSleepDuration(health.lastNightSleepMinutes),
                            subtext = "Moy. 7j : ${ComputeHealthSummaryUseCase.formatSleepDuration(health.avg7DaySleepMinutes)}",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            icon = Icons.Default.Favorite,
                            label = "FC au repos",
                            value = health.latestRestingHeartRateBpm?.let { "$it bpm" } ?: "—",
                            subtext = "${health.weeklyWorkoutsCompleted} séances / 7j",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Recent Deduplicated Workouts
                    if (health.recentSessions.isNotEmpty()) {
                        Text(
                            text = "Séances récentes (dédupliquées)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        health.recentSessions.take(3).forEach { session ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FitnessCenter,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${formatShortDateTime(session.startEpochMillis)} • ${ComputeHealthSummaryUseCase.friendlySourceName(session.sourcePackage)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = "${session.durationMinutes} min",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Progressive 2027 Milestones
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Tes paliers progressifs ${profile.targetYear}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                trajectory.milestones.forEach { milestone ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (milestone.isReached) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            )
                            Column {
                                Text(milestone.title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${milestone.estimatedDateLabel} • ${milestone.subtitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            text = MilestoneCalculator.formatWeightInt(
                                milestone.targetWeightLbs,
                                profile.preferredUnit,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = "Zone santé long terme (${MilestoneCalculator.formatHeight(profile.heightInches)}) : ${trajectory.healthyZoneMinLbs}–${trajectory.healthyZoneMaxLbs} lb",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }

        // Today's Adaptive Workout & Gemini Coach Shortcut
        val todayDayIndex = remember { java.time.LocalDate.now().dayOfWeek.value }
        val todayWorkout = uiState.activePlan?.days?.find { it.dayIndex == todayDayIndex }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (todayWorkout != null) "Séance du jour • ${todayWorkout.dayName}" else "Plan adaptatif & Coach Gemini",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (todayWorkout != null) {
                    Text(
                        text = todayWorkout.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${todayWorkout.environment.label} • ${todayWorkout.estimatedDurationMinutes} min • RPE ${todayWorkout.intensityRpeTarget}/10",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Génère ta première semaine adaptée à ton poids (${MilestoneCalculator.formatWeight(profile.currentWeightLbs, profile.preferredUnit)}) et à tes stats Health Connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (todayWorkout != null && !todayWorkout.isRestDay && todayWorkout.exercises.isNotEmpty()) {
                        Button(
                            onClick = { onStartGuidedWorkout(todayWorkout) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Démarrer")
                        }
                    } else {
                        Button(
                            onClick = onOpenPlan,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (todayWorkout != null) "Voir la séance" else "Créer mon plan")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenCoach,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Coach Gemini")
                    }
                }
            }
        }

        // Daily Calorie Budget & 2-Person Maxi Meal Plan Shortcut
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Alimentation & Épicerie Maxi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Budget : ${uiState.calorieBudget.consumedCaloriesKcal}/${uiState.calorieBudget.dailyCalorieBudgetKcal} kcal • ${uiState.calorieBudget.consumedProteinGrams}/${uiState.calorieBudget.dailyProteinTargetGrams}g P",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                OutlinedButton(onClick = onOpenNutrition) {
                    Text("Repas")
                }
            }
        }

        Text(
            text = "Momentum est un outil d'accompagnement sportif et de suivi personnel. Il ne remplace pas un avis médical.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
    }

    if (showWeightDialog) {
        var tempWeight by remember { mutableDoubleStateOf(profile.currentWeightLbs) }
        AlertDialog(
            onDismissRequest = { showWeightDialog = false },
            title = { Text("Enregistrer une pesée") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = MilestoneCalculator.formatWeight(tempWeight, profile.preferredUnit),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Slider(
                        value = tempWeight.toFloat(),
                        onValueChange = { tempWeight = (it * 2).roundToInt() / 2.0 },
                        valueRange = 160f..340f,
                    )
                    Text(
                        text = if (perms.hasWriteWeightPermission) {
                            "Cette pesée sera enregistrée dans Momentum et écrite dans Google Health Connect."
                        } else {
                            "Connecte Health Connect pour synchroniser automatiquement ta balance connectée et sauvegarder tes pesées."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecordManualWeight(tempWeight)
                        showWeightDialog = false
                    },
                ) {
                    Text("Sauvegarder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeightDialog = false }) {
                    Text("Annuler")
                }
            },
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatCount(value: Long): String {
    return if (value <= 0L) "—" else String.format(Locale.CANADA_FRENCH, "%,d", value)
}

private fun formatShortDateTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.CANADA_FRENCH)
    return Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
