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
        get() = prefs.getFloat(KEY_USER_WEIGHT, 70.0f)
        set(value) = prefs.edit().putFloat(KEY_USER_WEIGHT, value).apply()

    var userHeight: Float
        get() = prefs.getFloat(KEY_USER_HEIGHT, 175.0f)
        set(value) = prefs.edit().putFloat(KEY_USER_HEIGHT, value).apply()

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
        get() = prefs.getFloat(KEY_OB_WEIGHT, 70.0f)
        set(value) = prefs.edit().putFloat(KEY_OB_WEIGHT, value).apply()

    var obHeight: Float
        get() = prefs.getFloat(KEY_OB_HEIGHT, 175.0f)
        set(value) = prefs.edit().putFloat(KEY_OB_HEIGHT, value).apply()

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
        val seeded = prefs.getBoolean("app_notifications_seeded", false)
        if (json.isNullOrBlank()) {
            if (!seeded) {
                val initial = mutableListOf(
                    AppNotificationLocal(
                        id = UUID.randomUUID().toString(),
                        title = "Sẵn sàng buổi tập hôm nay",
                        message = "Mở mục Luyện tập để chọn lịch hoặc khởi chạy buổi tập trực tiếp.",
                        timeLabel = "Hôm nay",
                        category = "workout",
                        read = false
                    ),
                    AppNotificationLocal(
                        id = UUID.randomUUID().toString(),
                        title = "Tùy chỉnh chuông báo nghỉ",
                        message = "Bạn có thể chọn nhạc chuông báo hết giờ nghỉ ngay trong Cài đặt.",
                        timeLabel = "Hệ thống",
                        category = "system",
                        read = true
                    )
                )
                saveNotifications(initial)
                prefs.edit().putBoolean("app_notifications_seeded", true).apply()
                return initial
            }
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

    fun clearSession() {
        val editor = prefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_USER_NAME)
            .remove(KEY_USER_EMAIL)
            .remove(KEY_USER_LEVEL)
            .remove(KEY_USER_XP)
            .remove(KEY_USER_STREAK)
            .remove(KEY_USER_ROLE)
            .remove("user_followers_count")
            .remove("user_following_count")
            .remove("user_total_workouts")
            .remove(KEY_WATER_ML)
            .remove("logged_calories")
            .remove("logged_protein")
            .remove("logged_carbs")
            .remove("logged_fat")
            .remove("nutrition_history_raw")
            .remove("daily_nutrition_date")
            .remove("is_workout_active")
            .remove("active_workout_name")
            .remove("is_dark_mode")
        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
            editor.remove("weekly_schedule_$it")
        }
        editor.apply()
    }
}
