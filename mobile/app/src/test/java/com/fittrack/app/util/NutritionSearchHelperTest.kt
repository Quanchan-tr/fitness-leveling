package com.fittrack.app.util

import com.fittrack.app.data.models.FoodItemDto
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NutritionSearchHelperTest {

    private fun sampleFood(
        id: String,
        name: String,
        itemType: String = "DISH",
        category: String = "Món nước"
    ) = FoodItemDto(
        id = id,
        name = name,
        category = category,
        itemType = itemType,
        baseServing = "1 phần",
        servingSize = "1 phần",
        servingWeightG = 300.0,
        baseCalories = 400,
        calories = 400,
        protein = 25.0,
        carbs = 45.0,
        fat = 10.0,
        fiber = 2.0,
        description = null,
        tags = listOf(category, name.lowercase()),
        nameEn = null
    )

    @Test
    fun `accent insensitive ranking prioritizes exact then prefix then word match`() {
        val pool = listOf(
            sampleFood("1", "ComboBún Bò Đầy Đủ"),
            sampleFood("2", "Bún Bò Huế Đặc Biệt"),
            sampleFood("3", "Mì Xào Bún Bò"),
            sampleFood("4", "Bún Bò")
        )

        val ranked = NutritionSearchHelper.filterAndRankFoods(pool, "bun bo")
        assertEquals(
            listOf("Bún Bò", "Bún Bò Huế Đặc Biệt", "Mì Xào Bún Bò", "ComboBún Bò Đầy Đủ"),
            ranked.map { it.name }
        )
    }

    @Test
    fun `filter separates DISH and RAW cleanly with accent folding`() {
        val pool = listOf(
            sampleFood("d1", "Ức Gà Luộc", itemType = "DISH", category = "Món eat clean"),
            sampleFood("r1", "Ức Gà Sống", itemType = "RAW", category = "Thịt gia cầm"),
            sampleFood("r2", "Trứng Gà Tươi", itemType = "RAW", category = "Trứng & Sữa")
        )

        val rawChicken = NutritionSearchHelper.filterAndRankFoods(pool, "uc ga", itemType = "RAW")
        assertEquals(listOf("Ức Gà Sống"), rawChicken.map { it.name })

        val dishChicken = NutritionSearchHelper.filterAndRankFoods(pool, "uc ga", itemType = "DISH")
        assertEquals(listOf("Ức Gà Luộc"), dishChicken.map { it.name })
    }

    @Test
    fun `mobile and backend nutrition datasets stay synced with valid schema`() {
        val mobileFile = locateRepoFile("mobile/app/src/main/assets/nutrition_dataset.json")
        val backendFile = locateRepoFile("backend/database/data/nutrition_dataset.json")
        assertTrue("mobile nutrition_dataset.json must exist", mobileFile.exists())
        assertTrue("backend nutrition_dataset.json must exist", backendFile.exists())

        val type = object : TypeToken<List<FoodItemDto>>() {}.type
        val gson = Gson()
        val mobileList: List<FoodItemDto> = gson.fromJson(mobileFile.readText(Charsets.UTF_8), type)
        val backendList: List<FoodItemDto> = gson.fromJson(backendFile.readText(Charsets.UTF_8), type)

        assertEquals("Mobile and backend datasets should match in item count", mobileList.size, backendList.size)
        assertTrue("Expected expanded dataset > 4500 items", mobileList.size >= 4500)

        val ids = mobileList.map { it.id }
        assertEquals("Food IDs must be unique", ids.size, ids.toSet().size)

        val types = mobileList.map { it.itemType }.toSet()
        assertTrue(types.contains("DISH"))
        assertTrue(types.contains("RAW"))

        val normNames = mobileList.map { NutritionSearchHelper.normalize(it.name) }.toSet()
        assertTrue(normNames.contains("bun bo"))
        assertTrue(normNames.contains("pho ga"))
        assertTrue(normNames.contains("pho tai"))
        assertTrue(normNames.contains("uc ga song"))
    }

    private fun locateRepoFile(relPath: String): File {
        var dir: File? = File(".").canonicalFile
        repeat(6) {
            if (dir != null) {
                val candidate = File(dir, relPath)
                if (candidate.exists()) return candidate
                dir = dir!!.parentFile
            }
        }
        return File(relPath)
    }
}
