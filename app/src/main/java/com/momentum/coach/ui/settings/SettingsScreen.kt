package com.momentum.coach.ui.settings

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.HomeEquipment
import com.momentum.coach.domain.model.JointConstraint
import com.momentum.coach.domain.model.ProgressionStyle
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeightUnit
import com.momentum.coach.domain.usecase.MilestoneCalculator
import com.momentum.coach.ui.MomentumUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: MomentumUiState,
    onUpdateProfile: (UserProfile) -> Unit,
    onResetOnboarding: () -> Unit,
    onTriggerCloudSync: () -> Unit,
    onRequestHealthPermissions: (Boolean) -> Unit,
    onSyncHealthNow: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = uiState.profile
    val trajectory = uiState.trajectory
    val perms = uiState.healthPermissions

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Paramètres Momentum",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        // Google Health Connect Management
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Google Health Connect (Pixel Watch & Balance)", fontWeight = FontWeight.Bold)
                Text(
                    text = if (perms.hasCorePermissions) {
                        "Connecté (${perms.grantedCount}/${perms.requiredCount} permissions actives). " +
                            if (perms.hasBackgroundReadPermission) {
                                "Synchro en arrière-plan activée (toutes les 6h)."
                            } else {
                                "Synchro automatique à chaque ouverture de Momentum."
                            }
                    } else {
                        "${perms.availability.label} — non connecté."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!perms.hasCorePermissions) {
                        Button(
                            onClick = { onRequestHealthPermissions(false) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Autoriser")
                        }
                    } else {
                        Button(
                            onClick = onSyncHealthNow,
                            enabled = !uiState.isSyncingHealth,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (uiState.isSyncingHealth) "Synchro..." else "Synchroniser")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenHealthConnectSettings,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Réglages HC")
                    }
                }

                if (perms.hasCorePermissions && perms.isBackgroundReadSupported && !perms.hasBackgroundReadPermission) {
                    OutlinedButton(
                        onClick = { onRequestHealthPermissions(true) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Activer la lecture en arrière-plan (sync 6h)")
                    }
                }
            }
        }

        // Firebase Cloud Sync Status
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Synchronisation Firebase / Firestore", fontWeight = FontWeight.Bold)
                Text(
                    text = uiState.firebaseState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onTriggerCloudSync,
                    enabled = uiState.firebaseState.isConfigured && !uiState.isSyncingCloud,
                ) {
                    Text(if (uiState.isSyncingCloud) "Synchronisation..." else "Synchroniser Firestore")
                }
            }
        }

        // Biometrics & Pace
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Objectifs & biométrie", fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WeightUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = profile.preferredUnit == unit,
                            onClick = { onUpdateProfile(profile.copy(preferredUnit = unit)) },
                            label = { Text(unit.label) },
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Rythme hebdomadaire visé")
                    Text(
                        text = String.format("%.1f lb / sem.", trajectory.safeWeeklyRateLbs),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = profile.weeklyLossRateLbs.toFloat(),
                    onValueChange = {
                        val rounded = (it * 10).roundToInt() / 10.0
                        onUpdateProfile(profile.copy(weeklyLossRateLbs = rounded))
                    },
                    valueRange = 0.8f..2.0f,
                    steps = 11,
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Séances par semaine")
                    Text(
                        text = "${profile.sessionsPerWeek} jours",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = profile.sessionsPerWeek.toFloat(),
                    onValueChange = { onUpdateProfile(profile.copy(sessionsPerWeek = it.roundToInt())) },
                    valueRange = 2f..6f,
                    steps = 3,
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Durée cible")
                    Text(
                        text = "${profile.sessionDurationMinutes} min",
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = profile.sessionDurationMinutes.toFloat(),
                    onValueChange = {
                        val stepped = ((it / 5f).roundToInt() * 5).coerceIn(20, 90)
                        onUpdateProfile(profile.copy(sessionDurationMinutes = stepped))
                    },
                    valueRange = 20f..75f,
                    steps = 10,
                )
            }
        }

        // Progression Style
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Style de progression", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProgressionStyle.entries.forEach { style ->
                        FilterChip(
                            selected = profile.progressionStyle == style,
                            onClick = { onUpdateProfile(profile.copy(progressionStyle = style)) },
                            label = { Text(style.title) },
                        )
                    }
                }
            }
        }

        // Environments & Equipment
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Lieux & équipement", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TrainingEnvironment.entries.forEach { env ->
                        val selected = env in profile.preferredEnvironments
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected && profile.preferredEnvironments.size > 1) {
                                    profile.preferredEnvironments - env
                                } else {
                                    profile.preferredEnvironments + env
                                }
                                onUpdateProfile(profile.copy(preferredEnvironments = next))
                            },
                            label = { Text(env.label) },
                        )
                    }
                }

                Text("Équipement maison", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HomeEquipment.entries.forEach { equip ->
                        val selected = equip in profile.homeEquipment
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) profile.homeEquipment - equip else profile.homeEquipment + equip
                                onUpdateProfile(profile.copy(homeEquipment = next))
                            },
                            label = { Text(equip.label) },
                        )
                    }
                }

                Text("Points articulaires à ménager", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    JointConstraint.entries.forEach { constraint ->
                        val selected = constraint in profile.jointConstraints
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) {
                                    profile.jointConstraints - constraint
                                } else {
                                    profile.jointConstraints + constraint
                                }
                                onUpdateProfile(profile.copy(jointConstraints = next))
                            },
                            label = { Text(constraint.label) },
                        )
                    }
                }
            }
        }

        // Pixel 10 Theme & Reset
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Couleurs dynamiques Pixel (Material You)", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Désactivé par défaut pour garder la palette Momentum",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = profile.useDynamicColor,
                        onCheckedChange = { onUpdateProfile(profile.copy(useDynamicColor = it)) },
                    )
                }

                OutlinedButton(
                    onClick = onResetOnboarding,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Relancer l'assistant de configuration initiale")
                }
            }
        }

        Text(
            text = "Momentum v0.4 (Phase 4 — Séance Guidée & Repas Maxi) • ${MilestoneCalculator.formatHeight(profile.heightInches)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
    }
}
