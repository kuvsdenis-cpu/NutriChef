package com.example.nutrichef.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update

@Entity(tableName = "ingredients")
data class Ingredient(
    @PrimaryKey val id: Int,
    val name: String,
    val calories: Double,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val pricePerKg: Double,
    val category: String,
    val isGluten: Boolean,
    val isDairy: Boolean,
    val isNuts: Boolean,
    val isEggs: Boolean,
    val isSoy: Boolean,
    val isFish: Boolean,
    val avgUnitWeight: Double,
    val isVegan: Boolean = true,
    // ✅ НОВОЕ: unknown | auto_exact | auto_fuzzy | auto | manual
    val priceSource: String = "unknown"
)

@Entity(tableName = "recipes")
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val imageUrl: String = "",
    val cookingTimeMin: Int = 30,
    val difficulty: String = "",
    val goalTag: String = "",
    val servings: Int = 1,
    val tags: String = "",
    val description: String = "",
    val steps: String = "",
    val calories: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val carbs: Double = 0.0
) {
    val tagList: List<String>
        get() = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    val stepList: List<String>
        get() = steps.split("|||").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "recipe_ingredients", primaryKeys = ["recipeId", "ingredientId"])
data class RecipeIngredient(
    val recipeId: Int,
    val ingredientId: Int,
    val weight: Double,
    val unit: String
)

@Entity(tableName = "meal_plans", primaryKeys = ["date", "recipeId"])
data class MealPlan(
    val date: String,
    val recipeId: Int,
    val mealType: String = "Обед",
    val servings: Int = 0
)

@Entity(tableName = "custom_replacements")
data class CustomReplacement(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val originalName: String,
    val replacementName: String,
    val reason: String,
    val category: String = ""
)

@Entity(tableName = "event_plans")
data class EventPlan(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "event_meals",
    foreignKeys = [ForeignKey(
        entity = EventPlan::class,
        parentColumns = ["id"],
        childColumns = ["planId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["planId"])]
)
data class EventMeal(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val planId: Int,
    val dayIndex: Int,
    val mealType: String,
    val recipeId: Int,
    val recipeName: String,
    val servings: Int = 0
)

@Dao
interface IngredientDao {
    @Query("SELECT * FROM ingredients WHERE name LIKE :query ORDER BY LENGTH(name) ASC LIMIT 50")
    suspend fun searchIngredients(query: String): List<Ingredient>

    @Query(
        """
        SELECT * FROM ingredients
        WHERE name LIKE :contains
        ORDER BY
            CASE
                WHEN name = :exact THEN 0
                WHEN name LIKE :starts THEN 1
                WHEN name LIKE :contains THEN 2
                ELSE 3
            END,
            LENGTH(name) ASC
        LIMIT 50
    """
    )
    suspend fun searchIngredientsRanked(
        contains: String,
        exact: String,
        starts: String
    ): List<Ingredient>

    @Query(
        """
        SELECT * FROM ingredients 
        WHERE name LIKE :query 
        AND (:categories IS NULL OR category IN (:categories))
        AND (:excludeGluten = 0 OR isGluten = 0)
        AND (:excludeDairy = 0 OR isDairy = 0)
        AND (:excludeNuts = 0 OR isNuts = 0)
        AND (:excludeEggs = 0 OR isEggs = 0)
        AND (:excludeSoy = 0 OR isSoy = 0)
        AND (:excludeFish = 0 OR isFish = 0)
        LIMIT 50
    """
    )
    suspend fun searchIngredientsWithFilters(
        query: String,
        categories: List<String>?,
        excludeGluten: Boolean,
        excludeDairy: Boolean,
        excludeNuts: Boolean,
        excludeEggs: Boolean,
        excludeSoy: Boolean,
        excludeFish: Boolean
    ): List<Ingredient>

    @Query("SELECT * FROM ingredients WHERE id IN (:ids)")
    suspend fun getIngredientsByIds(ids: List<Int>): List<Ingredient>

    @Query("SELECT * FROM ingredients WHERE id = :id LIMIT 1")
    suspend fun getIngredientById(id: Int): Ingredient?

    @Query("SELECT DISTINCT category FROM ingredients ORDER BY category")
    suspend fun getAllCategories(): List<String>

    @Query("SELECT COUNT(*) FROM ingredients")
    suspend fun countIngredients(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(ingredients: List<Ingredient>)

    // ✅ Обнулить все цены (один раз при переходе на новую схему цен)
    @Query("UPDATE ingredients SET pricePerKg = 0.0, priceSource = 'unknown' WHERE priceSource != 'manual'")
    suspend fun resetAutoPrices()

    // ✅ Обновить автоматическую цену (не трогает manual)
    @Query(
        """
        UPDATE ingredients
        SET pricePerKg = :price, priceSource = :source
        WHERE id = :id AND priceSource != 'manual'
    """
    )
    suspend fun updateAutoPrice(id: Int, price: Double, source: String)

    // ✅ Установить ручную цену (перезаписывает всё)
    @Query(
        """
        UPDATE ingredients
        SET pricePerKg = :price, priceSource = 'manual'
        WHERE id = :id
    """
    )
    suspend fun updateManualPrice(id: Int, price: Double)
}

@Dao
interface RecipeDao {
    @Insert
    suspend fun insertRecipe(recipe: Recipe): Long

    @Update
    suspend fun updateRecipe(recipe: Recipe)

    @Query("UPDATE recipes SET name = :name, servings = :servings WHERE id = :id")
    suspend fun updateNameAndServings(id: Int, name: String, servings: Int)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredientsForRecipe(recipeId: Int)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId AND ingredientId = :ingredientId")
    suspend fun deleteIngredientRow(recipeId: Int, ingredientId: Int)

    @Insert
    suspend fun addIngredientToRecipe(recipeIngredient: RecipeIngredient)

    @Transaction
    @Query("SELECT * FROM recipes")
    suspend fun getAllRecipes(): List<RecipeWithIngredients>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :recipeId")
    suspend fun getRecipeWithIngredients(recipeId: Int): RecipeWithIngredients?

    @Query("DELETE FROM recipes WHERE id = :recipeId")
    suspend fun deleteRecipe(recipeId: Int)
}

@Dao
interface MealPlanDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMealPlan(mealPlan: MealPlan)

    @Delete
    suspend fun removeMealPlan(mealPlan: MealPlan)

    @Query("UPDATE meal_plans SET servings = :servings WHERE date = :date AND recipeId = :recipeId")
    suspend fun updateServings(date: String, recipeId: Int, servings: Int)

    @Query("SELECT * FROM meal_plans WHERE date = :date ORDER BY mealType")
    suspend fun getPlansForDate(date: String): List<MealPlan>

    @Query("SELECT * FROM meal_plans WHERE date BETWEEN :startDate AND :endDate")
    suspend fun getPlansForRange(startDate: String, endDate: String): List<MealPlan>
}

@Dao
interface CustomReplacementDao {
    @Insert
    suspend fun insert(replacement: CustomReplacement)

    @Update
    suspend fun update(replacement: CustomReplacement)

    @Query("SELECT * FROM custom_replacements ORDER BY originalName")
    suspend fun getAll(): List<CustomReplacement>

    @Query("DELETE FROM custom_replacements WHERE id = :id")
    suspend fun deleteById(id: Int)
}

@Dao
interface EventPlanDao {
    @Insert
    suspend fun insertPlan(plan: EventPlan): Long

    @Query("SELECT * FROM event_plans ORDER BY createdAt DESC")
    suspend fun getAllPlans(): List<EventPlan>

    @Query("DELETE FROM event_plans WHERE id = :id")
    suspend fun deletePlan(id: Int)

    @Insert
    suspend fun insertMeal(meal: EventMeal)

    @Query("SELECT * FROM event_meals WHERE planId = :planId ORDER BY dayIndex, mealType")
    suspend fun getMealsForPlan(planId: Int): List<EventMeal>
}

data class RecipeWithIngredients(
    @Embedded val recipe: Recipe,
    @Relation(
        parentColumn = "id",
        entityColumn = "recipeId"
    )
    val ingredients: List<RecipeIngredient>
)

@Database(
    entities = [
        Ingredient::class, Recipe::class, RecipeIngredient::class, MealPlan::class,
        CustomReplacement::class, EventPlan::class, EventMeal::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ingredientDao(): IngredientDao
    abstract fun recipeDao(): RecipeDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun customReplacementDao(): CustomReplacementDao
    abstract fun eventPlanDao(): EventPlanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nutrichef_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}