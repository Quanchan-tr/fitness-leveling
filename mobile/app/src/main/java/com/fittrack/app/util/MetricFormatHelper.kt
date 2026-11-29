package com.fittrack.app.util

import java.util.Locale
import kotlin.math.abs

/**
 * Pure formatting and state helpers for UI metrics and notifications.
 */
object MetricFormatHelper {

    fun formatMetricDelta(
        latest: Double?,
        previous: Double?,
        unit: String
    ): String {
        if (latest == null) return "Chưa có dữ liệu"
        if (previous == null) return "Lần đo đầu"
        val diff = latest - previous
        if (abs(diff) < 0.05) return "Ổn định (0.0 $unit)"
        return String.format(Locale.US, "%+.1f %s", diff, unit)
    }

    fun isDeltaPositiveOrNeutral(latest: Double?, previous: Double?): Boolean {
        if (latest == null || previous == null) return true
        return latest <= previous
    }
}
