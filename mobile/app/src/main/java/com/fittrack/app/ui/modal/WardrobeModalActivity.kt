package com.fittrack.app.ui.modal

import com.fittrack.app.ui.BaseActivity
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.AvatarItemDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityModalWardrobeBinding
import com.fittrack.app.util.AvatarOutfitBridge
import com.fittrack.app.util.WindowInsetsHelper
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class WardrobeModalActivity : BaseActivity() {

    private lateinit var binding: ActivityModalWardrobeBinding
    private lateinit var adapter: EquipmentAdapter
    private lateinit var session: SessionManager

    private var activeSlotKey = "TOP"
    private var userLevel = 1
    private var userStreak = 0
    private var isWebViewReady = false

    private var catalogItems: List<AvatarItemDto> = emptyList()
    private var inventoryIds: Set<String> = emptySet()

    private var originalGender = "male"
    private val originalEquipped = mutableMapOf<String, AvatarItemDto?>()

    private var draftGender = "male"
    private val draftEquipped = mutableMapOf<String, AvatarItemDto?>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModalWardrobeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applyBottomSheetInsets(this, binding.rootContainer, binding.cardModal)

        session = SessionManager.getInstance(this)
        userLevel = session.userLevel.coerceAtLeast(1)
        userStreak = session.userStreak.coerceAtLeast(0)
        binding.tvModalLevelBadge.text = "Cấp $userLevel"

        setup3DPreview()
        setupSlotCategories()
        setupRecyclerView()
        setupActionButtons()
        fetchAvatarCatalogFromBackend()
    }

    private fun fetchAvatarCatalogFromBackend() {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@WardrobeModalActivity).getAvatarConfig()
                }
                val avatarData = res.body()?.data
                if (res.isSuccessful && avatarData != null) {
                    catalogItems = avatarData.catalog.orEmpty()
                    inventoryIds = avatarData.inventory.orEmpty().map { it.id }.toSet()

                    originalGender = AvatarOutfitBridge.normalizeGender(
                        avatarData.config?.gender ?: avatarData.gender
                    )
                    draftGender = originalGender

                    originalEquipped.clear()
                    draftEquipped.clear()
                    avatarData.equipped.forEach { (slot, item) ->
                        val normSlot = AvatarOutfitBridge.normalizeSlotKey(slot)
                        originalEquipped[normSlot] = item
                        draftEquipped[normSlot] = item
                    }

                    updateGenderButtonUi()
                    refreshCategoryItems()
                    update3DPreviewModel()
                } else {
                    Toast.makeText(
                        this@WardrobeModalActivity,
                        "Không thể tải tủ đồ từ máy chủ (${res.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@WardrobeModalActivity,
                    "Lỗi kết nối mạng khi tải tủ đồ.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun setup3DPreview() {
        binding.webviewWardrobeCharacter.apply {
            settings.javaScriptEnabled = true
            setBackgroundColor(Color.TRANSPARENT)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isWebViewReady = true
                    zoomToSlot(activeSlotKey)
                    update3DPreviewModel()
                }
            }
            loadUrl("file:///android_asset/character3d.html")
        }

        binding.btnToggleRotate.setOnClickListener {
            binding.webviewWardrobeCharacter.evaluateJavascript("toggleAutoRotate()", null)
        }

        binding.btnToggleGender.setOnClickListener {
            draftGender = if (draftGender == "male") "female" else "male"
            updateGenderButtonUi()
            // Switch incompatible gender-locked hair/bottom to a matching unlocked item in draft
            listOf("HAIR", "BOTTOM", "TOP").forEach { slot ->
                val cur = draftEquipped[slot]
                if (cur != null && !cur.gender.isNullOrBlank() &&
                    !cur.gender.equals("unisex", true) && !cur.gender.equals(draftGender, true)
                ) {
                    val replacement = catalogItems.firstOrNull { candidate ->
                        AvatarOutfitBridge.normalizeSlotKey(candidate.slot) == slot &&
                            (candidate.gender.isNullOrBlank() ||
                                candidate.gender.equals("unisex", true) ||
                                candidate.gender.equals(draftGender, true)) &&
                            AvatarOutfitBridge.isItemUnlocked(candidate, inventoryIds, userLevel, userStreak)
                    }
                    draftEquipped[slot] = replacement
                }
            }
            refreshCategoryItems()
            update3DPreviewModel()
        }
    }

    private fun updateGenderButtonUi() {
        binding.btnToggleGender.text = if (draftGender == "female") "Nữ" else "Nam"
    }

    private fun zoomToSlot(slotKey: String) {
        if (!isWebViewReady) return
        val jsSlot = when (slotKey) {
            "HEADWEAR", "HAIR" -> "head"
            "TOP" -> "top"
            "BOTTOM" -> "bottom"
            "SHOES" -> "shoes"
            "ACCESSORIES" -> "accessories"
            else -> "full"
        }
        binding.webviewWardrobeCharacter.evaluateJavascript("zoomSlot('$jsSlot')", null)
    }

    private fun update3DPreviewModel() {
        if (!isWebViewReady) return
        val payload = AvatarOutfitBridge.buildModularOutfitPayload(draftGender, draftEquipped)
        binding.webviewWardrobeCharacter.evaluateJavascript(
            AvatarOutfitBridge.toJsCall(payload),
            null
        )
    }

    private fun setupSlotCategories() {
        val slots = listOf(
            Triple(binding.chipSlotHeadwear, "HEADWEAR", "Mũ & Nón"),
            Triple(binding.chipSlotHair, "HAIR", "Kiểu tóc"),
            Triple(binding.chipSlotTop, "TOP", "Áo & Giáp"),
            Triple(binding.chipSlotBottom, "BOTTOM", "Quần & Váy"),
            Triple(binding.chipSlotShoes, "SHOES", "Giày & Ủng"),
            Triple(binding.chipSlotAccessories, "ACCESSORIES", "Phụ kiện"),
            Triple(binding.chipSlotSpecial, "SPECIAL", "Cánh & Aura")
        )

        fun updateSlotUi() {
            slots.forEach { (chip, key, label) ->
                if (key == activeSlotKey) {
                    chip.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_active)
                    chip.setTextColor(ContextCompat.getColor(this, R.color.white))
                    chip.setTypeface(null, android.graphics.Typeface.BOLD)
                    binding.tvCameraZoomHint.text = "Đang xem: $label"
                } else {
                    chip.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_inactive)
                    chip.setTextColor(ContextCompat.getColor(this, R.color.text_dark))
                    chip.setTypeface(null, android.graphics.Typeface.NORMAL)
                }
            }
        }

        slots.forEach { (chip, key, _) ->
            chip.setOnClickListener {
                activeSlotKey = key
                updateSlotUi()
                zoomToSlot(key)
                refreshCategoryItems()
            }
        }

        updateSlotUi()
    }

    private fun setupRecyclerView() {
        adapter = EquipmentAdapter(
            items = emptyList(),
            equippedId = null,
            inventoryIds = inventoryIds,
            userLevel = userLevel,
            userStreak = userStreak
        ) { item ->
            val unlocked = AvatarOutfitBridge.isItemUnlocked(item, inventoryIds, userLevel, userStreak)
            if (!unlocked) {
                Toast.makeText(
                    this,
                    AvatarOutfitBridge.getUnlockRequirementLabel(item),
                    Toast.LENGTH_SHORT
                ).show()
                return@EquipmentAdapter
            }

            val slotKey = AvatarOutfitBridge.normalizeSlotKey(item.slot)
            draftEquipped[slotKey] = item
            adapter.updateData(getItemsForSlot(activeSlotKey), item.id, inventoryIds)
            binding.btnUnequipSlot.visibility = View.VISIBLE
            update3DPreviewModel()
        }

        binding.rvEquipmentGrid.layoutManager = GridLayoutManager(this, 2)
        binding.rvEquipmentGrid.adapter = adapter

        binding.btnUnequipSlot.setOnClickListener {
            draftEquipped[activeSlotKey] = null
            adapter.updateData(getItemsForSlot(activeSlotKey), null, inventoryIds)
            binding.btnUnequipSlot.visibility = View.GONE
            update3DPreviewModel()
        }
    }

    private fun getItemsForSlot(slotKey: String): List<AvatarItemDto> =
        catalogItems.filter { item ->
            val matchesSlot = AvatarOutfitBridge.normalizeSlotKey(item.slot) == slotKey
            val matchesGender = item.gender.isNullOrBlank() ||
                item.gender.equals("unisex", ignoreCase = true) ||
                item.gender.equals(draftGender, ignoreCase = true)
            matchesSlot && matchesGender
        }

    private fun refreshCategoryItems() {
        val list = getItemsForSlot(activeSlotKey)
        val equippedId = draftEquipped[activeSlotKey]?.id
        binding.tvSlotItemsCount.text = "Vật phẩm (${list.size})"
        binding.btnUnequipSlot.visibility = if (equippedId != null) View.VISIBLE else View.GONE
        adapter.updateData(list, equippedId, inventoryIds)
    }

    private fun setupActionButtons() {
        val revertAndClose = {
            draftGender = originalGender
            draftEquipped.clear()
            draftEquipped.putAll(originalEquipped)
            finish()
        }

        binding.btnCloseWardrobe.setOnClickListener { revertAndClose() }
        binding.btnCancelWardrobe.setOnClickListener { revertAndClose() }

        binding.btnApplyOutfit.setOnClickListener {
            if (!session.isLoggedIn) {
                Toast.makeText(this, "Vui lòng đăng nhập để lưu trang phục.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            binding.btnApplyOutfit.isEnabled = false
            val api = ApiClient.getService(this)
            val req = AvatarOutfitBridge.buildEquipRequest(draftGender, draftEquipped)

            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) { api.equipAvatarItem(req) }
                    val updatedData = res.body()?.data
                    if (res.isSuccessful && updatedData != null) {
                        val payloadJson = Gson().toJson(AvatarOutfitBridge.buildModularOutfitPayload(updatedData))
                        SessionManager(this@WardrobeModalActivity).cachedAvatarOutfitJson = payloadJson
                        val resultIntent = Intent().apply {
                            putExtra("AVATAR_OUTFIT_JSON", payloadJson)
                        }
                        setResult(Activity.RESULT_OK, resultIntent)
                        finish()
                    } else {
                        binding.btnApplyOutfit.isEnabled = true
                        val errMsg = com.fittrack.app.util.ApiErrorParser.extractMessage(
                            res,
                            "Không thể lưu trang phục (${res.code()})."
                        )
                        Toast.makeText(
                            this@WardrobeModalActivity,
                            errMsg,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    binding.btnApplyOutfit.isEnabled = true
                    Toast.makeText(
                        this@WardrobeModalActivity,
                        "Lỗi kết nối máy chủ khi lưu trang phục.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    inner class EquipmentAdapter(
        private var items: List<AvatarItemDto>,
        private var equippedId: String?,
        private var inventoryIds: Set<String>,
        private val userLevel: Int,
        private val userStreak: Int,
        private val onItemClick: (AvatarItemDto) -> Unit
    ) : RecyclerView.Adapter<EquipmentAdapter.ViewHolder>() {

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val root: View = itemView.findViewById(R.id.card_equipment_root)
            val tvTier: TextView = itemView.findViewById(R.id.tv_item_tier)
            val tvEquippedBadge: TextView = itemView.findViewById(R.id.tv_equipped_badge)
            val tvIcon: TextView = itemView.findViewById(R.id.tv_item_icon)
            val ivLock: ImageView = itemView.findViewById(R.id.iv_lock_status)
            val tvName: TextView = itemView.findViewById(R.id.tv_item_name)
            val tvTheme: TextView = itemView.findViewById(R.id.tv_item_theme)
        }

        fun updateData(newItems: List<AvatarItemDto>, newEquippedId: String?, newInvIds: Set<String>) {
            items = newItems
            equippedId = newEquippedId
            inventoryIds = newInvIds
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_wardrobe_equipment, parent, false)
            return ViewHolder(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val unlocked = AvatarOutfitBridge.isItemUnlocked(item, inventoryIds, userLevel, userStreak)
            val isEquipped = item.id == equippedId
            val tierUpper = item.rarity.uppercase(Locale.ROOT)
            val ctx = holder.itemView.context

            holder.tvName.text = item.name
            holder.tvTheme.text = if (unlocked) {
                item.theme?.takeIf { it.isNotBlank() } ?: "Trang bị"
            } else {
                AvatarOutfitBridge.getUnlockRequirementLabel(item)
            }
            holder.tvIcon.text = slotEmoji(AvatarOutfitBridge.normalizeSlotKey(item.slot))
            holder.tvTier.text = tierUpper

            when (tierUpper) {
                "COMMON" -> {
                    holder.tvTier.setTextColor(ContextCompat.getColor(ctx, R.color.tier_basic_text))
                    holder.tvTier.setBackgroundColor(ContextCompat.getColor(ctx, R.color.tier_basic_bg))
                }
                "RARE" -> {
                    holder.tvTier.setTextColor(ContextCompat.getColor(ctx, R.color.tier_rare_text))
                    holder.tvTier.setBackgroundColor(ContextCompat.getColor(ctx, R.color.tier_rare_bg))
                }
                "EPIC" -> {
                    holder.tvTier.setTextColor(ContextCompat.getColor(ctx, R.color.tier_epic_text))
                    holder.tvTier.setBackgroundColor(ContextCompat.getColor(ctx, R.color.tier_epic_bg))
                }
                "LEGENDARY" -> {
                    holder.tvTier.setTextColor(ContextCompat.getColor(ctx, R.color.tier_legend_text))
                    holder.tvTier.setBackgroundColor(ContextCompat.getColor(ctx, R.color.tier_legend_bg))
                }
                else -> {
                    holder.tvTier.setTextColor(ContextCompat.getColor(ctx, R.color.tier_basic_text))
                    holder.tvTier.setBackgroundColor(ContextCompat.getColor(ctx, R.color.tier_basic_bg))
                }
            }

            if (isEquipped) {
                holder.root.background = ContextCompat.getDrawable(ctx, R.drawable.bg_wardrobe_item_equipped)
                holder.tvEquippedBadge.visibility = View.VISIBLE
            } else {
                holder.root.background = ContextCompat.getDrawable(ctx, R.drawable.bg_wardrobe_item_card)
                holder.tvEquippedBadge.visibility = View.GONE
            }

            if (!unlocked) {
                holder.ivLock.visibility = View.VISIBLE
                holder.root.alpha = 0.55f
            } else {
                holder.ivLock.visibility = View.GONE
                holder.root.alpha = 1.0f
            }

            holder.root.setOnClickListener { onItemClick(item) }
        }

        private fun slotEmoji(slotKey: String): String = when (slotKey) {
            "HEADWEAR" -> "👑"
            "HAIR" -> "💇"
            "TOP" -> "👕"
            "BOTTOM" -> "👖"
            "SHOES" -> "👟"
            "ACCESSORIES" -> "🎒"
            "SPECIAL" -> "✨"
            else -> "🎽"
        }
    }
}
