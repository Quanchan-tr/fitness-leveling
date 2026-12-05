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

    fun matchScore(name: String, normalizedQuery: String): Int =
        matchScore(name, normalizedQuery, normalizedQuery)

    fun matchScore(name: String, rawQuery: String, normalizedQuery: String): Int {
        if (normalizedQuery.isEmpty()) return 8
        val rawLower = rawQuery.trim().lowercase(Locale.ROOT)
        val nameLower = name.trim().lowercase(Locale.ROOT)
        val normName = normalize(name)

        if (rawLower.isNotEmpty()) {
            when {
                nameLower == rawLower -> return 0
                nameLower.startsWith(rawLower) -> return 1
                Regex("(?:^|\\s)${Regex.escape(rawLower)}").containsMatchIn(nameLower) -> return 2
                nameLower.contains(rawLower) -> return 3
            }
        }

        return when {
            normName == normalizedQuery -> 4
            normName.startsWith(normalizedQuery) -> 5
            Regex("(?:^|\\s)${Regex.escape(normalizedQuery)}").containsMatchIn(normName) -> 6
            normName.contains(normalizedQuery) -> 7
            else -> 8
        }
    }

    fun rankFoods(foods: List<FoodItemDto>, query: String): List<FoodItemDto> {
        val rawLower = query.trim().lowercase(Locale.ROOT)
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) {
            return foods.sortedBy { it.name }
        }
        return foods.sortedWith(
            compareBy<FoodItemDto> { matchScore(it.name, rawLower, normQuery) }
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
