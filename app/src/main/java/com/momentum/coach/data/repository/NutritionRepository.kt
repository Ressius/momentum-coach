package com.momentum.coach.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.momentum.coach.data.ai.GeminiCoachService
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.domain.model.DailyCalorieBudgetSummary
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.GroceryListItem
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.LoggedMealEntry
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyMealPlan
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.nutritionStore: DataStore<Preferences> by preferencesDataStore(
    name = "momentum_nutrition_store",
)

/**
 * Offline-first repository for:
 * - Household 2-person food preferences (you + partner)
 * - Weekly 2-person meal plans & consolidated Maxi grocery list
 * - Daily quick calorie/protein meal log
 * Mirrors plans and preferences to Cloud Firestore when Firebase is configured.
 */
class NutritionRepository(
    private val context: Context,
    private val geminiCoachService: GeminiCoachService,
    private val firebaseProvider: MomentumFirebaseProvider,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val householdPreferences: Flow<HouseholdFoodPreferences> = context.nutritionStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[HOUSEHOLD_PREFS_KEY]
            if (raw.isNullOrBlank()) {
                HouseholdFoodPreferences()
            } else {
                runCatching { json.decodeFromString<HouseholdFoodPreferences>(raw) }
                    .getOrDefault(HouseholdFoodPreferences())
            }
        }

    val weeklyMealPlan: Flow<WeeklyMealPlan?> = context.nutritionStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[WEEKLY_MEAL_PLAN_KEY]
            if (raw.isNullOrBlank()) {
                null
            } else {
                runCatching { json.decodeFromString<WeeklyMealPlan>(raw) }.getOrNull()
            }
        }

    val loggedMeals: Flow<List<LoggedMealEntry>> = context.nutritionStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[LOGGED_MEALS_KEY]
            if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<LoggedMealEntry>>(raw) }
                    .getOrDefault(emptyList())
            }
        }

    suspend fun saveHouseholdPreferences(prefs: HouseholdFoodPreferences) {
        val serialized = json.encodeToString(prefs)
        context.nutritionStore.edit { store ->
            store[HOUSEHOLD_PREFS_KEY] = serialized
        }
        mirrorDocToFirestore("nutrition", "household_prefs", serialized)
    }

    suspend fun generateWeeklyMealPlan(
        profile: UserProfile,
        budget: DailyCalorieBudgetSummary,
        prefs: HouseholdFoodPreferences,
    ): WeeklyMealPlan {
        val plan = geminiCoachService.generateWeeklyMealPlan(
            profile = profile,
            budget = budget,
            prefs = prefs,
        )
        saveMealPlan(plan)
        return plan
    }

    suspend fun toggleGroceryItem(itemId: String) {
        val current = weeklyMealPlan.first() ?: return
        val updated = current.copy(
            groceryItems = current.groceryItems.map { item ->
                if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
            },
        )
        saveMealPlan(updated)
    }

    suspend fun addCustomGroceryItem(
        name: String,
        quantity: String,
        category: GroceryCategory,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val current = weeklyMealPlan.first() ?: return
        val newItem = GroceryListItem(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            quantityLabel = quantity.trim().ifBlank { "1 unité" },
            category = category,
            searchQueryForMaxi = cleanName,
            isChecked = false,
            isCustomAdded = true,
        )
        saveMealPlan(current.copy(groceryItems = current.groceryItems + newItem))
    }

    suspend fun uncheckAllGroceryItems() {
        val current = weeklyMealPlan.first() ?: return
        saveMealPlan(
            current.copy(
                groceryItems = current.groceryItems.map { it.copy(isChecked = false) },
            ),
        )
    }

    suspend fun logMealEntry(
        label: String,
        caloriesKcal: Int,
        proteinGrams: Int,
        dateIso: String = LocalDate.now().toString(),
    ) {
        val existing = loggedMeals.first()
        val entry = LoggedMealEntry(
            id = "log_${UUID.randomUUID().toString().take(8)}",
            dateIso = dateIso,
            label = label.trim().ifBlank { "Repas" },
            caloriesKcal = caloriesKcal.coerceIn(10, 3000),
            proteinGrams = proteinGrams.coerceIn(0, 200),
        )
        // Keep last 14 days of entries locally
        val cutoffIso = LocalDate.now().minusDays(14).toString()
        val trimmed = (existing + entry).filter { it.dateIso >= cutoffIso }
        val serialized = json.encodeToString(trimmed)
        context.nutritionStore.edit { store ->
            store[LOGGED_MEALS_KEY] = serialized
        }
        mirrorDocToFirestore("nutrition", "recent_logs", serialized)
    }

    suspend fun deleteMealEntry(entryId: String) {
        val updated = loggedMeals.first().filterNot { it.id == entryId }
        val serialized = json.encodeToString(updated)
        context.nutritionStore.edit { store ->
            store[LOGGED_MEALS_KEY] = serialized
        }
        mirrorDocToFirestore("nutrition", "recent_logs", serialized)
    }

    private suspend fun saveMealPlan(plan: WeeklyMealPlan) {
        val serialized = json.encodeToString(plan)
        context.nutritionStore.edit { store ->
            store[WEEKLY_MEAL_PLAN_KEY] = serialized
        }
        mirrorDocToFirestore("nutrition", "active_meal_plan", serialized)
    }

    private suspend fun mirrorDocToFirestore(collection: String, document: String, payloadJson: String) {
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return
        try {
            db.collection("users")
                .document(uid)
                .collection(collection)
                .document(document)
                .set(
                    mapOf(
                        "updatedAtEpochMillis" to System.currentTimeMillis(),
                        "payloadJson" to payloadJson,
                    ),
                )
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Firestore nutrition mirror deferred/offline", e)
        }
    }

    companion object {
        private const val TAG = "NutritionRepository"
        private val HOUSEHOLD_PREFS_KEY = stringPreferencesKey("household_food_prefs_json")
        private val WEEKLY_MEAL_PLAN_KEY = stringPreferencesKey("weekly_meal_plan_json")
        private val LOGGED_MEALS_KEY = stringPreferencesKey("logged_meals_json")
    }
}
