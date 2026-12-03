package com.fittrack.app.util

import com.fittrack.app.data.models.AvatarColorsDto
import com.fittrack.app.data.models.AvatarData
import com.fittrack.app.data.models.AvatarItemDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarOutfitBridgeTest {

    @Test
    fun `buildModularOutfitPayload preserves slot item_code colors and hidesHair`() {
        val hat = AvatarItemDto(
            id = "h1",
            itemCode = "straw_hat",
            slot = "HEADWEAR",
            name = "Straw Hat",
            gender = "female",
            colors = AvatarColorsDto(primary = "#EAB308", secondary = "#B91C1C"),
            unlockType = "LEVEL",
            unlockValue = 3,
            hidesHair = true
        )
        val top = AvatarItemDto(
            id = "t1",
            itemCode = "female_tunic",
            slot = "TOP",
            name = "Tunic",
            gender = "female",
            colors = AvatarColorsDto(primary = "#EC4899", secondary = "#F8FAFC"),
            unlockType = "DEFAULT",
            unlockValue = 0
        )

        val payload = AvatarOutfitBridge.buildModularOutfitPayload(
            AvatarData(
                gender = "female",
                equipped = mapOf("HEADWEAR" to hat, "TOP" to top)
            )
        )

        assertEquals("female", payload.gender)
        assertNotNull(payload.headwear)
        assertEquals("straw_hat", payload.headwear?.itemCode)
        assertEquals("#EAB308", payload.headwear?.primary)
        assertTrue(payload.headwear?.hidesHair == true)
        assertEquals("female_tunic", payload.top?.itemCode)

        val js = AvatarOutfitBridge.toJsCall(payload)
        assertTrue(js.contains("applyModularOutfit"))
        assertTrue(js.contains("straw_hat"))
        assertTrue(js.contains("female_tunic"))
    }

    @Test
    fun `unlock logic honors inventory, level, and streak thresholds`() {
        val levelItem = AvatarItemDto(
            id = "lv5",
            itemCode = "cyber_visor",
            slot = "ACCESSORIES",
            name = "Cyber Visor",
            unlockType = "LEVEL",
            unlockValue = 5
        )
        val streakItem = AvatarItemDto(
            id = "st7",
            itemCode = "fur_cap",
            slot = "HEADWEAR",
            name = "Fur Cap",
            unlockType = "STREAK",
            unlockValue = 7
        )

        assertFalse(AvatarOutfitBridge.isItemUnlocked(levelItem, emptySet(), userLevel = 4, userStreak = 0))
        assertTrue(AvatarOutfitBridge.isItemUnlocked(levelItem, emptySet(), userLevel = 5, userStreak = 0))
        assertTrue(AvatarOutfitBridge.isItemUnlocked(levelItem, setOf("lv5"), userLevel = 1, userStreak = 0))
        assertFalse(AvatarOutfitBridge.isItemUnlocked(streakItem, emptySet(), userLevel = 10, userStreak = 6))
        assertTrue(AvatarOutfitBridge.isItemUnlocked(streakItem, emptySet(), userLevel = 1, userStreak = 7))
    }
}
