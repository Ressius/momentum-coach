package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeightMilestone
import com.momentum.coach.domain.model.WeightUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Computes realistic, progressive weight-loss milestones for 2027 based on height,
 * starting weight, and a safe weekly loss rate—without imposing a rigid single target weight.
 */
object MilestoneCalculator {

    const val MIN_SAFE_WEEKLY_LOSS_LBS = 0.5
    const val MAX_SAFE_WEEKLY_LOSS_LBS = 2.0
    const val MIN_SAFE_DEFICIT_KCAL = 350
    const val MAX_SAFE_DEFICIT_KCAL = 850
    private const val KCAL_PER_LB = 3500.0
    private const val LBS_TO_KG = 0.45359237

    fun computeTrajectory(
        profile: UserProfile,
        referenceDate: LocalDate = LocalDate.now(),
    ): TrajectorySummary {
        val heightInches = profile.heightInches.coerceIn(54, 84)
        val startWeight = profile.startWeightLbs.coerceAtLeast(100.0)
        val currentWeight = profile.currentWeightLbs.coerceAtLeast(90.0)
        val safeRate = profile.weeklyLossRateLbs.coerceIn(
            MIN_SAFE_WEEKLY_LOSS_LBS,
            MAX_SAFE_WEEKLY_LOSS_LBS,
        )

        val bmi = computeBmi(currentWeight, heightInches)

        // Healthy athletic/sustainable reference zone for height (BMI ~25.0 to ~27.8 for active build)
        // For 6'0" (72 in): ~185 lb – 205 lb
        val healthyMin = roundToNearest5((25.0 * heightInches * heightInches) / 703.0)
        val healthyMax = roundToNearest5((27.8 * heightInches * heightInches) / 703.0)

        val endOfTargetYear = LocalDate.of(profile.targetYear, 12, 31)
        val weeksAvailable = max(12L, ChronoUnit.WEEKS.between(referenceDate, endOfTargetYear))

        // Realistic sustainable loss horizon through end of 2027 (capped so it never drops below healthyMin)
        val potentialLossLbs = weeksAvailable * safeRate
        val maxHealthyLossFromCurrent = max(0.0, currentWeight - healthyMin)
        val realisticLossByEnd2027 = minOf(potentialLossLbs, maxHealthyLossFromCurrent)
        val projectedEnd2027 = roundToNearest5(currentWeight - realisticLossByEnd2027).toDouble()

        val totalSpanFromStart = max(5.0, startWeight - projectedEnd2027)
        val milestoneFractions = listOf(
            Triple(1, 0.33, "Palier 1 — Élan initial"),
            Triple(2, 0.67, "Palier 2 — Cap mi-parcours"),
            Triple(3, 1.00, "Palier 3 — Cap ${profile.targetYear}"),
        )

        val monthFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.CANADA_FRENCH)

        val milestones = milestoneFractions.map { (step, fraction, title) ->
            val rawTarget = startWeight - (totalSpanFromStart * fraction)
            val roundedTarget = if (step == 3) {
                projectedEnd2027
            } else {
                roundToNearest5(rawTarget).toDouble().coerceAtLeast(projectedEnd2027)
            }
            val cumulativeLoss = max(0.0, startWeight - roundedTarget)
            val remainingToStep = max(0.0, currentWeight - roundedTarget)
            val weeksToStep = (remainingToStep / safeRate).roundToInt().toLong()
            val etaDate = referenceDate.plusWeeks(weeksToStep)
            val isReached = currentWeight <= roundedTarget

            val subtitle = when (step) {
                1 -> "Construire la constance et protéger les articulations"
                2 -> "Augmentation de l'endurance et de la force globale"
                else -> "Objectif réaliste et durable pour fin ${profile.targetYear}"
            }

            WeightMilestone(
                stepNumber = step,
                title = title,
                subtitle = subtitle,
                targetWeightLbs = roundedTarget,
                cumulativeLossLbs = cumulativeLoss,
                estimatedDateLabel = if (isReached) "Atteint" else etaDate.format(monthFormatter),
                isReached = isReached,
            )
        }

        val totalLostSoFar = max(0.0, startWeight - currentWeight)
        val progressFraction = (totalLostSoFar / totalSpanFromStart).toFloat().coerceIn(0f, 1f)

        val recommendedDeficit = ((safeRate * KCAL_PER_LB) / 7.0)
            .roundToInt()
            .coerceIn(MIN_SAFE_DEFICIT_KCAL, MAX_SAFE_DEFICIT_KCAL)

        // Conservative daily intake floor scaled slightly by height
        val calorieFloor = if (heightInches >= 70) 1800 else 1550

        return TrajectorySummary(
            currentWeightLbs = currentWeight,
            startWeightLbs = startWeight,
            totalLostSoFarLbs = totalLostSoFar,
            currentBmi = bmi,
            healthyZoneMinLbs = healthyMin,
            healthyZoneMaxLbs = healthyMax,
            projectedEnd2027WeightLbs = projectedEnd2027,
            safeWeeklyRateLbs = safeRate,
            recommendedDailyDeficitKcal = recommendedDeficit,
            minimumDailyCaloriesFloorKcal = calorieFloor,
            milestones = milestones,
            overallProgressFraction = progressFraction,
        )
    }

    fun computeBmi(weightLbs: Double, heightInches: Int): Double {
        if (heightInches <= 0) return 0.0
        return (703.0 * weightLbs) / (heightInches * heightInches)
    }

    fun formatWeight(weightLbs: Double, unit: WeightUnit): String {
        return when (unit) {
            WeightUnit.LBS -> String.format(Locale.CANADA_FRENCH, "%.1f lb", weightLbs)
            WeightUnit.KG -> String.format(Locale.CANADA_FRENCH, "%.1f kg", lbsToKg(weightLbs))
        }
    }

    fun formatWeightInt(weightLbs: Double, unit: WeightUnit): String {
        return when (unit) {
            WeightUnit.LBS -> "${weightLbs.roundToInt()} lb"
            WeightUnit.KG -> "${lbsToKg(weightLbs).roundToInt()} kg"
        }
    }

    fun formatHeight(heightInches: Int): String {
        val feet = heightInches / 12
        val inches = heightInches % 12
        val cm = (heightInches * 2.54).roundToInt()
        return "$feet'$inches\" ($cm cm)"
    }

    fun lbsToKg(lbs: Double): Double = lbs * LBS_TO_KG

    private fun roundToNearest5(value: Double): Int {
        return ((value / 5.0).roundToInt() * 5)
    }
}
