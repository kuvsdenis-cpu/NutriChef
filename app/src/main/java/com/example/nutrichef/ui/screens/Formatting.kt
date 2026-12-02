package com.example.nutrichef.ui.screens

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Перевод веса в граммы с учётом единицы измерения.
 * "pcs" требует avgUnitWeight (вес одной штуки из справочника).
 */
fun weightToGrams(weight: Double, unit: String, avgUnitWeight: Double): Double = when (unit) {
    "kg" -> weight * 1000
    "pcs" -> weight * avgUnitWeight
    "cup" -> weight * 200.0
    "tbsp" -> weight * 15.0
    "tsp" -> weight * 5.0
    "dsp" -> weight * 10.0
    else -> weight
}

/**
 * Форматирование числа: <1 → одна цифра после точки, иначе целое.
 * Чтобы 0.3 г белка не превращалось в "0".
 */
fun fmtShort(v: Double): String =
    if (v < 1.0 && v > 0.0) String.format(Locale.US, "%.1f", v)
    else v.roundToInt().toString()