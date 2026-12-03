package com.fittrack.app.ui.onboarding

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.round

/**
 * Pure-Kotlin formatting, parsing, and validation helpers for Registration & Onboarding inputs.
 */
object OnboardingInputValidator {

    val FULL_VIETNAMESE_MONTHS: List<String> = listOf(
        "Tháng 1",
        "Tháng 2",
        "Tháng 3",
        "Tháng 4",
        "Tháng 5",
        "Tháng 6",
        "Tháng 7",
        "Tháng 8",
        "Tháng 9",
        "Tháng 10",
        "Tháng 11",
        "Tháng 12"
    )

    const val DEFAULT_BIRTH_YEAR = 1998
    const val DEFAULT_BIRTH_MONTH = 5
    const val DEFAULT_BIRTH_DAY = 15

    const val MIN_WEIGHT_KG = 20.0
    const val MAX_WEIGHT_KG = 300.0
    const val SLIDER_MIN_WEIGHT_KG = 20.0
    const val SLIDER_MAX_WEIGHT_KG = 200.0
    const val KG_TO_LBS = 2.20462262185

    const val MIN_HEIGHT_CM = 80.0
    const val MAX_HEIGHT_CM = 250.0
    const val CM_PER_FT = 30.48

    private val ALLOWED_GOALS = setOf("lose_weight", "gain_muscle", "maintain")
    private val DECIMAL_PATTERN = Regex("^\\d+(?:[.,]\\d)?$")

    data class ValidationResult<T>(
        val value: T? = null,
        val errorMessage: String? = null
    ) {
        val isValid: Boolean get() = value != null && errorMessage == null
    }

    fun daysInMonth(year: Int, month1To12: Int): Int {
        val safeMonth = month1To12.coerceIn(1, 12)
        return YearMonth.of(year, safeMonth).lengthOfMonth()
    }

    fun formatBirthDateIso(year: Int, month1To12: Int, day: Int): String {
        val safeMonth = month1To12.coerceIn(1, 12)
        val safeDay = day.coerceIn(1, daysInMonth(year, safeMonth))
        return String.format(Locale.US, "%04d-%02d-%02d", year, safeMonth, safeDay)
    }

    fun formatBirthDateVi(year: Int, month1To12: Int, day: Int): String {
        val safeMonth = month1To12.coerceIn(1, 12)
        val safeDay = day.coerceIn(1, daysInMonth(year, safeMonth))
        return "$safeDay ${FULL_VIETNAMESE_MONTHS[safeMonth - 1]}, $year"
    }

    fun parseBirthDateIso(iso: String?): Triple<Int, Int, Int> {
        if (iso.isNullOrBlank()) {
            return Triple(DEFAULT_BIRTH_YEAR, DEFAULT_BIRTH_MONTH, DEFAULT_BIRTH_DAY)
        }
        val parts = iso.trim().split("-")
        if (parts.size != 3) {
            return Triple(DEFAULT_BIRTH_YEAR, DEFAULT_BIRTH_MONTH, DEFAULT_BIRTH_DAY)
        }
        val year = parts[0].toIntOrNull() ?: DEFAULT_BIRTH_YEAR
        val month = (parts[1].toIntOrNull() ?: DEFAULT_BIRTH_MONTH).coerceIn(1, 12)
        val rawDay = parts[2].toIntOrNull() ?: DEFAULT_BIRTH_DAY
        val safeDay = rawDay.coerceIn(1, daysInMonth(year, month))
        return Triple(year, month, safeDay)
    }

    fun validateBirthDate(
        year: Int,
        month1To12: Int,
        day: Int,
        today: LocalDate = LocalDate.now()
    ): String? {
        if (month1To12 !in 1..12) return "Tháng sinh không hợp lệ"
        val maxDay = daysInMonth(year, month1To12)
        if (day !in 1..maxDay) return "Ngày sinh không hợp lệ trong tháng"

        val selected = LocalDate.of(year, month1To12, day)
        if (!selected.isBefore(today)) {
            return "Ngày sinh phải trước ngày hôm nay"
        }
        if (selected.isAfter(today.minusYears(10))) {
            return "Người dùng phải từ 10 tuổi trở lên"
        }
        if (selected.isBefore(today.minusYears(120))) {
            return "Năm sinh không hợp lệ"
        }
        return null
    }

    fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0

    fun formatOneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", roundOneDecimal(value))

    fun parseDecimalInput(raw: String): Double? {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        if (!DECIMAL_PATTERN.matches(normalized.replace('.', ',').replace(',', '.'))) {
            // Check canonical normalized dot format strictly: digits with at most 1 decimal digit
            if (!Regex("^\\d+(?:\\.\\d)?$").matches(normalized)) return null
        }
        return normalized.toDoubleOrNull()?.let { roundOneDecimal(it) }
    }

    fun kgToLbs(kg: Double): Double = roundOneDecimal(kg * KG_TO_LBS)

    fun lbsToKg(lbs: Double): Double = roundOneDecimal(lbs / KG_TO_LBS)

    fun kgToSliderTenths(kg: Double): Int {
        val clamped = kg.coerceIn(SLIDER_MIN_WEIGHT_KG, SLIDER_MAX_WEIGHT_KG)
        return round(clamped * 10.0).toInt().coerceIn(200, 2000)
    }

    fun sliderTenthsToKg(tenths: Int): Double =
        roundOneDecimal(tenths.coerceIn(200, 2000) / 10.0)

    fun validateWeightKg(rawInput: String, isLbs: Boolean): ValidationResult<Double> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(errorMessage = "Vui lòng nhập cân nặng")
        }
        val parsed = parseDecimalInput(trimmed)
            ?: return ValidationResult(errorMessage = "Chỉ nhập số với tối đa 1 chữ số thập phân (vd: 61.8)")

        val kg = if (isLbs) lbsToKg(parsed) else parsed
        if (kg < MIN_WEIGHT_KG || kg > MAX_WEIGHT_KG) {
            val rangeText = if (isLbs) {
                "${formatOneDecimal(kgToLbs(MIN_WEIGHT_KG))} – ${formatOneDecimal(kgToLbs(MAX_WEIGHT_KG))} lbs"
            } else {
                "20.0 – 300.0 kg"
            }
            return ValidationResult(errorMessage = "Cân nặng hợp lệ trong khoảng $rangeText")
        }
        return ValidationResult(value = roundOneDecimal(kg))
    }

    fun cmToFeet(cm: Double): Double = roundOneDecimal(cm / CM_PER_FT)

    fun feetToCm(ft: Double): Double = roundOneDecimal(ft * CM_PER_FT)

    fun cmToSliderInt(cm: Double): Int =
        round(cm).toInt().coerceIn(MIN_HEIGHT_CM.toInt(), MAX_HEIGHT_CM.toInt())

    fun sliderIntToCm(cmInt: Int): Double =
        cmInt.coerceIn(MIN_HEIGHT_CM.toInt(), MAX_HEIGHT_CM.toInt()).toDouble()

    fun cmToSliderTenths(cm: Double): Int {
        val clamped = cm.coerceIn(MIN_HEIGHT_CM, MAX_HEIGHT_CM)
        return round(clamped * 10.0).toInt().coerceIn(800, 2500)
    }

    fun sliderTenthsToCm(tenths: Int): Double =
        roundOneDecimal(tenths.coerceIn(800, 2500) / 10.0)

    fun validateHeightCm(rawInput: String, isFeet: Boolean): ValidationResult<Double> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(errorMessage = "Vui lòng nhập chiều cao")
        }
        val parsed = parseDecimalInput(trimmed)
            ?: return ValidationResult(errorMessage = "Chiều cao không hợp lệ (tối đa 1 chữ số thập phân)")

        val cm = if (isFeet) feetToCm(parsed) else parsed
        if (cm < MIN_HEIGHT_CM || cm > MAX_HEIGHT_CM) {
            val rangeText = if (isFeet) {
                "${formatOneDecimal(cmToFeet(MIN_HEIGHT_CM))} – ${formatOneDecimal(cmToFeet(MAX_HEIGHT_CM))} ft"
            } else {
                "80 – 250 cm"
            }
            return ValidationResult(errorMessage = "Chiều cao hợp lệ trong khoảng $rangeText")
        }
        return ValidationResult(value = roundOneDecimal(cm))
    }

    fun normalizeGoalForApi(rawGoal: String?): String {
        return when (rawGoal?.trim()?.lowercase(Locale.US)) {
            "lose_weight", "fat_loss", "lose_fat" -> "lose_weight"
            "maintain" -> "maintain"
            "gain_muscle", "gain_strength", "build_muscle", "muscle_gain" -> "gain_muscle"
            else -> if (rawGoal in ALLOWED_GOALS) rawGoal!! else "gain_muscle"
        }
    }

    fun normalizeEquipmentForApi(rawEquipment: String?): String {
        val cleaned = rawEquipment?.trim().orEmpty()
        if (cleaned.isEmpty()) return "bodyweight"
        val tokens = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (tokens.isEmpty()) return "bodyweight"
        val sb = StringBuilder()
        for (token in tokens) {
            val candidateLen = if (sb.isEmpty()) token.length else sb.length + 1 + token.length
            if (candidateLen <= 50) {
                if (sb.isNotEmpty()) sb.append(',')
                sb.append(token)
            }
        }
        return if (sb.isNotEmpty()) sb.toString() else tokens.first().take(50)
    }
}
