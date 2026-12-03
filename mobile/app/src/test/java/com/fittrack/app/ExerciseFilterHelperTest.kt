package com.fittrack.app.util

import com.fittrack.app.data.models.ExerciseDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseFilterHelperTest {

    private val sampleCatalog = listOf(
        ExerciseDto(
            id = "e1",
            name = "Barbell Bench Press",
            bodyPart = "chest",
            targetMuscle = "pectorals",
            secondaryMuscles = listOf("triceps", "delts"),
            equipment = "barbell"
        ),
        ExerciseDto(
            id = "e2",
            name = "Dumbbell Incline Press",
            bodyPart = "chest",
            targetMuscle = "pectorals",
            secondaryMuscles = listOf("anterior delts"),
            equipment = "dumbbell"
        ),
        ExerciseDto(
            id = "e3",
            name = "Bodyweight Push-up",
            bodyPart = "chest",
            targetMuscle = "pectorals",
            secondaryMuscles = listOf("triceps"),
            equipment = "body weight"
        ),
        ExerciseDto(
            id = "e4",
            name = "Pull-up",
            bodyPart = "back",
            targetMuscle = "lats",
            secondaryMuscles = listOf("biceps"),
            equipment = "body weight"
        )
    )

    @Test
    fun `taxonomy covers 19 equipment groups and 16 muscle groups`() {
        assertEquals(19, ExerciseFilterHelper.EQUIPMENT_TAXONOMY.size)
        assertEquals(16, ExerciseFilterHelper.MUSCLE_TAXONOMY.size)
    }

    @Test
    fun `OR within equipment group and AND across equipment plus muscle groups`() {
        val chestBarbellOrDb = ExerciseFilterHelper.filterExercises(
            exercises = sampleCatalog,
            query = "",
            selectedEquipments = setOf("Barbells", "Dumbbells"),
            selectedMuscles = setOf("Chest")
        )
        assertEquals(listOf("e1", "e2"), chestBarbellOrDb.map { it.id })
    }

    @Test
    fun `secondary muscles match muscle filter and multi-token search works`() {
        val tricepsHits = ExerciseFilterHelper.filterExercises(
            exercises = sampleCatalog,
            query = "",
            selectedEquipments = emptySet(),
            selectedMuscles = setOf("Triceps")
        )
        assertEquals(listOf("e1", "e3"), tricepsHits.map { it.id })

        val tokenHit = ExerciseFilterHelper.filterExercises(
            exercises = sampleCatalog,
            query = "bench barbell",
            selectedEquipments = emptySet(),
            selectedMuscles = emptySet()
        )
        assertEquals(listOf("e1"), tokenHit.map { it.id })
        assertTrue(ExerciseFilterHelper.normalizeEquipment("barbell", "Barbell Bench Press").contains("Bench"))
    }
}
