package com.example.nutrichef.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStreamReader

/**
 * Стриминговый читатель cookbook.json.
 *
 * cookbook.json ~30-40 МБ. Обычное чтение (readText + JSONArray) пикует
 * до 250+ МБ и вызывает OutOfMemoryError. JsonReader читает потоково,
 * пик — единицы МБ.
 */
object CookbookReader {
    private const val TAG = "CookbookReader"
    private const val FILE = "cookbook.json"

    /** Найти один рецепт по имени. Возвращает null, если не найден. */
    fun findRecipe(context: Context, recipeName: String): JSONObject? {
        try {
            context.assets.open(FILE).use { input ->
                JsonReader(InputStreamReader(input, "UTF-8")).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext()) {
                        val obj = readObject(reader) ?: continue
                        if (obj.optString("name") == recipeName) {
                            return obj
                        }
                    }
                    reader.endArray()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "findRecipe failed for '$recipeName'", e)
        }
        return null
    }

    /** Прочитать все рецепты, вызывая onRecipe для каждого. */
    fun forEachRecipe(context: Context, onRecipe: (JSONObject) -> Unit) {
        try {
            context.assets.open(FILE).use { input ->
                JsonReader(InputStreamReader(input, "UTF-8")).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext()) {
                        val obj = readObject(reader) ?: continue
                        onRecipe(obj)
                    }
                    reader.endArray()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "forEachRecipe failed", e)
        }
    }

    private fun readObject(reader: JsonReader): JSONObject? {
        return try {
            val obj = JSONObject()
            reader.beginObject()
            while (reader.hasNext()) {
                val key = reader.nextName()
                val value = readValue(reader)
                // Пропускаем null — JSONObject.put(key, null) удаляет ключ
                if (value != null && value != JSONObject.NULL) {
                    obj.put(key, value)
                }
            }
            reader.endObject()
            obj
        } catch (e: Exception) {
            Log.e(TAG, "readObject failed", e)
            null
        }
    }

    private fun readValue(reader: JsonReader): Any? {
        return when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> readObject(reader)
            JsonToken.BEGIN_ARRAY -> readArray(reader)
            JsonToken.STRING -> reader.nextString()
            JsonToken.NUMBER -> {
                val s = reader.nextString()
                s.toIntOrNull() ?: s.toLongOrNull() ?: s.toDoubleOrNull() ?: s
            }

            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.NULL -> {
                reader.nextNull()
                JSONObject.NULL
            }

            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readArray(reader: JsonReader): JSONArray {
        val arr = JSONArray()
        reader.beginArray()
        while (reader.hasNext()) {
            arr.put(readValue(reader) ?: JSONObject.NULL)
        }
        reader.endArray()
        return arr
    }
}