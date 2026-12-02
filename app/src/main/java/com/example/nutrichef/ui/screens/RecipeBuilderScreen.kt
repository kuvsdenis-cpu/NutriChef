package com.example.nutrichef.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.Ingredient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeBuilderScreen(
    viewModel: RecipeViewModel,
    onBackClick: () -> Unit,
    onShowListClick: () -> Unit,
    onOpenShoppingList: () -> Unit,
    onSelectIngredients: () -> Unit,
    // ✅ НОВОЕ: тап по ингредиенту
    onIngredientClick: (Ingredient, Double, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.setContext(context) }

    val recipeName by viewModel.recipeName.collectAsState()
    val selectedIngredients by viewModel.selectedIngredients.collectAsState()
    val diet by viewModel.currentDiet.collectAsState()
    val dietWarnings by viewModel.dietWarnings.collectAsState()
    val pendingIngredient by viewModel.pendingIngredient.collectAsState()

    val baseServings by viewModel.baseServings.collectAsState()
    val targetServings by viewModel.targetServings.collectAsState()

    val nutrition = viewModel.getTotalNutrition()
    val calories = nutrition["cal"] ?: 0.0
    val protein = nutrition["prot"] ?: 0.0
    val fat = nutrition["fat"] ?: 0.0
    val carbs = nutrition["carb"] ?: 0.0

    var dietMenuExpanded by remember { mutableStateOf(false) }
    val dietLabel = when (diet) {
        DietType.NONE -> "Без диеты"
        DietType.VEGETARIAN -> "🌱 Вегетарианское"
        DietType.VEGAN -> "🌿 Веганское"
        DietType.KETO -> "🥑 Кето"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Конструктор ТТК") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = onSelectIngredients) {
                        Icon(Icons.Default.Search, "Поиск ингредиентов")
                    }
                    IconButton(
                        onClick = {
                            viewModel.generateShoppingListFromCurrentIngredients()
                            onOpenShoppingList()
                        },
                        enabled = selectedIngredients.isNotEmpty()
                    ) {
                        Icon(Icons.Default.ShoppingCart, "Купить эти ингредиенты")
                    }
                    IconButton(
                        onClick = { viewModel.saveRecipe() },
                        enabled = recipeName.isNotEmpty() && selectedIngredients.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Save, "Сохранить рецепт")
                    }
                    IconButton(onClick = onShowListClick) {
                        Icon(Icons.Default.List, "Мои рецепты")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // ===== Название =====
            OutlinedTextField(
                value = recipeName,
                onValueChange = { viewModel.updateRecipeName(it) },
                label = { Text("Название рецепта") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium
            )

            // ===== Порции + КБЖУ =====
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "Порций",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { viewModel.setTargetServings(targetServings - 1) },
                                enabled = targetServings > 1,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Remove, "Минус", modifier = Modifier.size(18.dp))
                            }
                            OutlinedTextField(
                                value = targetServings.toString(),
                                onValueChange = { s ->
                                    s.toIntOrNull()?.let { viewModel.setTargetServings(it) }
                                },
                                modifier = Modifier.width(64.dp),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    textAlign = TextAlign.Center
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            IconButton(
                                onClick = { viewModel.setTargetServings(targetServings + 1) },
                                enabled = targetServings < 200,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Add, "Плюс", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (baseServings != targetServings) {
                            TextButton(
                                onClick = { viewModel.resetServings() },
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(
                                    "было $baseServings → сброс",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "КБЖУ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${calories.toInt()} ккал",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "Б ${String.format("%.1f", protein)} · " +
                                    "Ж ${String.format("%.1f", fat)} · " +
                                    "У ${String.format("%.1f", carbs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (targetServings > 1) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "на 1 порц: ${(calories / targetServings).toInt()} ккал",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // ===== Диета =====
            ExposedDropdownMenuBox(
                expanded = dietMenuExpanded,
                onExpandedChange = { dietMenuExpanded = !dietMenuExpanded }
            ) {
                OutlinedTextField(
                    value = dietLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Диета", style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = dietMenuExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                ExposedDropdownMenu(
                    expanded = dietMenuExpanded,
                    onDismissRequest = { dietMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Без диеты") },
                        onClick = { viewModel.setDiet(DietType.NONE); dietMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("🌱 Вегетарианское") },
                        onClick = {
                            viewModel.setDiet(DietType.VEGETARIAN); dietMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("🌿 Веганское") },
                        onClick = { viewModel.setDiet(DietType.VEGAN); dietMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("🥑 Кето") },
                        onClick = { viewModel.setDiet(DietType.KETO); dietMenuExpanded = false }
                    )
                }
            }

            // ===== Заголовок =====
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Ингредиенты (${selectedIngredients.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // ===== Список =====
            if (selectedIngredients.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Restaurant,
                            null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Нет ингредиентов",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Нажмите 🔍 вверху или импортируйте из книги",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    itemsIndexed(selectedIngredients) { index, triple ->
                        val (ing, weight, unit) = triple
                        val warning = dietWarnings[index]
                        val isPlaceholder = ing.id < 0

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // ✅ Кликабельная левая часть: имя + вес + КБЖУ
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = !isPlaceholder) {
                                            onIngredientClick(ing, weight, unit)
                                        }
                                ) {
                                    Text(
                                        ing.name,
                                        fontWeight = FontWeight.Medium,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isPlaceholder)
                                            MaterialTheme.colorScheme.onSurface
                                        else
                                            MaterialTheme.colorScheme.primary,
                                        textDecoration = if (isPlaceholder) null else TextDecoration.Underline
                                    )

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (unit == "to_taste") "по вкусу"
                                            else "$weight $unit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (warning != null) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                warning,
                                                color = MaterialTheme.colorScheme.error,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    // ✅ КБЖУ рядом с граммовкой
                                    if (!isPlaceholder) {
                                        val grams = weightToGrams(weight, unit, ing.avgUnitWeight)
                                        val f = grams / 100.0
                                        Text(
                                            "${(ing.calories * f).toInt()} ккал · " +
                                                    "Б ${fmtShort(ing.protein * f)} " +
                                                    "Ж ${fmtShort(ing.fat * f)} " +
                                                    "У ${fmtShort(ing.carbs * f)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // ✅ Кнопки Edit/Delete — тап не протекает в Column
                                Row {
                                    IconButton(
                                        onClick = { viewModel.startAddIngredient(ing) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            "Изменить вес",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeIngredient(index) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            "Удалить",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingIngredient?.let { ing ->
        AddIngredientDialog(
            ingredient = ing,
            onConfirm = { weight, unit -> viewModel.confirmAddIngredient(weight, unit) },
            onCancel = { viewModel.cancelAddIngredient() }
        )
    }
}

@Composable
fun AddIngredientDialog(
    ingredient: Ingredient,
    onConfirm: (Double, String) -> Unit,
    onCancel: () -> Unit
) {
    var weight by remember { mutableStateOf("100") }
    var unit by remember { mutableStateOf("g") }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Добавить ${ingredient.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    label = { Text("Вес") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("g", "kg", "pcs").forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(weight.toDoubleOrNull() ?: 0.0, unit)
            }) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("Отмена")
            }
        }
    )
}