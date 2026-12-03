package com.fittrack.app

import com.fittrack.app.data.models.UpdateProfileRequest
import com.fittrack.app.ui.onboarding.OnboardingInputValidator
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OnboardingInputValidatorTest {

    @Test
    fun `vietnamese months are full non-abbreviated names`() {
        val months = OnboardingInputValidator.FULL_VIETNAMESE_MONTHS
        assertEquals(12, months.size)
        assertEquals("Tháng 1", months.first())
        assertEquals("Tháng 12", months.last())
        months.forEachIndexed { idx, label ->
            assertEquals("Tháng ${idx + 1}", label)
            assertFalse("Month should not be abbreviated: $label", label.contains("Thg"))
        }
    }

    @Test
    fun `days in month handles leap years and short months cleanly`() {
        assertEquals(29, OnboardingInputValidator.daysInMonth(2000, 2))
        assertEquals(29, OnboardingInputValidator.daysInMonth(2024, 2))
        assertEquals(28, OnboardingInputValidator.daysInMonth(2025, 2))
        assertEquals(30, OnboardingInputValidator.daysInMonth(2025, 4))
        assertEquals(31, OnboardingInputValidator.daysInMonth(2025, 1))
    }

    @Test
    fun `birthday formatting and validation work for valid and invalid dates`() {
        assertEquals("1998-05-15", OnboardingInputValidator.formatBirthDateIso(1998, 5, 15))
        assertEquals("15 Tháng 5, 1998", OnboardingInputValidator.formatBirthDateVi(1998, 5, 15))
        assertEquals(Triple(1998, 2, 28), OnboardingInputValidator.parseBirthDateIso("1998-02-31"))

        val today = LocalDate.of(2026, 11, 30)
        assertNull(OnboardingInputValidator.validateBirthDate(1998, 5, 15, today))
        assertNotNull(OnboardingInputValidator.validateBirthDate(2026, 12, 1, today))
        assertNotNull(OnboardingInputValidator.validateBirthDate(2020, 1, 1, today))
    }

    @Test
    fun `weight decimal 61_8 is preserved without rounding and serializes cleanly`() {
        val dotResult = OnboardingInputValidator.validateWeightKg("61.8", isLbs = false)
        assertTrue(dotResult.isValid)
        assertEquals(61.8, dotResult.value!!, 0.0001)
        assertEquals("61.8", OnboardingInputValidator.formatOneDecimal(dotResult.value!!))

        val commaResult = OnboardingInputValidator.validateWeightKg("61,8", isLbs = false)
        assertTrue(commaResult.isValid)
        assertEquals(61.8, commaResult.value!!, 0.0001)

        val tenths = OnboardingInputValidator.kgToSliderTenths(61.8)
        assertEquals(618, tenths)
        assertEquals(61.8, OnboardingInputValidator.sliderTenthsToKg(tenths), 0.0001)

        val req = UpdateProfileRequest(
            weightKg = dotResult.value,
            heightCm = 175.5,
            goal = OnboardingInputValidator.normalizeGoalForApi("gain_strength"),
            birthDate = "1998-05-15"
        )
        val json = Gson().toJson(req)
        assertTrue("Expected exact 61.8 in JSON: $json", json.contains("\"weight_kg\":61.8"))
        assertTrue("Expected normalized goal in JSON: $json", json.contains("\"goal\":\"gain_muscle\""))
    }

    @Test
    fun `weight validation rejects empty invalid and out of range values`() {
        assertFalse(OnboardingInputValidator.validateWeightKg("", isLbs = false).isValid)
        assertFalse(OnboardingInputValidator.validateWeightKg("   ", isLbs = false).isValid)
        assertFalse(OnboardingInputValidator.validateWeightKg("61.85", isLbs = false).isValid)
        assertFalse(OnboardingInputValidator.validateWeightKg("abc", isLbs = false).isValid)
        assertFalse(OnboardingInputValidator.validateWeightKg("19.9", isLbs = false).isValid)
        assertFalse(OnboardingInputValidator.validateWeightKg("300.1", isLbs = false).isValid)

        val lbsResult = OnboardingInputValidator.validateWeightKg("136.2", isLbs = true)
        assertTrue(lbsResult.isValid)
        assertEquals(61.8, lbsResult.value!!, 0.1)
    }

    @Test
    fun `height validation accepts cm and ft and rejects invalid ranges`() {
        val cmOk = OnboardingInputValidator.validateHeightCm("175.5", isFeet = false)
        assertTrue(cmOk.isValid)
        assertEquals(175.5, cmOk.value!!, 0.0001)

        val ftOk = OnboardingInputValidator.validateHeightCm("5.8", isFeet = true)
        assertTrue(ftOk.isValid)
        assertEquals(176.8, ftOk.value!!, 0.1)

        assertFalse(OnboardingInputValidator.validateHeightCm("", isFeet = false).isValid)
        assertFalse(OnboardingInputValidator.validateHeightCm("79.9", isFeet = false).isValid)
        assertFalse(OnboardingInputValidator.validateHeightCm("250.1", isFeet = false).isValid)

        val tenths = OnboardingInputValidator.cmToSliderTenths(172.5)
        assertEquals(1725, tenths)
        assertEquals(172.5, OnboardingInputValidator.sliderTenthsToCm(tenths), 0.0001)
    }

    @Test
    fun `equipment accent folding matches vietnamese search queries`() {
        assertEquals("ta don", com.fittrack.app.ui.onboarding.OnboardingEquipmentActivity.foldAccents("Tạ đơn"))
        assertEquals("xa kep", com.fittrack.app.ui.onboarding.OnboardingEquipmentActivity.foldAccents("Xà kép"))
        assertEquals("may keo xo", com.fittrack.app.ui.onboarding.OnboardingEquipmentActivity.foldAccents("Máy kéo xô"))
    }

    @Test
    fun `equipment string is capped within backend 50 char limit`() {
        val longEquip = "dumbbell,barbell,kettlebell,pull_up_bar,squat_rack,flat_bench"
        val normalized = OnboardingInputValidator.normalizeEquipmentForApi(longEquip)
        assertTrue(normalized.length <= 50)
        assertFalse(normalized.endsWith(","))
        assertEquals("bodyweight", OnboardingInputValidator.normalizeEquipmentForApi(""))
    }
}
