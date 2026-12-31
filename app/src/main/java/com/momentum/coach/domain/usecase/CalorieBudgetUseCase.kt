package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyCalorieBudgetSummary
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.LoggedMealEntry
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyMealPlan
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Computes today's dynamic calorie & protein budget from Pixel Watch / Fitbit burn telemetry,
 * enforces safe calorie floors, and builds Maxi.ca / PC Express search & sharing helpers.
 */
object CalorieBudgetUseCase {

    fun computeDailyBudget(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        loggedMeals: List<LoggedMealEntry>,
        todayIso: String = LocalDate.now().toString(),
    ): DailyCalorieBudgetSummary {
        val (burnedKcal, sourceLabel) = when {
            health.todayTotalCaloriesKcal >= 1800 ->
                health.todayTotalCaloriesKcal to "Pixel Watch / Fitbit (aujourd'hui)"
            health.avg7DayTotalCaloriesKcal >= 1600 ->
                health.avg7DayTotalCaloriesKcal to "TDEE moy. 7j (Pixel Watch / Fitbit)"
            else -> {
                // Conservative TDEE estimate for height & weight until Health Connect syncs
                val weightKg = MilestoneCalculator.lbsToKg(profile.currentWeightLbs)
                val heightCm = profile.heightInches * 2.54
                val bmr = (10.0 * weightKg + 6.25 * heightCm - 5.0 * 35 + 5.0)
                val estimated = (bmr * 1.32).roundToInt().coerceIn(2200, 3400)
                estimated to "Estimation biométrique (en attente montre)"
            }
        }

        val targetDeficit = trajectory.recommendedDailyDeficitKcal
        val safeBudget = (burnedKcal - targetDeficit)
            .coerceAtLeast(trajectory.minimumDailyCaloriesFloorKcal)

        // High-protein target anchored to healthy lean-mass zone (~0.85 g / lb of healthy reference weight)
        val proteinTarget = (trajectory.healthyZoneMaxLbs * 0.85)
            .roundToInt()
            .coerceIn(145, 190)

        val todayEntries = loggedMeals.filter { it.dateIso == todayIso }
        val consumedKcal = todayEntries.sumOf { it.caloriesKcal }
        val consumedProtein = todayEntries.sumOf { it.proteinGrams }
        val remainingKcal = safeBudget - consumedKcal
        val estimatedActualDeficit = burnedKcal - consumedKcal

        return DailyCalorieBudgetSummary(
            estimatedBurnedKcal = burnedKcal,
            burnSourceLabel = sourceLabel,
            targetDeficitKcal = targetDeficit,
            dailyCalorieBudgetKcal = safeBudget,
            dailyProteinTargetGrams = proteinTarget,
            consumedCaloriesKcal = consumedKcal,
            consumedProteinGrams = consumedProtein,
            remainingCaloriesKcal = remainingKcal,
            estimatedActualDeficitKcal = estimatedActualDeficit,
            calorieProgressFraction = (consumedKcal.toFloat() / safeBudget.coerceAtLeast(1)).coerceIn(0f, 1.2f),
            proteinProgressFraction = (consumedProtein.toFloat() / proteinTarget.coerceAtLeast(1)).coerceIn(0f, 1.2f),
        )
    }

    /**
     * Builds the verified Maxi.ca French search URL for 1-tap lookup in PC Express app or Chrome.
     */
    fun buildMaxiSearchUrl(searchQuery: String): String {
        val encoded = URLEncoder.encode(searchQuery.trim(), StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return "https://www.maxi.ca/fr/search?search-bar=$encoded"
    }

    /**
     * Formats the grocery list cleanly by aisle for sharing with a partner (SMS / WhatsApp / Keep).
     */
    fun formatShareableGroceryList(plan: WeeklyMealPlan): String = buildString {
        appendLine("Liste d'épicerie Maxi — ${plan.title}")
        appendLine("Budget estimé : ~${plan.estimatedWeeklyCostCad} $ CAD (2 personnes)")
        appendLine()
        val grouped = plan.groceryItems
            .filterNot { it.isChecked }
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })

        if (grouped.isEmpty()) {
            appendLine("Tous les articles sont cochés !")
        } else {
            grouped.forEach { (category, items) ->
                appendLine("=== ${category.label} ===")
                items.forEach { item ->
                    appendLine("• ${item.name} (${item.quantityLabel})")
                }
                appendLine()
            }
        }
    }.trim()
}
