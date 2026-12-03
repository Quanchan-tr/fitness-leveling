package com.fittrack.app.util

import java.util.Locale

object WorkoutExerciseHelper {

    private val WEIGHTED_EQUIPMENTS = listOf(
        "barbell", "dumbbell", "kettlebell", "cable", "machine",
        "smith", "ez bar", "trap bar", "medicine ball", "weight plate",
        "resistance band", "tạ đòn", "tạ đơn", "tạ ấm", "dây kéo", "máy"
    )

    private val BODYWEIGHT_EQUIPMENTS = listOf(
        "bodyweight", "body weight", "body only", "none",
        "trọng lượng cơ thể", "không dụng cụ", "tự do"
    )

    private val BODYWEIGHT_NAMES = listOf(
        "push-up", "push up", "pushup", "hít đất",
        "pull-up", "pull up", "pullup", "chin-up", "chin up", "kéo xà", "hít xà",
        "plank", "burpee", "crunch", "sit-up", "sit up", "gập bụng",
        "jumping jack", "mountain climber", "muscle-up", "muscle up",
        "pistol squat", "handstand", "hollow hold", "v-up", "superman"
    )

    fun isBodyweightExercise(equipment: String?, name: String?): Boolean {
        val eq = equipment.orEmpty().trim().lowercase(Locale.ROOT)
        val n = name.orEmpty().trim().lowercase(Locale.ROOT)

        if (WEIGHTED_EQUIPMENTS.any { n.contains(it) }) return false
        if (eq.isNotBlank()) {
            if (BODYWEIGHT_EQUIPMENTS.any { eq == it || eq.contains(it) }) return true
            if (WEIGHTED_EQUIPMENTS.any { eq.contains(it) }) return false
        }
        return BODYWEIGHT_NAMES.any { n.contains(it) }
    }
}
