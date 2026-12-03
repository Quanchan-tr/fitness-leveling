package com.fittrack.app.util

import java.util.Locale

/**
 * Maps UI nutrition chip identifiers to exact Vietnamese `category` strings
 * present in `nutrition_dataset.json` / Laravel `foods.category`.
 */
object FoodCategoryMapper {

    fun toServerCategory(uiKey: String?): String? {
        val clean = uiKey?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("ALL", ignoreCase = true) || clean.equals("Tất cả", ignoreCase = true)) {
            return null
        }
        return when (clean.uppercase(Locale.ROOT)) {
            "PROTEIN" -> "Thịt"
            "CARB" -> "Cơm"
            "VEGGIE" -> "Rau củ"
            "WHEY" -> "Sữa & chế phẩm"
            else -> clean
        }
    }
}
