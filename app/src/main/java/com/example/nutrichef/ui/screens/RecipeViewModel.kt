package com.example.nutrichef.ui.screens

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutrichef.data.CookbookRepository
import com.example.nutrichef.data.DataSeeder
import com.example.nutrichef.data.IngredientLookup
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.CustomReplacement
import com.example.nutrichef.data.local.Ingredient
import com.example.nutrichef.data.local.Recipe
import com.example.nutrichef.data.local.RecipeIngredient
import com.example.nutrichef.utils.AiSuggestion
import com.example.nutrichef.utils.SmartReplacer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.InputStreamReader

private const val TAG_IMPORT = "RecipeImport"

enum class DietType { NONE, VEGETARIAN, VEGAN, KETO }

class RecipeViewModel(private val db: AppDatabase) : ViewModel() {

    // ============================================================
    // STATE FLOWS
    // ============================================================
    private val _recipeName = MutableStateFlow("")
    val recipeName: StateFlow<String> = _recipeName

    private val _selectedIngredients =
        MutableStateFlow(listOf<Triple<Ingredient, Double, String>>())
    val selectedIngredients: StateFlow<List<Triple<Ingredient, Double, String>>> =
        _selectedIngredients

    private val _baseServings = MutableStateFlow(1)
    val baseServings: StateFlow<Int> = _baseServings

    private val _targetServings = MutableStateFlow(1)
    val targetServings: StateFlow<Int> = _targetServings

    private var baseIngredients: List<Triple<Ingredient, Double, String>> = emptyList()

    private val _searchResults = MutableStateFlow(listOf<Ingredient>())
    val searchResults: StateFlow<List<Ingredient>> = _searchResults

    private val _pendingIngredient = MutableStateFlow<Ingredient?>(null)
    val pendingIngredient: StateFlow<Ingredient?> = _pendingIngredient

    private val _currentDiet = MutableStateFlow(DietType.NONE)
    val currentDiet: StateFlow<DietType> = _currentDiet

    private val _aiSuggestions = MutableStateFlow<List<AiSuggestion>>(emptyList())
    val aiSuggestions: StateFlow<List<AiSuggestion>> = _aiSuggestions

    private val _editingRecipeId = MutableStateFlow<Int?>(null)
    val editingRecipeId: StateFlow<Int?> = _editingRecipeId

    private val _context = MutableStateFlow<Context?>(null)

    private val _dietWarnings = MutableStateFlow<Map<Int, String>>(emptyMap())
    val dietWarnings: StateFlow<Map<Int, String>> = _dietWarnings
    private var pendingWarning = ""

    private val _selectedCategories = MutableStateFlow<Set<String>>(emptySet())
    val selectedCategories: StateFlow<Set<String>> = _selectedCategories

    private val _excludedAllergens = MutableStateFlow<Set<String>>(emptySet())
    val excludedAllergens: StateFlow<Set<String>> = _excludedAllergens

    private val _availableCategories = MutableStateFlow<List<String>>(emptyList())
    val availableCategories: StateFlow<List<String>> = _availableCategories

    private val _currentSearchQuery = MutableStateFlow("")

    private val _loadingProgress = MutableStateFlow("")
    val loadingProgress: StateFlow<String> = _loadingProgress

    private val loadedAdditionalCategories = mutableSetOf<String>()

    data class ShoppingListItem(
        val ingredient: Ingredient,
        val totalWeightGrams: Double,
        val totalPrice: Double,
        val isChecked: Boolean = false
    )

    private val _shoppingList = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    val shoppingList: StateFlow<List<ShoppingListItem>> = _shoppingList

    data class ReplacementDisplayItem(
        val original: String,
        val replacement: String,
        val reason: String,
        val category: String,
        val isCustom: Boolean,
        val id: Int? = null
    )

    private val _replacementMap = MutableStateFlow<List<ReplacementDisplayItem>>(emptyList())
    val replacementMap: StateFlow<List<ReplacementDisplayItem>> = _replacementMap

    private val _eventPlans =
        MutableStateFlow<List<com.example.nutrichef.data.local.EventPlan>>(emptyList())
    val eventPlans: StateFlow<List<com.example.nutrichef.data.local.EventPlan>> = _eventPlans

    data class PlannedMeal(
        val date: String,
        val recipeId: Int,
        val recipeName: String,
        val mealType: String,
        val servings: Int = 0
    )

    private val _plannedMeals = MutableStateFlow<List<PlannedMeal>>(emptyList())
    val plannedMeals: StateFlow<List<PlannedMeal>> = _plannedMeals

    // ============================================================
    // НЕРАСПОЗНАННЫЕ ИНГРЕДИЕНТЫ
    // ============================================================
    data class UnmatchedIngredient(
        val placeholderId: Int,
        val recipeId: Int,
        val namePart: String,
        val weight: Double,
        val unit: String,
        val suggestedId: Int? = null,
        val suggestedName: String? = null,
        val suggestedScore: Int = 0
    )

    private val _unmatchedIngredients = MutableStateFlow<List<UnmatchedIngredient>>(emptyList())
    val unmatchedIngredients: StateFlow<List<UnmatchedIngredient>> = _unmatchedIngredients

    // ============================================================
    // БАЗОВЫЕ ОПЕРАЦИИ
    // ============================================================
    fun setContext(context: Context) {
        _context.value = context
        IngredientLookup.load(context)
    }

    fun setDiet(diet: DietType) {
        _currentDiet.value = diet
        recheckWarnings()
    }

    fun toggleCategory(category: String) {
        val current = _selectedCategories.value.toMutableSet()
        if (current.contains(category)) current.remove(category) else current.add(category)
        _selectedCategories.value = current
        val currentQuery = _searchResults.value.firstOrNull()?.name?.substring(0, 2) ?: ""
        if (currentQuery.isNotEmpty()) updateSearchQuery(currentQuery)
    }

    fun clearCategories() {
        _selectedCategories.value = emptySet()
        val currentQuery = _searchResults.value.firstOrNull()?.name?.substring(0, 2) ?: ""
        if (currentQuery.isNotEmpty()) updateSearchQuery(currentQuery)
    }

    fun toggleAllergen(allergen: String) {
        val current = _excludedAllergens.value.toMutableSet()
        if (current.contains(allergen)) current.remove(allergen) else current.add(allergen)
        _excludedAllergens.value = current
        val currentQuery = _searchResults.value.firstOrNull()?.name?.substring(0, 2) ?: ""
        if (currentQuery.isNotEmpty()) updateSearchQuery(currentQuery)
    }

    fun loadAvailableCategories() {
        viewModelScope.launch {
            try {
                val englishCategories = db.ingredientDao().getAllCategories()
                _availableCategories.value = englishCategories
                    .map { DataSeeder.getLocalizedCategory(it) }
                    .distinct()
                    .sorted()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun recheckWarnings() {
        val newWarnings = mutableMapOf<Int, String>()
        _selectedIngredients.value.forEachIndexed { index, (ing, _, _) ->
            val warning = checkDietCompliance(ing)
            if (warning.isNotEmpty()) newWarnings[index] = warning
        }
        _dietWarnings.value = newWarnings
    }

    fun updateRecipeName(name: String) {
        _recipeName.value = name
    }

    // ============================================================
    // ПОРЦИИ
    // ============================================================
    fun setTargetServings(servings: Int) {
        _targetServings.value = servings.coerceIn(1, 200)
        recalcIngredients()
    }

    fun resetServings() {
        _targetServings.value = _baseServings.value
        recalcIngredients()
    }

    private fun recalcIngredients() {
        if (baseIngredients.isEmpty()) {
            _selectedIngredients.value = emptyList()
            return
        }
        val n = _targetServings.value
        _selectedIngredients.value = baseIngredients.map { (ing, perServingW, u) ->
            val displayW = if (u == "to_taste" || perServingW == 0.0) perServingW
            else (perServingW * n).let { kotlin.math.round(it * 10.0) / 10.0 }
            Triple(ing, displayW, u)
        }
        recheckWarnings()
    }

    // ============================================================
    // ПОИСК
    // ============================================================
    private fun detectCategoryByQuery(query: String): String? {
        val lower = query.lowercase()
        return when {
            lower.contains("напиток") || lower.contains("сок") || lower.contains("коктейль") ||
                    lower.contains("смузи") || lower.contains("чай") || lower.contains("кофе") ||
                    lower.contains("drink") || lower.contains("juice") || lower.contains("cocktail") ||
                    lower.contains("wine") || lower.contains("beer") || lower.contains("vodka") ||
                    lower.contains("вода") || lower.contains("лимонад") || lower.contains("кола") -> "drinks"

            lower.contains("ресторан") || lower.contains("блюдо") || lower.contains("суши") ||
                    lower.contains("ролл") || lower.contains("пицца") || lower.contains("стейк") ||
                    lower.contains("паста карбонара") || lower.contains("ризотто") ||
                    lower.contains("restaurant") || lower.contains("dish") ||
                    lower.contains("taco") || lower.contains("burrito") -> "restaurant"

            lower.contains("экзот") || lower.contains("тропическ") || lower.contains("манго") ||
                    lower.contains("папайя") || lower.contains("дракон") || lower.contains("дуриан") ||
                    lower.contains("личи") || lower.contains("рамбутан") ||
                    lower.contains("exotic") || lower.contains("tropical") -> "exotic"

            lower.contains("добавк") || lower.contains("витамин") || lower.contains("бад") ||
                    lower.contains("протеин") || lower.contains("аминокислот") || lower.contains("creatine") ||
                    lower.contains("supplement") || lower.contains("vitamin") -> "supplements"

            else -> null
        }
    }

    fun updateSearchQuery(query: String) {
        _currentSearchQuery.value = query
        if (query.length >= 2) {
            viewModelScope.launch {
                try {
                    val allergens = _excludedAllergens.value
                    val categoriesList =
                        _selectedCategories.value.toList().takeIf { it.isNotEmpty() }

                    var results = db.ingredientDao().searchIngredientsWithFilters(
                        query = "%$query%",
                        categories = categoriesList,
                        excludeGluten = allergens.contains("Глютен"),
                        excludeDairy = allergens.contains("Молочка"),
                        excludeNuts = allergens.contains("Орехи"),
                        excludeEggs = allergens.contains("Яйца"),
                        excludeSoy = allergens.contains("Соя"),
                        excludeFish = allergens.contains("Рыба")
                    )

                    if (results.isEmpty()) {
                        val category = detectCategoryByQuery(query)
                        if (category != null && category !in loadedAdditionalCategories) {
                            loadedAdditionalCategories.add(category)
                            val context = _context.value
                            if (context != null && !DataSeeder.isCategoryLoaded(
                                    context,
                                    category
                                )
                            ) {
                                _loadingProgress.value = "Подгрузка категории..."
                                DataSeeder.onProgress = { text, _ -> _loadingProgress.value = text }
                                DataSeeder.loadAdditionalCategory(context, db, category)
                                delay(500)
                                _loadingProgress.value = ""
                                results = db.ingredientDao().searchIngredientsWithFilters(
                                    query = "%$query%",
                                    categories = categoriesList,
                                    excludeGluten = allergens.contains("Глютен"),
                                    excludeDairy = allergens.contains("Молочка"),
                                    excludeNuts = allergens.contains("Орехи"),
                                    excludeEggs = allergens.contains("Яйца"),
                                    excludeSoy = allergens.contains("Соя"),
                                    excludeFish = allergens.contains("Рыба")
                                )
                            }
                        }
                    }
                    _searchResults.value = results
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } else {
            _searchResults.value = emptyList()
        }
    }

    // ============================================================
    // ДОБАВЛЕНИЕ ИНГРЕДИЕНТА
    // ============================================================
    fun startAddIngredient(ingredient: Ingredient) {
        _pendingIngredient.value = ingredient
        pendingWarning = checkDietCompliance(ingredient)
    }

    private fun checkDietCompliance(ing: Ingredient): String {
        val diet = _currentDiet.value
        val nameLower = ing.name.lowercase()
        val categoryLower = ing.category.lowercase()

        val hasNonVeganENumber = Regex(
            "\\b(E120|E441|E542|E901|E904|E1105)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(nameLower)
        val isExplicitlyNonVegan = !ing.isVegan || hasNonVeganENumber

        return when (diet) {
            DietType.VEGAN -> {
                if (ing.isDairy || ing.isEggs || ing.isFish || categoryLower.contains("meat")) {
                    "⛔ Не для веганов (животный продукт)"
                } else if (isExplicitlyNonVegan) {
                    "⛔ Не для веганов (содержит желатин, кармин, E-добавки и т.д.)"
                } else ""
            }

            DietType.VEGETARIAN -> {
                if (ing.isFish || categoryLower.contains("meat")) {
                    "⛔ Не для вегетарианцев"
                } else if (isExplicitlyNonVegan && !ing.isDairy && !ing.isEggs) {
                    "⚠️ Возможно не вегетарианское (желатин, сычужный фермент и т.д.)"
                } else ""
            }

            DietType.KETO -> {
                if (ing.carbs > 20 &&
                    !categoryLower.contains("meat") &&
                    !categoryLower.contains("fat") &&
                    !categoryLower.contains("oil")
                ) {
                    "⚠️ Много углеводов для Кето"
                } else ""
            }

            else -> ""
        }
    }

    fun confirmAddIngredient(weight: Double, unit: String) {
        val ing = _pendingIngredient.value ?: return

        val n = _targetServings.value.toDouble().coerceAtLeast(1.0)
        val perServingW = if (unit == "to_taste" || weight == 0.0) 0.0 else weight / n

        baseIngredients = baseIngredients + Triple(ing, perServingW, unit)
        recalcIngredients()

        if (pendingWarning.isNotEmpty()) {
            val warnings = _dietWarnings.value.toMutableMap()
            warnings[_selectedIngredients.value.size - 1] = pendingWarning
            _dietWarnings.value = warnings
        }

        _pendingIngredient.value = null
        pendingWarning = ""
    }

    fun cancelAddIngredient() {
        _pendingIngredient.value = null
        pendingWarning = ""
    }

    fun removeIngredient(index: Int) {
        val list = _selectedIngredients.value.toMutableList()
        if (index in list.indices) {
            baseIngredients = baseIngredients.toMutableList().also { it.removeAt(index) }
            list.removeAt(index)
            _selectedIngredients.value = list

            val warnings = _dietWarnings.value.toMutableMap()
            warnings.remove(index)
            val newWarnings = mutableMapOf<Int, String>()
            for ((key, value) in warnings) {
                if (key > index) newWarnings[key - 1] = value else newWarnings[key] = value
            }
            _dietWarnings.value = newWarnings
        }
    }

    fun processVoiceCommand(text: String) {
        val cleanName = text.lowercase()
            .replace(
                Regex("\\d+(?:[.,]\\d+)?\\s*(г|грамм|кг|шт|штуки|ст\\.?\\s*л\\.?|ч\\.?\\s*л\\.?)?"),
                ""
            )
            .replace(Regex("[^а-яa-z\\s]"), "")
            .trim()
        if (cleanName.length >= 2) updateSearchQuery(cleanName)
    }

    // ============================================================
    // МАТЧИНГ
    // ============================================================
    data class MatchResult(
        val id: Int?,
        val confidence: String,
        val suggestedName: String? = null,
        val score: Int = 0
    )

    private suspend fun findMatch(namePart: String): MatchResult {
        if (namePart.isBlank()) return MatchResult(null, "none")

        val ctx = _context.value

        if (ctx != null) {
            IngredientLookup.load(ctx)
            val entry = IngredientLookup.get(namePart)
            if (entry != null) {
                val found = db.ingredientDao().getIngredientsByIds(listOf(entry.id))
                if (found.isNotEmpty()) {
                    val real = found[0]
                    return if (entry.confidence == "high") {
                        Log.d(TAG_IMPORT, "LOOKUP high: '$namePart' → '${real.name}'")
                        MatchResult(entry.id, "high", real.name, 100)
                    } else {
                        Log.w(TAG_IMPORT, "LOOKUP low: '$namePart' → '${real.name}'")
                        MatchResult(
                            null, "low", real.name,
                            if (entry.score > 0) entry.score else 70
                        )
                    }
                } else {
                    Log.e(TAG_IMPORT, "❌ LOOKUP ID MISSING: '$namePart' → id=${entry.id}")
                    return MatchResult(null, "low", namePart, 70)
                }
            }
        }

        if (ctx != null) {
            for (syn in DataSeeder.getSynonyms(ctx, namePart.trim())) {
                val e = IngredientLookup.get(syn)
                if (e != null) {
                    val f = db.ingredientDao().getIngredientsByIds(listOf(e.id))
                    if (f.isNotEmpty()) {
                        return if (e.confidence == "high")
                            MatchResult(e.id, "high", f[0].name, 100)
                        else
                            MatchResult(null, "low", f[0].name, e.score)
                    }
                }
            }
        }

        Log.w(TAG_IMPORT, "Нет в lookup: '$namePart' → в диалог")
        return MatchResult(null, "none")
    }

    private fun parseIngredientLine(line: String): Triple<String, Double, String> {
        val dashIdx = line.lastIndexOf(" — ")
        if (dashIdx < 0) return Triple(line.trim(), 0.0, "to_taste")

        val name = line.substring(0, dashIdx).trim()
        val rest = line.substring(dashIdx + 3).trim()
        val parts = rest.split(" ", limit = 2)
        val weight = parts.getOrNull(0)?.toDoubleOrNull() ?: 0.0
        val unit = parts.getOrNull(1) ?: "g"
        return Triple(name, weight, unit)
    }

    // ============================================================
    // ИМПОРТ ИЗ КУЛИНАРНОЙ КНИГИ
    // ============================================================
    fun loadCookbookRecipe(context: Context, recipeName: String) {
        _context.value = context
        IngredientLookup.load(context)
        viewModelScope.launch {
            try {
                val cookbook = withContext(Dispatchers.IO) {
                    CookbookRepository.findRecipe(context, recipeName)
                } ?: run {
                    Log.w(TAG_IMPORT, "Рецепт '$recipeName' не найден")
                    return@launch
                }

                _recipeName.value = "$recipeName (Импорт)"
                val displayedList = mutableListOf<Triple<Ingredient, Double, String>>()

                var position = 0
                for (line in cookbook.ingredients) {
                    val (namePart, weight, unit) = parseIngredientLine(line)
                    val match = findMatch(namePart)

                    if (match.confidence == "high" && match.id != null) {
                        val dbIngredients = db.ingredientDao()
                            .getIngredientsByIds(listOf(match.id))
                        if (dbIngredients.isNotEmpty()) {
                            val real = dbIngredients[0]
                            Log.d(
                                TAG_IMPORT, "DB CHECK: '${real.name}' id=${real.id} " +
                                        "kcal=${real.calories} prot=${real.protein} " +
                                        "fat=${real.fat} carbs=${real.carbs} " +
                                        "avg=${real.avgUnitWeight}"
                            )
                            displayedList.add(Triple(real, weight, unit))
                        } else {
                            Log.e(TAG_IMPORT, "DB EMPTY: '$namePart' id=${match.id}")
                        }
                    } else {
                        position++
                        val fallbackIng = Ingredient(
                            id = -position,
                            name = "$namePart (не распознано)",
                            calories = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0,
                            pricePerKg = 0.0, category = "Не распознано",
                            isGluten = false, isDairy = false, isNuts = false,
                            isEggs = false, isSoy = false, isFish = false,
                            avgUnitWeight = 0.0, isVegan = true
                        )
                        displayedList.add(Triple(fallbackIng, weight, unit))
                    }
                }

                val baseServ = cookbook.servings.coerceAtLeast(1)
                _baseServings.value = baseServ
                _targetServings.value = baseServ
                baseIngredients = displayedList.map { (ing, w, u) ->
                    val perServing = if (u == "to_taste" || w == 0.0) 0.0 else w / baseServ
                    Triple(ing, perServing, u)
                }
                recalcIngredients()

                Log.i(
                    TAG_IMPORT,
                    "Загружено в конструктор: ${displayedList.size} ингредиентов, порций: $baseServ"
                )
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "loadCookbookRecipe failed", e)
            }
        }
    }

    fun loadRecipeForEditing(recipeId: Int) {
        viewModelScope.launch {
            val recipeData = db.recipeDao().getRecipeWithIngredients(recipeId)
            if (recipeData != null) {
                _recipeName.value = recipeData.recipe.name
                _editingRecipeId.value = recipeId

                val loadedList = mutableListOf<Triple<Ingredient, Double, String>>()
                val neededIds = recipeData.ingredients.map { it.ingredientId }
                val allIngs = if (neededIds.any { it > 0 })
                    db.ingredientDao().getIngredientsByIds(neededIds.filter { it > 0 })
                else emptyList()
                val ingMap = allIngs.associateBy { it.id }

                for (ri in recipeData.ingredients) {
                    val ing = ingMap[ri.ingredientId]
                    if (ing != null) {
                        loadedList.add(Triple(ing, ri.weight, ri.unit))
                    } else {
                        loadedList.add(
                            Triple(
                                Ingredient(
                                    id = ri.ingredientId,
                                    name = if (ri.ingredientId < 0) "(не распознано)" else "Удалённый ингредиент",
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

                val baseServ = recipeData.recipe.servings.coerceAtLeast(1)
                _baseServings.value = baseServ
                _targetServings.value = baseServ
                baseIngredients = loadedList.map { (ing, w, u) ->
                    val perServing = if (u == "to_taste" || w == 0.0) 0.0 else w / baseServ
                    Triple(ing, perServing, u)
                }
                recalcIngredients()
            }
        }
    }

    fun saveCookbookRecipeToDb(
        context: Context,
        recipe: CookbookRecipe,
        onSaved: (Int) -> Unit
    ) {
        _context.value = context
        IngredientLookup.load(context)

        viewModelScope.launch {
            try {
                val recipeId = db.recipeDao().insertRecipe(
                    Recipe(
                        name = recipe.name,
                        imageUrl = recipe.imageUrl,
                        cookingTimeMin = recipe.cookingTimeMin,
                        difficulty = recipe.difficulty,
                        goalTag = recipe.goalTag,
                        servings = recipe.servings,
                        tags = recipe.tags.joinToString(","),
                        description = recipe.description.cleanHtml(),
                        steps = recipe.steps.joinToString("|||"),
                        calories = recipe.calories,
                        protein = recipe.protein,
                        fat = recipe.fat,
                        carbs = recipe.carbs
                    )
                ).toInt()

                var highCount = 0
                val pending = mutableListOf<UnmatchedIngredient>()

                var position = 0
                for (line in recipe.ingredients) {
                    val (namePart, weight, unit) = parseIngredientLine(line)
                    val match = findMatch(namePart)

                    if (match.confidence == "high" && match.id != null) {
                        db.recipeDao().addIngredientToRecipe(
                            RecipeIngredient(recipeId, match.id, weight, unit)
                        )
                        highCount++
                    } else {
                        position++
                        val placeholderId = -position
                        db.recipeDao().addIngredientToRecipe(
                            RecipeIngredient(recipeId, placeholderId, weight, unit)
                        )
                        pending.add(
                            UnmatchedIngredient(
                                placeholderId = placeholderId,
                                recipeId = recipeId,
                                namePart = namePart,
                                weight = weight,
                                unit = unit,
                                suggestedId = if (match.confidence == "low") match.id else null,
                                suggestedName = match.suggestedName,
                                suggestedScore = match.score
                            )
                        )
                    }
                }

                Log.i(
                    TAG_IMPORT,
                    "Рецепт '${recipe.name}': high=$highCount, диалог=${pending.size}"
                )

                if (pending.isNotEmpty()) {
                    _unmatchedIngredients.value = _unmatchedIngredients.value + pending
                }

                onSaved(recipeId)
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "Ошибка импорта '${recipe.name}'", e)
                onSaved(-1)
            }
        }
    }

    // ============================================================
    // РАЗБОР НЕРАСПОЗНАННЫХ
    // ============================================================
    fun resolveUnmatched(placeholder: UnmatchedIngredient, realIngredient: Ingredient) {
        viewModelScope.launch {
            try {
                db.recipeDao().deleteIngredientRow(placeholder.recipeId, placeholder.placeholderId)
                db.recipeDao().addIngredientToRecipe(
                    RecipeIngredient(
                        recipeId = placeholder.recipeId,
                        ingredientId = realIngredient.id,
                        weight = placeholder.weight,
                        unit = placeholder.unit
                    )
                )
                _unmatchedIngredients.value = _unmatchedIngredients.value
                    .filterNot {
                        it.placeholderId == placeholder.placeholderId &&
                                it.recipeId == placeholder.recipeId
                    }
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "resolveUnmatched failed", e)
            }
        }
    }

    fun acceptSuggested(placeholder: UnmatchedIngredient) {
        val sid = placeholder.suggestedId ?: return
        viewModelScope.launch {
            try {
                val found = db.ingredientDao().getIngredientsByIds(listOf(sid))
                if (found.isNotEmpty()) resolveUnmatched(placeholder, found[0])
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "acceptSuggested failed", e)
            }
        }
    }

    fun skipUnmatched(placeholder: UnmatchedIngredient) {
        _unmatchedIngredients.value = _unmatchedIngredients.value
            .filterNot {
                it.placeholderId == placeholder.placeholderId &&
                        it.recipeId == placeholder.recipeId
            }
    }

    fun deleteUnmatched(placeholder: UnmatchedIngredient) {
        viewModelScope.launch {
            try {
                db.recipeDao().deleteIngredientRow(placeholder.recipeId, placeholder.placeholderId)
                _unmatchedIngredients.value = _unmatchedIngredients.value
                    .filterNot {
                        it.placeholderId == placeholder.placeholderId &&
                                it.recipeId == placeholder.recipeId
                    }
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "deleteUnmatched failed", e)
            }
        }
    }

    fun dismissUnmatchedQueue() {
        _unmatchedIngredients.value = emptyList()
    }

    fun loadUnmatchedForRecipe(recipeId: Int) {
        viewModelScope.launch {
            try {
                val recipeWithIngs =
                    db.recipeDao().getRecipeWithIngredients(recipeId) ?: return@launch
                val placeholders = recipeWithIngs.ingredients.filter { it.ingredientId < 0 }
                if (placeholders.isEmpty()) return@launch

                val ctx = _context.value ?: return@launch
                val recipeName = recipeWithIngs.recipe.name.removeSuffix(" (Импорт)")

                val cookbook = withContext(Dispatchers.IO) {
                    CookbookRepository.findRecipe(ctx, recipeName)
                }

                val nameParts =
                    cookbook?.ingredients?.map { parseIngredientLine(it).first } ?: emptyList()

                val pending = placeholders.mapIndexedNotNull { idx, ri ->
                    val namePart = nameParts.getOrNull(idx) ?: return@mapIndexedNotNull null
                    UnmatchedIngredient(
                        placeholderId = ri.ingredientId,
                        recipeId = recipeId,
                        namePart = namePart,
                        weight = ri.weight,
                        unit = ri.unit
                    )
                }
                _unmatchedIngredients.value = _unmatchedIngredients.value + pending
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "loadUnmatchedForRecipe failed", e)
            }
        }
    }

    // ============================================================
    // СМАРТ-ЗАМЕНЫ
    // ============================================================
    fun requestSmartModifications(context: Context) {
        _context.value = context
        viewModelScope.launch {
            val smartSuggestions = SmartReplacer.getLocalSuggestions(
                context, db, _selectedIngredients.value
            )
            _aiSuggestions.value = smartSuggestions.map { s ->
                AiSuggestion(
                    s.originalName,
                    s.replacementName,
                    if (s.isCustom) "${s.reason} (Ваша замена)" else s.reason,
                    s.foundIngredient
                )
            }
        }
    }

    fun clearAiSuggestions() {
        _aiSuggestions.value = emptyList()
    }

    fun saveCustomReplacement(original: String, replacement: String, reason: String) {
        val ctx = _context.value ?: return
        SmartReplacer.saveCustomReplacement(ctx, original, replacement, reason)
        ctx.let { requestSmartModifications(it) }
    }

    fun updateReplacement(
        item: ReplacementDisplayItem,
        newOriginal: String,
        newReplacement: String,
        newReason: String,
        newCategory: String
    ) {
        viewModelScope.launch {
            if (item.isCustom && item.id != null) {
                db.customReplacementDao().update(
                    CustomReplacement(
                        id = item.id,
                        originalName = newOriginal.trim(),
                        replacementName = newReplacement.trim(),
                        reason = newReason.trim(),
                        category = newCategory.trim()
                    )
                )
            } else {
                db.customReplacementDao().insert(
                    CustomReplacement(
                        originalName = newOriginal.trim(),
                        replacementName = newReplacement.trim(),
                        reason = newReason.trim(),
                        category = newCategory.trim()
                    )
                )
            }
            _context.value?.let { loadReplacementMap(it) }
        }
    }

    fun applyAiSuggestion(suggestion: AiSuggestion) {
        if (suggestion.foundIngredient != null) {
            val list = _selectedIngredients.value.toMutableList()
            val index = list.indexOfFirst {
                it.first.name.trim().lowercase()
                    .contains(suggestion.originalName.trim().lowercase()) ||
                        suggestion.originalName.trim().lowercase()
                            .contains(it.first.name.trim().lowercase())
            }
            if (index != -1) {
                list[index] =
                    Triple(suggestion.foundIngredient, list[index].second, list[index].third)
                _selectedIngredients.value = list

                val baseList = baseIngredients.toMutableList()
                if (index in baseList.indices) {
                    baseList[index] = Triple(
                        suggestion.foundIngredient,
                        baseList[index].second,
                        baseList[index].third
                    )
                    baseIngredients = baseList
                }
                recheckWarnings()
            }
        }
    }

    // ============================================================
    // КБЖУ
    // ============================================================
    private fun getWeightInGrams(weight: Double, unit: String, avgUnitWeight: Double): Double =
        when (unit) {
            "kg" -> weight * 1000
            "pcs" -> weight * avgUnitWeight
            "cup" -> weight * 200.0
            "tbsp" -> weight * 15.0
            "tsp" -> weight * 5.0
            "dsp" -> weight * 10.0
            else -> weight
        }

    fun getTotalNutrition(): Map<String, Double> {
        var calories = 0.0;
        var protein = 0.0;
        var fat = 0.0;
        var carbs = 0.0
        for ((ing, weight, unit) in _selectedIngredients.value) {
            if (ing.id < 0) continue
            val w = getWeightInGrams(weight, unit, ing.avgUnitWeight)
            val factor = w / 100.0
            calories += ing.calories * factor
            protein += ing.protein * factor
            fat += ing.fat * factor
            carbs += ing.carbs * factor
        }
        return mapOf("cal" to calories, "prot" to protein, "fat" to fat, "carb" to carbs)
    }

    // ============================================================
    // РУЧНАЯ ЦЕНА
    // ============================================================
    fun setManualPrice(ingredientId: Int, pricePerKg: Double, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                db.ingredientDao().updateManualPrice(ingredientId, pricePerKg.coerceAtLeast(0.0))
            } catch (e: Exception) {
                Log.e(TAG_IMPORT, "setManualPrice failed", e)
            }
            onDone()
        }
    }

    // ============================================================
    // СОХРАНЕНИЕ РЕЦЕПТА
    // ============================================================
    fun saveRecipe() {
        if (_recipeName.value.isEmpty() || _selectedIngredients.value.isEmpty()) return
        viewModelScope.launch {
            try {
                val targetServ = _targetServings.value.coerceAtLeast(1)
                val currentId = _editingRecipeId.value

                if (currentId != null) {
                    db.recipeDao().updateNameAndServings(currentId, _recipeName.value, targetServ)
                    db.recipeDao().deleteIngredientsForRecipe(currentId)
                    for ((ing, weight, unit) in _selectedIngredients.value) {
                        if (ing.id != 0) {
                            db.recipeDao().addIngredientToRecipe(
                                RecipeIngredient(currentId, ing.id, weight, unit)
                            )
                        }
                    }
                } else {
                    val recipeId = db.recipeDao()
                        .insertRecipe(Recipe(name = _recipeName.value, servings = targetServ))
                        .toInt()
                    for ((ing, weight, unit) in _selectedIngredients.value) {
                        if (ing.id != 0) {
                            db.recipeDao().addIngredientToRecipe(
                                RecipeIngredient(recipeId, ing.id, weight, unit)
                            )
                        }
                    }
                }

                baseIngredients = emptyList()
                _baseServings.value = 1
                _targetServings.value = 1
                _selectedIngredients.value = emptyList()
                _recipeName.value = ""
                _editingRecipeId.value = null
                _aiSuggestions.value = emptyList()
                _dietWarnings.value = emptyMap()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // ============================================================
    // СПИСКИ ПОКУПОК
    // ============================================================
    fun generateShoppingList(startDate: String, endDate: String) {
        viewModelScope.launch {
            try {
                val plans = db.mealPlanDao().getPlansForRange(startDate, endDate)
                val ingredientMap = mutableMapOf<Int, Pair<Double, Double>>()

                for (plan in plans) {
                    val recipeWithIngs =
                        db.recipeDao().getRecipeWithIngredients(plan.recipeId) ?: continue
                    val recipeServ = recipeWithIngs.recipe.servings.coerceAtLeast(1)
                    val targetServ = if (plan.servings > 0) plan.servings else recipeServ
                    val factor = targetServ.toDouble() / recipeServ.toDouble()

                    for (ri in recipeWithIngs.ingredients) {
                        if (ri.ingredientId <= 0) continue
                        val w = getWeightInGrams(ri.weight, ri.unit, 0.0) * factor
                        val cur = ingredientMap[ri.ingredientId] ?: Pair(0.0, 0.0)
                        ingredientMap[ri.ingredientId] = Pair(cur.first + w, 0.0)
                    }
                }

                val neededIds = ingredientMap.keys.toList()
                val allIngredients = if (neededIds.isNotEmpty())
                    db.ingredientDao().getIngredientsByIds(neededIds) else emptyList()
                val ingMap = allIngredients.associateBy { it.id }
                _shoppingList.value = ingredientMap.mapNotNull { (ingId, data) ->
                    ingMap[ingId]?.let {
                        ShoppingListItem(it, data.first, (data.first / 1000.0) * it.pricePerKg)
                    }
                }.sortedBy { it.ingredient.category }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun generateShoppingListFromCurrentIngredients() {
        viewModelScope.launch {
            try {
                val ingredientMap = mutableMapOf<Int, Pair<Double, Double>>()
                for ((ing, weight, unit) in _selectedIngredients.value) {
                    if (ing.id <= 0) continue
                    val weightInGrams = getWeightInGrams(weight, unit, ing.avgUnitWeight)
                    val price = (weightInGrams / 1000.0) * ing.pricePerKg
                    val current = ingredientMap[ing.id] ?: Pair(0.0, 0.0)
                    ingredientMap[ing.id] =
                        Pair(current.first + weightInGrams, current.second + price)
                }
                val neededIds = ingredientMap.keys.toList()
                val allIngredients = if (neededIds.isNotEmpty())
                    db.ingredientDao().getIngredientsByIds(neededIds) else emptyList()
                val ingMap = allIngredients.associateBy { it.id }
                _shoppingList.value = ingredientMap.mapNotNull { (ingId, data) ->
                    ingMap[ingId]?.let { ShoppingListItem(it, data.first, data.second) }
                }.sortedBy { it.ingredient.category }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun generateShoppingListForEventRecipes(
        recipeServings: Map<Int, Int>
    ) {
        viewModelScope.launch {
            try {
                val ingredientMap = mutableMapOf<Int, Pair<Double, Double>>()
                for ((recipeId, targetServ) in recipeServings) {
                    val recipeWithIngs =
                        db.recipeDao().getRecipeWithIngredients(recipeId) ?: continue
                    val recipeServ = recipeWithIngs.recipe.servings.coerceAtLeast(1)
                    val target = if (targetServ > 0) targetServ else recipeServ
                    val factor = target.toDouble() / recipeServ.toDouble()

                    for (ri in recipeWithIngs.ingredients) {
                        if (ri.ingredientId <= 0) continue
                        val w = getWeightInGrams(ri.weight, ri.unit, 0.0) * factor
                        val cur = ingredientMap[ri.ingredientId] ?: Pair(0.0, 0.0)
                        ingredientMap[ri.ingredientId] = Pair(cur.first + w, 0.0)
                    }
                }

                val neededIds = ingredientMap.keys.toList()
                val allIngredients = if (neededIds.isNotEmpty())
                    db.ingredientDao().getIngredientsByIds(neededIds) else emptyList()
                val ingMap = allIngredients.associateBy { it.id }
                _shoppingList.value = ingredientMap.mapNotNull { (ingId, data) ->
                    ingMap[ingId]?.let {
                        ShoppingListItem(it, data.first, (data.first / 1000.0) * it.pricePerKg)
                    }
                }.sortedBy { it.ingredient.category }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun toggleShoppingItem(index: Int) {
        val list = _shoppingList.value.toMutableList()
        if (index in list.indices) {
            list[index] = list[index].copy(isChecked = !list[index].isChecked)
            _shoppingList.value = list
        }
    }

    fun getTotalCartPrice(): Double = _shoppingList.value.sumOf { it.totalPrice }

    // ============================================================
    // КАРТА ЗАМЕН
    // ============================================================
    fun loadReplacementMap(context: Context) {
        viewModelScope.launch {
            val customReps = db.customReplacementDao().getAll()
            val customMap = customReps.associateBy {
                it.originalName.trim() to it.replacementName.trim()
            }
            val result = mutableListOf<ReplacementDisplayItem>()
            customReps.forEach {
                result.add(
                    ReplacementDisplayItem(
                        it.originalName.trim(),
                        it.replacementName.trim(),
                        it.reason.trim(),
                        it.category.ifEmpty { "Пользовательские" },
                        true, it.id
                    )
                )
            }
            try {
                val inputStream = context.assets.open("replacements_db.json")
                val reader = InputStreamReader(inputStream, "UTF-8")
                val jsonArray = JSONArray(reader.readText())
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val orig = obj.optString("original", "").trim()
                    val repl = obj.optString("replacement", "").trim()
                    val reason = obj.optString("reason", "").trim()
                    val category = obj.optString("category", "Другое").trim()
                    if (orig.isNotEmpty() && repl.isNotEmpty() &&
                        !customMap.containsKey(orig to repl)
                    ) {
                        result.add(
                            ReplacementDisplayItem(orig, repl, reason, category, false, null)
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            _replacementMap.value = result.sortedWith(
                compareBy({ it.category }, { it.original })
            )
        }
    }

    fun addCustomReplacement(
        original: String,
        replacement: String,
        reason: String,
        category: String = ""
    ) {
        viewModelScope.launch {
            db.customReplacementDao().insert(
                CustomReplacement(
                    originalName = original.trim(),
                    replacementName = replacement.trim(),
                    reason = reason.trim(),
                    category = category.trim()
                )
            )
            _context.value?.let { loadReplacementMap(it) }
        }
    }

    fun deleteCustomReplacement(id: Int) {
        viewModelScope.launch {
            db.customReplacementDao().deleteById(id)
            _context.value?.let { loadReplacementMap(it) }
        }
    }

    // ============================================================
    // МЕРОПРИЯТИЯ
    // ============================================================
    fun loadEventPlans() {
        viewModelScope.launch {
            _eventPlans.value = db.eventPlanDao().getAllPlans()
        }
    }

    fun saveEventPlan(name: String, meals: List<com.example.nutrichef.data.local.EventMeal>) {
        viewModelScope.launch {
            val planId = db.eventPlanDao()
                .insertPlan(com.example.nutrichef.data.local.EventPlan(name = name)).toInt()
            for (meal in meals) db.eventPlanDao().insertMeal(meal.copy(planId = planId))
            loadEventPlans()
        }
    }

    fun deleteEventPlan(id: Int) {
        viewModelScope.launch {
            db.eventPlanDao().deletePlan(id)
            loadEventPlans()
        }
    }

    suspend fun getEventMeals(planId: Int): List<com.example.nutrichef.data.local.EventMeal> =
        db.eventPlanDao().getMealsForPlan(planId)

    // ============================================================
    // ПЛАНЕР
    // ============================================================
    fun loadPlannedMeals(date: String) {
        viewModelScope.launch {
            try {
                val plans = db.mealPlanDao().getPlansForDate(date)
                val meals = plans.map { plan ->
                    val recipe = db.recipeDao().getRecipeWithIngredients(plan.recipeId)?.recipe
                    PlannedMeal(
                        date = plan.date,
                        recipeId = plan.recipeId,
                        recipeName = recipe?.name ?: "Неизвестно",
                        mealType = plan.mealType,
                        servings = plan.servings
                    )
                }
                _plannedMeals.value = meals
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun addMealToPlan(date: String, recipeId: Int, mealType: String, servings: Int = 0) {
        viewModelScope.launch {
            try {
                db.mealPlanDao().addMealPlan(
                    com.example.nutrichef.data.local.MealPlan(date, recipeId, mealType, servings)
                )
                loadPlannedMeals(date)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun updateMealServings(date: String, recipeId: Int, servings: Int) {
        viewModelScope.launch {
            try {
                db.mealPlanDao().updateServings(date, recipeId, servings.coerceAtLeast(0))
                loadPlannedMeals(date)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun removeMealFromPlan(date: String, recipeId: Int) {
        viewModelScope.launch {
            try {
                db.mealPlanDao().removeMealPlan(
                    com.example.nutrichef.data.local.MealPlan(date, recipeId, "")
                )
                loadPlannedMeals(date)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}