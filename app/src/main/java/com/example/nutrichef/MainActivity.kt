package com.example.nutrichef

import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nutrichef.data.DataSeeder
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.ui.screens.CookbookScreen
import com.example.nutrichef.ui.screens.EventMenuScreen
import com.example.nutrichef.ui.screens.HomeScreen
import com.example.nutrichef.ui.screens.IngredientDetailScreen
import com.example.nutrichef.ui.screens.IngredientSelectionScreen
import com.example.nutrichef.ui.screens.MealPlannerScreen
import com.example.nutrichef.ui.screens.MyRecipesScreen
import com.example.nutrichef.ui.screens.RecipeBuilderScreen
import com.example.nutrichef.ui.screens.RecipeDetailScreen
import com.example.nutrichef.ui.screens.RecipeViewModel
import com.example.nutrichef.ui.screens.ReplacementMapScreen
import com.example.nutrichef.ui.screens.ShoppingListScreen
import com.example.nutrichef.ui.screens.UnmatchedIngredientsDialog

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(applicationContext)
        DataSeeder.seedFromAssets(applicationContext, db)

        setContent {
            MaterialTheme {
                val viewModel: RecipeViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return RecipeViewModel(db) as T
                        }
                    }
                )

                val voiceHandler = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        val matches =
                            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        val spokenText = matches?.firstOrNull() ?: ""
                        viewModel.processVoiceCommand(spokenText)
                    }
                }

                var currentScreen by remember { mutableStateOf("home") }
                var selectedRecipeId by remember { mutableStateOf(0) }

                var selectedIngredientId by remember { mutableStateOf(0) }
                var selectedIngredientWeight by remember { mutableStateOf(0.0) }
                var selectedIngredientUnit by remember { mutableStateOf("g") }
                var selectedIngredientName by remember { mutableStateOf("") }
                var ingredientDetailReturnTo by remember { mutableStateOf("detail") }

                BackHandler(enabled = currentScreen != "home") {
                    currentScreen = when (currentScreen) {
                        "ingredientDetail" -> ingredientDetailReturnTo
                        "detail" -> "list"
                        "ingredientSelection" -> "builder"
                        "shopping_current" -> "builder"
                        "shopping_planner" -> "planner"
                        else -> "home"
                    }
                }

                val stateHolder = rememberSaveableStateHolder()

                val unmatched by viewModel.unmatchedIngredients.collectAsState()
                if (unmatched.isNotEmpty()) {
                    UnmatchedIngredientsDialog(
                        viewModel = viewModel,
                        items = unmatched,
                        onDismissAll = { viewModel.dismissUnmatchedQueue() }
                    )
                }

                stateHolder.SaveableStateProvider(currentScreen) {
                    when (currentScreen) {
                        "home" -> HomeScreen(
                            onNavigateToBuilder = { currentScreen = "builder" },
                            onNavigateToPlanner = { currentScreen = "planner" },
                            onNavigateToEventMenu = { currentScreen = "eventMenu" },
                            onNavigateToCookbook = { currentScreen = "cookbook" },
                            onNavigateToMyRecipes = { currentScreen = "list" },
                            onNavigateToReplacementMap = { currentScreen = "replacementMap" }
                        )

                        "builder" -> RecipeBuilderScreen(
                            viewModel = viewModel,
                            onBackClick = { currentScreen = "home" },
                            onShowListClick = { currentScreen = "list" },
                            onOpenShoppingList = { currentScreen = "shopping_current" },
                            onSelectIngredients = { currentScreen = "ingredientSelection" },
                            onIngredientClick = { ing, weight, unit ->
                                selectedIngredientId = ing.id
                                selectedIngredientWeight = weight
                                selectedIngredientUnit = unit
                                selectedIngredientName = ing.name
                                ingredientDetailReturnTo = "builder"
                                currentScreen = "ingredientDetail"
                            }
                        )

                        "ingredientSelection" -> IngredientSelectionScreen(
                            viewModel = viewModel,
                            onVoiceClick = {
                                val intent =
                                    android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                        .apply {
                                            putExtra(
                                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                            )
                                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                            putExtra(
                                                RecognizerIntent.EXTRA_PROMPT,
                                                "Назовите ингредиент..."
                                            )
                                        }
                                voiceHandler.launch(intent)
                            },
                            onBackClick = { currentScreen = "builder" }
                        )

                        "planner" -> MealPlannerScreen(
                            viewModel = viewModel,
                            db = db,
                            onBackClick = { currentScreen = "home" },
                            onOpenShoppingList = { currentScreen = "shopping_planner" },
                            onIngredientClick = { ing, weight, unit ->
                                selectedIngredientId = ing.id
                                selectedIngredientWeight = weight
                                selectedIngredientUnit = unit
                                selectedIngredientName = ing.name
                                ingredientDetailReturnTo = "planner"
                                currentScreen = "ingredientDetail"
                            }
                        )

                        "eventMenu" -> EventMenuScreen(
                            viewModel = viewModel,
                            db = db,
                            onBackClick = { currentScreen = "home" },
                            onIngredientClick = { ing, weight, unit ->
                                selectedIngredientId = ing.id
                                selectedIngredientWeight = weight
                                selectedIngredientUnit = unit
                                selectedIngredientName = ing.name
                                ingredientDetailReturnTo = "eventMenu"
                                currentScreen = "ingredientDetail"
                            }
                        )

                        "shopping_planner" -> ShoppingListScreen(
                            viewModel = viewModel,
                            source = "planner",
                            onBackClick = { currentScreen = "planner" }
                        )

                        "shopping_current" -> ShoppingListScreen(
                            viewModel = viewModel,
                            source = "current",
                            onBackClick = { currentScreen = "builder" }
                        )

                        "list" -> MyRecipesScreen(
                            viewModel = viewModel,
                            db = db,
                            onBackClick = { currentScreen = "home" },
                            onViewRecipeClick = { id: Int ->
                                selectedRecipeId = id
                                currentScreen = "detail"
                            },
                            onEditRecipeClick = { id: Int ->
                                viewModel.loadRecipeForEditing(id)
                                currentScreen = "builder"
                            }
                        )

                        "detail" -> RecipeDetailScreen(
                            db = db,
                            recipeId = selectedRecipeId,
                            onBackClick = { currentScreen = "list" },
                            onEditClick = { id ->
                                viewModel.loadRecipeForEditing(id)
                                currentScreen = "builder"
                            },
                            onResolveUnmatchedClick = {
                                viewModel.setContext(applicationContext)
                                viewModel.loadUnmatchedForRecipe(selectedRecipeId)
                            },
                            onIngredientClick = { ing, weight, unit ->
                                selectedIngredientId = ing.id
                                selectedIngredientWeight = weight
                                selectedIngredientUnit = unit
                                selectedIngredientName = ing.name
                                ingredientDetailReturnTo = "detail"
                                currentScreen = "ingredientDetail"
                            }
                        )

                        "ingredientDetail" -> IngredientDetailScreen(
                            db = db,
                            ingredientId = selectedIngredientId,
                            weight = selectedIngredientWeight,
                            unit = selectedIngredientUnit,
                            displayName = selectedIngredientName,
                            onBackClick = { currentScreen = ingredientDetailReturnTo },
                            viewModel = viewModel
                        )

                        "cookbook" -> CookbookScreen(
                            context = applicationContext,
                            onRecipeSelected = { name ->
                                viewModel.loadCookbookRecipe(applicationContext, name)
                                currentScreen = "builder"
                            },
                            onAddToPlanner = { name -> currentScreen = "planner" },
                            onBackClick = { currentScreen = "home" }
                        )

                        "replacementMap" -> ReplacementMapScreen(
                            viewModel = viewModel,
                            onBackClick = { currentScreen = "home" }
                        )
                    }
                }
            }
        }
    }
}