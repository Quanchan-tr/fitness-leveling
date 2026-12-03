package com.fittrack.app.util

import com.fittrack.app.data.models.ExerciseDto
import java.util.Locale

/**
 * Normalizes exercise taxonomy (19 equipment groups, 16 muscle groups) and executes
 * multi-select OR-within-group / AND-across-group filtering plus keyword search.
 */
object ExerciseFilterHelper {

    val EQUIPMENT_TAXONOMY: List<String> = listOf(
        "Bodyweight",
        "Dumbbells",
        "Barbells",
        "Kettlebells",
        "Resistance Bands",
        "Cable Machine",
        "Weight Machines",
        "Smith Machine",
        "Bench",
        "Pull-up Bar",
        "Dip Bar",
        "Gymnastic Rings",
        "Suspension Trainer",
        "Landmine",
        "Medicine Ball",
        "Stability Ball",
        "Foam Roller",
        "Parallettes",
        "Exercise Mat"
    )

    val MUSCLE_TAXONOMY: List<String> = listOf(
        "Chest",
        "Back",
        "Shoulders",
        "Biceps",
        "Triceps",
        "Forearms",
        "Abs",
        "Obliques",
        "Lower Back",
        "Glutes",
        "Quadriceps",
        "Hamstrings",
        "Calves",
        "Hip Flexors",
        "Adductors",
        "Abductors"
    )

    fun normalizeEquipment(rawEquipment: String?, exerciseName: String = ""): Set<String> {
        val raw = rawEquipment?.trim()?.lowercase(Locale.US).orEmpty()
        val name = exerciseName.trim().lowercase(Locale.US)
        val out = linkedSetOf<String>()

        when {
            raw.contains("body weight") || raw == "bodyweight" -> out.add("Bodyweight")
            raw.contains("dumbbell") -> out.add("Dumbbells")
            raw.contains("barbell") || raw.contains("trap bar") -> out.add("Barbells")
            raw.contains("kettlebell") -> out.add("Kettlebells")
            raw.contains("band") -> out.add("Resistance Bands")
            raw.contains("cable") || raw == "rope" -> out.add("Cable Machine")
            raw.contains("smith") -> out.add("Smith Machine")
            raw.contains("medicine ball") -> out.add("Medicine Ball")
            raw.contains("stability ball") || raw.contains("bosu") -> out.add("Stability Ball")
            raw.contains("foam") || raw == "roller" || raw.contains("wheel roller") -> out.add("Foam Roller")
            raw.contains("pull-up") || raw.contains("pull up") -> out.add("Pull-up Bar")
            raw.contains("dip") -> out.add("Dip Bar")
            raw.contains("ring") -> out.add("Gymnastic Rings")
            raw.contains("suspension") || raw.contains("trx") -> out.add("Suspension Trainer")
            raw.contains("landmine") -> out.add("Landmine")
            raw.contains("parallette") -> out.add("Parallettes")
            raw.contains("mat") -> out.add("Exercise Mat")
            raw.contains("bench") -> out.add("Bench")
            raw.contains("machine") || raw == "assisted" || raw == "weighted" ||
                raw == "hammer" || raw.contains("ergometer") -> out.add("Weight Machines")
            raw.isNotBlank() -> out.add(rawEquipment!!.trim())
        }

        // Secondary name inference for accessories commonly omitted as primary equipment
        if (name.contains("bench") && !out.contains("Bench")) out.add("Bench")
        if (name.contains("pull-up") || name.contains("pull up") || name.contains("chin-up") || name.contains("chin up")) {
            out.add("Pull-up Bar")
        }
        if (name.contains("dip ") || name.endsWith(" dips") || name.contains("dip bar")) out.add("Dip Bar")
        if (name.contains("ring ")) out.add("Gymnastic Rings")
        if (name.contains("suspension") || name.contains("trx")) out.add("Suspension Trainer")
        if (name.contains("landmine")) out.add("Landmine")
        if (name.contains("parallette")) out.add("Parallettes")
        if (name.contains("foam roll")) out.add("Foam Roller")

        return out
    }

    fun normalizeMuscleToken(rawMuscle: String?): List<String> {
        val m = rawMuscle?.trim()?.lowercase(Locale.US).orEmpty()
        if (m.isEmpty()) return emptyList()
        return when {
            m.contains("pectoral") || m == "chest" || m.contains("ngực") -> listOf("Chest")
            m.contains("lower back") || m == "spine" || m.contains("erector") || m.contains("lưng dưới") -> listOf("Lower Back")
            m.contains("lat") || m.contains("upper back") || m.contains("rhomboid") ||
                m.contains("trap") || m.contains("levator") || m == "back" || m.contains("lưng") -> listOf("Back")
            m.contains("delt") || m.contains("shoulder") || m.contains("rotator") || m.contains("vai") -> listOf("Shoulders")
            m.contains("bicep") || m.contains("tay trước") -> listOf("Biceps")
            m.contains("tricep") || m.contains("tay sau") -> listOf("Triceps")
            m.contains("forearm") || m.contains("wrist") || m.contains("lower arms") || m.contains("cẳng tay") -> listOf("Forearms")
            m.contains("oblique") -> listOf("Obliques")
            m.contains("abs") || m.contains("abdom") || m == "core" || m == "waist" ||
                m.contains("serratus") || m.contains("bụng") -> listOf("Abs")
            m.contains("glute") || m.contains("mông") -> listOf("Glutes")
            m.contains("quad") -> listOf("Quadriceps")
            m.contains("hamstring") -> listOf("Hamstrings")
            m.contains("calv") || m.contains("soleus") || m.contains("lower legs") || m.contains("bắp chân") -> listOf("Calves")
            m.contains("hip flexor") -> listOf("Hip Flexors")
            m.contains("adductor") -> listOf("Adductors")
            m.contains("abductor") -> listOf("Abductors")
            m.contains("upper legs") || m.contains("chân") -> listOf("Quadriceps", "Hamstrings")
            m.contains("upper arms") -> listOf("Biceps", "Triceps")
            else -> emptyList()
        }
    }

    fun extractPrimaryMuscles(ex: ExerciseDto): Set<String> {
        val result = linkedSetOf<String>()
        listOf(ex.targetMuscle, ex.muscleGroup, ex.bodyPart, ex.category).forEach { raw ->
            result.addAll(normalizeMuscleToken(raw))
        }
        return result
    }

    fun extractSecondaryMuscles(ex: ExerciseDto): Set<String> {
        val result = linkedSetOf<String>()
        ex.secondaryMuscles?.forEach { raw ->
            result.addAll(normalizeMuscleToken(raw))
        }
        return result
    }

    fun filterExercises(
        exercises: List<ExerciseDto>,
        query: String,
        selectedEquipments: Set<String>,
        selectedMuscles: Set<String>
    ): List<ExerciseDto> {
        val q = query.trim().lowercase(Locale.US)
        val tokens = if (q.isEmpty()) emptyList() else q.split(Regex("\\s+")).filter { it.isNotEmpty() }

        return exercises.filter { ex ->
            val equipGroups = normalizeEquipment(ex.equipment, ex.name)
            val primaryMuscles = extractPrimaryMuscles(ex)
            val secondaryMuscles = extractSecondaryMuscles(ex)
            val allMuscles = primaryMuscles + secondaryMuscles

            val matchesEquip = selectedEquipments.isEmpty() ||
                selectedEquipments.any { sel -> equipGroups.any { it.equals(sel, ignoreCase = true) } }

            val matchesMuscle = selectedMuscles.isEmpty() ||
                selectedMuscles.any { sel -> allMuscles.any { it.equals(sel, ignoreCase = true) } }

            val matchesQuery = if (tokens.isEmpty()) {
                true
            } else {
                val searchable = buildString {
                    append(ex.name.lowercase(Locale.US)).append(' ')
                    append(ex.equipment?.lowercase(Locale.US).orEmpty()).append(' ')
                    append(equipGroups.joinToString(" ").lowercase(Locale.US)).append(' ')
                    append(ex.targetMuscle?.lowercase(Locale.US).orEmpty()).append(' ')
                    append(ex.muscleGroup?.lowercase(Locale.US).orEmpty()).append(' ')
                    append(ex.bodyPart?.lowercase(Locale.US).orEmpty()).append(' ')
                    append(allMuscles.joinToString(" ").lowercase(Locale.US))
                }
                tokens.all { searchable.contains(it) }
            }

            matchesEquip && matchesMuscle && matchesQuery
        }
    }

    fun displayPrimaryMuscle(ex: ExerciseDto): String {
        val normalized = extractPrimaryMuscles(ex)
        if (normalized.isNotEmpty()) return normalized.first()
        return ex.targetMuscle?.takeIf { it.isNotBlank() }
            ?: ex.bodyPart?.takeIf { it.isNotBlank() }
            ?: "General"
    }

    fun displayEquipment(ex: ExerciseDto): String {
        val normalized = normalizeEquipment(ex.equipment, ex.name)
        if (normalized.isNotEmpty()) return normalized.first()
        return ex.equipment?.takeIf { it.isNotBlank() } ?: "Bodyweight"
    }
}
