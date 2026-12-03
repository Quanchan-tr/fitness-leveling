package com.fittrack.app

import com.fittrack.app.data.models.ApplyAiScheduleRequest
import com.fittrack.app.data.models.ApplyAiScheduleRoutineItem
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.util.AiScheduleHelper
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineExtractionAndAiScheduleTest {

    @Test
    fun `extractRoutineExercises preserves null sets, note, and snake or camelCase keys`() {
        val routineData: Map<String, Any> = mapOf(
            "is_rest_day" to false,
            "exercises" to listOf(
                mapOf(
                    "exerciseId" to "ex-1",
                    "name" to "Barbell Bench Press",
                    "note" to "Giữ khuỷu tay 45 độ",
                    "restSeconds" to 90,
                    "sets" to listOf(
                        mapOf("setNumber" to 1, "weightKg" to null, "reps" to null),
                        mapOf("set_number" to 2, "weight_kg" to 60.5, "reps" to 8)
                    )
                )
            )
        )

        val parsed = extractRoutineExercises(routineData)
        assertEquals(1, parsed.size)
        val ex = parsed.first()
        assertEquals("ex-1", ex.exerciseId)
        assertEquals("Giữ khuỷu tay 45 độ", ex.note)
        assertEquals(90, ex.restSeconds)
        assertEquals(2, ex.sets.size)
        assertNull("Unentered weightKg must stay null, not coerce to 0f", ex.sets[0].weightKg)
        assertNull("Unentered reps must stay null, not coerce to 10", ex.sets[0].reps)
        assertEquals(2, ex.sets[1].setNumber)
        assertEquals(60.5f, ex.sets[1].weightKg)
        assertEquals(8, ex.sets[1].reps)
    }

    @Test
    fun `AiScheduleHelper maps UI keys and numeric ISO days to canonical Laravel weekdays`() {
        assertEquals("monday", AiScheduleHelper.dayKeyToServerDay("T2"))
        assertEquals("wednesday", AiScheduleHelper.dayKeyToServerDay("T4"))
        assertEquals("sunday", AiScheduleHelper.dayKeyToServerDay("CN"))

        assertEquals("monday", AiScheduleHelper.normalizeToServerDay("1"))
        assertEquals("thursday", AiScheduleHelper.normalizeToServerDay("thu"))
        assertEquals("sunday", AiScheduleHelper.normalizeToServerDay("SUNDAY"))
        assertNull(AiScheduleHelper.normalizeToServerDay("unknown"))

        val json = Gson().toJson(
            ApplyAiScheduleRequest(
                conflictStrategy = "overwrite",
                routines = listOf(
                    ApplyAiScheduleRoutineItem(
                        title = "AI Push",
                        scheduleDays = listOf(AiScheduleHelper.dayKeyToServerDay("T2"))
                    )
                )
            )
        )
        assertTrue(json.contains("\"schedule_days\":[\"monday\"]"))
        assertTrue(json.contains("\"conflict_strategy\":\"overwrite\""))
    }
}
