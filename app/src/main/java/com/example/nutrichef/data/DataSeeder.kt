package com.example.nutrichef.data

import android.content.Context
import android.content.SharedPreferences
import android.util.JsonReader
import android.util.Log
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.Ingredient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean

object DataSeeder {
    private const val TAG = "DataSeeder"
    private const val PREFS_NAME = "nutrichef_prefs"
    private const val KEY_SYNONYMS_LOADED = "synonyms_loaded"
    private const val KEY_CATEGORIES_LOADED = "categories_loaded"
    private const val KEY_USED_LOADED = "used_loaded_v2"
    private const val KEY_FULL_LOADED = "full_loaded_v2"

    // ✅ Сброс старых цен — один раз
    private const val KEY_PRICES_RESET = "prices_reset_v1"

    // ✅ Версия набора цен. Меняй вручную, когда обновляешь ingredients_*.json
    //    с новыми pricePerKg. Тогда приложение применит их к БД.
    private const val PRICES_VERSION = 3L

    private val fullLoadStarted = AtomicBoolean(false)

    private var categoryTranslations: Map<String, String> = emptyMap()
    var onProgress: ((String, Int) -> Unit)? = null

    private val FULL_FILES = listOf(
        "ingredients_main.json" to "Основная база",
        "ingredients_drinks.json" to "Напитки",
        "ingredients_exotic.json" to "Экзотические продукты",
        "ingredients_restaurant.json" to "Ресторанные блюда",
        "ingredients_supplements.json" to "Добавки и БАДы",
    )

    private const val MIN_USED_COUNT = 500

    fun seedFromAssets(context: Context, db: AppDatabase) {
        CoroutineScope(Dispatchers.IO).launch {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            // ===== СБРОС СТАРЫХ ЦЕН (один раз) =====
            if (!prefs.getBoolean(KEY_PRICES_RESET, false)) {
                Log.i(TAG, "🧹 Обнуляем автоматические цены (первый запуск новой схемы)")
                try {
                    db.ingredientDao().resetAutoPrices()
                } catch (e: Exception) {
                    Log.e(TAG, "resetAutoPrices failed", e)
                }
                prefs.edit().putBoolean(KEY_PRICES_RESET, true).apply()
            }

            // ===== ФАЗА 1: быстрый стартовый набор =====
            val count = try {
                db.ingredientDao().countIngredients()
            } catch (e: Exception) {
                Log.e(TAG, "countIngredients failed", e)
                0
            }
            Log.i(TAG, "В БД сейчас: $count ингредиентов")

            val needSeed = count < MIN_USED_COUNT ||
                    !prefs.getBoolean(KEY_USED_LOADED, false)

            if (needSeed) {
                Log.i(TAG, "⚡ ФАЗА 1: загрузка ingredients_used.json...")
                loadIngredientsFile(
                    context, db, "ingredients_used.json",
                    "Стартовый набор"
                ) { progress ->
                    onProgress?.invoke("Загрузка: $progress%", progress)
                }
                prefs.edit().putBoolean(KEY_USED_LOADED, true).apply()
                Log.i(TAG, "✅ ФАЗА 1 завершена")
            }

            // ===== ФАЗА 2: фоновая загрузка всей базы =====
            if (prefs.getBoolean(KEY_FULL_LOADED, false)) {
                Log.i(TAG, "✅ Полная база уже загружена ранее")
            } else if (fullLoadStarted.compareAndSet(false, true)) {
                Log.i(TAG, "📦 ФАЗА 2: фоновая загрузка 555k ингредиентов...")
                loadFullBase(context, db)
                prefs.edit().putBoolean(KEY_FULL_LOADED, true).apply()
                Log.i(TAG, "✅ ФАЗА 2 завершена — вся база в БД")
            }

            // ===== ПРИМЕНЕНИЕ ЦЕН ИЗ JSON (если версия изменилась) =====
            val appliedVersion = prefs.getLong("prices_applied_version", 0L)
            if (appliedVersion < PRICES_VERSION) {
                Log.i(TAG, "💰 Применяем цены из JSON (версия $PRICES_VERSION)")
                applyPricesFromJson(context, db)
                prefs.edit().putLong("prices_applied_version", PRICES_VERSION).apply()
                Log.i(TAG, "✅ Цены применены")
            } else {
                Log.i(TAG, "✅ Цены уже применены (версия $appliedVersion)")
            }

            loadCategoriesAndSynonyms(context, prefs)
        }
    }

    /**
     * Читает ingredients_used.json и все остальные, и для каждого ингредиента
     * обновляет цену в БД, если в JSON есть ненулевая цена.
     * НЕ трогает ингредиенты с priceSource='manual'.
     */
    private suspend fun applyPricesFromJson(context: Context, db: AppDatabase) {
        val files = listOf("ingredients_used.json") + FULL_FILES.map { it.first }
        var updated = 0

        for (fileName in files) {
            try {
                context.assets.open(fileName).use { inputStream ->
                    val reader = JsonReader(InputStreamReader(inputStream, "UTF-8"))
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginObject()
                        var id = 0
                        var price = 0.0
                        var source = "auto"
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = reader.nextInt()
                                "pricePerKg" -> price = reader.nextDouble()
                                "priceSource" -> source = reader.nextString()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        if (id > 0 && price > 0) {
                            db.ingredientDao().updateAutoPrice(id, price, source)
                            updated++
                        }
                    }
                    reader.endArray()
                }
                Log.d(TAG, "   $fileName: обработан")
            } catch (e: Exception) {
                Log.e(TAG, "applyPricesFromJson $fileName failed", e)
            }
        }
        Log.i(TAG, "   Обновлено цен: $updated")
    }

    private suspend fun loadFullBase(context: Context, db: AppDatabase) {
        for ((fileName, displayName) in FULL_FILES) {
            try {
                val before = db.ingredientDao().countIngredients()
                loadIngredientsFile(context, db, fileName, displayName) { }
                val after = db.ingredientDao().countIngredients()
                Log.i(TAG, "   $displayName: +${after - before} (итого $after)")
            } catch (e: Exception) {
                Log.e(TAG, "Ошибка фоновой загрузки $fileName", e)
            }
        }
    }

    private suspend fun loadIngredientsFile(
        context: Context,
        db: AppDatabase,
        fileName: String,
        displayName: String,
        onFileProgress: (Int) -> Unit
    ) {
        try {
            context.assets.open(fileName).use { inputStream ->
                val reader = JsonReader(InputStreamReader(inputStream, "UTF-8"))
                reader.beginArray()
                val batch = mutableListOf<Ingredient>()
                val batchSize = 2000
                var count = 0

                while (reader.hasNext()) {
                    reader.beginObject()
                    var id = 0
                    var name = ""
                    var calories = 0.0
                    var protein = 0.0
                    var fat = 0.0
                    var carbs = 0.0
                    var pricePerKg = 0.0
                    var category = ""
                    var isGluten = false
                    var isDairy = false
                    var isNuts = false
                    var isEggs = false
                    var isSoy = false
                    var isFish = false
                    var avgUnitWeight = 0.0
                    var isVegan = true
                    var priceSource = "unknown"

                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "id" -> id = reader.nextInt()
                            "name" -> name = reader.nextString()
                            "calories" -> calories = reader.nextDouble()
                            "protein" -> protein = reader.nextDouble()
                            "fat" -> fat = reader.nextDouble()
                            "carbs" -> carbs = reader.nextDouble()
                            "pricePerKg" -> pricePerKg = reader.nextDouble()
                            "category" -> category = reader.nextString()
                            "isGluten" -> isGluten = reader.nextBoolean()
                            "isDairy" -> isDairy = reader.nextBoolean()
                            "isNuts" -> isNuts = reader.nextBoolean()
                            "isEggs" -> isEggs = reader.nextBoolean()
                            "isSoy" -> isSoy = reader.nextBoolean()
                            "isFish" -> isFish = reader.nextBoolean()
                            "avgUnitWeight" -> avgUnitWeight = reader.nextDouble()
                            "isVegan" -> isVegan = reader.nextBoolean()
                            "priceSource" -> priceSource = reader.nextString()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

                    batch.add(
                        Ingredient(
                            id, name, calories, protein, fat, carbs, pricePerKg, category,
                            isGluten, isDairy, isNuts, isEggs, isSoy, isFish,
                            avgUnitWeight, isVegan, priceSource
                        )
                    )
                    count++

                    if (batch.size >= batchSize) {
                        db.ingredientDao().insertAll(batch)
                        batch.clear()
                        if (count % 10000 == 0) {
                            Log.d(TAG, "   $displayName: $count...")
                        }
                    }
                }
                reader.endArray()
                if (batch.isNotEmpty()) {
                    db.ingredientDao().insertAll(batch)
                }
                onFileProgress(100)
                Log.i(TAG, "✅ $displayName: $count записей")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка загрузки $fileName", e)
            onFileProgress(0)
        }
    }

    private fun loadCategoriesAndSynonyms(context: Context, prefs: SharedPreferences) {
        prefs.edit().putBoolean(KEY_CATEGORIES_LOADED, false).apply()
        prefs.edit().putBoolean(KEY_SYNONYMS_LOADED, false).apply()

        try {
            val catStream = context.assets.open("category_translations.json")
            val catJson = JSONObject(InputStreamReader(catStream, "UTF-8").readText())
            val translations = mutableMapOf<String, String>()
            val keys = catJson.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                translations[rawKey.trim()] = catJson.optString(rawKey, "").trim()
            }
            categoryTranslations = translations
            Log.i(TAG, "✅ Словарь категорий: ${translations.size}")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка категорий", e)
        }

        try {
            val synStream = context.assets.open("synonyms.json")
            val synJson = JSONObject(InputStreamReader(synStream, "UTF-8").readText())
            val editor = prefs.edit()
            val keys = synJson.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val cleanKey = rawKey.trim()
                val arr = synJson.getJSONArray(rawKey)
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) list.add(s)
                }
                editor.putString("syn_$cleanKey", list.joinToString(","))
            }
            editor.putBoolean(KEY_SYNONYMS_LOADED, true)
            editor.apply()
            Log.i(TAG, "✅ Синонимы загружены")
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка синонимов", e)
        }
    }

    fun getSynonyms(context: Context, query: String): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleanQuery = query.trim()
        val synonymsStr = prefs.getString("syn_$cleanQuery", null) ?: return emptyList()
        return synonymsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun getLocalizedCategory(englishCategory: String): String {
        return categoryTranslations[englishCategory.trim()] ?: englishCategory.trim()
    }

    fun isCategoryLoaded(context: Context, category: String): Boolean = true
    fun loadAdditionalCategory(context: Context, db: AppDatabase, category: String) {
        // Заглушка: всё грузится в фазе 2 автоматически
    }
}