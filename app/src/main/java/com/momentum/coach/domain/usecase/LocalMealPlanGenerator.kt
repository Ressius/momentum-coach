package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.DailyCalorieBudgetSummary
import com.momentum.coach.domain.model.DayMealPlan
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.GroceryListItem
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.MealRecipe
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyMealPlan
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/**
 * Generates a realistic, high-protein, budget-friendly 7-day Quebec meal plan for 2 people
 * (you + your partner) with a single shared cooking flow, tailored portions, and a consolidated
 * Maxi grocery list grouped by aisle. Used offline or before Firebase google-services.json is added.
 */
object LocalMealPlanGenerator {

    private val DAYS = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")

    fun generateWeeklyMealPlan(
        profile: UserProfile,
        budget: DailyCalorieBudgetSummary,
        prefs: HouseholdFoodPreferences,
        referenceDate: LocalDate = LocalDate.now(),
        sourceLabel: String = "Planificateur local Momentum (Maxi)",
    ): WeeklyMealPlan {
        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val avoid = prefs.dislikedOrAllergicFoods.lowercase()
        val avoidFish = "poisson" in avoid || "saumon" in avoid || "fruit de mer" in avoid || "fruits de mer" in avoid
        val avoidPork = "porc" in avoid
        val partner = prefs.partnerName.ifBlank { "Conjointe" }

        val dinners = listOf(
            DinnerTemplate(
                name = "Bol poulet grillé, riz basmati, brocoli & sauce yogourt citron",
                prepMinutes = 25,
                yourKcal = 640,
                yourProtein = 54,
                yourPortion = "200 g poitrine de poulet + 3/4 tasse riz cuit + brocoli à volonté",
                partnerPortion = "$partner : 130 g poulet + 1/2 tasse riz + brocoli",
                ingredients = listOf("Poitrines de poulet", "Riz basmati", "Brocoli", "Yogourt grec nature 0%", "Citrons"),
            ),
            DinnerTemplate(
                name = if (avoidFish) {
                    "Plaque dinde hachée rôtie, patates douces & haricots verts"
                } else {
                    "Saumon au four érable-moutarde, patates douces & haricots verts"
                },
                prepMinutes = 25,
                yourKcal = 660,
                yourProtein = 48,
                yourPortion = if (avoidFish) {
                    "200 g dinde hachée maigre + 220 g patate douce + haricots verts"
                } else {
                    "190 g filet de saumon + 220 g patate douce + haricots verts"
                },
                partnerPortion = if (avoidFish) {
                    "$partner : 130 g dinde + 150 g patate douce + haricots verts"
                } else {
                    "$partner : 130 g saumon + 150 g patate douce + haricots verts"
                },
                ingredients = if (avoidFish) {
                    listOf("Dinde hachée extra-maigre", "Patates douces", "Haricots verts")
                } else {
                    listOf("Filets de saumon", "Patates douces", "Haricots verts", "Moutarde de Dijon")
                },
            ),
            DinnerTemplate(
                name = "Sauté bœuf haché extra-maigre, légumes croquants & nouilles soba",
                prepMinutes = 20,
                yourKcal = 630,
                yourProtein = 50,
                yourPortion = "190 g bœuf extra-maigre + 1 portion nouilles + poivrons & courgettes",
                partnerPortion = "$partner : 125 g bœuf + 3/4 portion nouilles + légumes",
                ingredients = listOf("Bœuf haché extra-maigre", "Poivrons", "Courgettes", "Sauce soya réduite en sodium"),
            ),
            DinnerTemplate(
                name = "Tacos-bols poulet effiloché, haricots noirs, salsa & avocat",
                prepMinutes = 20,
                yourKcal = 620,
                yourProtein = 52,
                yourPortion = "190 g poulet + 1/2 tasse haricots noirs + salsa + 1/4 avocat + laitue",
                partnerPortion = "$partner : 125 g poulet + 1/3 tasse haricots + 2 tortillas ou bol",
                ingredients = listOf("Poitrines de poulet", "Haricots noirs en conserve", "Salsa douce", "Avocats", "Laitue romaine"),
            ),
            DinnerTemplate(
                name = if (avoidPork) {
                    "Pâtes blé entier sauce bolognaise à la dinde & épinards"
                } else {
                    "Filet de porc rôti aux herbes, pommes de terre grelots & asperges"
                },
                prepMinutes = 30,
                yourKcal = 640,
                yourProtein = 50,
                yourPortion = if (avoidPork) {
                    "180 g sauce dinde + 1 tasse pâtes blé entier + épinards"
                } else {
                    "200 g filet de porc + 200 g grelots + asperges/brocoli"
                },
                partnerPortion = if (avoidPork) {
                    "$partner : 120 g sauce dinde + 3/4 tasse pâtes + épinards"
                } else {
                    "$partner : 130 g filet de porc + 150 g grelots + légumes"
                },
                ingredients = if (avoidPork) {
                    listOf("Dinde hachée extra-maigre", "Pâtes de blé entier", "Sauce tomate sans sucre ajouté", "Épinards frais")
                } else {
                    listOf("Filet de porc", "Pommes de terre grelots", "Brocoli", "Épinards frais")
                },
            ),
            DinnerTemplate(
                name = "Burgers maison dinde/bœuf sans excès, salade chou croquante & frites au four",
                prepMinutes = 25,
                yourKcal = 670,
                yourProtein = 52,
                yourPortion = "1 grosse galette 190 g + pain grains entiers + salade chou + patates au four",
                partnerPortion = "$partner : 1 galette 130 g + pain + salade chou + patates au four",
                ingredients = listOf("Bœuf haché extra-maigre", "Pain ou petits pains grains entiers", "Salade de chou", "Pommes de terre grelots"),
            ),
            DinnerTemplate(
                name = "Chili santé au bœuf maigre & haricots rouges (batch cooking pour lundi)",
                prepMinutes = 35,
                yourKcal = 620,
                yourProtein = 48,
                yourPortion = "2 tasses de chili + 2 c. à soupe yogourt grec nature",
                partnerPortion = "$partner : 1,25 tasse de chili + yogourt grec",
                ingredients = listOf("Bœuf haché extra-maigre", "Haricots rouges en conserve", "Tomates en dés en conserve", "Oignons jaunes"),
            ),
        )

        val days = DAYS.mapIndexed { idx, dayName ->
            val dinner = dinners[idx]
            val breakfast = if (idx % 2 == 0) {
                MealRecipe(
                    id = "b_$idx",
                    slotLabel = "Déjeuner",
                    name = "Bol yogourt grec protéiné, petits fruits surgelés & avoine",
                    prepMinutes = 5,
                    yourCaloriesKcal = 430,
                    yourProteinGrams = 34,
                    yourPortionNote = "250 g yogourt grec 0% + 1/2 tasse flocons d'avoine + 1 tasse petits fruits",
                    partnerPortionNote = "$partner : 175 g yogourt grec + 1/3 tasse avoine + petits fruits",
                    keyIngredients = listOf("Yogourt grec nature 0%", "Flocons d'avoine", "Petits fruits surgelés"),
                )
            } else {
                MealRecipe(
                    id = "b_$idx",
                    slotLabel = "Déjeuner",
                    name = "Omelette 3 œufs + blancs d'œufs, épinards & rôtie grains entiers",
                    prepMinutes = 10,
                    yourCaloriesKcal = 450,
                    yourProteinGrams = 36,
                    yourPortionNote = "3 œufs + 100 ml blancs d'œufs + épinards + 2 rôties grains entiers",
                    partnerPortionNote = "$partner : 2 œufs + épinards + 1 rôtie grains entiers",
                    keyIngredients = listOf("Œufs gros", "Blancs d'œufs liquides", "Épinards frais", "Pain grains entiers"),
                )
            }

            val lunch = if (idx % 2 == 0) {
                MealRecipe(
                    id = "l_$idx",
                    slotLabel = "Dîner",
                    name = "Wrap ou bol poulet grillé, crudités & houmous",
                    prepMinutes = 10,
                    yourCaloriesKcal = 560,
                    yourProteinGrams = 46,
                    yourPortionNote = "180 g poulet cuit (restes) + grand wrap blé entier + crudités + 2 c. à s. houmous",
                    partnerPortionNote = "$partner : 120 g poulet + wrap + crudités + houmous",
                    keyIngredients = listOf("Poitrines de poulet", "Tortillas blé entier", "Houmous", "Concombres"),
                )
            } else {
                MealRecipe(
                    id = "l_$idx",
                    slotLabel = "Dîner",
                    name = "Restes du souper de la veille (optimisé zéro gaspillage)",
                    prepMinutes = 5,
                    yourCaloriesKcal = 580,
                    yourProteinGrams = 45,
                    yourPortionNote = "Portion complète préparée la veille + salade verte",
                    partnerPortionNote = "$partner : Portion équilibrée préparée la veille",
                    keyIngredients = listOf("Laitue romaine", "Tomates cerises"),
                )
            }

            val snack = MealRecipe(
                id = "s_$idx",
                slotLabel = "Collation",
                name = "Pomme ou banane + fromage cottage / poignée d'amandes",
                prepMinutes = 2,
                yourCaloriesKcal = 280,
                yourProteinGrams = 22,
                yourPortionNote = "1 tasse fromage cottage 1-2% + 1 pomme (ou shake protéiné post-séance)",
                partnerPortionNote = "$partner : 1/2 tasse fromage cottage ou yogourt + fruit",
                keyIngredients = listOf("Fromage cottage", "Pommes", "Bananes"),
            )

            val dinnerRecipe = MealRecipe(
                id = "d_$idx",
                slotLabel = "Souper",
                name = dinner.name,
                prepMinutes = dinner.prepMinutes,
                yourCaloriesKcal = dinner.yourKcal,
                yourProteinGrams = dinner.yourProtein,
                yourPortionNote = dinner.yourPortion,
                partnerPortionNote = dinner.partnerPortion,
                keyIngredients = dinner.ingredients,
            )

            val allMeals = listOf(breakfast, lunch, dinnerRecipe, snack)
            DayMealPlan(
                dayIndex = idx + 1,
                dayName = dayName,
                totalYourCaloriesKcal = allMeals.sumOf { it.yourCaloriesKcal },
                totalYourProteinGrams = allMeals.sumOf { it.yourProteinGrams },
                meals = allMeals,
            )
        }

        val groceryItems = buildConsolidatedMaxiList(avoidFish = avoidFish, avoidPork = avoidPork)

        return WeeklyMealPlan(
            id = "meal_${UUID.randomUUID().toString().take(8)}",
            weekStartIso = monday.toString(),
            title = "Menu Semaine — 2 personnes (Économique & Protéiné)",
            coachNote = "Calibré autour de ~${budget.dailyCalorieBudgetKcal} kcal/j et ${budget.dailyProteinTargetGrams} g protéines pour toi, tout en cuisinant une seule fois pour deux avec des portions adaptées pour $partner.",
            householdSummary = "2 personnes (${profile.displayName} + $partner) • ${prefs.preferredStyle.label}",
            estimatedWeeklyCostCad = prefs.weeklyGroceryBudgetCad.coerceIn(135, 240),
            generatedBy = sourceLabel,
            days = days,
            groceryItems = groceryItems,
        )
    }

    private fun buildConsolidatedMaxiList(
        avoidFish: Boolean,
        avoidPork: Boolean,
    ): List<GroceryListItem> {
        val raw = mutableListOf(
            // Fruits & Légumes
            Triple("Brocoli frais", "2 couronnes", GroceryCategory.PRODUCE),
            Triple("Épinards frais", "1 grand contenant (312 g)", GroceryCategory.PRODUCE),
            Triple("Patates douces", "4 moyennes (~1,5 kg)", GroceryCategory.PRODUCE),
            Triple("Pommes de terre grelots", "1 sac (1,36 kg)", GroceryCategory.PRODUCE),
            Triple("Poivrons assortis", "1 sac de 4", GroceryCategory.PRODUCE),
            Triple("Haricots verts frais", "1 sac (454 g)", GroceryCategory.PRODUCE),
            Triple("Laitue romaine", "1 paquet de 3 cœurs", GroceryCategory.PRODUCE),
            Triple("Concombres anglais", "2 unités", GroceryCategory.PRODUCE),
            Triple("Oignons jaunes", "1 sac (3 lb)", GroceryCategory.PRODUCE),
            Triple("Avocats", "1 filet de 4", GroceryCategory.PRODUCE),
            Triple("Pommes & Bananes", "1 sac pommes + 1 régime bananes", GroceryCategory.PRODUCE),
            Triple("Citrons", "2 unités", GroceryCategory.PRODUCE),

            // Viandes, Volailles & Poissons
            Triple("Poitrines de poulet désossées", "1,8 kg (format familial Maxi)", GroceryCategory.MEAT_FISH),
            Triple("Bœuf haché extra-maigre", "1,2 kg", GroceryCategory.MEAT_FISH),
            if (avoidFish) {
                Triple("Dinde hachée extra-maigre", "900 g", GroceryCategory.MEAT_FISH)
            } else {
                Triple("Filets de saumon frais ou surgelés", "650 g", GroceryCategory.MEAT_FISH)
            },
            if (avoidPork) {
                Triple("Dinde hachée maigre (sauce pâtes)", "450 g", GroceryCategory.MEAT_FISH)
            } else {
                Triple("Filet de porc frais", "700 g", GroceryCategory.MEAT_FISH)
            },

            // Produits laitiers & Œufs
            Triple("Yogourt grec nature 0%", "2 pots (750 g chacun)", GroceryCategory.DAIRY_EGGS),
            Triple("Œufs gros", "1 boîte de 18", GroceryCategory.DAIRY_EGGS),
            Triple("Blancs d'œufs liquides", "1 carton (500 ml)", GroceryCategory.DAIRY_EGGS),
            Triple("Fromage cottage 1% ou 2%", "2 pots (500 g)", GroceryCategory.DAIRY_EGGS),

            // Garde-manger & Céréales
            Triple("Flocons d'avoine gros", "1 sac (1 kg)", GroceryCategory.PANTRY),
            Triple("Riz basmati", "1 sac (900 g ou 2 kg)", GroceryCategory.PANTRY),
            Triple("Pain tranché grains entiers", "1 miche", GroceryCategory.PANTRY),
            Triple("Tortillas blé entier", "1 paquet (10 unités)", GroceryCategory.PANTRY),
            Triple("Haricots noirs & rouges en conserve", "3 boîtes (540 ml)", GroceryCategory.PANTRY),
            Triple("Tomates en dés en conserve", "2 boîtes (796 ml)", GroceryCategory.PANTRY),
            Triple("Salsa douce", "1 pot (650 ml)", GroceryCategory.PANTRY),
            Triple("Houmous classique", "1 contenant (227 g)", GroceryCategory.PANTRY),
            Triple("Sauce soya réduite en sodium", "1 bouteille", GroceryCategory.PANTRY),

            // Surgelés & Divers
            Triple("Petits fruits mélangés surgelés", "1 sac (600 g)", GroceryCategory.FROZEN_OTHER),
        )

        return raw.mapIndexed { idx, (name, qty, cat) ->
            GroceryListItem(
                id = "g_$idx",
                name = name,
                quantityLabel = qty,
                category = cat,
                searchQueryForMaxi = name.substringBefore("(").trim(),
            )
        }
    }

    private data class DinnerTemplate(
        val name: String,
        val prepMinutes: Int,
        val yourKcal: Int,
        val yourProtein: Int,
        val yourPortion: String,
        val partnerPortion: String,
        val ingredients: List<String>,
    )
}
