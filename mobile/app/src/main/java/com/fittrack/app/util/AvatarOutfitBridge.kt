package com.fittrack.app.util

import com.fittrack.app.data.models.AvatarData
import com.fittrack.app.data.models.AvatarItemDto
import com.fittrack.app.data.models.EquipAvatarRequest
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.util.Locale

data class SlotRenderSpec(
    @SerializedName("item_code") val itemCode: String,
    @SerializedName("primary") val primary: String,
    @SerializedName("secondary") val secondary: String,
    @SerializedName("hides_hair") val hidesHair: Boolean = false
)

data class ModularOutfitPayload(
    @SerializedName("gender") val gender: String = "male",
    @SerializedName("headwear") val headwear: SlotRenderSpec? = null,
    @SerializedName("hair") val hair: SlotRenderSpec? = null,
    @SerializedName("top") val top: SlotRenderSpec? = null,
    @SerializedName("bottom") val bottom: SlotRenderSpec? = null,
    @SerializedName("shoes") val shoes: SlotRenderSpec? = null,
    @SerializedName("accessories") val accessories: SlotRenderSpec? = null,
    @SerializedName("special") val special: SlotRenderSpec? = null
)

object AvatarOutfitBridge {

    private val gson = Gson()

    fun normalizeGender(raw: String?): String =
        if (raw.equals("female", ignoreCase = true)) "female" else "male"

    fun normalizeSlotKey(raw: String?): String = when (raw?.trim()?.uppercase(Locale.ROOT)) {
        "HEADWEAR", "HEAD", "HAT" -> "HEADWEAR"
        "HAIR" -> "HAIR"
        "TOP", "SHIRT", "TORSO" -> "TOP"
        "BOTTOM", "PANTS", "SHORTS", "LEGS" -> "BOTTOM"
        "SHOES", "FOOTWEAR" -> "SHOES"
        "ACCESSORIES", "ACCESSORY" -> "ACCESSORIES"
        "SPECIAL", "AURA", "WINGS" -> "SPECIAL"
        else -> "TOP"
    }

    fun itemToSpec(item: AvatarItemDto?): SlotRenderSpec? {
        if (item == null) return null
        return SlotRenderSpec(
            itemCode = item.resolvedCode,
            primary = item.resolvedPrimaryColor,
            secondary = item.resolvedSecondaryColor,
            hidesHair = item.hidesHair
        )
    }

    fun buildModularOutfitPayload(
        gender: String,
        equippedBySlot: Map<String, AvatarItemDto?>
    ): ModularOutfitPayload {
        fun findSlot(vararg keys: String): AvatarItemDto? {
            for (k in keys) {
                equippedBySlot[k]?.let { return it }
                equippedBySlot.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.let {
                    return it
                }
            }
            return null
        }

        return ModularOutfitPayload(
            gender = normalizeGender(gender),
            headwear = itemToSpec(findSlot("HEADWEAR", "headwear")),
            hair = itemToSpec(findSlot("HAIR", "hair")),
            top = itemToSpec(findSlot("TOP", "top")),
            bottom = itemToSpec(findSlot("BOTTOM", "bottom")),
            shoes = itemToSpec(findSlot("SHOES", "shoes")),
            accessories = itemToSpec(findSlot("ACCESSORIES", "ACCESSORY", "accessories")),
            special = itemToSpec(findSlot("SPECIAL", "special"))
        )
    }

    fun buildModularOutfitPayload(avatarData: AvatarData): ModularOutfitPayload {
        val g = avatarData.config?.gender ?: avatarData.gender
        return buildModularOutfitPayload(g, avatarData.equipped)
    }

    fun buildModularOutfitPayload(resp: com.fittrack.app.data.models.AvatarEquipResponseData): ModularOutfitPayload {
        return buildModularOutfitPayload(resp.gender, resp.equipped)
    }

    fun toJsCall(payload: ModularOutfitPayload): String {
        val json = gson.toJson(payload)
        return "window.applyModularOutfit && window.applyModularOutfit($json);"
    }

    fun toJsCall(avatarData: AvatarData): String = toJsCall(buildModularOutfitPayload(avatarData))

    fun buildEquipRequest(
        gender: String,
        equippedBySlot: Map<String, AvatarItemDto?>
    ): EquipAvatarRequest {
        fun slotId(key: String): String? =
            equippedBySlot.entries.firstOrNull { normalizeSlotKey(it.key) == key }?.value?.id

        return EquipAvatarRequest(
            gender = normalizeGender(gender),
            headwearId = slotId("HEADWEAR"),
            hairId = slotId("HAIR"),
            topId = slotId("TOP"),
            bottomId = slotId("BOTTOM"),
            shoesId = slotId("SHOES"),
            accessoryId = slotId("ACCESSORIES"),
            specialId = slotId("SPECIAL")
        )
    }

    fun isItemUnlocked(
        item: AvatarItemDto,
        inventoryIds: Set<String>,
        userLevel: Int,
        userStreak: Int
    ): Boolean {
        if (item.id in inventoryIds) return true
        val type = item.unlockType.uppercase(Locale.ROOT)
        val reqVal = maxOf(item.unlockValue, item.unlockLevel)
        return when (type) {
            "DEFAULT", "FREE", "" -> true
            "LEVEL" -> userLevel >= reqVal
            "STREAK" -> userStreak >= reqVal
            else -> false
        }
    }

    fun getUnlockRequirementLabel(item: AvatarItemDto): String {
        val reqVal = maxOf(item.unlockValue, item.unlockLevel)
        return when (item.unlockType.uppercase(Locale.ROOT)) {
            "LEVEL" -> "Mở khóa tại Cấp $reqVal"
            "STREAK" -> "Cần chuỗi $reqVal ngày"
            "DEFAULT", "FREE", "" -> "Miễn phí"
            else -> "Vật phẩm giới hạn"
        }
    }
}
