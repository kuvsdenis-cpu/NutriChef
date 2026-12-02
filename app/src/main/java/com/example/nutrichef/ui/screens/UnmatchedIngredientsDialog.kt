package com.example.nutrichef.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.nutrichef.data.local.Ingredient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnmatchedIngredientsDialog(
    viewModel: RecipeViewModel,
    items: List<RecipeViewModel.UnmatchedIngredient>,
    onDismissAll: () -> Unit
) {
    var pickingFor by remember { mutableStateOf<RecipeViewModel.UnmatchedIngredient?>(null) }

    if (pickingFor != null) {
        IngredientPickerSheet(
            viewModel = viewModel,
            title = "Замена для «${pickingFor!!.namePart}»",
            prefilledQuery = pickingFor!!.namePart,
            onCancel = { pickingFor = null },
            onPicked = { real ->
                viewModel.resolveUnmatched(pickingFor!!, real)
                pickingFor = null
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismissAll,
        title = {
            Text(
                "Не найдено точно: ${items.size}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    "Проверьте каждый ингредиент: подтвердите предложенный вариант, выберите другой или оставьте без изменений.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { "${it.recipeId}_${it.placeholderId}" }) { u ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(u.namePart, fontWeight = FontWeight.Medium)
                                Text(
                                    "${u.weight} ${u.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // ✅ Предложенный вариант
                                if (u.suggestedName != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Возможно: ${u.suggestedName}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                if (u.suggestedScore > 0) {
                                                    Text(
                                                        "уверенность: ${u.suggestedScore}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { viewModel.acceptSuggested(u) }
                                            ) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = "Подтвердить",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Button(
                                        onClick = { pickingFor = u },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Search, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (u.suggestedId != null) "Другой" else "Найти",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.skipUnmatched(u) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            "Оставить",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.deleteUnmatched(u) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Text("✕")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissAll) { Text("Готово") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IngredientPickerSheet(
    viewModel: RecipeViewModel,
    title: String,
    prefilledQuery: String,
    onCancel: () -> Unit,
    onPicked: (Ingredient) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val results by viewModel.searchResults.collectAsState()

    // предзаполняем запрос (первые 2+ символа)
    LaunchedEffect(Unit) {
        val short = prefilledQuery.take(6)
        if (short.length >= 2) {
            query = short
            viewModel.updateSearchQuery(short)
        }
    }

    LaunchedEffect(query) {
        if (query.length >= 2) viewModel.updateSearchQuery(query)
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title, maxLines = 2) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск ингредиента") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, null)
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))

                if (query.length < 2) {
                    Text(
                        "Введите минимум 2 символа",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (results.isEmpty()) {
                    Text(
                        "Ничего не найдено",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(results, key = { it.id }) { ing ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPicked(ing) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(ing.name, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${ing.calories.toInt()} ккал • ${ing.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("Отмена") }
        }
    )
}