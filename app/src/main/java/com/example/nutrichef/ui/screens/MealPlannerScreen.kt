package com.example.nutrichef.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.Ingredient
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealPlannerScreen(
    viewModel: RecipeViewModel,
    db: AppDatabase,
    onBackClick: () -> Unit,
    onOpenShoppingList: () -> Unit,
    onIngredientClick: (Ingredient, Double, String) -> Unit = { _, _, _ -> }
) {
    // ✅ Контекст вытащен в начало — используется и в композаблах, и в лямбдах
    val context = LocalContext.current

    val today = LocalDate.now()
    val dates = (0..6).map { today.plusDays(it.toLong()) }
    var selectedDate by remember { mutableStateOf(today) }
    val plannedMeals by viewModel.plannedMeals.collectAsState()
    var showAddMealDialog by remember { mutableStateOf(false) }
    var selectedMealType by remember { mutableStateOf("Обед") }
    val dateFormatter = DateTimeFormatter.ofPattern("dd.MM")
    val dayFormatter = DateTimeFormatter.ofPattern("E", Locale("ru"))

    var ingredientsByRecipe by remember {
        mutableStateOf<Map<Int, List<Triple<Ingredient, Double, String>>>>(emptyMap())
    }

    LaunchedEffect(selectedDate) {
        viewModel.loadPlannedMeals(selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE))
    }

    LaunchedEffect(plannedMeals) {
        val map = mutableMapOf<Int, List<Triple<Ingredient, Double, String>>>()
        for (meal in plannedMeals) {
            if (map.containsKey(meal.recipeId)) continue
            val rw = db.recipeDao().getRecipeWithIngredients(meal.recipeId) ?: continue
            val neededIds = rw.ingredients.map { it.ingredientId }.filter { it > 0 }
            val allIngs = if (neededIds.isNotEmpty())
                db.ingredientDao().getIngredientsByIds(neededIds) else emptyList()
            val ingMap = allIngs.associateBy { it.id }
            map[meal.recipeId] = rw.ingredients.mapNotNull { ri ->
                ingMap[ri.ingredientId]?.let { Triple(it, ri.weight, ri.unit) }
            }
        }
        ingredientsByRecipe = map
    }

    val mealTypes = listOf("Завтрак", "Обед", "Ужин", "Перекус")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Планировщик питания") },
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
                    onClick = onOpenShoppingList,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.ShoppingCart, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Список покупок на неделю")
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(dates) { date ->
                    val isSelected = date == selectedDate
                    Surface(
                        modifier = Modifier
                            .width(56.dp)
                            .height(62.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { selectedDate = date }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = date.format(dayFormatter)
                                    .replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = date.format(dateFormatter),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mealTypes.forEach { mealType ->
                    val mealForType = plannedMeals.firstOrNull { it.mealType == mealType }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (mealForType != null)
                                MaterialTheme.colorScheme.surface
                            else
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (mealType) {
                                        "Завтрак" -> Icons.Default.WbSunny
                                        "Обед" -> Icons.Default.Restaurant
                                        "Ужин" -> Icons.Default.Nightlight
                                        else -> Icons.Default.Cookie
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        mealType,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (mealForType != null) {
                                        Text(
                                            mealForType.recipeName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            "Не запланировано",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.7f
                                            )
                                        )
                                    }
                                }
                                if (mealForType != null) {
                                    IconButton(
                                        onClick = {
                                            viewModel.removeMealFromPlan(
                                                selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                                mealForType.recipeId
                                            )
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            "Удалить",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            selectedMealType = mealType
                                            showAddMealDialog = true
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            "Добавить",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (mealForType != null) {
                                Spacer(Modifier.height(4.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Порций:",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val base =
                                                if (mealForType.servings > 0) mealForType.servings else 4
                                            viewModel.updateMealServings(
                                                selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                                mealForType.recipeId,
                                                (base - 1).coerceAtLeast(1)
                                            )
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Remove,
                                            "Минус",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        if (mealForType.servings > 0) "${mealForType.servings}"
                                        else "по рецепту",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = {
                                            val base =
                                                if (mealForType.servings > 0) mealForType.servings else 4
                                            viewModel.updateMealServings(
                                                selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                                mealForType.recipeId,
                                                base + 1
                                            )
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            "Плюс",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                val ings = ingredientsByRecipe[mealForType.recipeId].orEmpty()
                                if (ings.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    HorizontalDivider()
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Ингредиенты (${ings.size}) — нажмите для подробностей:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    ings.forEach { triple ->
                                        val (ing, w, u) = triple
                                        val grams = weightToGrams(w, u, ing.avgUnitWeight)
                                        val f = grams / 100.0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onIngredientClick(ing, w, u) }
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    ing.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                                Text(
                                                    "${(ing.calories * f).toInt()} ккал · " +
                                                            "Б ${fmtShort(ing.protein * f)} " +
                                                            "Ж ${fmtShort(ing.fat * f)} " +
                                                            "У ${fmtShort(ing.carbs * f)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                if (u == "to_taste") "по вкусу" else "$w $u",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    }

    if (showAddMealDialog) {
        CookbookRecipePickerDialog(
            context = context,
            onDismiss = { showAddMealDialog = false },
            onRecipeSelected = { cookbookRecipe ->
                viewModel.saveCookbookRecipeToDb(context, cookbookRecipe) { recipeId ->
                    if (recipeId > 0) {
                        viewModel.addMealToPlan(
                            selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            recipeId,
                            selectedMealType,
                            0
                        )
                    }
                }
                showAddMealDialog = false
            }
        )
    }
}