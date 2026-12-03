package com.fittrack.app.util

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class LevelProgress(
    val level: Int,
    val totalXp: Int,
    val currentLevelBaseXp: Int,
    val nextLevelXp: Int,
    val xpIntoLevel: Int,
    val xpRequiredForLevel: Int,
    val progressPercent: Int
)

object GamificationProgressHelper {

    fun levelForXp(totalXp: Int): Int {
        val safeXp = totalXp.coerceAtLeast(0)
        return floor(sqrt(safeXp / 100.0)).toInt() + 1
    }

    fun calculateProgress(totalXp: Int, reportedLevel: Int? = null): LevelProgress {
        val safeXp = totalXp.coerceAtLeast(0)
        val derivedLevel = levelForXp(safeXp)
        val level = maxOf(derivedLevel, (reportedLevel ?: 1).coerceAtLeast(1))
        val baseXp = (level - 1) * (level - 1) * 100
        val nextXp = level * level * 100
        val span = (nextXp - baseXp).coerceAtLeast(100)
        val intoLevel = (safeXp - baseXp).coerceIn(0, span)
        val pct = ((intoLevel * 100f) / span).roundToInt().coerceIn(0, 100)

        return LevelProgress(
            level = level,
            totalXp = safeXp,
            currentLevelBaseXp = baseXp,
            nextLevelXp = nextXp,
            xpIntoLevel = intoLevel,
            xpRequiredForLevel = span,
            progressPercent = pct
        )
    }
}
