package com.fittrack.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class GamificationProgressTest {

    @Test
    fun `level formula matches backend floor(sqrt(xp div 100)) + 1`() {
        assertEquals(1, GamificationProgressHelper.levelForXp(0))
        assertEquals(1, GamificationProgressHelper.levelForXp(99))
        assertEquals(2, GamificationProgressHelper.levelForXp(100))
        assertEquals(2, GamificationProgressHelper.levelForXp(399))
        assertEquals(3, GamificationProgressHelper.levelForXp(400))
        assertEquals(5, GamificationProgressHelper.levelForXp(1600))
    }

    @Test
    fun `calculateProgress computes bracket span and percentage accurately`() {
        val p = GamificationProgressHelper.calculateProgress(totalXp = 250, reportedLevel = 2)
        assertEquals(2, p.level)
        assertEquals(100, p.currentLevelBaseXp)
        assertEquals(400, p.nextLevelXp)
        assertEquals(150, p.xpIntoLevel)
        assertEquals(300, p.xpRequiredForLevel)
        assertEquals(50, p.progressPercent)
    }
}
