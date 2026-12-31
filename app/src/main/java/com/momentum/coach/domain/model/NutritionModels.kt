package com.momentum.coach.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class GroceryCategory(val label: String, val sortOrder: Int) {
    PRODUCE("Fruits & Légumes", 1),
    MEAT_FISH("Viandes, Volailles & Poissons", 2),
    DAIRY_EGGS("Produits laitiers & Œufs", 3),
    PANTRY("Garde-manger & Céréales", 4),
    FROZEN_OTHER("Surgelés & Divers", 5),
}

@Serializable
enum class MealStyle(val label: String) {
    QUEBEC_ECONOMICAL("Québécois simple & économique (Maxi)"),
    QUICK_WEEKDAY("Express semaine (≤ 25 min)"),
    HIGH_PROTEIN_PREP("Meal prep riche en protéines"),
    MEDITERRANEAN("Méditerranéen équilibré"),
}

@Serializable
data class HouseholdFoodPreferences(
    val partnerName: String = "Ma conjointe",
    val partnerDailyCaloriesTarget: Int = 1750,
    val preferredStyle: MealStyle = MealStyle.QUEBEC_ECONOMICAL,
    val maxPrepMinutesWeekday: Int = 30,
    val weeklyGroceryBudgetCad: Int = 180,
    val dislikedOrAllergicFoods: String = "",
    val cookOnceForTwo: Boolean = true,
)

@Serializable
data class MealRecipe(
    val id: String,
    val slotLabel: String, // Déjeuner, Dîner, Souper, Collation
    val name: String,
    val prepMinutes: Int,
    val yourCaloriesKcal: Int,
    val yourProteinGrams: Int,
    val yourPortionNote: String,
    val partnerPortionNote: String,
    val keyIngredients: List<String> = emptyList(),
)

@Serializable
data class DayMealPlan(
    val dayIndex: Int, // 1 = Lundi .. 7 = Dimanche
    val dayName: String,
    val totalYourCaloriesKcal: Int,
    val totalYourProteinGrams: Int,
    val meals: List<MealRecipe> = emptyList(),
)

@Serializable
data class GroceryListItem(
    val id: String,
    val name: String,
    val quantityLabel: String,
    val category: GroceryCategory,
    val searchQueryForMaxi: String,
    val isChecked: Boolean = false,
    val isCustomAdded: Boolean = false,
)

@Serializable
data class WeeklyMealPlan(
    val id: String,
    val weekStartIso: String,
    val title: String,
    val coachNote: String,
    val householdSummary: String,
    val estimatedWeeklyCostCad: Int,
    val generatedBy: String,
    val generatedAtEpochMillis: Long = System.currentTimeMillis(),
    val days: List<DayMealPlan> = emptyList(),
    val groceryItems: List<GroceryListItem> = emptyList(),
)

@Serializable
data class LoggedMealEntry(
    val id: String,
    val dateIso: String,
    val label: String,
    val caloriesKcal: Int,
    val proteinGrams: Int,
    val timestampEpochMillis: Long = System.currentTimeMillis(),
)

data class DailyCalorieBudgetSummary(
    val estimatedBurnedKcal: Int,
    val burnSourceLabel: String,
    val targetDeficitKcal: Int,
    val dailyCalorieBudgetKcal: Int,
    val dailyProteinTargetGrams: Int,
    val consumedCaloriesKcal: Int,
    val consumedProteinGrams: Int,
    val remainingCaloriesKcal: Int,
    val estimatedActualDeficitKcal: Int,
    val calorieProgressFraction: Float,
    val proteinProgressFraction: Float,
)
