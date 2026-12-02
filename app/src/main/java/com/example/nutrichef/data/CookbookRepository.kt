package com.example.nutrichef.data

import android.content.Context
import android.util.Log
import com.example.nutrichef.ui.screens.CookbookRecipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Загрузка рецептов по чанкам из assets/cookbook/.
 * Требует файлы (создаются split_cookbook.py):
 *   • cookbook_index.json
 *   • cookbook_name_index.json
 *   • cookbook/chunk_NNNN.json
 */
object CookbookRepository {
    private const val TAG = "CookbookRepo"
    private const val INDEX_FILE = "cookbook_index.json"
    private const val NAME_INDEX_FILE = "cookbook_name_index.json"
    private const val CHUNK_DIR = "cookbook"
    private const val CHUNK_PREFIX = "chunk_"

    data class Index(
        val total: Int,
        val chunkSize: Int,
        val chunksCount: Int,
    )

    @Volatile
    private var index: Index? = null
    @Volatile
    private var nameIndex: Map<String, Int>? = null

    // ============================================================
    //  ИНДЕКС
    // ============================================================

    fun loadIndex(context: Context): Index {
        index?.let { return it }
        synchronized(this) {
            index?.let { return it }
            val text = context.assets.open(INDEX_FILE)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = JSONObject(text)
            val idx = Index(
                total = obj.getInt("total"),
                chunkSize = obj.getInt("chunk_size"),
                chunksCount = obj.getInt("chunks_count"),
            )
            index = idx
            Log.i(TAG, "Index: ${idx.total} рецептов, ${idx.chunksCount} чанков")
            return idx
        }
    }

    private fun loadNameIndex(context: Context): Map<String, Int> {
        nameIndex?.let { return it }
        synchronized(this) {
            nameIndex?.let { return it }
            val text = context.assets.open(NAME_INDEX_FILE)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = JSONObject(text)
            val map = HashMap<String, Int>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.getInt(k)
            }
            nameIndex = map
            Log.i(TAG, "Name index: ${map.size} имён")
            return map
        }
    }

    // ============================================================
    //  ЗАГРУЗКА
    // ============================================================

    /** Найти рецепт по имени. Читает 1 чанк (200 рецептов). */
    suspend fun findRecipe(context: Context, name: String): CookbookRecipe? =
        withContext(Dispatchers.IO) {
            try {
                val nameIdx = loadNameIndex(context)
                val chunkIdx = nameIdx[name] ?: return@withContext null
                val chunk = loadChunk(context, chunkIdx)
                chunk.firstOrNull { it.name == name }
            } catch (e: Exception) {
                Log.e(TAG, "findRecipe failed for '$name'", e)
                null
            }
        }

    /** Прочитать чанк. Возвращает список CookbookRecipe. */
    suspend fun loadChunk(context: Context, chunkIndex: Int): List<CookbookRecipe> =
        withContext(Dispatchers.IO) {
            try {
                val path =
                    "$CHUNK_DIR/${CHUNK_PREFIX}${chunkIndex.toString().padStart(4, '0')}.json"
                val text = context.assets.open(path)
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = JSONArray(text)
                val list = ArrayList<CookbookRecipe>(arr.length())
                for (i in 0 until arr.length()) {
                    list.add(parseRecipe(arr.getJSONObject(i)))
                }
                list
            } catch (e: Exception) {
                Log.e(TAG, "loadChunk $chunkIndex failed", e)
                emptyList()
            }
        }

    /** Пройтись по всем чанкам. Для каждого рецепта вызывает onRecipe. */
    suspend fun forEachRecipe(context: Context, onRecipe: (CookbookRecipe) -> Unit) =
        withContext(Dispatchers.IO) {
            try {
                val idx = loadIndex(context)
                for (c in 0 until idx.chunksCount) {
                    val chunk = loadChunk(context, c)
                    for (r in chunk) onRecipe(r)
                }
            } catch (e: Exception) {
                Log.e(TAG, "forEachRecipe failed", e)
            }
        }

    // ============================================================
    //  ПАРСИНГ
    // ============================================================

    private fun parseRecipe(obj: JSONObject): CookbookRecipe {
        val tags = mutableListOf<String>()
        obj.optJSONArray("tags")?.let { arr ->
            for (j in 0 until arr.length()) tags.add(arr.getString(j))
        }

        val ingredients = mutableListOf<String>()
        obj.optJSONArray("ingredients")?.let { arr ->
            for (j in 0 until arr.length()) {
                val ingObj = arr.getJSONObject(j)
                val name = ingObj.optString("namePart", "")
                val weight = ingObj.optDouble("weight", 0.0)
                val unit = ingObj.optString("unit", "g")
                ingredients.add(if (weight > 0) "$name — $weight $unit" else name)
            }
        }

        val steps = mutableListOf<String>()
        obj.optJSONArray("steps")?.let { arr ->
            for (j in 0 until arr.length()) steps.add(arr.getString(j))
        }

        return CookbookRecipe(
            name = obj.getString("name"),
            imageUrl = obj.optString("imageUrl", ""),
            cookingTimeMin = obj.optInt("cookingTimeMin", 0),
            difficulty = obj.optString("difficulty", ""),
            goalTag = obj.optString("goalTag", ""),
            description = obj.optString("description", ""),
            servings = obj.optInt("servings", 1),
            calories = obj.optDouble("calories", 0.0),
            protein = obj.optDouble("protein", 0.0),
            fat = obj.optDouble("fat", 0.0),
            carbs = obj.optDouble("carbs", 0.0),
            tags = tags,
            ingredients = ingredients,
            steps = steps,
        )
    }
}