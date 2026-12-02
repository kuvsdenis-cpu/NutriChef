package com.example.nutrichef.utils

import com.example.nutrichef.data.local.Ingredient

data class AiSuggestion(
    val originalName: String,
    val replacementName: String,
    val reason: String,
    val foundIngredient: Ingredient?,
    val isCustom: Boolean = false // ✅ ДОБАВЛЕНО
)