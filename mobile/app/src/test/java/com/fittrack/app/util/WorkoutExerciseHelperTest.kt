package com.fittrack.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutExerciseHelperTest {

    @Test
    fun `detects bodyweight equipment explicitly`() {
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise("Bodyweight", "Push-Up"))
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise("Trọng lượng cơ thể", "Hít đất"))
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise("none", "Plank"))
    }

    @Test
    fun `detects classic calisthenics names when equipment blank`() {
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise("", "Pull-Up"))
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise(null, "Mountain Climber"))
        assertTrue(WorkoutExerciseHelper.isBodyweightExercise("", "Burpee"))
    }

    @Test
    fun `treats barbell dumbbell cable and machine exercises as weighted`() {
        assertFalse(WorkoutExerciseHelper.isBodyweightExercise("Barbell", "Bench Press"))
        assertFalse(WorkoutExerciseHelper.isBodyweightExercise("Dumbbell", "Dumbbell Lunge"))
        assertFalse(WorkoutExerciseHelper.isBodyweightExercise("Machine", "Leg Press"))
        assertFalse(WorkoutExerciseHelper.isBodyweightExercise("", "Barbell Squat"))
        assertFalse(WorkoutExerciseHelper.isBodyweightExercise("Kettlebell", "Kettlebell Swing"))
    }
}
