package com.example.nutrichef.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.nutrichef.data.CookbookRepository

// =============================================================================
//  МОДЕЛЬ ДАННЫХ
// =============================================================================
data class CookbookRecipe(
    val name: String,
    val imageUrl: String,
    val cookingTimeMin: Int,
    val difficulty: String,
    val goalTag: String,
    val description: String,
    val servings: Int = 1,
    val calories: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val carbs: Double = 0.0,
    val tags: List<String> = emptyList(),
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
)

// =============================================================================
//  СЛОВАРИ ТЕГОВ (без изменений)
// =============================================================================
val tagTranslations = mapOf(
    "breakfast" to "🍳 Завтрак",
    "brunch" to "🥞 Бранч",
    "dinner" to "🍽 Ужин",
    "lunch" to "🥗 Обед",
    "snack" to "🍪 Перекус",
    "dessert" to "🍰 Десерт",
    "cake" to "🎂 Торт",
    "cheesecake" to "🍰 Чизкейк",
    "pie" to "🥧 Пирог",
    "tart" to "🥮 Тарт",
    "muffin" to "🧁 Маффин",
    "pancake" to "🥞 Блинчики",
    "waffle" to "🧇 Вафли",
    "bread" to "🍞 Хлеб",
    "roll" to "🥐 Булочка",
    "pizza" to "🍕 Пицца",
    "taco" to "🌮 Тако",
    "burrito" to "🌯 Буррито",
    "enchilada" to "🌯 Энчилада",
    "sandwich" to "🥪 Сэндвич",
    "salad" to "🥗 Салат",
    "soup" to "🍲 Суп",
    "stew" to "🍲 Рагу",
    "casserole" to "🥘 Запеканка",
    "sauce" to "🥫 Соус",
    "dressing" to "🥗 Заправка",
    "drink" to "🥤 Напиток",
    "cocktail" to "🍸 Коктейль",
    "punch" to "🍹 Пунш",
    "smoothie" to "🥤 Смузи",
    "juice" to "🧃 Сок",
    "hot-drink" to "☕ Горячий напиток",
    "pasta" to "🍝 Паста",
    "rice" to "🍚 Рис",
    "grains" to "🌾 Злаки",
    "legumes" to "🫘 Бобовые",
    "side" to "🥗 Гарнир",
    "meat" to "🥩 Мясо",
    "poultry" to "🍗 Птица",
    "fish" to "🐟 Рыба",
    "seafood" to "🦐 Морепродукты",
    "shellfish" to "🦞 Моллюски",
    "dairy" to "🥛 Молочные",
    "eggs" to "🥚 Яйца",
    "vegetable" to "🥬 Овощи",
    "leafy-greens" to "🥬 Зелень",
    "root-vegetables" to "🥕 Корнеплоды",
    "mushrooms" to "🍄 Грибы",
    "fruit" to "🍎 Фрукты",
    "berries" to "🫐 Ягоды",
    "citrus" to "🍊 Цитрусовые",
    "tropical-fruits" to "🥥 Тропические фрукты",
    "dried-fruit" to "🍇 Сухофрукты",
    "nuts" to "🥜 Орехи",
    "seeds" to "🌰 Семена",
    "chili" to "🌶️ Острый перец",
    "baking" to "🔥 Запекание",
    "boiling" to "💧 Варка",
    "frying" to "🍳 Жарка",
    "deep-fry" to "🍟 Фритюр",
    "pan-fry" to "🍳 На сковороде",
    "grilling" to "🔥 Гриль",
    "stewing" to "🍲 Тушение",
    "steaming" to "💨 На пару",
    "poaching" to "🥚 Пашот",
    "no-cook" to "❄️ Без готовки",
    "stir-fry" to "🥘 Стир-фрай",
    "wok" to "🥘 Вок",
    "roast" to "🔥 Жаркое",
    "braise" to "🍲 Брезирование",
    "freeze" to "❄️ Заморозка",
    "chill" to "🧊 Охлаждение",
    "marinate" to "🧂 Маринование",
    "prep-required" to "⏳ Требует подготовки",
    "advance-prep" to "⏰ Заранее",
    "make-ahead" to "📦 Наперёд",
    "one-pot" to "🍲 В одной кастрюле",
    "quick" to "⚡ Быстрое",
    "weeknight" to "🌙 На вечер",
    "kid-friendly" to "👶 Для детей",
    "vegetarian" to "🌱 Вегетарианское",
    "vegan" to "🌿 Веганское",
    "pescatarian" to "🐟 Пескетарианское",
    "gluten-free" to "🚫🌾 Без глютена",
    "dairy-free" to "🚫🥛 Без молока",
    "soy-free" to "🚫🫘 Без сои",
    "nut-free" to "🚫🥜 Без орехов",
    "kosher" to "✡️ Кошерное",
    "low-fat" to "📉 Низкожирное",
    "low-calorie" to "📉 Низкокалорийное",
    "low-carb" to "📉 Низкоуглеводное",
    "low-sodium" to "📉 Низкосолевое",
    "sugar-free" to "🍬 Без сахара",
    "high-fiber" to "🌾 Высокое содержание клетчатки",
    "paleo" to "🦴 Палео",
    "healthy" to "💚 Полезное",
    "thanksgiving" to "🦃 День благодарения",
    "christmas" to "🎄 Рождество",
    "new-year" to "🎊 Новый год",
    "easter" to "🐣 Пасха",
    "mothers-day" to "💐 День матери",
    "fathers-day" to "👔 День отца",
    "birthday" to "🎂 День рождения",
    "party" to "🎉 Вечеринка",
    "cocktail-party" to "🍸 Коктейльная вечеринка",
    "super-bowl" to "🏈 Супербоул",
    "july-4th" to "🎆 4 июля",
    "halloween" to "🎃 Хэллоуин",
    "valentines" to "💝 День святого Валентина",
    "anniversary" to "💍 Годовщина",
    "wedding" to "💒 Свадьба",
    "engagement" to "💍 Помолвка",
    "st-patricks-day" to "☘️ День святого Патрика",
    "mardi-gras" to "🎭 Марди Гра",
    "cinco-de-mayo" to "🇲🇽 Синко де Майо",
    "lunar-new-year" to "🧧 Лунный Новый год",
    "ramadan" to "🌙 Рамадан",
    "rosh-hashanah" to "🍎 Рош ха-Шана",
    "sukkot" to "🛖 Суккот",
    "hanukkah" to "🕎 Ханука",
    "shavuot" to "📜 Шавуот",
    "kosher-passover" to "🍷 Кошерная Пасха",
    "passover" to "🍷 Пасха",
    "picnic" to "🧺 Пикник",
    "potluck" to "🍽️ Потлак",
    "buffet" to "🍽️ Буфет",
    "game-day" to "🏈 Игровой день",
    "tailgating" to "🚗 Тейлгейтинг",
    "back-to-school" to "🎒 Возвращение в школу",
    "poker-night" to "🃏 Покерная ночь",
    "family-gathering" to "👨‍👩‍👧‍👦 Семейный сбор",
    "holiday" to "🎄 Праздник",
    "spring" to "🌸 Весна",
    "summer" to "☀️ Лето",
    "autumn" to "🍂 Осень",
    "winter" to "❄️ Зима",
)

val tagGroups = mapOf(
    "🍽 Тип блюда" to listOf(
        "breakfast",
        "brunch",
        "dinner",
        "lunch",
        "snack",
        "dessert",
        "cake",
        "cheesecake",
        "pie",
        "tart",
        "muffin",
        "pancake",
        "waffle",
        "bread",
        "roll",
        "pizza",
        "taco",
        "burrito",
        "enchilada",
        "sandwich",
        "salad",
        "soup",
        "stew",
        "casserole",
        "sauce",
        "dressing",
        "drink",
        "cocktail",
        "punch",
        "smoothie",
        "juice",
        "hot-drink",
        "pasta",
        "rice",
        "grains",
        "legumes",
        "side"
    ),
    "🥩 Ингредиенты" to listOf(
        "meat",
        "poultry",
        "fish",
        "seafood",
        "shellfish",
        "dairy",
        "eggs",
        "vegetable",
        "leafy-greens",
        "root-vegetables",
        "mushrooms",
        "fruit",
        "berries",
        "citrus",
        "tropical-fruits",
        "dried-fruit",
        "nuts",
        "seeds",
        "chili"
    ),
    "🍳 Приготовление" to listOf(
        "baking",
        "boiling",
        "frying",
        "deep-fry",
        "pan-fry",
        "grilling",
        "stewing",
        "steaming",
        "poaching",
        "no-cook",
        "stir-fry",
        "wok",
        "roast",
        "braise",
        "freeze",
        "chill",
        "marinate",
        "prep-required",
        "advance-prep",
        "make-ahead",
        "one-pot",
        "quick",
        "weeknight",
        "kid-friendly"
    ),
    "🌿 Диета" to listOf(
        "vegetarian",
        "vegan",
        "pescatarian",
        "gluten-free",
        "dairy-free",
        "soy-free",
        "nut-free",
        "kosher",
        "low-fat",
        "low-calorie",
        "low-carb",
        "low-sodium",
        "sugar-free",
        "high-fiber",
        "paleo",
        "healthy"
    ),
    "🎉 Праздники" to listOf(
        "thanksgiving",
        "christmas",
        "new-year",
        "easter",
        "mothers-day",
        "fathers-day",
        "birthday",
        "party",
        "cocktail-party",
        "super-bowl",
        "july-4th",
        "halloween",
        "valentines",
        "anniversary",
        "wedding",
        "engagement",
        "st-patricks-day",
        "mardi-gras",
        "cinco-de-mayo",
        "lunar-new-year",
        "ramadan",
        "rosh-hashanah",
        "sukkot",
        "hanukkah",
        "shavuot",
        "kosher-passover",
        "passover",
        "picnic",
        "potluck",
        "buffet",
        "game-day",
        "tailgating",
        "back-to-school",
        "poker-night",
        "family-gathering",
        "holiday"
    ),
    "🌸 Сезон" to listOf("spring", "summer", "autumn", "winter"),
)

fun String.cleanHtml(): String = this
    .replace(Regex("<br\\s*/?>"), "\n")
    .replace(Regex("<p\\s*/?>"), "\n")
    .replace(Regex("</p>"), " ")
    .replace(Regex("<[^>]*>"), " ")
    .replace(Regex("&nbsp;"), "  ")
    .replace(Regex("&amp;"), " & ")
    .replace(Regex("&lt;"), " < ")
    .replace(Regex("&gt;"), " > ")
    .replace(Regex("&quot;"), "\"")
    .replace(Regex("\\s+"), "  ")
    .trim()

fun translateTag(tag: String): String = tagTranslations[tag] ?: tag

fun resolveImageModel(imageUrl: String): String = when {
    imageUrl.isBlank() -> ""
    imageUrl.startsWith("http") -> imageUrl
    imageUrl.startsWith("file://") -> imageUrl
    else -> "file:///android_asset/$imageUrl"
}

// =============================================================================
//  ГЛАВНЫЙ ЭКРАН
// =============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookbookScreen(
    context: Context,
    onRecipeSelected: (String) -> Unit,
    onAddToPlanner: (String) -> Unit,
    onBackClick: () -> Unit,
) {
    // ✅ listState вынесен наружу — сохраняет позицию скролла между переходами
    val listState = rememberLazyListState()

    var recipes by remember { mutableStateOf<List<CookbookRecipe>>(emptyList()) }
    var loadedChunks by remember { mutableStateOf(0) }
    var totalChunks by remember { mutableStateOf(0) }
    var totalRecipes by remember { mutableStateOf(0) }
    var isLoadingMore by remember { mutableStateOf(false) }

    var selectedRecipe by remember { mutableStateOf<CookbookRecipe?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedDifficulty by remember { mutableStateOf<String?>(null) }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedMenus by remember { mutableStateOf<Set<String>>(emptySet()) }

    // ===== Начальная загрузка =====
    LaunchedEffect(Unit) {
        val idx = CookbookRepository.loadIndex(context)
        totalChunks = idx.chunksCount
        totalRecipes = idx.total
        if (recipes.isEmpty()) {
            recipes = CookbookRepository.loadChunk(context, 0)
            loadedChunks = 1
        }
    }

    // ===== Автоподгрузка при скролле к концу =====
    val shouldLoadMore by remember {
        derivedStateOf {
            if (loadedChunks >= totalChunks) return@derivedStateOf false
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = layoutInfo.totalItemsCount
            totalItems > 0 && lastVisible >= totalItems - 5
        }
    }

    LaunchedEffect(shouldLoadMore, loadedChunks, totalChunks) {
        if (shouldLoadMore && !isLoadingMore && loadedChunks < totalChunks) {
            isLoadingMore = true
            val next = CookbookRepository.loadChunk(context, loadedChunks)
            recipes = recipes + next
            loadedChunks += 1
            isLoadingMore = false
        }
    }

    // ===== Фильтрация =====
val filteredRecipes by remember(recipes, searchQuery, selectedDifficulty, selectedTags) {
    derivedStateOf {
        recipes.filter { recipe ->
            val matchesSearch = searchQuery.isBlank() ||
                    recipe.name.contains(searchQuery, ignoreCase = true)
            val matchesDifficulty = selectedDifficulty == null ||
                    recipe.difficulty == selectedDifficulty
            val matchesTags = selectedTags.isEmpty() ||
                    selectedTags.all { it in recipe.tags }
            
            // ✅ ДОБАВЛЯЕМ ПРОВЕРКУ СЮДА (в итоговое условие)
            matchesSearch && matchesDifficulty && matchesTags && "meat" !in recipe.tags
            }
        }
    }

    // ===== Переход на деталь =====
    if (selectedRecipe != null) {
        CookbookDetailScreen(
            recipe = selectedRecipe!!,
            onBackClick = { selectedRecipe = null },
            onGoToBuilder = {
                onRecipeSelected(selectedRecipe!!.name)
                selectedRecipe = null
            },
            onGoToPlanner = {
                onAddToPlanner(selectedRecipe!!.name)
                selectedRecipe = null
            },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Кулинарная книга") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ----- Поиск -----
            item {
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
                    },
                )
            }

            // ----- Сложность -----
            item {
                Text("Сложность:", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDifficulty == null,
                            onClick = { selectedDifficulty = null },
                            label = { Text("Все", style = MaterialTheme.typography.labelSmall) },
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
                            },
                        )
                    }
                }
            }

            // ----- Теги -----
            item {
                Text(
                    "Теги (можно выбрать несколько):",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            tagGroups.forEach { (groupName, tags) ->
                item {
                    val isExpanded = expandedMenus.contains(groupName)
                    val selectedInGroup = selectedTags.filter { tags.contains(it) }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        groupName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (selectedInGroup.isNotEmpty()) {
                                        Text(
                                            "Выбрано: ${selectedInGroup.size}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    expandedMenus = if (isExpanded) {
                                        expandedMenus - groupName
                                    } else {
                                        expandedMenus + groupName
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isExpanded)
                                            Icons.Default.ExpandLess
                                        else
                                            Icons.Default.ExpandMore,
                                        contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                                    )
                                }
                            }
                            if (isExpanded) {
                                Spacer(Modifier.height(8.dp))
                                tags.forEach { tag ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedTags = if (selectedTags.contains(tag)) {
                                                    selectedTags - tag
                                                } else {
                                                    selectedTags + tag
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = selectedTags.contains(tag),
                                            onCheckedChange = {
                                                selectedTags = if (it) {
                                                    selectedTags + tag
                                                } else {
                                                    selectedTags - tag
                                                }
                                            },
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(translateTag(tag))
                                    }
                                }
                                if (selectedInGroup.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(
                                        onClick = {
                                            selectedTags = selectedTags
                                                .filterNot { tags.contains(it) }
                                                .toSet()
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "Сбросить в этой категории",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ----- Счётчик -----
            item {
                Text(
                    "Загружено: $loadedChunks/$totalChunks чанков · " +
                            "найдено: ${filteredRecipes.size} из ${recipes.size} " +
                            "(всего ${totalRecipes})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ----- Список -----
            if (filteredRecipes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (recipes.isEmpty()) "Загрузка..."
                            else "Рецепты не найдены"
                        )
                    }
                }
            } else {
                items(filteredRecipes, key = { it.name }) { recipe ->
                    CookbookRecipeCard(
                        recipe = recipe,
                        onClick = { selectedRecipe = recipe },
                    )
                }
            }

            // ----- Индикатор подгрузки -----
            if (isLoadingMore) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

// =============================================================================
//  КАРТОЧКА РЕЦЕПТА
// =============================================================================
@Composable
fun CookbookRecipeCard(recipe: CookbookRecipe, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            if (recipe.imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = resolveImageModel(recipe.imageUrl),
                    contentDescription = recipe.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    recipe.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "⏱ ${recipe.cookingTimeMin} мин",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "📊 ${recipe.difficulty}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (recipe.servings > 1) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "🍽 ${recipe.servings} порц.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (recipe.tags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        recipe.tags.take(3).joinToString(", ") { translateTag(it) } +
                                if (recipe.tags.size > 3) " +${recipe.tags.size - 3}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// =============================================================================
//  ДЕТАЛЬНЫЙ ЭКРАН
// =============================================================================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CookbookDetailScreen(
    recipe: CookbookRecipe,
    onBackClick: () -> Unit,
    onGoToBuilder: () -> Unit,
    onGoToPlanner: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад к списку")
                    }
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp),
        ) {
            LazyColumn(modifier = Modifier.weight(1f)) {
                if (recipe.imageUrl.isNotEmpty()) {
                    item {
                        AsyncImage(
                            model = resolveImageModel(recipe.imageUrl),
                            contentDescription = recipe.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .padding(bottom = 16.dp),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        InfoBadge("⏱", "${recipe.cookingTimeMin} мин")
                        InfoBadge("🍽", "${recipe.servings} порц.")
                        if (recipe.difficulty.isNotBlank())
                            InfoBadge("📊", recipe.difficulty)
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(16.dp))
                }

                if (recipe.description.isNotEmpty()) {
                    item {
                        Text(recipe.description, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(24.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(16.dp))
                    }
                }

                if (recipe.calories > 0) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "КБЖУ на всё блюдо:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    Text("${recipe.calories.toInt()} ккал")
                                    Text("Б: ${String.format("%.1f", recipe.protein)} г")
                                    Text("Ж: ${String.format("%.1f", recipe.fat)} г")
                                    Text("У: ${String.format("%.1f", recipe.carbs)} г")
                                }

                                if (recipe.servings > 1) {
                                    Spacer(Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "На 1 порцию (${recipe.servings} шт):",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        Text("${(recipe.calories / recipe.servings).toInt()} ккал")
                                        Text(
                                            "Б: ${
                                                String.format(
                                                    "%.1f",
                                                    recipe.protein / recipe.servings
                                                )
                                            } г"
                                        )
                                        Text(
                                            "Ж: ${
                                                String.format(
                                                    "%.1f",
                                                    recipe.fat / recipe.servings
                                                )
                                            } г"
                                        )
                                        Text(
                                            "У: ${
                                                String.format(
                                                    "%.1f",
                                                    recipe.carbs / recipe.servings
                                                )
                                            } г"
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }

                if (recipe.tags.isNotEmpty()) {
                    item {
                        Text(
                            "Теги:",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            recipe.tags.take(10).forEach { tag ->
                                SuggestionChip(
                                    onClick = { },
                                    label = {
                                        Text(
                                            translateTag(tag),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(16.dp))
                    }
                }

                if (recipe.ingredients.isNotEmpty()) {
                    item {
                        Text(
                            "🛒 Ингредиенты:",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    itemsIndexed(recipe.ingredients) { index, ing ->
                        Text(
                            "${index + 1}. $ing",
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }

                if (recipe.steps.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "👨‍🍳 Как готовить:",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    itemsIndexed(recipe.steps) { index, step ->
                        Text(
                            "${index + 1}. $step",
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onGoToBuilder,
                    modifier = Modifier.weight(1f),
                ) { Text("В конструктор") }
                OutlinedButton(
                    onClick = onGoToPlanner,
                    modifier = Modifier.weight(1f),
                ) { Text("В план питания") }
            }
        }
    }
}

@Composable
private fun InfoBadge(icon: String, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(2.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}