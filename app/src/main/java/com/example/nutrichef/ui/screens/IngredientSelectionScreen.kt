package com.example.nutrichef.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.DataSeeder

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun IngredientSelectionScreen(
    viewModel: RecipeViewModel,
    onVoiceClick: () -> Unit,
    onBackClick: () -> Unit
) {
    val searchResults by viewModel.searchResults.collectAsState()
    val selectedIngredients by viewModel.selectedIngredients.collectAsState()
    val pendingIngredient by viewModel.pendingIngredient.collectAsState()
    val dietWarnings by viewModel.dietWarnings.collectAsState()
    val availableCategories by viewModel.availableCategories.collectAsState()
    val selectedCategories by viewModel.selectedCategories.collectAsState()
    val excludedAllergens by viewModel.excludedAllergens.collectAsState()
    val loadingProgress by viewModel.loadingProgress.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    // ✅ СОСТОЯНИЕ РАСКРЫТИЯ БЛОКА КАТЕГОРИЙ
    var isCategoriesExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.loadAvailableCategories() }

    val groupedResults = searchResults.groupBy { DataSeeder.getLocalizedCategory(it.category) }
    val sortedCategories = groupedResults.keys.sorted()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Выбор ингредиентов") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                }
            )
        }
    ) { paddingValues ->
        // ✅ СКРОЛЛИНГ ВСЕГО ЭКРАНА ЧЕРЕЗ LazyColumn
        LazyColumn(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ✅ ИНДИКАТОР ПРОГРЕССА ЗАГРУЗКИ
            if (loadingProgress.isNotEmpty()) {
                item {
                    Column(modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text(
                            loadingProgress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ✅ ПОИСК
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        viewModel.updateSearchQuery(it)
                    },
                    label = { Text("Поиск продукта...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = onVoiceClick) {
                                Icon(Icons.Default.Mic, "Голосовой ввод")
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    viewModel.updateSearchQuery("")
                                }) {
                                    Icon(Icons.Default.Clear, "Очистить")
                                }
                            }
                        }
                    }
                )
            }

            // ✅ АЛЛЕРГЕНЫ
            item {
                Text("Исключить аллергены:", style = MaterialTheme.typography.labelMedium)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(listOf("Глютен", "Молочка", "Орехи", "Яйца", "Соя", "Рыба")) { allergen ->
                        FilterChip(
                            selected = excludedAllergens.contains(allergen),
                            onClick = { viewModel.toggleAllergen(allergen) },
                            label = { Text(allergen, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // ✅ КАТЕГОРИИ — ВЫПАДАЮЩИЙ БЛОК С ЧЕКБОКСАМИ
            if (availableCategories.isNotEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Категории (можно выбрать несколько):",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (selectedCategories.isNotEmpty()) {
                                        Text(
                                            "Выбрано: ${selectedCategories.size}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    isCategoriesExpanded = !isCategoriesExpanded
                                }) {
                                    Icon(
                                        imageVector = if (isCategoriesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = if (isCategoriesExpanded) "Свернуть" else "Развернуть"
                                    )
                                }
                            }
                            if (isCategoriesExpanded) {
                                Spacer(Modifier.height(4.dp))
                                if (selectedCategories.isNotEmpty()) {
                                    TextButton(
                                        onClick = { viewModel.clearCategories() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "Сбросить все",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                availableCategories.forEach { category ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.toggleCategory(category) }
                                            .padding(vertical = 4.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = selectedCategories.contains(category),
                                            onCheckedChange = { viewModel.toggleCategory(category) }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(category)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ✅ РЕЗУЛЬТАТЫ ПОИСКА
            if (searchResults.isNotEmpty()) {
                item {
                    LazyColumn(
                        modifier = Modifier
                            .height(250.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        sortedCategories.forEach { category ->
                            stickyHeader {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = " $category (${groupedResults[category]?.size ?: 0})",
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 6.dp
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            items(
                                groupedResults[category] ?: emptyList(),
                                key = { it.id }) { ingredient ->
                                val allergenIcons = buildString {
                                    if (ingredient.isGluten) append("🌾")
                                    if (ingredient.isDairy) append("")
                                    if (ingredient.isNuts) append("🥜")
                                    if (ingredient.isEggs) append("🥚")
                                    if (ingredient.isSoy) append("🫘")
                                    if (ingredient.isFish) append("")
                                }
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            ingredient.name,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    supportingContent = {
                                        Text(
                                            "${ingredient.calories.toInt()} ккал $allergenIcons",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    trailingContent = {
                                        Button(onClick = { viewModel.startAddIngredient(ingredient) }) {
                                            Text("+")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // ✅ ВЫБРАННЫЕ ИНГРЕДИЕНТЫ
            item {
                Text(
                    "Выбрано (${selectedIngredients.size}):",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            itemsIndexed(selectedIngredients) { index, triple ->
                val (ing, weight, unit) = triple
                val warning = dietWarnings[index]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(8.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ing.name, fontWeight = FontWeight.Medium)
                            Text(
                                buildString {
                                    append("$weight $unit")
                                    if (ing.avgUnitWeight > 0) append(" • 1 шт ≈ ${ing.avgUnitWeight.toInt()} г")
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (warning != null) {
                                Text(
                                    warning,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.removeIngredient(index) }) {
                            Icon(
                                Icons.Default.Delete,
                                "Удалить",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // ✅ КНОПКА ПОДТВЕРЖДЕНИЯ
            item {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onBackClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Подтвердить и вернуться", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    pendingIngredient?.let { ing ->
        AddIngredientDialog(
            ingredient = ing,
            onConfirm = { weight: Double, unit: String ->
                viewModel.confirmAddIngredient(
                    weight,
                    unit
                )
            },
            onCancel = { viewModel.cancelAddIngredient() }
        )
    }
}