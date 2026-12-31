package com.momentum.coach.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.HealthConnectAvailability
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.ChartTimeRange
import com.momentum.coach.domain.usecase.ComputeHealthSummaryUseCase
import com.momentum.coach.domain.usecase.MilestoneCalculator
import com.momentum.coach.domain.usecase.ProgressAnalyticsUseCase
import com.momentum.coach.ui.MomentumUiState
import com.momentum.coach.ui.components.DailyMetricBarChart
import com.momentum.coach.ui.components.MomentumCard
import com.momentum.coach.ui.components.RecoveryScoreRing
import com.momentum.coach.ui.components.WeightTrendChart
import com.momentum.coach.ui.theme.MomentumAmber
import com.momentum.coach.ui.theme.MomentumCoral
import com.momentum.coach.ui.theme.MomentumMauve
import com.momentum.coach.ui.theme.MomentumMauveSoft
import com.momentum.coach.ui.theme.MomentumTurquoise
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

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
    var selectedRangeIndex by rememberSaveable { mutableIntStateOf(1) } // Default 14j
    var selectedHistogramTab by rememberSaveable { mutableIntStateOf(0) } // 0=Pas, 1=Calories, 2=Sommeil

    val selectedRange = ChartTimeRange.entries[selectedRangeIndex.coerceIn(0, ChartTimeRange.entries.lastIndex)]
    val chartsState = remember(profile, health, selectedRange) {
        ProgressAnalyticsUseCase.buildChartsState(
            profile = profile,
            health = health,
            range = selectedRange,
        )
    }

    val nextMilestone = trajectory.milestones.firstOrNull { !it.isReached } ?: trajectory.milestones.lastOrNull()
    val dailyStepGoal = uiState.activePlan?.recommendedDailySteps ?: 8500
    val todayDayIndex = remember { LocalDate.now().dayOfWeek.value }
    val todayWorkout = uiState.activePlan?.days?.find { it.dayIndex == todayDayIndex }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Level 1 Header: Greeting + Clean Pill Status Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bonjour ${profile.displayName}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Momentum • ${MilestoneCalculator.formatHeight(profile.heightInches)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (perms.hasCorePermissions) {
                    if (uiState.isSyncingHealth) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = onSyncHealthNow, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Synchroniser Health Connect",
                                tint = MomentumMauveSoft,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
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
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(if (uiState.firebaseState.isConfigured) "Cloud" else "Local") },
                )
            }
        }

        // Level 1 Hero Card: Current Weight + Glowing 7d Rolling Curve + Range Switcher
        MomentumCard(cornerRadius = 24.dp, contentPadding = 18.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (health.latestWeightSource != null) {
                            "Poids actuel · ${health.latestWeightSource}"
                        } else {
                            "Poids actuel"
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
                        color = MomentumTurquoise,
                    )
                    health.rolling7DayWeightLbs?.let { avg7 ->
                        val trendSuffix = health.weeklyWeightTrendLbs?.let { trend ->
                            val sign = if (trend > 0) "+" else ""
                            " ($sign${String.format(Locale.CANADA_FRENCH, "%.1f", trend)} lb/sem.)"
                        }.orEmpty()
                        Text(
                            text = "Moy. 7j : ${MilestoneCalculator.formatWeight(avg7, profile.preferredUnit)}$trendSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = MomentumMauveSoft,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showWeightDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Default.Scale, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Pesée")
                }
            }

            // Connected Time Range Selector (7j / 14j / 30j / 90j)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ChartTimeRange.entries.forEachIndexed { idx, range ->
                    SegmentedButton(
                        selected = idx == selectedRangeIndex,
                        onClick = { selectedRangeIndex = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = ChartTimeRange.entries.size),
                        label = { Text(range.label, maxLines = 1) },
                    )
                }
            }

            // Smooth OLED Weight Curve
            WeightTrendChart(
                points = chartsState.weightPoints,
                milestoneWeightLbs = nextMilestone?.targetWeightLbs,
                unit = profile.preferredUnit,
            )

            LinearProgressIndicator(
                progress = { trajectory.overallProgressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MomentumTurquoise,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Départ : ${MilestoneCalculator.formatWeightInt(trajectory.startWeightLbs, profile.preferredUnit)} (-${MilestoneCalculator.formatWeight(trajectory.totalLostSoFarLbs, profile.preferredUnit)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Cap ${profile.targetYear} : ${MilestoneCalculator.formatWeightInt(trajectory.projectedEnd2027WeightLbs, profile.preferredUnit)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MomentumMauveSoft,
                )
            }
        }

        // Health Connect 1-Tap Connect Banner (shown until permissions granted)
        if (!perms.hasCorePermissions) {
            MomentumCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                cornerRadius = 22.dp,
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
                            "Relie automatiquement ta Pixel Watch / Fitbit et ta balance connectée pour remplir tes graphiques et ton score de récupération."
                        else -> perms.availability.label
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                )
                Button(
                    onClick = onRequestHealthPermissions,
                    enabled = perms.availability == HealthConnectAvailability.AVAILABLE,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Autoriser Health Connect")
                }
            }
        }

        // Level 2 Asymmetric Bento Grid: Recovery Ring (Left) + Steps & Calories (Right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val recoveryColor = when (health.recoveryStatus) {
                RecoveryStatus.OPTIMAL -> MomentumTurquoise
                RecoveryStatus.MODERATE -> MomentumAmber
                RecoveryStatus.LOW -> MomentumCoral
            }

            MomentumCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                cornerRadius = 22.dp,
                contentPadding = 14.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Récupération",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RecoveryScoreRing(
                        score = health.recoveryScore,
                        status = health.recoveryStatus,
                        size = 104.dp,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = health.recoveryStatus.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = recoveryColor,
                        )
                        Text(
                            text = "Sommeil ${ComputeHealthSummaryUseCase.formatSleepDuration(health.lastNightSleepMinutes)}" +
                                (health.latestRestingHeartRateBpm?.let { " · $it bpm" }.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Steps Bento Tile
                MomentumCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 20.dp,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            tint = MomentumMauveSoft,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Pas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = formatCount(health.todaySteps),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    LinearProgressIndicator(
                        progress = { (health.todaySteps.toFloat() / dailyStepGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = MomentumTurquoise,
                    )
                    Text(
                        text = "Objectif ${formatCount(dailyStepGoal.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Calories Burned Bento Tile
                MomentumCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 20.dp,
                    contentPadding = 14.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = MomentumAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Calories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${uiState.calorieBudget.estimatedBurnedKcal} kcal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Budget : ${uiState.calorieBudget.dailyCalorieBudgetKcal} kcal/j",
                        style = MaterialTheme.typography.labelSmall,
                        color = MomentumMauveSoft,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Level 1 Actionable Today's Workout Banner
        MomentumCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MomentumTurquoise,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (todayWorkout != null) "Séance du jour · ${todayWorkout.dayName}" else "Plan adaptatif Gemini",
                            style = MaterialTheme.typography.labelMedium,
                            color = MomentumMauveSoft,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = todayWorkout?.title ?: "Génère ta semaine personnalisée",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (todayWorkout != null) {
                            "${todayWorkout.estimatedDurationMinutes} min · ${todayWorkout.environment.label} · RPE ${todayWorkout.intensityRpeTarget}/10"
                        } else {
                            "Adapté à ton poids, tes lieux et Health Connect"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (todayWorkout != null && !todayWorkout.isRestDay && todayWorkout.exercises.isNotEmpty()) {
                    Button(
                        onClick = { onStartGuidedWorkout(todayWorkout) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(2.dp))
                        Text("Démarrer")
                    }
                } else {
                    Button(
                        onClick = onOpenPlan,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp),
                    ) {
                        Text(if (todayWorkout != null) "Voir la séance" else "Créer mon plan")
                    }
                }
                OutlinedButton(
                    onClick = onOpenCoach,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("Coach IA")
                }
            }
        }

        // Level 3 Interactive Histograms (Pas / Calories / Sommeil) & Compassionate Consistency
        MomentumCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
            Text(
                text = "Tendances & Constance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            val histogramTabs = listOf("Pas", "Calories", "Sommeil")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                histogramTabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedHistogramTab == idx,
                        onClick = { selectedHistogramTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = histogramTabs.size),
                        label = { Text(label) },
                    )
                }
            }

            when (selectedHistogramTab) {
                0 -> {
                    DailyMetricBarChart(
                        bars = chartsState.stepBars,
                        targetValue = dailyStepGoal.toFloat(),
                        barStartColor = MomentumTurquoise,
                        barEndColor = MomentumMauveSoft,
                    )
                    Text(
                        text = "Moyenne 7 jours : ${formatCount(health.avg7DaySteps)} pas/j · Cible : ${formatCount(dailyStepGoal.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                1 -> {
                    DailyMetricBarChart(
                        bars = chartsState.calorieBars,
                        targetValue = health.avg7DayTotalCaloriesKcal.takeIf { it > 0 }?.toFloat(),
                        barStartColor = MomentumAmber,
                        barEndColor = MomentumMauve,
                    )
                    Text(
                        text = "TDEE moyen 7 jours : ${if (health.avg7DayTotalCaloriesKcal > 0) "${health.avg7DayTotalCaloriesKcal} kcal/j" else "en attente synchro montre"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    DailyMetricBarChart(
                        bars = chartsState.sleepHoursBars,
                        targetValue = 7.5f,
                        barStartColor = MomentumMauveSoft,
                        barEndColor = MomentumTurquoise,
                    )
                    Text(
                        text = "Sommeil moyen 7 jours : ${ComputeHealthSummaryUseCase.formatSleepDuration(health.avg7DaySleepMinutes)} · Cible : 7h 30m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Flat Consistency Strip (zero nested bordered cards)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConsistencyMetricColumn(
                        label = "Jours actifs (14j)",
                        value = "${chartsState.consistency.activeDaysLast14}/14",
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    )
                    ConsistencyMetricColumn(
                        label = "Série active",
                        value = "${chartsState.consistency.currentActiveStreakDays} j",
                        modifier = Modifier.weight(1f),
                    )
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    )
                    ConsistencyMetricColumn(
                        label = "Prochain palier",
                        value = chartsState.consistency.estimatedWeeksToNextMilestone?.let { "~${it} sem." } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2027 Progressive Milestones Timeline
        MomentumCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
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
                            tint = if (milestone.isReached) MomentumTurquoise else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(milestone.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${milestone.estimatedDateLabel} • ${milestone.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = MilestoneCalculator.formatWeightInt(milestone.targetWeightLbs, profile.preferredUnit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MomentumTurquoise,
                    )
                }
            }
            Text(
                text = "Zone santé long terme (${MilestoneCalculator.formatHeight(profile.heightInches)}) : ${trajectory.healthyZoneMinLbs}–${trajectory.healthyZoneMaxLbs} lb",
                style = MaterialTheme.typography.labelSmall,
                color = MomentumMauveSoft,
            )
        }

        // Quick Nutrition & Maxi Shortcut
        MomentumCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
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
                    Icon(Icons.Default.Restaurant, contentDescription = null, tint = MomentumTurquoise)
                    Column {
                        Text(
                            text = "Repas 2 pers. & Épicerie Maxi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${uiState.calorieBudget.consumedCaloriesKcal}/${uiState.calorieBudget.dailyCalorieBudgetKcal} kcal • ${uiState.calorieBudget.consumedProteinGrams}/${uiState.calorieBudget.dailyProteinTargetGrams}g P",
                            style = MaterialTheme.typography.bodySmall,
                            color = MomentumMauveSoft,
                        )
                    }
                }
                OutlinedButton(onClick = onOpenNutrition, shape = RoundedCornerShape(999.dp)) {
                    Text("Ouvrir")
                }
            }
        }

        // Recent Deduplicated Watch Workouts (if available)
        if (health.recentSessions.isNotEmpty()) {
            MomentumCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Text(
                    text = "Séances récentes (Health Connect)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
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
                                tint = MomentumTurquoise,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(session.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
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
                            color = MomentumMauveSoft,
                        )
                    }
                }
            }
        }

        Text(
            text = "Momentum est un outil d'accompagnement sportif et de suivi personnel. Il ne remplace pas un avis médical.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(10.dp))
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
                        color = MomentumTurquoise,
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
                            "Connecte Health Connect pour synchroniser automatiquement ta balance connectée."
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
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Sauvegarder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeightDialog = false }) { Text("Annuler") }
            },
        )
    }
}

@Composable
private fun ConsistencyMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MomentumTurquoise,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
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
