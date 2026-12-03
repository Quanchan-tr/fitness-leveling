package com.fittrack.app.util

import java.util.Locale

/**
 * Normalizes weekday identifiers across UI labels ("T2".."CN"), numeric ISO ("1".."7"),
 * and Laravel weekday enums ("monday".."sunday").
 */
object AiScheduleHelper {

    fun dayKeyToServerDay(dayKey: String): String = when (dayKey.trim().uppercase(Locale.ROOT)) {
        "T2", "1", "MON", "MONDAY" -> "monday"
        "T3", "2", "TUE", "TUESDAY" -> "tuesday"
        "T4", "3", "WED", "WEDNESDAY" -> "wednesday"
        "T5", "4", "THU", "THURSDAY" -> "thursday"
        "T6", "5", "FRI", "FRIDAY" -> "friday"
        "T7", "6", "SAT", "SATURDAY" -> "saturday"
        "CN", "7", "SUN", "SUNDAY" -> "sunday"
        else -> "monday"
    }

    fun normalizeToServerDay(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "1", "mon", "monday", "t2" -> "monday"
        "2", "tue", "tuesday", "t3" -> "tuesday"
        "3", "wed", "wednesday", "t4" -> "wednesday"
        "4", "thu", "thursday", "t5" -> "thursday"
        "5", "fri", "friday", "t6" -> "friday"
        "6", "sat", "saturday", "t7" -> "saturday"
        "7", "sun", "sunday", "cn" -> "sunday"
        else -> null
    }

    fun serverDayToVietnameseLabel(serverDay: String): String = when (normalizeToServerDay(serverDay)) {
        "monday" -> "Thứ 2"
        "tuesday" -> "Thứ 3"
        "wednesday" -> "Thứ 4"
        "thursday" -> "Thứ 5"
        "friday" -> "Thứ 6"
        "saturday" -> "Thứ 7"
        "sunday" -> "Chủ Nhật"
        else -> serverDay
    }
}
