package com.fittrack.app

import com.fittrack.app.data.models.ApiResponse
import com.fittrack.app.data.models.AuthStatsData
import com.fittrack.app.data.models.BodyMetricDto
import com.fittrack.app.data.models.CompleteWorkoutLogData
import com.fittrack.app.ui.onboarding.OnboardingInputValidator
import com.fittrack.app.util.ApiErrorParser
import com.fittrack.app.util.ExerciseFilterHelper
import com.fittrack.app.util.FoodCategoryMapper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractDtosAndErrorParserTest {

    private val gson = Gson()

    @Test
    fun `completeWorkoutLog deserializes log and gamification xp_earned cleanly`() {
        val raw = """
            {
              "data": {
                "log": { "id": "log-1", "user_id": "u-1", "log_date": "2026-11-30", "duration_sec": 1800 },
                "gamification": { "level": 2, "xp": 150, "xp_earned": 105, "current_streak": 3 },
                "message": "Workout completed!"
              }
            }
        """.trimIndent()
        val type = object : TypeToken<ApiResponse<CompleteWorkoutLogData>>() {}.type
        val parsed: ApiResponse<CompleteWorkoutLogData> = gson.fromJson(raw, type)
        assertEquals(1800, parsed.data?.log?.durationSec)
        assertEquals(105, parsed.data?.gamification?.xpEarned)
        assertEquals(150, parsed.data?.gamification?.xp)
    }

    @Test
    fun `bodyMetric and authStats B1 and B2 payloads deserialize all fields`() {
        val metricJson = """
            {"id":"m1","weight_kg":68.5,"chest_cm":96.5,"waist_cm":77.0,"arm_cm":35.5,"thigh_cm":55.0,"hip_cm":94.0,"log_date":"2026-11-30"}
        """.trimIndent()
        val metric = gson.fromJson(metricJson, BodyMetricDto::class.java)
        assertEquals(96.5, metric.chestCm ?: 0.0, 0.01)
        assertEquals(94.0, metric.hipCm ?: 0.0, 0.01)

        val statsJson = """
            {
              "social_stats": {"followers_count": 4, "following_count": 7, "posts_count": 2},
              "workout_stats": {"total_workouts": 12, "total_reps": 800, "total_volume_kg": 15200.5, "total_duration_min": 410},
              "weekly_breakdown": [{"week_start":"2026-11-23","week_end":"2026-11-29","workouts_count":3,"total_reps":200,"total_volume_kg":4000.0,"total_duration_min":110}]
            }
        """.trimIndent()
        val stats = gson.fromJson(statsJson, AuthStatsData::class.java)
        assertEquals(4, stats.socialStats.followersCount)
        assertEquals(410, stats.workoutStats.totalDurationMin)
        assertEquals(1, stats.weeklyBreakdown.size)
    }

    @Test
    fun `ApiErrorParser reads both standard error envelope and Laravel errors object`() {
        val stdJson = """{"error":{"code":"VALIDATION_ERROR","message":"Email không hợp lệ","details":{"email":["Email đã được sử dụng."]}}}"""
        assertEquals("Email đã được sử dụng.", ApiErrorParser.parseErrorJson(stdJson, "Fallback"))

        val laravelJson = """{"message":"The given data was invalid.","errors":{"password":["Mật khẩu tối thiểu 8 ký tự."]}}"""
        assertEquals("Mật khẩu tối thiểu 8 ký tự.", ApiErrorParser.parseErrorJson(laravelJson, "Fallback"))
        assertEquals("Fallback", ApiErrorParser.parseErrorJson("not json", "Fallback"))
    }

    @Test
    fun `FoodCategoryMapper, equipment sanitizer, and Lower Back muscle normalization work cleanly`() {
        assertNull(FoodCategoryMapper.toServerCategory("ALL"))
        assertEquals("Thịt", FoodCategoryMapper.toServerCategory("PROTEIN"))
        assertEquals("Cơm", FoodCategoryMapper.toServerCategory("CARB"))
        assertEquals("Rau củ", FoodCategoryMapper.toServerCategory("VEGGIE"))
        assertEquals("Sữa & chế phẩm", FoodCategoryMapper.toServerCategory("WHEY"))

        val truncated = OnboardingInputValidator.normalizeEquipmentForApi(
            "dumbbell,barbell,kettlebell,pull_up_bar,squat_rack,flat_bench"
        )
        assertTrue(truncated.length <= 50)
        assertFalse(truncated.contains("flat_ben"))
        assertFalse(truncated.endsWith(","))

        assertEquals(listOf("Lower Back"), ExerciseFilterHelper.normalizeMuscleToken("lưng dưới"))
    }
}
