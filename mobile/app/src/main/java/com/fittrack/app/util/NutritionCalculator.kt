package com.fittrack.app.util

import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

data class NutritionTargets(
    val calories: Int,
    val proteinGrams: Int,
    val carbsGrams: Int,
    val fatGrams: Int
)

data class ScaledMacros(
    val calories: Int,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double
)

object NutritionCalculator {

    fun parseAgeYears(birthDate: String?): Int {
        if (birthDate.isNullOrBlank()) return 25
        val yearStr = birthDate.trim().take(4)
        val birthYear = yearStr.toIntOrNull() ?: return 25
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        return (currentYear - birthYear).coerceIn(14, 90)
    }

    fun calculateDailyTargets(
        weightKg: Double,
        heightCm: Double,
        ageYears: Int,
        gender: String,
        goal: String,
        workoutsPerWeek: Int = 3
    ): NutritionTargets {
        val w = weightKg.coerceIn(30.0, 220.0)
        val h = heightCm.coerceIn(120.0, 230.0)
        val age = ageYears.coerceIn(14, 90)

        val genderOffset = if (gender.equals("female", ignoreCase = true)) -161.0 else 5.0
        val bmr = (10.0 * w) + (6.25 * h) - (5.0 * age) + genderOffset

        val activityMultiplier = when {
            workoutsPerWeek <= 1 -> 1.25
            workoutsPerWeek <= 3 -> 1.375
            workoutsPerWeek <= 5 -> 1.55
            else -> 1.725
        }
        val tdee = bmr * activityMultiplier

        val normGoal = goal.trim().lowercase(Locale.ROOT)
        val targetCalories = when {
            normGoal.contains("lose") || normGoal.contains("fat") || normGoal.contains("giảm") ->
                (tdee - 450.0).roundToInt().coerceAtLeast(1200)
            normGoal.contains("gain") || normGoal.contains("muscle") || normGoal.contains("tăng") ->
                (tdee + 300.0).roundToInt().coerceAtLeast(1500)
            else -> tdee.roundToInt().coerceAtLeast(1400)
        }

        val proteinFactor = when {
            normGoal.contains("lose") || normGoal.contains("fat") || normGoal.contains("giảm") -> 2.0
            normGoal.contains("gain") || normGoal.contains("muscle") || normGoal.contains("tăng") -> 2.0
            else -> 1.6
        }
        val proteinGrams = (w * proteinFactor).roundToInt().coerceIn(50, 260)
        val fatGrams = ((targetCalories * 0.25) / 9.0).roundToInt().coerceAtLeast(35)
        val remainingCal = targetCalories - (proteinGrams * 4) - (fatGrams * 9)
        val carbsGrams = (remainingCal / 4.0).roundToInt().coerceAtLeast(50)

        return NutritionTargets(
            calories = targetCalories,
            proteinGrams = proteinGrams,
            carbsGrams = carbsGrams,
            fatGrams = fatGrams
        )
    }

    fun scaleMacros(
        calories: Int,
        protein: Double,
        carbs: Double,
        fat: Double,
        multiplier: Double
    ): ScaledMacros {
        val m = multiplier.coerceIn(0.1, 10.0)
        return ScaledMacros(
            calories = (calories * m).roundToInt(),
            proteinGrams = ((protein * m) * 10.0).roundToInt() / 10.0,
            carbsGrams = ((carbs * m) * 10.0).roundToInt() / 10.0,
            fatGrams = ((fat * m) * 10.0).roundToInt() / 10.0
        )
    }
}
