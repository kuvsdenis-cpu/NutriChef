package com.example.nutrichef.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.RecipeWithIngredients
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MyRecipesScreen(
    viewModel: RecipeViewModel,
    db: AppDatabase,
    onBackClick: () -> Unit,
    onViewRecipeClick: (Int) -> Unit,
    onEditRecipeClick: (Int) -> Unit
) {
    val context = LocalContext.current
    var recipes by remember { mutableStateOf(listOf<RecipeWithIngredients>()) }
    var showCookbookPicker by remember { mutableStateOf(false) }

    var selectedGoal by remember { mutableStateOf("Все") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val listState = rememberLazyListState()

    suspend fun reload() {
        recipes = db.recipeDao().getAllRecipes()
    }

    LaunchedEffect(Unit) { reload() }

    val allGoals = remember(recipes) {
        listOf("Все") + recipes
            .map { it.recipe.goalTag }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val allTags = remember(recipes) {
        recipes.flatMap { it.recipe.tagList }.distinct().sorted()
    }

    val filtered = remember(recipes, selectedGoal, selectedTag, searchQuery) {
        recipes.filter { r ->
            val byGoal = selectedGoal == "Все" || r.recipe.goalTag == selectedGoal
            val byTag = selectedTag == null || selectedTag in r.recipe.tagList
            val bySearch = searchQuery.isBlank() ||
                    r.recipe.name.contains(searchQuery, ignoreCase = true)
            byGoal && byTag && bySearch
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мои рецепты") },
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
                    onClick = { showCookbookPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.ImportExport, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Импортировать из кулинарной книги")
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // ===== Поиск =====
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Поиск по названию...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, "Очистить")
                        }
                    }
                }
            )

            // ===== Фильтр цели =====
            if (allGoals.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allGoals) { goal ->
                        FilterChip(
                            selected = selectedGoal == goal,
                            onClick = { selectedGoal = goal },
                            label = {
                                Text(
                                    goal,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            // ===== Фильтр тегов =====
            if (allTags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedTag == null,
                            onClick = { selectedTag = null },
                            label = {
                                Text("Все теги", style = MaterialTheme.typography.labelSmall)
                            }
                        )
                    }
                    items(allTags) { tag ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = {
                                selectedTag = if (selectedTag == tag) null else tag
                            },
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

            // ===== Счётчик =====
            Text(
                "Найдено: ${filtered.size} из ${recipes.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ===== Список =====
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (recipes.isEmpty())
                            "Список пуст.\nНажмите «Импортировать» внизу."
                        else "Ничего не найдено по фильтру.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.recipe.id }) { recipeWithIng ->
                        RecipeCard(
                            recipeWithIng = recipeWithIng,
                            onClick = { onViewRecipeClick(recipeWithIng.recipe.id) },
                            onEdit = { onEditRecipeClick(recipeWithIng.recipe.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCookbookPicker) {
        CookbookRecipePickerDialog(
            context = context,
            onDismiss = { showCookbookPicker = false },
            onRecipeSelected = { cookbookRecipe ->
                viewModel.saveCookbookRecipeToDb(context, cookbookRecipe) { recipeId ->
                    if (recipeId > 0) {
                        CoroutineScope(Dispatchers.Main).launch { reload() }
                    }
                }
                showCookbookPicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeCard(
    recipeWithIng: RecipeWithIngredients,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    val recipe = recipeWithIng.recipe

    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        recipe.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${recipeWithIng.ingredients.size} ингр. · " +
                                "${recipe.cookingTimeMin} мин · " +
                                "${recipe.servings} порц." +
                                if (recipe.difficulty.isNotBlank()) " · ${recipe.difficulty}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Edit,
                        "Редактировать",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (recipe.goalTag.isNotBlank() || recipe.tagList.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (recipe.goalTag.isNotBlank()) {
                        AssistChip(
                            onClick = { },
                            label = {
                                Text(
                                    recipe.goalTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        )
                    }
                    recipe.tagList.take(4).forEach { tag ->
                        SuggestionChip(
                            onClick = { },
                            label = {
                                Text(
                                    translateTag(tag),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            shape = RoundedCornerShape(50)
                        )
                    }
                    if (recipe.tagList.size > 4) {
                        SuggestionChip(
                            onClick = { },
                            label = {
                                Text(
                                    "+${recipe.tagList.size - 4}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }
        }
    }
}