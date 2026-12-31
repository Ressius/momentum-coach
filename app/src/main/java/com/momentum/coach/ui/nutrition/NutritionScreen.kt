package com.momentum.coach.ui.nutrition

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.MealStyle
import com.momentum.coach.domain.usecase.CalorieBudgetUseCase
import com.momentum.coach.ui.MomentumUiState
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Complete Alimentation screen in 3 focused sub-tabs:
 * 1. Budget & Journal (dynamic Watch-driven calorie/protein budget + quick meal logging)
 * 2. Menu 2 pers. (7-day Gemini meal plan for you + partner with distinct portions)
 * 3. Épicerie Maxi (consolidated aisle-grouped list, 1-tap Maxi.ca search, PC Express launcher, partner share)
 */
@Composable
fun NutritionScreen(
    uiState: MomentumUiState,
    onGenerateMealPlan: () -> Unit,
    onSaveHouseholdPrefs: (HouseholdFoodPreferences) -> Unit,
    onToggleGroceryItem: (String) -> Unit,
    onAddCustomGroceryItem: (name: String, quantity: String, category: GroceryCategory) -> Unit,
    onUncheckAllGrocery: () -> Unit,
    onLogMeal: (label: String, calories: Int, protein: Int) -> Unit,
    onDeleteLoggedMeal: (String) -> Unit,
    onOpenMaxiSearch: (String) -> Unit,
    onOpenPcExpressApp: () -> Unit,
    onShareGroceryList: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showPrefsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Alimentation & Épicerie",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Pour toi + ${uiState.householdFoodPreferences.partnerName} • Maxi / PC Express",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            IconButton(onClick = { showPrefsDialog = true }) {
                Icon(Icons.Default.Tune, contentDescription = "Préférences alimentaires foyer")
            }
        }

        val tabs = listOf("Budget", "Menu 2 pers.", "Épicerie Maxi")
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, title ->
                SegmentedButton(
                    selected = selectedSubTab == index,
                    onClick = { selectedSubTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    label = { Text(title, maxLines = 1) },
                )
            }
        }

        when (selectedSubTab) {
            0 -> CalorieBudgetSubTab(
                uiState = uiState,
                onLogMeal = onLogMeal,
                onDeleteLoggedMeal = onDeleteLoggedMeal,
                onGoToMenu = { selectedSubTab = 1 },
            )
            1 -> WeeklyMealPlanSubTab(
                uiState = uiState,
                onGenerateMealPlan = onGenerateMealPlan,
                onOpenPrefs = { showPrefsDialog = true },
                onQuickLogRecipe = { name, kcal, prot ->
                    onLogMeal(name, kcal, prot)
                    selectedSubTab = 0
                },
                onOpenGrocery = { selectedSubTab = 2 },
            )
            else -> MaxiGroceryListSubTab(
                uiState = uiState,
                onGenerateMealPlan = onGenerateMealPlan,
                onToggleItem = onToggleGroceryItem,
                onAddCustomItem = onAddCustomGroceryItem,
                onUncheckAll = onUncheckAllGrocery,
                onOpenMaxiSearch = onOpenMaxiSearch,
                onOpenPcExpressApp = onOpenPcExpressApp,
                onShareGroceryList = onShareGroceryList,
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showPrefsDialog) {
        HouseholdFoodPrefsDialog(
            initial = uiState.householdFoodPreferences,
            onDismiss = { showPrefsDialog = false },
            onSave = { updated ->
                onSaveHouseholdPrefs(updated)
                showPrefsDialog = false
            },
        )
    }
}

@Composable
private fun CalorieBudgetSubTab(
    uiState: MomentumUiState,
    onLogMeal: (String, Int, Int) -> Unit,
    onDeleteLoggedMeal: (String) -> Unit,
    onGoToMenu: () -> Unit,
) {
    val budget = uiState.calorieBudget
    val todayIso = remember { LocalDate.now().toString() }
    val todayLogs = uiState.loggedMeals.filter { it.dateIso == todayIso }
    var showAddDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Budget calorique dynamique",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${budget.burnSourceLabel} : ~${budget.estimatedBurnedKcal} kcal brûlées − ${budget.targetDeficitKcal} kcal déficit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "${budget.consumedCaloriesKcal} / ${budget.dailyCalorieBudgetKcal} kcal",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (budget.remainingCaloriesKcal >= 0) {
                            "Il te reste ${budget.remainingCaloriesKcal} kcal aujourd'hui"
                        } else {
                            "Dépassement de ${-budget.remainingCaloriesKcal} kcal"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                Button(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Ajouter")
                }
            }

            LinearProgressIndicator(
                progress = { budget.calorieProgressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Protéines : ${budget.consumedProteinGrams} / ${budget.dailyProteinTargetGrams} g",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Déficit estimé : ${budget.estimatedActualDeficitKcal} kcal",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { budget.proteinProgressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }

    // Quick-Add Preset Chips
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Journal d'aujourd'hui", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            if (todayLogs.isEmpty()) {
                Text(
                    text = "Aucun repas enregistré aujourd'hui. Ajoute un repas manuellement ou clique sur un plat dans l'onglet « Menu 2 pers. » pour le logger en 1 tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onGoToMenu, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Restaurant, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Voir le menu de la semaine")
                }
            } else {
                todayLogs.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${entry.caloriesKcal} kcal • ${entry.proteinGrams} g protéines",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteLoggedMeal(entry.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("") }
        var kcalText by remember { mutableStateOf("550") }
        var protText by remember { mutableStateOf("40") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Logger un repas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Repas ou collation") },
                        placeholder = { Text("Ex : Poulet grillé + riz + brocoli") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = kcalText,
                        onValueChange = { kcalText = it.filter(Char::isDigit) },
                        label = { Text("Calories (kcal)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = protText,
                        onValueChange = { protText = it.filter(Char::isDigit) },
                        label = { Text("Protéines (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLogMeal(
                            label.ifBlank { "Repas rapide" },
                            kcalText.toIntOrNull() ?: 500,
                            protText.toIntOrNull() ?: 35,
                        )
                        showAddDialog = false
                    },
                ) {
                    Text("Enregistrer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Annuler") }
            },
        )
    }
}

@Composable
private fun WeeklyMealPlanSubTab(
    uiState: MomentumUiState,
    onGenerateMealPlan: () -> Unit,
    onOpenPrefs: () -> Unit,
    onQuickLogRecipe: (name: String, kcal: Int, protein: Int) -> Unit,
    onOpenGrocery: () -> Unit,
) {
    val mealPlan = uiState.weeklyMealPlan
    val todayDayIndex = remember { LocalDate.now().dayOfWeek.value }
    var selectedDayIndex by rememberSaveable { mutableIntStateOf(todayDayIndex) }

    if (mealPlan == null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Plan de repas 7 jours pour 2 personnes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Gemini prépare un menu complet pour toi et ${uiState.householdFoodPreferences.partnerName} (un seul plat cuisiné avec portions ajustées pour chacun) et génère automatiquement ta liste d'épicerie consolidée pour Maxi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = onOpenPrefs, modifier = Modifier.weight(1f)) {
                        Text("Préférences")
                    }
                    Button(
                        onClick = onGenerateMealPlan,
                        enabled = !uiState.isGeneratingMealPlan,
                        modifier = Modifier.weight(1.3f),
                    ) {
                        if (uiState.isGeneratingMealPlan) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.padding(3.dp))
                        Text(if (uiState.isGeneratingMealPlan) "Création..." else "Générer le menu")
                    }
                }
            }
        }
        return
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(mealPlan.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = mealPlan.coachNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(onClick = {}, label = { Text("~${mealPlan.estimatedWeeklyCostCad} $ CAD / sem.") })
                AssistChip(onClick = onOpenGrocery, label = { Text("${mealPlan.groceryItems.size} articles Maxi") })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onGenerateMealPlan,
                    enabled = !uiState.isGeneratingMealPlan,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (uiState.isGeneratingMealPlan) "Génération..." else "Nouveau menu")
                }
                Button(onClick = onOpenGrocery, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Liste Maxi")
                }
            }
        }
    }

    // Day selector
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        mealPlan.days.sortedBy { it.dayIndex }.forEach { day ->
            FilterChip(
                selected = day.dayIndex == selectedDayIndex,
                onClick = { selectedDayIndex = day.dayIndex },
                label = { Text(day.dayName.take(3)) },
            )
        }
    }

    val activeDay = mealPlan.days.find { it.dayIndex == selectedDayIndex } ?: mealPlan.days.firstOrNull()
    if (activeDay != null) {
        Text(
            text = "${activeDay.dayName} • Ta cible du jour : ${activeDay.totalYourCaloriesKcal} kcal • ${activeDay.totalYourProteinGrams} g prot.",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.SemiBold,
        )

        activeDay.meals.forEach { meal ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${meal.slotLabel.uppercase()} • ${meal.prepMinutes} min",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${meal.yourCaloriesKcal} kcal • ${meal.yourProteinGrams}g P",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(meal.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Toi : ${meal.yourPortionNote}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = meal.partnerPortionNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { onQuickLogRecipe(meal.name, meal.yourCaloriesKcal, meal.yourProteinGrams) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Logger dans mon budget")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaxiGroceryListSubTab(
    uiState: MomentumUiState,
    onGenerateMealPlan: () -> Unit,
    onToggleItem: (String) -> Unit,
    onAddCustomItem: (String, String, GroceryCategory) -> Unit,
    onUncheckAll: () -> Unit,
    onOpenMaxiSearch: (String) -> Unit,
    onOpenPcExpressApp: () -> Unit,
    onShareGroceryList: (String) -> Unit,
) {
    val mealPlan = uiState.weeklyMealPlan
    var showAddItemDialog by remember { mutableStateOf(false) }

    if (mealPlan == null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Génère d'abord ton menu 2 personnes", fontWeight = FontWeight.Bold)
                Text(
                    text = "Ta liste d'épicerie consolidée par rayon Maxi sera créée automatiquement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onGenerateMealPlan, modifier = Modifier.fillMaxWidth()) {
                    Text("Générer le menu + liste Maxi")
                }
            }
        }
        return
    }

    val remainingCount = mealPlan.groceryItems.count { !it.isChecked }
    val totalCount = mealPlan.groceryItems.size

    // Maxi / PC Express Assistant Card
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Assistant Commande Maxi (PC Express)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = "Maxi/PC Express n'offre pas d'API de commande automatique silencieuse, mais tu peux toucher « Maxi » sur chaque article pour ouvrir la recherche directement sur maxi.ca / l'app PC Express, ajouter au panier en 1 tap (prix en magasin + points PC Optimum) et réserver ton ramassage.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenPcExpressApp,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Ouvrir Maxi")
                }
                OutlinedButton(
                    onClick = { onShareGroceryList(CalorieBudgetUseCase.formatShareableGroceryList(mealPlan)) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(3.dp))
                    Text("Partager")
                }
            }
        }
    }

    // List Toolbar
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$remainingCount / $totalCount articles à acheter",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = onUncheckAll) { Text("Tout décocher") }
            OutlinedButton(onClick = { showAddItemDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Article")
            }
        }
    }

    // Grouped by Maxi Aisle
    val grouped = mealPlan.groceryItems
        .groupBy { it.category }
        .toSortedMap(compareBy { it.sortOrder })

    grouped.forEach { (category, items) ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                )
                HorizontalDivider()
                items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = item.isChecked,
                            onCheckedChange = { onToggleItem(item.id) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (item.isChecked) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text(
                                text = item.quantityLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AssistChip(
                            onClick = { onOpenMaxiSearch(item.searchQueryForMaxi) },
                            label = { Text("Maxi") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Chercher sur Maxi.ca",
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showAddItemDialog) {
        var name by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("1 unité") }
        var cat by remember { mutableStateOf(GroceryCategory.PANTRY) }

        AlertDialog(
            onDismissRequest = { showAddItemDialog = false },
            title = { Text("Ajouter à la liste Maxi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Produit") },
                        placeholder = { Text("Ex : Café moulu, papier essuie-tout") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it },
                        label = { Text("Quantité") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GroceryCategory.entries.forEach { option ->
                            FilterChip(
                                selected = cat == option,
                                onClick = { cat = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomItem(name, qty, cat)
                        showAddItemDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Ajouter")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddItemDialog = false }) { Text("Annuler") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HouseholdFoodPrefsDialog(
    initial: HouseholdFoodPreferences,
    onDismiss: () -> Unit,
    onSave: (HouseholdFoodPreferences) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Préférences repas (2 personnes)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = draft.partnerName,
                    onValueChange = { draft = draft.copy(partnerName = it) },
                    label = { Text("Prénom de ta conjointe") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Budget épicerie Maxi / sem.")
                    Text("${draft.weeklyGroceryBudgetCad} $", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = draft.weeklyGroceryBudgetCad.toFloat(),
                    onValueChange = { draft = draft.copy(weeklyGroceryBudgetCad = ((it / 10f).roundToInt() * 10)) },
                    valueRange = 120f..300f,
                )
                Text("Style de menu", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MealStyle.entries.forEach { style ->
                        FilterChip(
                            selected = draft.preferredStyle == style,
                            onClick = { draft = draft.copy(preferredStyle = style) },
                            label = { Text(style.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.dislikedOrAllergicFoods,
                    onValueChange = { draft = draft.copy(dislikedOrAllergicFoods = it) },
                    label = { Text("Allergies ou aliments à éviter") },
                    placeholder = { Text("Ex : fruits de mer, champignons, porc") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(draft) }) { Text("Sauvegarder") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}
