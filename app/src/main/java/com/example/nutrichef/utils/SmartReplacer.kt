package com.example.nutrichef.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.Ingredient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SmartSuggestion(
    val originalName: String,
    val replacementName: String,
    val reason: String,
    val foundIngredient: Ingredient?,
    val isCustom: Boolean = false
)

object SmartReplacer {
    private const val PREFS_NAME = "custom_replacements"
    private const val KEY_REPLACEMENTS = "replacements_list"

    private fun getCustomReplacements(prefs: SharedPreferences): Map<String, Pair<String, String>> {
        val json = prefs.getString(KEY_REPLACEMENTS, "{}") ?: "{}"
        val map = mutableMapOf<String, Pair<String, String>>()
        try {
            val obj = JSONObject(json)
            val allKeys = obj.keys()
            while (allKeys.hasNext()) {
                val rawKey = allKeys.next()
                val cleanKey = rawKey.trim()
                val pairObj = obj.getJSONObject(rawKey)
                val replacement = pairObj.optString("replacement", "").trim()
                val reason = pairObj.optString("reason", "").trim()
                map[cleanKey] = Pair(replacement, reason)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map
    }

    fun saveCustomReplacement(
        context: Context,
        original: String,
        replacement: String,
        reason: String
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_REPLACEMENTS, "{}") ?: "{}"
        try {
            val obj = JSONObject(json)
            val pairObj = JSONObject().apply {
                put("replacement", replacement.trim())
                put("reason", reason.trim())
            }
            obj.put(original.trim(), pairObj)
            prefs.edit().putString(KEY_REPLACEMENTS, obj.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ✅ НОВОЕ: Поиск замены с учётом частичного совпадения
    private fun findReplacement(
        ingName: String,
        baseMap: Map<String, MutableList<Pair<String, String>>>
    ): Pair<String, String>? {
        val cleanName = ingName.trim().lowercase()

        // 1. Точное совпадение
        baseMap.keys.firstOrNull { it.trim().lowercase() == cleanName }?.let {
            return baseMap[it]?.firstOrNull()?.let { pair -> it to pair.second }
        }

        // 2. Имя ингредиента СОДЕРЖИТ ключ замены
        baseMap.keys.firstOrNull { key ->
            cleanName.contains(key.trim().lowercase())
        }?.let {
            return baseMap[it]?.firstOrNull()?.let { pair -> it to pair.second }
        }

        // 3. Ключ СОДЕРЖИТ имя ингредиента
        baseMap.keys.firstOrNull { key ->
            key.trim().lowercase().contains(cleanName)
        }?.let {
            return baseMap[it]?.firstOrNull()?.let { pair -> it to pair.second }
        }

        return null
    }

    suspend fun getLocalSuggestions(
        context: Context,
        db: AppDatabase,
        currentIngredients: List<Triple<Ingredient, Double, String>>
    ): List<SmartSuggestion> = withContext(Dispatchers.IO) {
        val suggestions = mutableListOf<SmartSuggestion>()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val customReplacements = getCustomReplacements(prefs)

        val dbCustomReps = db.customReplacementDao().getAll()
        val dbCustomMap = dbCustomReps.associate {
            it.originalName.trim() to (it.replacementName.trim() to it.reason.trim())
        }

        val baseReplacementsJson = context.assets.open("replacements_db.json")
            .bufferedReader().use { it.readText() }
        val baseArray = JSONArray(baseReplacementsJson)

        val baseMap = mutableMapOf<String, MutableList<Pair<String, String>>>()
        for (i in 0 until baseArray.length()) {
            val rule = baseArray.getJSONObject(i)

            // ✅ ИСПРАВЛЕНО: перебираем ключи и ищем совпадение после .trim()
            var original = ""
            var replacement = ""
            var reason = ""
            val allKeys = rule.keys()
            while (allKeys.hasNext()) {
                val rawKey = allKeys.next()
                val cleanKey = rawKey.trim()
                val value = rule.optString(rawKey, "").trim()
                when (cleanKey) {
                    "original" -> original = value
                    "replacement" -> replacement = value
                    "reason" -> reason = value
                }
            }

            if (original.isNotEmpty() && replacement.isNotEmpty()) {
                baseMap.getOrPut(original) { mutableListOf() }.add(Pair(replacement, reason))
            }
        }

        for ((ing, _, _) in currentIngredients) {
            val ingName = ing.name.trim()

            // 1. Переопределения из БД
            val dbCustomPair = dbCustomMap.entries.firstOrNull { (key, _) ->
                ingName.lowercase().contains(key.trim().lowercase()) || key.trim().lowercase()
                    .contains(ingName.lowercase())
            }?.value
            if (dbCustomPair != null) {
                val repIng =
                    db.ingredientDao().searchIngredients("%${dbCustomPair.first}%").firstOrNull()
                suggestions.add(
                    SmartSuggestion(
                        originalName = ingName,
                        replacementName = dbCustomPair.first,
                        reason = "${dbCustomPair.second} (Ваша замена)",
                        foundIngredient = repIng,
                        isCustom = true
                    )
                )
                continue
            }

            // 2. Пользовательские замены из SharedPreferences
            val customPair = customReplacements.entries.firstOrNull { (key, _) ->
                ingName.lowercase().contains(key.trim().lowercase()) || key.trim().lowercase()
                    .contains(ingName.lowercase())
            }?.value
            if (customPair != null) {
                val repIng =
                    db.ingredientDao().searchIngredients("%${customPair.first}%").firstOrNull()
                suggestions.add(
                    SmartSuggestion(
                        originalName = ingName,
                        replacementName = customPair.first,
                        reason = "${customPair.second} (Ваша замена)",
                        foundIngredient = repIng,
                        isCustom = true
                    )
                )
                continue
            }

            // 3. Базовые замены из JSON (с учётом частичного совпадения)
            val found = findReplacement(ingName, baseMap)
            if (found != null) {
                val (repName, reason) = found
                val repIng = db.ingredientDao().searchIngredients("%$repName%").firstOrNull()
                suggestions.add(
                    SmartSuggestion(
                        originalName = ingName,
                        replacementName = repName,
                        reason = reason,
                        foundIngredient = repIng,
                        isCustom = false
                    )
                )
            }
        }

        return@withContext suggestions.distinctBy { it.originalName to it.replacementName }
    }
}