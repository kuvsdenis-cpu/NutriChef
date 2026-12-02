package com.example.nutrichef.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.CookbookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CookbookRecipePickerDialog(
    context: Context,
    onDismiss: () -> Unit,
    onRecipeSelected: (CookbookRecipe) -> Unit
) {
    var recipes by remember { mutableStateOf<List<CookbookRecipe>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedDifficulty by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val list = mutableListOf<CookbookRecipe>()
        withContext(Dispatchers.IO) {
            CookbookRepository.forEachRecipe(context) { recipe ->
                list.add(recipe)
            }
        }
        recipes = list
        isLoading = false
    }

    val filteredRecipes = remember(recipes, searchQuery, selectedDifficulty) {
        recipes.filter { recipe ->
            val matchesSearch = searchQuery.isBlank() ||
                    recipe.name.contains(searchQuery, ignoreCase = true)
            val diff = selectedDifficulty
            val matchesDifficulty = diff == null || recipe.difficulty == diff
            matchesSearch && matchesDifficulty
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите рецепт из кулинарной книги") },
        text = {
            Column {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Поиск по названию...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, "Очистить")
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text("Сложность:", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDifficulty == null,
                            onClick = { selectedDifficulty = null },
                            label = { Text("Все", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(listOf("Легкая", "Средняя", "Сложная")) { difficulty ->
                        FilterChip(
                            selected = selectedDifficulty == difficulty,
                            onClick = {
                                selectedDifficulty =
                                    if (selectedDifficulty == difficulty) null else difficulty
                            },
                            label = {
                                Text(
                                    difficulty,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Загрузка рецептов...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else if (filteredRecipes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Рецепты не найдены")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredRecipes, key = { it.name }) { recipe ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onRecipeSelected(recipe) },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            recipe.name,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "⏱ ${recipe.cookingTimeMin} мин",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "📊 ${recipe.difficulty}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            if (recipe.servings > 1) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "🍽 ${recipe.servings} порц.",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                    Icon(
                                        Icons.Default.AddCircle,
                                        "Выбрать",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}