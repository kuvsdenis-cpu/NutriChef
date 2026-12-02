package com.example.nutrichef.ui.screens

import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingModeScreen(
    recipeName: String,
    steps: List<String>,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current

    // Включаем KeepScreenOn только пока этот экран активен
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var currentStepIndex by remember { mutableStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableStateOf(0) }

    // Простой таймер для шага
    LaunchedEffect(timerRunning, secondsLeft) {
        if (timerRunning && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        } else if (secondsLeft == 0) {
            timerRunning = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipeName, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                NavigationBarItem(
                    icon = { Icon(Icons.Default.ArrowBack, contentDescription = null) },
                    label = { Text("Назад") },
                    selected = false,
                    onClick = {
                        if (currentStepIndex > 0) currentStepIndex--
                    },
                    enabled = currentStepIndex > 0
                )

                NavigationBarItem(
                    // ИСПРАВЛЕНО: Используем текст вместо ненадежной иконки
                    icon = { Text("⏱", fontSize = 24.sp) },
                    label = {
                        if (timerRunning) Text(
                            "${secondsLeft / 60}:${
                                String.format(
                                    "%02d",
                                    secondsLeft % 60
                                )
                            }"
                        )
                        else Text("Таймер")
                    },
                    selected = timerRunning,
                    onClick = {
                        if (!timerRunning) {
                            secondsLeft = 300 // Дефолт 5 минут
                            timerRunning = true
                        } else {
                            timerRunning = false
                            secondsLeft = 0
                        }
                    }
                )

                NavigationBarItem(
                    icon = { Icon(Icons.Default.ArrowForward, contentDescription = null) },
                    label = { Text("Далее") },
                    selected = false,
                    onClick = {
                        if (currentStepIndex < steps.lastIndex) currentStepIndex++
                    },
                    enabled = currentStepIndex < steps.lastIndex
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Шаг ${currentStepIndex + 1} из ${steps.size}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.height(32.dp))

            Text(
                text = steps[currentStepIndex],
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(48.dp))

            LinearProgressIndicator(
                progress = (currentStepIndex + 1).toFloat() / steps.size,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
        }
    }
}