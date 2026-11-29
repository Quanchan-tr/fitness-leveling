package com.fittrack.app

import com.fittrack.app.data.session.AppNotificationLocal
import com.fittrack.app.util.MetricFormatHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiDataFormattingTest {

    @Test
    fun formatMetricDelta_handlesMissingAndFirstMeasurement() {
        assertEquals("Chưa có dữ liệu", MetricFormatHelper.formatMetricDelta(null, null, "kg"))
        assertEquals("Lần đo đầu", MetricFormatHelper.formatMetricDelta(70.5, null, "kg"))
    }

    @Test
    fun formatMetricDelta_formatsLossGainAndStableCorrectly() {
        assertEquals("-0.8 kg", MetricFormatHelper.formatMetricDelta(69.2, 70.0, "kg"))
        assertEquals("+1.4 kg", MetricFormatHelper.formatMetricDelta(71.4, 70.0, "kg"))
        assertEquals("Ổn định (0.0 %)", MetricFormatHelper.formatMetricDelta(15.02, 15.00, "%"))
        assertTrue(MetricFormatHelper.isDeltaPositiveOrNeutral(69.2, 70.0))
        assertFalse(MetricFormatHelper.isDeltaPositiveOrNeutral(71.4, 70.0))
    }

    @Test
    fun notificationModel_tracksUnreadCountAndMarkAllRead() {
        val list = mutableListOf(
            AppNotificationLocal("1", "Hoàn thành", "Push Day", "10:00", "workout", read = false),
            AppNotificationLocal("2", "Nước", "2.5L", "09:00", "water", read = true)
        )
        assertEquals(1, list.count { !it.read })
        list.forEach { it.read = true }
        assertEquals(0, list.count { !it.read })
    }
}
