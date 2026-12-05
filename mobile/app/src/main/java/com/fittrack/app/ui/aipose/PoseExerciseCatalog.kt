package com.fittrack.app.ui.aipose

import com.fittrack.app.data.models.ExerciseDto

data class PoseExerciseOption(
    val key: String,
    val label: String,
    val hint: String,
    val keywords: List<String>
)

object PoseExerciseCatalog {
    val ALL: List<PoseExerciseOption> = listOf(
        PoseExerciseOption(
            key = "squat",
            label = "🏋️ Squat — Kiểm tra độ sâu & lưng",
            hint = "Đứng thẳng trước camera, thấy toàn thân trong khung hình.",
            keywords = listOf("squat")
        ),
        PoseExerciseOption(
            key = "pushup",
            label = "💪 Push-up (Hít đất) — Khuỷu tay & hông",
            hint = "Đặt camera nhìn từ bên cạnh để thấy rõ tay, vai và hông.",
            keywords = listOf("push up", "push-up", "pushup")
        ),
        PoseExerciseOption(
            key = "plank",
            label = "🧘 Plank — Đường thẳng vai-hông-gót",
            hint = "Đặt camera ngang tầm người từ bên hông.",
            keywords = listOf("plank")
        ),
        PoseExerciseOption(
            key = "lunge",
            label = "🦵 Lunge (Chùng chân) — Gối & thân trên",
            hint = "Quay nghiêng 45°–90°, thấy rõ hai chân và thân trên.",
            keywords = listOf("lunge")
        ),
        PoseExerciseOption(
            key = "glute_bridge",
            label = "🍑 Glute Bridge (Nâng hông) — Độ cao hông",
            hint = "Nằm ngửa ngang camera, thấy rõ vai, hông và gối.",
            keywords = listOf("glute bridge", "hip thrust")
        ),
        PoseExerciseOption(
            key = "jumping_jack",
            label = "⚡ Jumping Jack (Bật nhảy) — Tay & chân",
            hint = "Đứng chính diện và lùi xa để thấy cả tay giơ cao và chân.",
            keywords = listOf("jumping jack")
        ),
        PoseExerciseOption(
            key = "mountain_climber",
            label = "🧗 Mountain Climber (Leo núi) — Hông & gối",
            hint = "Quay ngang camera ở tư thế plank cao, thấy toàn thân.",
            keywords = listOf("mountain climber")
        ),
        PoseExerciseOption(
            key = "wall_sit",
            label = "🧱 Wall Sit (Ngồi tường) — Góc gối 90°",
            hint = "Quay ngang khi dựa lưng vào tường, thấy rõ hông, gối, cổ chân.",
            keywords = listOf("wall sit", "wall-sit")
        ),
        PoseExerciseOption(
            key = "bicep_curl",
            label = "💪 Bicep Curl (Cuốn tạ tay) — Khuỷu & đung đưa",
            hint = "Đứng hơi nghiêng hoặc chính diện, thấy rõ vai, khuỷu, cổ tay.",
            keywords = listOf("bicep curl", "hammer curl", "barbell curl", "dumbbell curl")
        ),
        PoseExerciseOption(
            key = "shoulder_press",
            label = "🙌 Shoulder Press (Đẩy vai) — Cân bằng hai tay",
            hint = "Đứng chính diện, chừa khoảng trống phía trên đầu.",
            keywords = listOf("shoulder press", "overhead press", "military press")
        ),
        PoseExerciseOption(
            key = "deadlift",
            label = "🏋️ Deadlift — Góc lưng & hông",
            hint = "Đứng ngang 90° so với camera để kiểm tra trục lưng.",
            keywords = listOf("deadlift")
        ),
        PoseExerciseOption(
            key = "situp",
            label = "🔥 Sit-up (Gập bụng) — Biên độ gập thân",
            hint = "Nằm nghiêng ngang camera, thấy đầu, vai, hông và gối.",
            keywords = listOf("sit up", "sit-up", "situp", "crunch")
        ),
        PoseExerciseOption(
            key = "lateral_raise",
            label = "🦅 Lateral Raise (Dang vai) — Độ cao khuỷu tay",
            hint = "Đứng chính diện, đảm bảo đủ chiều ngang hai sải tay.",
            keywords = listOf("lateral raise", "side raise")
        )
    )

    private val byKey = ALL.associateBy { it.key }

    fun findOption(key: String): PoseExerciseOption =
        byKey[key] ?: ALL.first()

    fun mapExerciseIds(items: List<ExerciseDto>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (ex in items) {
            val key = ex.poseRulesKey?.lowercase()?.removeSuffix("_v1")
            if (key != null && byKey.containsKey(key) && !map.containsKey(key)) {
                map[key] = ex.id
            }
        }
        for (ex in items) {
            val name = ex.name.lowercase()
            for (opt in ALL) {
                if (!map.containsKey(opt.key) && opt.keywords.any { name.contains(it) }) {
                    map[opt.key] = ex.id
                    break
                }
            }
        }
        return map
    }
}
