package com.example.nutrichef.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class HomeMenuItem(
    val title: String,
    val icon: ImageVector,
    val description: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToBuilder: () -> Unit,
    onNavigateToPlanner: () -> Unit,
    onNavigateToEventMenu: () -> Unit,
    onNavigateToCookbook: () -> Unit,
    onNavigateToMyRecipes: () -> Unit,
    onNavigateToReplacementMap: () -> Unit
) {
    val menuItems = listOf(
        HomeMenuItem(
            title = "Конструктор ТТК",
            icon = Icons.Default.Build,
            description = "Создание и расчет рецептов",
            onClick = onNavigateToBuilder
        ),
        HomeMenuItem(
            title = "Планировщик питания",
            icon = Icons.Default.CalendarMonth,
            description = "Меню на каждый день",
            onClick = onNavigateToPlanner
        ),
        HomeMenuItem(
            title = "Меню для мероприятия",
            icon = Icons.Default.Celebration,
            description = "Планирование на несколько дней",
            onClick = onNavigateToEventMenu
        ),
        HomeMenuItem(
            title = "Книга рецептов",
            icon = Icons.Default.MenuBook,
            description = "Готовые рецепты с предпросмотром",
            onClick = onNavigateToCookbook
        ),
        HomeMenuItem(
            title = "Мои рецепты",
            icon = Icons.Default.List,
            description = "Сохраненные рецепты",
            onClick = onNavigateToMyRecipes
        ),
        HomeMenuItem(
            title = "Карта замен",
            icon = Icons.Default.SwapHoriz,
            description = "Просмотр и редактирование замен",
            onClick = onNavigateToReplacementMap
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NutriChef", fontWeight = FontWeight.Bold) }
            )
        }
    ) { paddingValues ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(menuItems) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clickable { item.onClick() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}