package com.example.nutrichef.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.Ingredient
import com.example.nutrichef.data.local.Recipe

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailScreen(
    db: AppDatabase,
    recipeId: Int,
    onBackClick: () -> Unit,
    onEditClick: (Int) -> Unit,
    onResolveUnmatchedClick: () -> Unit = {},
    // ✅ НОВОЕ: тап по ингредиенту → карточка ингредиента
    onIngredientClick: (Ingredient, Double, String) -> Unit = { _, _, _ -> }
) {
    var recipe by remember { mutableStateOf<Recipe?>(null) }
    var ingredients by remember {
        mutableStateOf<List<Triple<Ingredient, Double, String>>>(emptyList())
    }
    var unmatchedCount by remember { mutableStateOf(0) }

    LaunchedEffect(recipeId) {
        val recipeData = db.recipeDao().getRecipeWithIngredients(recipeId)
        if (recipeData != null) {
            recipe = recipeData.recipe

            val loadedList = mutableListOf<Triple<Ingredient, Double, String>>()
            val neededIds = recipeData.ingredients.map { it.ingredientId }
            val allIngs = if (neededIds.any { it > 0 })
                db.ingredientDao().getIngredientsByIds(neededIds.filter { it > 0 })
            else emptyList()
            val ingMap = allIngs.associateBy { it.id }

            var unmatched = 0
            for (ri in recipeData.ingredients) {
                val ing = ingMap[ri.ingredientId]
                if (ing != null) {
                    loadedList.add(Triple(ing, ri.weight, ri.unit))
                } else if (ri.ingredientId < 0) {
                    loadedList.add(
                        Triple(
                            Ingredient(
                                id = ri.ingredientId,
                                name = "(не распознано, id=${ri.ingredientId})",
                                calories = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0,
                                pricePerKg = 0.0, category = "Не распознано",
                                isGluten = false, isDairy = false, isNuts = false,
                                isEggs = false, isSoy = false, isFish = false,
                                avgUnitWeight = 0.0, isVegan = true
                            ),
                            ri.weight, ri.unit
                        )
                    )
                    unmatched++
                } else {
                    loadedList.add(
                        Triple(
                            Ingredient(
                                id = ri.ingredientId,
                                name = "Удалённый ингредиент (id=${ri.ingredientId})",
                                calories = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0,
                                pricePerKg = 0.0, category = "",
                                isGluten = false, isDairy = false, isNuts = false,
                                isEggs = false, isSoy = false, isFish = false,
                                avgUnitWeight = 0.0, isVegan = true
                            ),
                            ri.weight, ri.unit
                        )
                    )
                }
            }
            ingredients = loadedList
            unmatchedCount = unmatched
        }
    }

    fun getNutritionFromIngredients(): Map<String, Double> {
        var cal = 0.0;
        var prot = 0.0;
        var fat = 0.0;
        var carb = 0.0
        for ((ing, weight, unit) in ingredients) {
            if (ing.id < 0) continue
            val w = weightToGrams(weight, unit, ing.avgUnitWeight)
            val factor = w / 100.0
            cal += ing.calories * factor
            prot += ing.protein * factor
            fat += ing.fat * factor
            carb += ing.carbs * factor
        }
        return mapOf("cal" to cal, "prot" to prot, "fat" to fat, "carb" to carb)
    }

    val nutrition = getNutritionFromIngredients()
    val servings = recipe?.servings?.coerceAtLeast(1) ?: 1

    val perServing = if (recipe != null && recipe!!.calories > 0) {
        mapOf(
            "cal" to recipe!!.calories / servings,
            "prot" to recipe!!.protein / servings,
            "fat" to recipe!!.fat / servings,
            "carb" to recipe!!.carbs / servings
        )
    } else {
        mapOf(
            "cal" to (nutrition["cal"] ?: 0.0) / servings,
            "prot" to (nutrition["prot"] ?: 0.0) / servings,
            "fat" to (nutrition["fat"] ?: 0.0) / servings,
            "carb" to (nutrition["carb"] ?: 0.0) / servings
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        recipe?.name ?: "",
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { onEditClick(recipeId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Редактировать")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Spacer(Modifier.height(8.dp)) }

            // ===== Плашка «Не распознано» =====
            if (unmatchedCount > 0) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(10.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Не распознано: $unmatchedCount",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    "Не участвуют в КБЖУ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            TextButton(onClick = onResolveUnmatchedClick) {
                                Text("Разобрать")
                            }
                        }
                    }
                }
            }

            // ===== Картинка =====
            if (recipe != null && recipe!!.imageUrl.isNotBlank()) {
                item {
                    AsyncImage(
                        model = resolveImageModel(recipe!!.imageUrl),
                        contentDescription = recipe!!.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            // ===== Метаданные =====
            if (recipe != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MetaBadge("⏱", "${recipe!!.cookingTimeMin} мин")
                        MetaBadge("🍽", "$servings порц.")
                        if (recipe!!.difficulty.isNotBlank())
                            MetaBadge("📊", recipe!!.difficulty)
                    }
                }
            }

            // ===== КБЖУ на порцию =====
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "КБЖУ на 1 порцию:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Text(
                                "${perServing["cal"]?.toInt()} ккал",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Б: ${String.format("%.1f", perServing["prot"])} г",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Ж: ${String.format("%.1f", perServing["fat"])} г",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "У: ${String.format("%.1f", perServing["carb"])} г",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // ===== Описание =====
            if (recipe != null && recipe!!.description.isNotBlank()) {
                item {
                    Text(recipe!!.description, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // ===== Теги =====
            if (recipe != null && recipe!!.tagList.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        recipe!!.tagList.take(10).forEach { tag ->
                            SuggestionChip(
                                onClick = { },
                                label = {
                                    Text(
                                        translateTag(tag),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // ===== Заголовок ингредиентов =====
            item {
                Text(
                    "Ингредиенты (${ingredients.size}):",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // ===== Ингредиенты с КБЖУ и тапом =====
            items(ingredients) { triple ->
                val (ing, weight, unit) = triple
                val isPlaceholder = ing.id < 0
                val grams = weightToGrams(weight, unit, ing.avgUnitWeight)
                val factor = grams / 100.0
                val ingCal = ing.calories * factor
                val ingProt = ing.protein * factor
                val ingFat = ing.fat * factor
                val ingCarb = ing.carbs * factor

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (isPlaceholder)
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    else
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .clickable(enabled = !isPlaceholder) {
                                onIngredientClick(ing, weight, unit)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                ing.name,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isPlaceholder)
                                    MaterialTheme.colorScheme.onErrorContainer
                                else
                                    MaterialTheme.colorScheme.primary,
                                textDecoration = if (isPlaceholder) null else TextDecoration.Underline
                            )
                            Text(
                                if (unit == "to_taste") "по вкусу"
                                else "$weight $unit",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPlaceholder)
                                    MaterialTheme.colorScheme.onErrorContainer
                                else
                                    MaterialTheme.colorScheme.primary
                            )
                        }

                        // ✅ КБЖУ рядом с граммовкой — только для реальных ингредиентов
                        if (!isPlaceholder) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${ingCal.toInt()} ккал  ·  " +
                                        "Б ${fmtShort(ingProt)}  " +
                                        "Ж ${fmtShort(ingFat)}  " +
                                        "У ${fmtShort(ingCarb)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ===== Шаги =====
            if (recipe != null && recipe!!.stepList.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "👨‍🍳 Приготовление:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                itemsIndexed(recipe!!.stepList) { idx, step ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            "${idx + 1}.",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(step, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MetaBadge(icon: String, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, style = MaterialTheme.typography.titleMedium)
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}