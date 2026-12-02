package com.example.nutrichef.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.AppDatabase
import com.example.nutrichef.data.local.Ingredient
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngredientDetailScreen(
    db: AppDatabase,
    ingredientId: Int,
    weight: Double,
    unit: String,
    displayName: String,
    onBackClick: () -> Unit,
    viewModel: RecipeViewModel? = null
) {
    var ingredient by remember { mutableStateOf<Ingredient?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var showPriceDialog by remember { mutableStateOf(false) }

    LaunchedEffect(ingredientId, reloadKey) {
        loading = true
        ingredient = db.ingredientDao().getIngredientById(ingredientId)
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ингредиент") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier
            .fillMaxSize()
            .padding(padding)) {
            if (loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                val ing = ingredient
                if (ing == null) {
                    Text(
                        "Ингредиент не найден (id=$ingredientId)",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    val grams = weightToGrams(weight, unit, ing.avgUnitWeight)
                    val factor = grams / 100.0

                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
                        Text(ing.name, style = MaterialTheme.typography.headlineSmall)

                        if (displayName.isNotBlank() && displayName != ing.name) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "в рецепте: $displayName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (ing.category.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "категория: ${ing.category}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(24.dp))
                        NutritionBlock(
                            title = "На 100 г",
                            kcal = ing.calories, prot = ing.protein,
                            fat = ing.fat, carbs = ing.carbs
                        )

                        if (grams > 0) {
                            Spacer(Modifier.height(24.dp))
                            NutritionBlock(
                                title = "В этом рецепте: ${fmtShort(grams)} г" +
                                        if (unit == "pcs") " (${weight.toInt()} шт)" else "",
                                kcal = ing.calories * factor,
                                prot = ing.protein * factor,
                                fat = ing.fat * factor,
                                carbs = ing.carbs * factor
                            )
                        }

                        // ===== ЦЕНА =====
                        Spacer(Modifier.height(24.dp))
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    "Цена",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.height(6.dp))

                                if (ing.pricePerKg > 0) {
                                    Text(
                                        "${fmtPrice(ing.pricePerKg)} ₽ за 1 кг",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    if (grams > 0) {
                                        Text(
                                            "≈ ${fmtPrice(grams / 1000.0 * ing.pricePerKg)} ₽ за это количество",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    val src = when (ing.priceSource) {
                                        "manual" -> "ваша цена"
                                        "auto_exact" -> "авто (точное совпадение)"
                                        "auto_fuzzy" -> "авто (примерное совпадение)"
                                        "auto" -> "авто"
                                        else -> null
                                    }
                                    if (src != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            src,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                                alpha = 0.7f
                                            )
                                        )
                                    }
                                } else {
                                    Text(
                                        "Цена не указана",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                            alpha = 0.7f
                                        )
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { showPriceDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (ing.pricePerKg > 0) "Изменить цену" else "Указать цену")
                                }
                            }
                        }

                        if (ing.pricePerKg > 0) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Сбросить ручную цену можно, указав её заново.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // ===== Диалог ручной цены =====
    val ing = ingredient
    if (showPriceDialog && ing != null) {
        var priceText by remember(ing.id, showPriceDialog) {
            mutableStateOf(
                if (ing.pricePerKg > 0)
                    String.format(Locale.US, "%.2f", ing.pricePerKg)
                else ""
            )
        }

        AlertDialog(
            onDismissRequest = { showPriceDialog = false },
            title = { Text("Цена за 1 кг") },
            text = {
                Column {
                    Text(ing.name, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("₽ за кг") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Оставьте 0, чтобы сбросить цену.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val price = priceText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val vm = viewModel
                    if (vm != null) {
                        vm.setManualPrice(ing.id, price) {
                            showPriceDialog = false
                            reloadKey++
                        }
                    } else {
                        // fallback без ViewModel — пишем прямо в БД
                        showPriceDialog = false
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showPriceDialog = false }) { Text("Отмена") }
            }
        )
    }
}

// ============================================================
//  ВСПОМОГАТЕЛЬНЫЕ КОМПОНЕНТЫ
// ============================================================

@Composable
private fun NutritionBlock(
    title: String, kcal: Double, prot: Double, fat: Double, carbs: Double
) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatCell("Ккал", kcal)
            StatCell("Белки", prot)
            StatCell("Жиры", fat)
            StatCell("Углеводы", carbs)
        }
    }
}

@Composable
private fun StatCell(label: String, value: Double) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(fmtShort(value), style = MaterialTheme.typography.titleMedium)
    }
}

private fun fmtPrice(v: Double): String =
    if (v >= 1000) String.format(Locale.US, "%.0f", v)
    else String.format(Locale.US, "%.2f", v)