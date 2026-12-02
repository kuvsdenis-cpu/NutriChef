package com.example.nutrichef.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.EventMeal
import com.example.nutrichef.data.local.Ingredient
import com.example.nutrichef.data.local.RecipeWithIngredients
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val eventEmojis = mapOf(
    "день рождения" to "🎂",
    "свадьба" to "💒",
    "корпоратив" to "🎉",
    "новый год" to "🎄",
    "праздник" to "🎊",
    "юбилей" to "🎊",
    "выпускной" to "🎓",
    "пикник" to "🧺",
    "вечеринка" to "🎈",
    "ужин" to "🍽️",
    "завтрак" to "🍳",
    "обед" to "🍽️"
)

val categoryEmojis = mapOf(
    "Vegetables" to "🥬",
    "Fruits" to "🍎",
    "Meat" to "🥩",
    "Poultry" to "🍗",
    "Fish" to "🐟",
    "Seafood" to "🦐",
    "Dairy" to "🥛",
    "Grains" to "🌾",
    "Legumes" to "🫘",
    "Nuts" to "🥜",
    "Spices" to "🌶️",
    "Beverages" to "🥤",
    "Bakery" to "🍞",
    "Sweets" to "🍬",
    "Oils" to "🫒",
    "Sauces" to "🥫"
)

fun translateIngredientCategory(category: String): String {
    return when (category) {
        "Vegetables" -> "Овощи"
        "Fruits" -> "Фрукты"
        "Meat" -> "Мясо"
        "Poultry" -> "Птица"
        "Fish" -> "Рыба"
        "Seafood" -> "Морепродукты"
        "Dairy" -> "Молочные продукты"
        "Grains" -> "Крупы и злаки"
        "Legumes" -> "Бобовые"
        "Nuts" -> "Орехи"
        "Spices" -> "Специи"
        "Beverages" -> "Напитки"
        "Bakery" -> "Выпечка"
        "Sweets" -> "Сладости"
        "Oils" -> "Масла"
        "Sauces" -> "Соусы"
        else -> category
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventMenuScreen(
    viewModel: RecipeViewModel,
    db: AppDatabase,
    onBackClick: () -> Unit,
    onIngredientClick: (Ingredient, Double, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentStep by remember { mutableStateOf(1) }
    var eventName by remember { mutableStateOf("") }
    var daysCount by remember { mutableStateOf(3) }
    var eventMeals by remember {
        mutableStateOf<Map<Int, Map<String, RecipeWithIngredients?>>>(emptyMap())
    }
    var showRecipePicker by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val eventPlans by viewModel.eventPlans.collectAsState()
    val shoppingList by viewModel.shoppingList.collectAsState()

    var eventServings by remember {
        mutableStateOf<Map<Pair<Int, String>, Int>>(emptyMap())
    }

    var ingredientsByRecipe by remember {
        mutableStateOf<Map<Int, List<Triple<Ingredient, Double, String>>>>(emptyMap())
    }

    val step1State = rememberLazyListState()
    val step2State = rememberLazyListState()
    val step3State = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.loadEventPlans()
    }

    LaunchedEffect(eventMeals) {
        val map = mutableMapOf<Int, List<Triple<Ingredient, Double, String>>>()
        val allRecipeIds = eventMeals.values
            .flatMap { it.values }
            .mapNotNull { it?.recipe?.id }
            .distinct()
        for (rid in allRecipeIds) {
            if (map.containsKey(rid)) continue
            val rw = db.recipeDao().getRecipeWithIngredients(rid) ?: continue
            val neededIds = rw.ingredients.map { it.ingredientId }.filter { it > 0 }
            val allIngs = if (neededIds.isNotEmpty())
                db.ingredientDao().getIngredientsByIds(neededIds) else emptyList()
            val ingMap = allIngs.associateBy { it.id }
            map[rid] = rw.ingredients.mapNotNull { ri ->
                ingMap[ri.ingredientId]?.let { Triple(it, ri.weight, ri.unit) }
            }
        }
        ingredientsByRecipe = map
    }

    when (currentStep) {
        1 -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Новое мероприятие") },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(Icons.Default.ArrowBack, "Назад")
                            }
                        }
                    )
                }
            ) { paddingValues ->
                LazyColumn(
                    state = step1State,
                    modifier = Modifier
                        .padding(paddingValues)
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = eventName,
                            onValueChange = { eventName = it },
                            label = { Text("Название мероприятия") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = daysCount.toString(),
                            onValueChange = { daysCount = it.toIntOrNull() ?: 1 },
                            label = { Text("Количество дней") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        Button(
                            onClick = {
                                if (eventName.isNotBlank() && daysCount > 0) {
                                    val initialMap = (1..daysCount).associate { day ->
                                        day to mapOf(
                                            "Завтрак" to null,
                                            "Обед" to null,
                                            "Ужин" to null
                                        )
                                    }
                                    eventMeals = initialMap
                                    eventServings = emptyMap()
                                    currentStep = 2
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = eventName.isNotBlank() && daysCount > 0
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Создать и продолжить")
                        }
                    }

                    if (eventPlans.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Сохраненные мероприятия:",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        items(eventPlans) { plan ->
                            val emoji = eventEmojis.entries.firstOrNull {
                                plan.name.lowercase().contains(it.key)
                            }?.value ?: "🎉"

                            val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                            val createdDate = dateFormat.format(Date(plan.createdAt))

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            eventName = plan.name
                                            val meals = viewModel.getEventMeals(plan.id)
                                            val mealsMap = meals.groupBy { it.dayIndex }
                                                .mapValues { (_, dayMeals) ->
                                                    dayMeals.associate { meal ->
                                                        meal.mealType to null
                                                    }
                                                }
                                            eventMeals = mealsMap

                                            val servMap = mutableMapOf<Pair<Int, String>, Int>()
                                            meals.forEach { m ->
                                                if (m.servings > 0) {
                                                    servMap[m.dayIndex to m.mealType] = m.servings
                                                }
                                            }
                                            eventServings = servMap
                                            currentStep = 3
                                        }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "$emoji ${plan.name}",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.DateRange,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "Создано: $createdDate",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { viewModel.deleteEventPlan(plan.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            "Удалить",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        2 -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(eventName) },
                        navigationIcon = {
                            IconButton(onClick = { currentStep = 1 }) {
                                Icon(Icons.Default.ArrowBack, "Назад")
                            }
                        }
                    )
                }
            ) { paddingValues ->
                LazyColumn(
                    state = step2State,
                    modifier = Modifier
                        .padding(paddingValues)
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    eventMeals.forEach { (dayIndex, meals) ->
                        item {
                            Text(
                                "День $dayIndex",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                        }

                        items(listOf("Завтрак", "Обед", "Ужин")) { mealType ->
                            val recipe = meals[mealType]
                            val mealEmoji = when (mealType) {
                                "Завтрак" -> "☀️"
                                "Обед" -> "🍽️"
                                "Ужин" -> "🌙"
                                else -> "🍴"
                            }
                            val slotServings = eventServings[dayIndex to mealType] ?: 0

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showRecipePicker = Pair(dayIndex, mealType)
                                    },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (recipe != null)
                                        MaterialTheme.colorScheme.surface
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "$mealEmoji $mealType",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                recipe?.recipe?.name
                                                    ?: "Не выбрано — нажмите, чтобы выбрать из книги",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (recipe != null)
                                                    MaterialTheme.colorScheme.primary
                                                else
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                        alpha = 0.7f
                                                    )
                                            )
                                        }
                                        Icon(
                                            if (recipe != null) Icons.Default.CheckCircle else Icons.Default.Add,
                                            contentDescription = null,
                                            tint = if (recipe != null)
                                                MaterialTheme.colorScheme.primary
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (recipe != null) {
                                        Spacer(Modifier.height(6.dp))
                                        HorizontalDivider()
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "Порций:",
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    val base = if (slotServings > 0) slotServings
                                                    else (recipe.recipe.servings.takeIf { it > 0 }
                                                        ?: 4)
                                                    eventServings =
                                                        eventServings.toMutableMap().apply {
                                                            this[dayIndex to mealType] =
                                                                (base - 1).coerceAtLeast(1)
                                                        }
                                                }
                                            ) {
                                                Icon(Icons.Default.Remove, "Минус")
                                            }
                                            Text(
                                                if (slotServings > 0) "$slotServings"
                                                else "по рецепту",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            IconButton(
                                                onClick = {
                                                    val base = if (slotServings > 0) slotServings
                                                    else (recipe.recipe.servings.takeIf { it > 0 }
                                                        ?: 4)
                                                    eventServings =
                                                        eventServings.toMutableMap().apply {
                                                            this[dayIndex to mealType] = base + 1
                                                        }
                                                }
                                            ) {
                                                Icon(Icons.Default.Add, "Плюс")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(Modifier.height(16.dp)) }
                    }

                    item {
                        Button(
                            onClick = { currentStep = 3 },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ArrowForward, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Далее: Итоги")
                        }
                    }
                }
            }

            showRecipePicker?.let { (dayIndex, mealType) ->
                CookbookRecipePickerDialog(
                    context = context,
                    onDismiss = { showRecipePicker = null },
                    onRecipeSelected = { cookbookRecipe ->
                        viewModel.saveCookbookRecipeToDb(context, cookbookRecipe) { recipeId ->
                            if (recipeId > 0) {
                                scope.launch {
                                    val recipeWithIng =
                                        db.recipeDao().getRecipeWithIngredients(recipeId)
                                    eventMeals = eventMeals.toMutableMap().apply {
                                        this[dayIndex] = this[dayIndex]!!.toMutableMap().apply {
                                            this[mealType] = recipeWithIng
                                        }
                                    }
                                }
                            }
                        }
                        showRecipePicker = null
                    }
                )
            }
        }

        3 -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Итоги: $eventName") },
                        navigationIcon = {
                            IconButton(onClick = { currentStep = 2 }) {
                                Icon(Icons.Default.ArrowBack, "Назад")
                            }
                        }
                    )
                }
            ) { paddingValues ->
                LazyColumn(
                    state = step3State,
                    modifier = Modifier
                        .padding(paddingValues)
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ✅ Состав по дням
                    item {
                        Text(
                            "Состав по дням (нажмите на ингредиент для подробностей):",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    eventMeals.forEach { (dayIndex, meals) ->
                        item {
                            Text(
                                "День $dayIndex",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        items(listOf("Завтрак", "Обед", "Ужин")) { mealType ->
                            val rw = meals[mealType]
                            if (rw == null) return@items
                            val ings = ingredientsByRecipe[rw.recipe.id].orEmpty()
                            val slotServings = eventServings[dayIndex to mealType] ?: 0
                            val recipeServ = rw.recipe.servings.coerceAtLeast(1)
                            val targetServ = if (slotServings > 0) slotServings else recipeServ
                            val factor = targetServ.toDouble() / recipeServ.toDouble()

                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(
                                        "$mealType: ${rw.recipe.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "порций: $targetServ" + if (slotServings == 0) " (по рецепту)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    if (ings.isEmpty()) {
                                        Text(
                                            "Нет данных по ингредиентам",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        ings.forEach { triple ->
                                            val (ing, w, u) = triple
                                            val scaledW = w * factor
                                            val grams = weightToGrams(scaledW, u, ing.avgUnitWeight)
                                            val f = grams / 100.0
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        onIngredientClick(
                                                            ing,
                                                            scaledW,
                                                            u
                                                        )
                                                    }
                                                    .padding(vertical = 3.dp),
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
                                                    if (u == "to_taste") "по вкусу"
                                                    else "${
                                                        String.format(
                                                            Locale.US,
                                                            "%.1f",
                                                            scaledW
                                                        )
                                                    } $u",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(Modifier.height(8.dp)) }
                    }

                    item {
                        Button(
                            onClick = {
                                val map = mutableMapOf<Int, Int>()
                                eventMeals.forEach { (dayIndex, meals) ->
                                    meals.forEach { (mealType, recipe) ->
                                        if (recipe != null) {
                                            val id = recipe.recipe.id
                                            val serv = eventServings[dayIndex to mealType] ?: 0
                                            if (!map.containsKey(id) || serv > 0) {
                                                map[id] = serv
                                            }
                                        }
                                    }
                                }
                                viewModel.generateShoppingListForEventRecipes(map)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ShoppingCart, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Сформировать список покупок")
                        }
                    }

                    if (shoppingList.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Список покупок:",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val groupedByCategory = shoppingList.groupBy { it.ingredient.category }
                        val sortedCategories = groupedByCategory.keys.sorted()

                        sortedCategories.forEach { category ->
                            val emoji = categoryEmojis[category] ?: "📦"
                            val translatedCategory = translateIngredientCategory(category)

                            item {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "$emoji $translatedCategory",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            items(groupedByCategory[category] ?: emptyList()) { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .padding(12.dp)
                                            .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                item.ingredient.name,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                "${
                                                    String.format(
                                                        Locale.US,
                                                        "%.0f",
                                                        item.totalWeightGrams
                                                    )
                                                } г",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // ✅ НОВОЕ: — вместо 0.00 ₽
                                        if (item.totalPrice > 0) {
                                            Text(
                                                "${
                                                    String.format(
                                                        Locale.US,
                                                        "%.2f",
                                                        item.totalPrice
                                                    )
                                                } ₽",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Text(
                                                "—",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(16.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                val total = viewModel.getTotalCartPrice()
                                Row(
                                    modifier = Modifier
                                        .padding(16.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Итого:",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    // ✅ НОВОЕ: если ничего не заполнено — «цены не указаны»
                                    if (total > 0) {
                                        Text(
                                            "${String.format(Locale.US, "%.2f", total)} ₽",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    } else {
                                        Text(
                                            "цены не указаны",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                alpha = 0.7f
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val mealsToSave = mutableListOf<EventMeal>()
                                            eventMeals.forEach { (dayIndex, meals) ->
                                                meals.forEach { (mealType, recipe) ->
                                                    if (recipe != null) {
                                                        mealsToSave.add(
                                                            EventMeal(
                                                                planId = 0,
                                                                dayIndex = dayIndex,
                                                                mealType = mealType,
                                                                recipeId = recipe.recipe.id,
                                                                recipeName = recipe.recipe.name,
                                                                servings = eventServings[dayIndex to mealType]
                                                                    ?: 0
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            viewModel.saveEventPlan(eventName, mealsToSave)
                                            onBackClick()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Сохранить")
                                }

                                Button(
                                    onClick = {
                                        val text = buildString {
                                            appendLine("🎉 $eventName")
                                            appendLine()
                                            eventMeals.forEach { (dayIndex, meals) ->
                                                appendLine("День $dayIndex:")
                                                meals.forEach { (mealType, recipe) ->
                                                    val serv =
                                                        eventServings[dayIndex to mealType] ?: 0
                                                    val servStr =
                                                        if (serv > 0) " ($serv порц.)" else ""
                                                    appendLine("  $mealType: ${recipe?.recipe?.name ?: "-"}$servStr")
                                                }
                                                appendLine()
                                            }
                                            if (shoppingList.isNotEmpty()) {
                                                appendLine("🛒 Список покупок:")
                                                shoppingList.forEach { item ->
                                                    val priceStr = if (item.totalPrice > 0)
                                                        " (${
                                                            String.format(
                                                                Locale.US,
                                                                "%.2f",
                                                                item.totalPrice
                                                            )
                                                        } ₽)"
                                                    else ""
                                                    appendLine(
                                                        "  ${item.ingredient.name}: ${
                                                            String.format(
                                                                Locale.US,
                                                                "%.0f",
                                                                item.totalWeightGrams
                                                            )
                                                        } г$priceStr"
                                                    )
                                                }
                                                appendLine()
                                                val total = viewModel.getTotalCartPrice()
                                                if (total > 0) {
                                                    appendLine(
                                                        "Итого: ${
                                                            String.format(
                                                                Locale.US,
                                                                "%.2f",
                                                                total
                                                            )
                                                        } ₽"
                                                    )
                                                } else {
                                                    appendLine("Итого: цены не указаны")
                                                }
                                            }
                                        }
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, text)
                                            type = "text/plain"
                                        }
                                        val shareIntent = Intent.createChooser(sendIntent, null)
                                        context.startActivity(shareIntent)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Поделиться")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}