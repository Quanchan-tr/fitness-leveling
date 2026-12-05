package com.fittrack.app.data.session

import android.content.Context
import android.content.SharedPreferences
import com.fittrack.app.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class AppNotificationLocal(
    val id: String,
    val title: String,
    val message: String,
    val timeLabel: String,
    val category: String = "system", // "workout", "water", "metrics", "system"
    var read: Boolean = false
)

class SessionManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "fittrack_session_prefs"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_LEVEL = "user_level"
        private const val KEY_USER_XP = "user_xp"
        private const val KEY_USER_STREAK = "user_streak"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_USER_AVATAR_URL = "user_avatar_url"
        private const val KEY_BASE_URL = "base_url"

        // User Physical Metrics
        private const val KEY_USER_WEIGHT = "user_weight"
        private const val KEY_USER_HEIGHT = "user_height"
        private const val KEY_USER_GOAL = "user_goal"
        private const val KEY_USER_GENDER = "user_gender"
        private const val KEY_USER_BIRTH_DATE = "user_birth_date"
        private const val KEY_WATER_ML = "water_logged_ml"

        // Onboarding Temp Survey State
        private const val KEY_OB_GENDER = "ob_gender"
        private const val KEY_OB_BIRTH_DATE = "ob_birth_date"
        private const val KEY_OB_WEIGHT = "ob_weight"
        private const val KEY_OB_HEIGHT = "ob_height"
        private const val KEY_OB_GOAL = "ob_goal"
        private const val KEY_OB_EXPERIENCE = "ob_experience"
        private const val KEY_OB_FREQUENCY = "ob_frequency"
        private const val KEY_OB_WORKOUT_TIME = "ob_workout_time"
        private const val KEY_OB_FOCUS_MUSCLE = "ob_focus_muscle"
        private const val KEY_OB_EQUIPMENT = "ob_equipment"

        // Production API Base URL from BuildConfig
        val CLOUD_BASE_URL: String get() = BuildConfig.API_BASE_URL
        val DEFAULT_BASE_URL: String get() = CLOUD_BASE_URL

        const val KEY_FONT_SCALE = "app_font_scale"
        const val FONT_SCALE_SMALL = 0.9f
        const val FONT_SCALE_NORMAL = 1.0f
        const val FONT_SCALE_LARGE = 1.12f

        fun getSavedFontScale(context: Context): Float {
            val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            return normalizeFontScale(sp.getFloat(KEY_FONT_SCALE, FONT_SCALE_NORMAL))
        }

        private fun normalizeFontScale(value: Float): Float {
            return when {
                value <= 0.95f -> FONT_SCALE_SMALL
                value >= 1.06f -> FONT_SCALE_LARGE
                else -> FONT_SCALE_NORMAL
            }
        }

        @Volatile
        private var instance: SessionManager? = null

        fun getInstance(context: Context): SessionManager {
            return instance ?: synchronized(this) {
                instance ?: SessionManager(context.applicationContext).also { instance = it }
            }
        }
    }

    var authToken: String?
        get() = prefs.getString(KEY_AUTH_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_AUTH_TOKEN, value).apply()

    val isLoggedIn: Boolean
        get() = !authToken.isNullOrBlank()

    var userId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        set(value) = prefs.edit().putString(KEY_USER_ID, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "Hội viên FitTrack") ?: "Hội viên FitTrack"
        set(value) = prefs.edit().putString(KEY_USER_NAME, value).apply()

    var userEmail: String
        get() = prefs.getString(KEY_USER_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USER_EMAIL, value).apply()

    var userLevel: Int
        get() = prefs.getInt(KEY_USER_LEVEL, 1)
        set(value) = prefs.edit().putInt(KEY_USER_LEVEL, value).apply()

    var userXp: Int
        get() = prefs.getInt(KEY_USER_XP, 0)
        set(value) = prefs.edit().putInt(KEY_USER_XP, value).apply()

    var userStreak: Int
        get() = prefs.getInt(KEY_USER_STREAK, 0)
        set(value) = prefs.edit().putInt(KEY_USER_STREAK, value).apply()

    var userRole: String
        get() = prefs.getString(KEY_USER_ROLE, "user") ?: "user"
        set(value) = prefs.edit().putString(KEY_USER_ROLE, value).apply()

    var userAvatarUrl: String?
        get() = prefs.getString(KEY_USER_AVATAR_URL, null)
        set(value) = prefs.edit().putString(KEY_USER_AVATAR_URL, value).apply()

    val isAdmin: Boolean
        get() = userRole.equals("admin", ignoreCase = true)

    var userFollowersCount: Int
        get() = prefs.getInt("user_followers_count", 0)
        set(value) = prefs.edit().putInt("user_followers_count", value).apply()

    var userFollowingCount: Int
        get() = prefs.getInt("user_following_count", 0)
        set(value) = prefs.edit().putInt("user_following_count", value).apply()

    var userTotalWorkouts: Int
        get() = prefs.getInt("user_total_workouts", 0)
        set(value) = prefs.edit().putInt("user_total_workouts", value).apply()

    var baseUrl: String
        get() {
            val saved = prefs.getString(KEY_BASE_URL, null)
            return if (
                saved.isNullOrBlank() ||
                saved.contains("10.0.2.2") ||
                saved.contains("localhost") ||
                saved.contains("127.0.0.1") ||
                saved.contains("cloudapp.azure.com")
            ) {
                DEFAULT_BASE_URL
            } else {
                saved
            }
        }
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    var userWeight: Float
        get() = userWeightKg.toFloat()
        set(value) {
            userWeightKg = value.toDouble()
        }

    var userWeightKg: Double
        get() {
            val raw = prefs.getString("user_weight_exact", null)
            return raw?.toDoubleOrNull() ?: prefs.getFloat(KEY_USER_WEIGHT, 70.0f).toDouble()
        }
        set(value) {
            val rounded = kotlin.math.round(value * 10.0) / 10.0
            prefs.edit()
                .putString("user_weight_exact", String.format(Locale.US, "%.1f", rounded))
                .putFloat(KEY_USER_WEIGHT, rounded.toFloat())
                .apply()
        }

    var userHeight: Float
        get() = userHeightCm.toFloat()
        set(value) {
            userHeightCm = value.toDouble()
        }

    var userHeightCm: Double
        get() {
            val raw = prefs.getString("user_height_exact", null)
            return raw?.toDoubleOrNull() ?: prefs.getFloat(KEY_USER_HEIGHT, 175.0f).toDouble()
        }
        set(value) {
            val rounded = kotlin.math.round(value * 10.0) / 10.0
            prefs.edit()
                .putString("user_height_exact", String.format(Locale.US, "%.1f", rounded))
                .putFloat(KEY_USER_HEIGHT, rounded.toFloat())
                .apply()
        }

    var userGoal: String
        get() = prefs.getString(KEY_USER_GOAL, "Tăng cơ") ?: "Tăng cơ"
        set(value) = prefs.edit().putString(KEY_USER_GOAL, value).apply()

    var userGender: String
        get() = prefs.getString(KEY_USER_GENDER, "male") ?: "male"
        set(value) = prefs.edit().putString(KEY_USER_GENDER, value).apply()

    var userBirthDate: String
        get() = prefs.getString(KEY_USER_BIRTH_DATE, "1998-01-01") ?: "1998-01-01"
        set(value) = prefs.edit().putString(KEY_USER_BIRTH_DATE, value).apply()

    var waterLoggedMl: Int
        get() = prefs.getInt(KEY_WATER_ML, 0)
        set(value) = prefs.edit().putInt(KEY_WATER_ML, value).apply()

    fun addWater(ml: Int): Int {
        val total = waterLoggedMl + ml
        waterLoggedMl = total
        return total
    }

    // ── Onboarding Temporary Fields ──────────────────────────
    var obGender: String
        get() = prefs.getString(KEY_OB_GENDER, "male") ?: "male"
        set(value) = prefs.edit().putString(KEY_OB_GENDER, value).apply()

    var obBirthDate: String
        get() = prefs.getString(KEY_OB_BIRTH_DATE, "1998-05-15") ?: "1998-05-15"
        set(value) = prefs.edit().putString(KEY_OB_BIRTH_DATE, value).apply()

    var obWeight: Float
        get() = obWeightKg.toFloat()
        set(value) {
            obWeightKg = value.toDouble()
        }

    var obWeightKg: Double
        get() {
            val raw = prefs.getString("ob_weight_exact", null)
            return raw?.toDoubleOrNull() ?: prefs.getFloat(KEY_OB_WEIGHT, 70.0f).toDouble()
        }
        set(value) {
            val rounded = kotlin.math.round(value * 10.0) / 10.0
            prefs.edit()
                .putString("ob_weight_exact", String.format(Locale.US, "%.1f", rounded))
                .putFloat(KEY_OB_WEIGHT, rounded.toFloat())
                .apply()
        }

    var obHeight: Float
        get() = obHeightCm.toFloat()
        set(value) {
            obHeightCm = value.toDouble()
        }

    var obHeightCm: Double
        get() {
            val raw = prefs.getString("ob_height_exact", null)
            return raw?.toDoubleOrNull() ?: prefs.getFloat(KEY_OB_HEIGHT, 175.0f).toDouble()
        }
        set(value) {
            val rounded = kotlin.math.round(value * 10.0) / 10.0
            prefs.edit()
                .putString("ob_height_exact", String.format(Locale.US, "%.1f", rounded))
                .putFloat(KEY_OB_HEIGHT, rounded.toFloat())
                .apply()
        }

    var obGoal: String
        get() = prefs.getString(KEY_OB_GOAL, "gain_muscle") ?: "gain_muscle"
        set(value) = prefs.edit().putString(KEY_OB_GOAL, value).apply()

    var obExperience: String
        get() = prefs.getString(KEY_OB_EXPERIENCE, "intermediate") ?: "intermediate"
        set(value) = prefs.edit().putString(KEY_OB_EXPERIENCE, value).apply()

    var obFrequency: Int
        get() = prefs.getInt(KEY_OB_FREQUENCY, 4)
        set(value) = prefs.edit().putInt(KEY_OB_FREQUENCY, value).apply()

    var obWorkoutTime: Int
        get() = prefs.getInt(KEY_OB_WORKOUT_TIME, 60)
        set(value) = prefs.edit().putInt(KEY_OB_WORKOUT_TIME, value).apply()

    var obFocusMuscle: String
        get() = prefs.getString(KEY_OB_FOCUS_MUSCLE, "chest") ?: "chest"
        set(value) = prefs.edit().putString(KEY_OB_FOCUS_MUSCLE, value).apply()

    var obEquipment: String
        get() = prefs.getString(KEY_OB_EQUIPMENT, "full_gym") ?: "full_gym"
        set(value) = prefs.edit().putString(KEY_OB_EQUIPMENT, value).apply()

    var isWorkoutActive: Boolean
        get() = prefs.getBoolean("is_workout_active", false)
        set(value) = prefs.edit().putBoolean("is_workout_active", value).apply()

    var activeWorkoutName: String
        get() = prefs.getString("active_workout_name", "Buổi tập thể lực") ?: "Buổi tập thể lực"
        set(value) = prefs.edit().putString("active_workout_name", value).apply()

    // ── Nutrition Daily State & Reset ──────────────────────────
    var dailyNutritionDate: String
        get() = prefs.getString("daily_nutrition_date", "") ?: ""
        set(value) = prefs.edit().putString("daily_nutrition_date", value).apply()

    var loggedCalories: Int
        get() = prefs.getInt("logged_calories", 0)
        set(value) = prefs.edit().putInt("logged_calories", value).apply()

    var loggedProtein: Int
        get() = prefs.getInt("logged_protein", 0)
        set(value) = prefs.edit().putInt("logged_protein", value).apply()

    var loggedCarbs: Int
        get() = prefs.getInt("logged_carbs", 0)
        set(value) = prefs.edit().putInt("logged_carbs", value).apply()

    var loggedFat: Int
        get() = prefs.getInt("logged_fat", 0)
        set(value) = prefs.edit().putInt("logged_fat", value).apply()

    var nutritionHistoryRaw: String
        get() = prefs.getString("nutrition_history_raw", "") ?: ""
        set(value) = prefs.edit().putString("nutrition_history_raw", value).apply()

    fun checkAndResetDailyNutrition() {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val savedDate = dailyNutritionDate
        if (savedDate.isBlank()) {
            dailyNutritionDate = today
            return
        }
        if (savedDate != today) {
            // Archive previous day if calories > 0
            if (loggedCalories > 0) {
                val record = "$savedDate|$loggedCalories|$loggedProtein|$loggedCarbs|$loggedFat"
                val existing = nutritionHistoryRaw
                nutritionHistoryRaw = if (existing.isNotBlank()) "$record;$existing" else record
            }
            // Reset for the new day
            loggedCalories = 0
            loggedProtein = 0
            loggedCarbs = 0
            loggedFat = 0
            waterLoggedMl = 0
            dailyNutritionDate = today
        }
    }

    var isDarkMode: Boolean
        get() = prefs.getBoolean("is_dark_mode", false)
        set(value) = prefs.edit().putBoolean("is_dark_mode", value).apply()

    var appFontScale: Float
        get() = normalizeFontScale(prefs.getFloat(KEY_FONT_SCALE, FONT_SCALE_NORMAL))
        set(value) = prefs.edit().putFloat(KEY_FONT_SCALE, normalizeFontScale(value)).apply()

    fun getFontScaleLabel(): String = when (appFontScale) {
        FONT_SCALE_SMALL -> "Nhỏ (0.9x)"
        FONT_SCALE_LARGE -> "Lớn (1.12x)"
        else -> "Chuẩn (1.0x)"
    }

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notifications_enabled", true)
        set(value) = prefs.edit().putBoolean("notifications_enabled", value).apply()

    // ── Rest Timer Alarm & Sound Preferences ────────────────
    var restAlarmEnabled: Boolean
        get() = prefs.getBoolean("rest_alarm_enabled", true)
        set(value) = prefs.edit().putBoolean("rest_alarm_enabled", value).apply()

    var restVibrationEnabled: Boolean
        get() = prefs.getBoolean("rest_vibration_enabled", true)
        set(value) = prefs.edit().putBoolean("rest_vibration_enabled", value).apply()

    var defaultRestSeconds: Int
        get() = prefs.getInt("default_rest_seconds", 60).coerceIn(15, 300)
        set(value) = prefs.edit().putInt("default_rest_seconds", value.coerceIn(15, 300)).apply()

    var defaultBetweenExerciseRestSeconds: Int
        get() = prefs.getInt("default_between_exercise_rest_seconds", 90).coerceIn(15, 300)
        set(value) = prefs.edit().putInt("default_between_exercise_rest_seconds", value.coerceIn(15, 300)).apply()

    var cachedAvatarOutfitJson: String?
        get() = prefs.getString("cached_avatar_outfit_json", null)
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove("cached_avatar_outfit_json").apply()
            } else {
                prefs.edit().putString("cached_avatar_outfit_json", value).apply()
            }
        }

    var hiddenSuggestedAthleteIds: Set<String>
        get() = prefs.getStringSet("hidden_suggested_athlete_ids", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("hidden_suggested_athlete_ids", value).apply()

    fun saveCustomExerciseMediaPath(exerciseId: String, localPath: String?) {
        val key = "custom_exercise_media_$exerciseId"
        if (localPath.isNullOrBlank()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, localPath).apply()
        }
    }

    fun getCustomExerciseMediaPath(exerciseId: String): String? =
        prefs.getString("custom_exercise_media_$exerciseId", null)

    /** "PRESET_BELL", "PRESET_BEEP", "PRESET_CHIME", or "SYSTEM_URI" */
    var restRingtoneMode: String
        get() = prefs.getString("rest_ringtone_mode", "PRESET_BELL") ?: "PRESET_BELL"
        set(value) = prefs.edit().putString("rest_ringtone_mode", value).apply()

    var restRingtoneUri: String
        get() = prefs.getString("rest_ringtone_uri", "") ?: ""
        set(value) = prefs.edit().putString("rest_ringtone_uri", value).apply()

    var restRingtoneTitle: String
        get() = prefs.getString("rest_ringtone_title", "Chuông phòng tập (Mặc định)")
            ?: "Chuông phòng tập (Mặc định)"
        set(value) = prefs.edit().putString("rest_ringtone_title", value).apply()

    // ── Local Notification Center Store ──────────────────────
    fun getNotifications(): MutableList<AppNotificationLocal> {
        val json = prefs.getString("app_notifications_json", null)
        if (json.isNullOrBlank()) {
            return mutableListOf()
        }
        return try {
            val type = object : com.google.gson.reflect.TypeToken<MutableList<AppNotificationLocal>>() {}.type
            gson.fromJson(json, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun saveNotifications(list: List<AppNotificationLocal>) {
        prefs.edit().putString("app_notifications_json", gson.toJson(list.take(30))).apply()
    }

    fun pushNotification(title: String, message: String, category: String = "system") {
        if (!notificationsEnabled) return
        val current = getNotifications()
        val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        current.add(
            0,
            AppNotificationLocal(
                id = UUID.randomUUID().toString(),
                title = title,
                message = message,
                timeLabel = timeLabel,
                category = category,
                read = false
            )
        )
        saveNotifications(current)
    }

    fun markNotificationRead(id: String) {
        val current = getNotifications()
        var changed = false
        current.forEach {
            if (it.id == id && !it.read) {
                it.read = true
                changed = true
            }
        }
        if (changed) saveNotifications(current)
    }

    fun deleteNotificationsByIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        val current = getNotifications().filterNot { it.id in ids }
        saveNotifications(current)
    }

    fun markAllNotificationsRead() {
        val current = getNotifications()
        if (current.isEmpty()) return
        current.forEach { it.read = true }
        saveNotifications(current)
    }

    fun clearNotifications() {
        prefs.edit()
            .putString("app_notifications_json", "[]")
            .putBoolean("app_notifications_seeded", true)
            .apply()
    }

    fun unreadNotificationsCount(): Int = getNotifications().count { !it.read }

    // ── Routine Exercises Local Persistence ────────
    private val gson = com.google.gson.Gson()

    fun getRoutineExercises(routineId: String): MutableList<com.fittrack.app.data.models.RoutineExerciseLocal> {
        if (routineId.isBlank()) return mutableListOf()
        val json = prefs.getString("routine_exercises_$routineId", null) ?: return mutableListOf()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<MutableList<com.fittrack.app.data.models.RoutineExerciseLocal>>() {}.type
            gson.fromJson(json, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveRoutineExercises(routineId: String, exercises: List<com.fittrack.app.data.models.RoutineExerciseLocal>) {
        if (routineId.isBlank()) return
        prefs.edit().putString("routine_exercises_$routineId", gson.toJson(exercises)).apply()
    }

    fun getUserRoutinesList(): List<com.fittrack.app.data.models.WorkoutRoutineDto> {
        val json = prefs.getString("cached_user_routines_json", null) ?: return emptyList()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<List<com.fittrack.app.data.models.WorkoutRoutineDto>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveUserRoutines(routines: List<com.fittrack.app.data.models.WorkoutRoutineDto>) {
        prefs.edit().putString("cached_user_routines_json", gson.toJson(routines)).apply()
    }

    fun getSavedCombos(): MutableList<com.fittrack.app.data.models.SavedComboLocal> {
        val json = prefs.getString("saved_combos_json", null) ?: return mutableListOf()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<MutableList<com.fittrack.app.data.models.SavedComboLocal>>() {}.type
            gson.fromJson(json, type) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveSavedCombos(combos: List<com.fittrack.app.data.models.SavedComboLocal>) {
        prefs.edit().putString("saved_combos_json", gson.toJson(combos)).apply()
    }

    fun getHiddenMetricIds(): MutableSet<String> {
        return prefs.getStringSet("hidden_metric_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun hideMetricId(id: String) {
        val next = getHiddenMetricIds()
        next.add(id)
        prefs.edit().putStringSet("hidden_metric_ids", next).apply()
    }

    fun saveBodyCircumferences(
        chestCm: Float?,
        waistCm: Float?,
        armCm: Float?,
        thighCm: Float?,
        updatedDate: String
    ) {
        val map = mapOf(
            "chest" to chestCm,
            "waist" to waistCm,
            "arm" to armCm,
            "thigh" to thighCm,
            "date" to updatedDate
        )
        prefs.edit().putString("body_circumferences_json", com.google.gson.Gson().toJson(map)).apply()
    }

    fun getBodyCircumferences(): Map<String, String> {
        val raw = prefs.getString("body_circumferences_json", null) ?: return emptyMap()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<Map<String, Any?>>() {}.type
            val map = com.google.gson.Gson().fromJson<Map<String, Any?>>(raw, type) ?: emptyMap()
            map.mapNotNull { (k, v) -> if (v != null) k to v.toString() else null }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    // Weekly routine schedule preferences (Day -> Routine title list)
    fun getScheduleForDay(dayKey: String): List<String> {
        val normalizedKey = dayKey.uppercase(Locale.US)
        val raw = prefs.getString("weekly_schedule_$normalizedKey", null) ?: return emptyList()
        return if (raw.isBlank()) emptyList() else raw.split(";;").filter { it.isNotBlank() }
    }

    fun setScheduleForDay(dayKey: String, routines: List<String>) {
        val normalizedKey = dayKey.uppercase(Locale.US)
        val raw = routines.filter { it.isNotBlank() }.joinToString(";;")
        prefs.edit().putString("weekly_schedule_$normalizedKey", raw).apply()
    }

    fun saveUserSession(
        token: String,
        id: String,
        name: String,
        email: String,
        level: Int = 1,
        xp: Int = 0,
        streak: Int = 0,
        role: String? = null
    ) {
        val editor = prefs.edit()
            .putString(KEY_AUTH_TOKEN, token)
            .putString(KEY_USER_ID, id)
            .putString(KEY_USER_NAME, name)
            .putString(KEY_USER_EMAIL, email)
            .putInt(KEY_USER_LEVEL, level)
            .putInt(KEY_USER_XP, xp)
            .putInt(KEY_USER_STREAK, streak)
        if (!role.isNullOrBlank()) {
            editor.putString(KEY_USER_ROLE, role)
        }
        editor.apply()
    }

    fun hydrateFromUserDto(user: com.fittrack.app.data.models.UserDto) {
        userName = user.name
        userEmail = user.email
        userLevel = user.level
        userXp = user.xp
        userStreak = user.currentStreak
        if (!user.role.isNullOrBlank()) userRole = user.role
        userAvatarUrl = user.avatarUrl?.takeIf { it.isNotBlank() }
        if (!user.gender.isNullOrBlank()) userGender = user.gender
        if (!user.birthDate.isNullOrBlank()) userBirthDate = user.birthDate
        if (!user.goal.isNullOrBlank()) {
            userGoal = com.fittrack.app.ui.onboarding.OnboardingInputValidator.normalizeGoalForApi(user.goal)
        }
        user.weightKg?.takeIf { it > 0.0 }?.let { userWeightKg = it }
        user.heightCm?.takeIf { it > 0.0 }?.let { userHeightCm = it }
    }

    fun hydrateFromUserProfile(me: com.fittrack.app.data.models.UserProfileDto) {
        userId = me.id
        userName = me.name
        userEmail = me.email
        if (!me.role.isNullOrBlank()) userRole = me.role
        userAvatarUrl = me.avatarUrl?.takeIf { it.isNotBlank() }
        if (!me.gender.isNullOrBlank()) userGender = me.gender
        if (!me.birthDate.isNullOrBlank()) userBirthDate = me.birthDate
        if (!me.goal.isNullOrBlank()) {
            userGoal = com.fittrack.app.ui.onboarding.OnboardingInputValidator.normalizeGoalForApi(me.goal)
        }
        me.weightKg?.takeIf { it > 0.0 }?.let { userWeightKg = it }
        me.heightCm?.takeIf { it > 0.0 }?.let { userHeightCm = it }
        val gam = me.gamification
        userLevel = gam?.level ?: me.level ?: userLevel
        userXp = gam?.xp ?: me.xp ?: userXp
        userStreak = gam?.currentStreak ?: me.currentStreak ?: userStreak
    }

    fun clearSession() {
        val editor = prefs.edit()
        val preserved = setOf(KEY_BASE_URL, "is_dark_mode", KEY_FONT_SCALE)
        for (key in prefs.all.keys) {
            if (key !in preserved) {
                editor.remove(key)
            }
        }
        editor.apply()
    }
}
