package com.example.nutrichef.data

import android.content.Context
import android.util.Log
import org.json.JSONObject

object IngredientLookup {
    private const val TAG = "IngredientLookup"
    private const val ASSET = "ingredient_lookup.json"

    data class Entry(
        val id: Int,
        val confidence: String,
        val suggestedName: String?,
        val score: Int
    )

    @Volatile
    private var map: Map<String, Entry> = emptyMap()
    @Volatile
    private var loaded = false

    /** Нормализация: trim + lowercase + ё→е */
    private fun normalize(s: String): String =
        s.trim().lowercase().replace("ё", "е")

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val json = context.assets.open(ASSET)
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val obj = JSONObject(json)
                val m = HashMap<String, Entry>(obj.length())
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val rawKey = keys.next()
                    val k = normalize(rawKey)   // храним нормализованно
                    val v = obj.get(rawKey)
                    m[k] = if (v is Int) {
                        Entry(v, "high", null, 100)
                    } else if (v is JSONObject) {
                        Entry(
                            id = v.getInt("id"),
                            confidence = v.optString("confidence", "high"),
                            suggestedName = v.optString("suggested_name", null),
                            score = v.optInt("score", 0)
                        )
                    } else {
                        continue
                    }
                }
                map = m
                loaded = true
                Log.i(TAG, "Загружено ${m.size} правил")
            } catch (e: Exception) {
                Log.e(TAG, "Не удалось загрузить $ASSET", e)
                map = emptyMap()
                loaded = true
            }
        }
    }

    fun get(namePart: String?): Entry? {
        if (namePart.isNullOrBlank()) return null
        return map[normalize(namePart)]   // ищем тоже нормализованно
    }

    fun size(): Int = map.size
}