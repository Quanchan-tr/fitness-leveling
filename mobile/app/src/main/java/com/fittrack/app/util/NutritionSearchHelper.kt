package com.fittrack.app.util

import com.fittrack.app.data.models.FoodItemDto
import java.text.Normalizer
import java.util.Locale

object NutritionSearchHelper {

    fun normalize(input: String): String {
        val nfd = Normalizer.normalize(input.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return Regex("\\p{InCombiningDiacriticalMarks}+")
            .replace(nfd, "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun matchScore(name: String, normalizedQuery: String): Int {
        if (normalizedQuery.isEmpty()) return 3
        val normName = normalize(name)
        return when {
            normName == normalizedQuery -> 0
            normName.startsWith(normalizedQuery) -> 1
            Regex("(?:^|\\s)${Regex.escape(normalizedQuery)}").containsMatchIn(normName) -> 2
            normName.contains(normalizedQuery) -> 3
            else -> 4
        }
    }

    fun rankFoods(foods: List<FoodItemDto>, query: String): List<FoodItemDto> {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) {
            return foods.sortedBy { it.name }
        }
        return foods.sortedWith(
            compareBy<FoodItemDto> { matchScore(it.name, normQuery) }
                .thenBy { it.name.length }
                .thenBy { it.name }
        )
    }

    fun filterAndRankFoods(
        pool: List<FoodItemDto>,
        query: String,
        serverCategory: String? = null,
        itemType: String? = null
    ): List<FoodItemDto> {
        val normQuery = normalize(query)
        val tokens = normQuery.split(' ').filter { it.isNotEmpty() }

        val filtered = pool.filter { item ->
            val typeOk = itemType.isNullOrBlank() ||
                itemType.equals("ALL", ignoreCase = true) ||
                item.itemType.equals(itemType, ignoreCase = true)
            val catOk = serverCategory.isNullOrBlank() ||
                item.category.equals(serverCategory, ignoreCase = true)
            if (!typeOk || !catOk) return@filter false
            if (tokens.isEmpty()) return@filter true

            val haystack = normalize(
                listOfNotNull(
                    item.name,
                    item.nameEn,
                    item.description,
                    item.tags?.joinToString(" ")
                ).joinToString(" ")
            )
            tokens.all { token -> haystack.contains(token) }
        }

        return rankFoods(filtered, query)
    }
}
