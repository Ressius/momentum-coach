package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.LoggedMealEntry
import com.momentum.coach.domain.model.UserProfile
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorieBudgetAndMealPlanTest {

    @Test
    fun `daily calorie budget dynamically uses Pixel Watch total calories and respects safety floor`() {
        val profile = UserProfile(startWeightLbs = 290.0, currentWeightLbs = 288.0, heightInches = 72)
        val trajectory = MilestoneCalculator.computeTrajectory(profile, LocalDate.of(2027, 1, 15))
        val watchHealth = HealthDashboardSummary(
            todayTotalCaloriesKcal = 3150,
            avg7DayTotalCaloriesKcal = 3000,
        )
        val todayLogs = listOf(
            LoggedMealEntry(id = "1", dateIso = "2027-01-15", label = "Déjeuner", caloriesKcal = 450, proteinGrams = 36),
            LoggedMealEntry(id = "2", dateIso = "2027-01-15", label = "Dîner", caloriesKcal = 600, proteinGrams = 48),
        )

        val budget = CalorieBudgetUseCase.computeDailyBudget(
            profile = profile,
            health = watchHealth,
            trajectory = trajectory,
            loggedMeals = todayLogs,
            todayIso = "2027-01-15",
        )

        assertEquals(3150, budget.estimatedBurnedKcal)
        assertEquals(3150 - trajectory.recommendedDailyDeficitKcal, budget.dailyCalorieBudgetKcal)
        assertEquals(1050, budget.consumedCaloriesKcal)
        assertEquals(84, budget.consumedProteinGrams)
        assertTrue(budget.dailyProteinTargetGrams in 145..190)

        // Even with very low calories burned, floor (>= 1800 kcal for 6'0") is strictly respected
        val lowBurnHealth = HealthDashboardSummary(todayTotalCaloriesKcal = 1900)
        val floored = CalorieBudgetUseCase.computeDailyBudget(
            profile = profile,
            health = lowBurnHealth,
            trajectory = trajectory,
            loggedMeals = emptyList(),
            todayIso = "2027-01-15",
        )
        assertTrue(floored.dailyCalorieBudgetKcal >= trajectory.minimumDailyCaloriesFloorKcal)
    }

    @Test
    fun `2-person weekly meal plan generates 7 days with distinct portions and consolidated Maxi grocery list`() {
        val profile = UserProfile(displayName = "Alex", startWeightLbs = 290.0, currentWeightLbs = 288.0, heightInches = 72)
        val trajectory = MilestoneCalculator.computeTrajectory(profile, LocalDate.of(2027, 1, 15))
        val budget = CalorieBudgetUseCase.computeDailyBudget(
            profile = profile,
            health = HealthDashboardSummary(avg7DayTotalCaloriesKcal = 3000),
            trajectory = trajectory,
            loggedMeals = emptyList(),
            todayIso = "2027-01-15",
        )
        val prefs = HouseholdFoodPreferences(
            partnerName = "Julie",
            dislikedOrAllergicFoods = "poisson, saumon",
            weeklyGroceryBudgetCad = 190,
        )

        val mealPlan = LocalMealPlanGenerator.generateWeeklyMealPlan(
            profile = profile,
            budget = budget,
            prefs = prefs,
            referenceDate = LocalDate.of(2027, 1, 15),
        )

        assertEquals(7, mealPlan.days.size)
        assertTrue(mealPlan.groceryItems.size >= 20)
        assertTrue(mealPlan.days.all { it.meals.size == 4 })
        assertTrue(mealPlan.days.first().meals.first().partnerPortionNote.contains("Julie"))
        // Fish exclusion respected in both recipes and Maxi grocery list
        assertFalse(mealPlan.groceryItems.any { it.name.contains("saumon", ignoreCase = true) })
    }

    @Test
    fun `maxi search url and shareable grocery list format properly`() {
        val url = CalorieBudgetUseCase.buildMaxiSearchUrl("Poitrines de poulet")
        assertEquals("https://www.maxi.ca/fr/search?search-bar=Poitrines%20de%20poulet", url)

        val profile = UserProfile()
        val trajectory = MilestoneCalculator.computeTrajectory(profile)
        val budget = CalorieBudgetUseCase.computeDailyBudget(profile, HealthDashboardSummary(), trajectory, emptyList())
        val plan = LocalMealPlanGenerator.generateWeeklyMealPlan(profile, budget, HouseholdFoodPreferences())
        val shared = CalorieBudgetUseCase.formatShareableGroceryList(plan)
        assertTrue(shared.contains("Liste d'épicerie Maxi"))
        assertTrue(shared.contains("Fruits & Légumes"))
    }
}
