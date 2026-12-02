package com.example.nutrichef.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    viewModel: RecipeViewModel,
    source: String = "planner",
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val shoppingList by viewModel.shoppingList.collectAsState()
    var selectedPeriod by remember { mutableStateOf("today") }

    LaunchedEffect(source, selectedPeriod) {
        if (source == "planner") {
            val today = LocalDate.now()
            val startDate = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val endDate = when (selectedPeriod) {
                "today" -> today.format(DateTimeFormatter.ISO_LOCAL_DATE)
                "3days" -> today.plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
                "week" -> today.plusDays(6).format(DateTimeFormatter.ISO_LOCAL_DATE)
                else -> startDate
            }
            viewModel.generateShoppingList(startDate, endDate)
        } else if (source == "current") {
            viewModel.generateShoppingListFromCurrentIngredients()
        }
    }

    val totalPrice = viewModel.getTotalCartPrice()
    val hasAnyPrice = shoppingList.any { it.totalPrice > 0 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Список покупок") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Назад")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            if (source == "planner") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedPeriod == "today",
                        onClick = { selectedPeriod = "today" },
                        label = { Text("На сегодня") })
                    FilterChip(
                        selected = selectedPeriod == "3days",
                        onClick = { selectedPeriod = "3days" },
                        label = { Text("На 3 дня") })
                    FilterChip(
                        selected = selectedPeriod == "week",
                        onClick = { selectedPeriod = "week" },
                        label = { Text("На неделю") })
                }
                Spacer(Modifier.height(16.dp))
            } else {
                Text(
                    "Список из конструктора ТТК",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
            }

            if (shoppingList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Список пуст.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(shoppingList) { index, item ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.isChecked,
                                    onCheckedChange = { viewModel.toggleShoppingItem(index) })
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.ingredient.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${
                                            String.format(
                                                Locale.US,
                                                "%.0f",
                                                item.totalWeightGrams
                                            )
                                        } г • ${item.ingredient.category}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (item.totalPrice > 0) {
                                    Text(
                                        "${String.format(Locale.US, "%.2f", item.totalPrice)} ₽",
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Text(
                                        "—",
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Итого:",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasAnyPrice) {
                            Text(
                                "${String.format(Locale.US, "%.2f", totalPrice)} ₽",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                "цены не указаны",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val text = buildString {
                            appendLine("🛒 СПИСОК ПОКУПОК")
                            appendLine("━━━━━━━━━━━━━━━━━━━━")
                            shoppingList.forEach { item ->
                                val mark = if (item.isChecked) "✅" else "⬜"
                                val priceStr = if (item.totalPrice > 0)
                                    " — ${String.format(Locale.US, "%.2f", item.totalPrice)} ₽"
                                else ""
                                appendLine(
                                    "$mark ${item.ingredient.name}: ${
                                        String.format(
                                            Locale.US,
                                            "%.0f",
                                            item.totalWeightGrams
                                        )
                                    } г$priceStr"
                                )
                            }
                            appendLine("━━━━━━━━━━━━━━━━━━━━")
                            if (hasAnyPrice) {
                                appendLine(
                                    "💰 ИТОГО: ${
                                        String.format(
                                            Locale.US,
                                            "%.2f",
                                            totalPrice
                                        )
                                    } ₽"
                                )
                            } else {
                                appendLine("💰 ИТОГО: цены не указаны")
                            }
                        }
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, text)
                            type = "text/plain"
                        }
                        val shareIntent =
                            Intent.createChooser(sendIntent, "Распечатать или отправить список")
                        context.startActivity(shareIntent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("📤 Распечатать / Поделиться")
                }
            }
        }
    }
}