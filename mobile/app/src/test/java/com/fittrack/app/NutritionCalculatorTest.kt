package com.fittrack.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionCalculatorTest {

    @Test
    fun `calculateDailyTargets differs cleanly across goals`() {
        val lose = NutritionCalculator.calculateDailyTargets(
            weightKg = 75.0,
            heightCm = 175.0,
            ageYears = 25,
            gender = "male",
            goal = "lose_weight",
            workoutsPerWeek = 4
        )
        val maintain = NutritionCalculator.calculateDailyTargets(
            weightKg = 75.0,
            heightCm = 175.0,
            ageYears = 25,
            gender = "male",
            goal = "maintain",
            workoutsPerWeek = 4
        )
        val gain = NutritionCalculator.calculateDailyTargets(
            weightKg = 75.0,
            heightCm = 175.0,
            ageYears = 25,
            gender = "male",
            goal = "gain_muscle",
            workoutsPerWeek = 4
        )

        assertTrue(lose.calories < maintain.calories)
        assertTrue(maintain.calories < gain.calories)
        assertTrue(lose.proteinGrams >= 140)
        assertTrue(gain.carbsGrams > lose.carbsGrams)
    }

    @Test
    fun `scaleMacros multiplies portion between 1_0x and 2_0x accurately`() {
        val scaled15 = NutritionCalculator.scaleMacros(
            calories = 400,
            protein = 32.0,
            carbs = 40.0,
            fat = 10.0,
            multiplier = 1.5
        )
        assertEquals(600, scaled15.calories)
        assertEquals(48.0, scaled15.proteinGrams, 0.01)
        assertEquals(60.0, scaled15.carbsGrams, 0.01)
        assertEquals(15.0, scaled15.fatGrams, 0.01)
    }
}
