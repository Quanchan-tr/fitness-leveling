package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingEquipmentBinding
import com.fittrack.app.util.WindowInsetsHelper
import java.text.Normalizer
import java.util.Locale

class OnboardingEquipmentActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingEquipmentBinding
    private lateinit var session: SessionManager

    data class EquipmentSpec(
        val key: String,
        val title: String,
        val category: String,
        val iconRes: Int,
        val keywords: String
    )

    private data class RenderedRow(
        val spec: EquipmentSpec,
        val cardView: LinearLayout,
        val iconView: ImageView,
        val checkBox: CheckBox
    )

    private data class RenderedCategory(
        val headerView: TextView,
        val rows: MutableList<RenderedRow>
    )

    private val equipmentCatalog = listOf(
        // 1. Tạ tự do & Thanh đòn
        EquipmentSpec("dumbbell", "Dumbbell (Tạ đơn)", "Tạ tự do & Thanh đòn", R.drawable.ic_dumbbell_solid, "ta don dumbbell"),
        EquipmentSpec("barbell", "Barbell (Thanh đòn)", "Tạ tự do & Thanh đòn", R.drawable.ic_dumbbell_solid, "thanh don barbell ta don dai"),
        EquipmentSpec("kettlebell", "Kettlebell (Tạ bình)", "Tạ tự do & Thanh đòn", R.drawable.ic_kettlebell_solid, "ta binh ta am kettlebell"),
        EquipmentSpec("ez_bar", "EZ Bar (Thanh đòn cong)", "Tạ tự do & Thanh đòn", R.drawable.ic_dumbbell_solid, "ez bar don cong tay truoc"),
        EquipmentSpec("weight_plate", "Weight Plates (Bánh tạ)", "Tạ tự do & Thanh đòn", R.drawable.ic_dumbbell_solid, "banh ta weight plate dia ta"),
        EquipmentSpec("medicine_ball", "Medicine Ball (Bóng tạ)", "Tạ tự do & Thanh đòn", R.drawable.ic_dumbbell_solid, "bong ta medicine ball"),

        // 2. Ghế & Khung gánh
        EquipmentSpec("flat_bench", "Flat Bench (Ghế phẳng)", "Ghế & Khung gánh", R.drawable.ic_bench_solid, "ghe phang flat bench day nguc"),
        EquipmentSpec("incline_bench", "Adjustable Bench (Ghế dốc đa năng)", "Ghế & Khung gánh", R.drawable.ic_bench_solid, "ghe doc ghe da nang incline decline bench"),
        EquipmentSpec("squat_rack", "Squat Rack (Giá gánh tạ)", "Ghế & Khung gánh", R.drawable.ic_rack_solid, "gia ganh ta squat rack power rack"),
        EquipmentSpec("pull_up_bar", "Pull-up Bar (Xà đơn)", "Ghế & Khung gánh", R.drawable.ic_pullup_solid, "xa don pull up bar chin up"),
        EquipmentSpec("dip_bar", "Dip Bar (Xà kép)", "Ghế & Khung gánh", R.drawable.ic_pullup_solid, "xa kep dip bar"),

        // 3. Máy tập & Dây cáp
        EquipmentSpec("cable_machine", "Cable Machine (Máy kéo cáp)", "Máy tập & Dây cáp", R.drawable.ic_rack_solid, "may keo cap cable machine rong roc"),
        EquipmentSpec("smith_machine", "Smith Machine (Máy Smith)", "Máy tập & Dây cáp", R.drawable.ic_rack_solid, "may smith machine"),
        EquipmentSpec("weight_machines", "Weight Machines (Máy khối tập gym)", "Máy tập & Dây cáp", R.drawable.ic_rack_solid, "may khoi tap gym machine"),
        EquipmentSpec("leg_press", "Leg Press (Máy đạp đùi)", "Máy tập & Dây cáp", R.drawable.ic_rack_solid, "may dap dui leg press chan"),
        EquipmentSpec("lat_pulldown", "Lat Pulldown (Máy kéo xô)", "Máy tập & Dây cáp", R.drawable.ic_pullup_solid, "may keo xo lat pulldown lung"),

        // 4. Phụ kiện & Tập tại nhà
        EquipmentSpec("resistance_band", "Resistance Bands (Dây kháng lực)", "Phụ kiện & Tập tại nhà", R.drawable.ic_dumbbell_solid, "day khang luc resistance band miniband"),
        EquipmentSpec("suspension_trx", "Gymnastic Rings / TRX (Vòng treo & Dây TRX)", "Phụ kiện & Tập tại nhà", R.drawable.ic_pullup_solid, "vong treo day trx suspension rings"),
        EquipmentSpec("exercise_mat", "Exercise Mat (Thảm tập)", "Phụ kiện & Tập tại nhà", R.drawable.ic_bench_solid, "tham tap yoga exercise mat"),
        EquipmentSpec("foam_roller", "Foam Roller / Stability Ball (Con lăn & Bóng tập)", "Phụ kiện & Tập tại nhà", R.drawable.ic_bench_solid, "con lan bong tap foam roller stability ball")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingEquipmentBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsHelper.applySystemInsets(this, binding.root, includeIme = true)
        com.fittrack.app.util.MotionHelper.attachPressScale(binding.btnContinue)

        session = SessionManager.getInstance(this)
        val savedKeys = session.obEquipment.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "full_gym" && it != "bodyweight" }
            .toSet()

        val selectedKeys = linkedSetOf<String>()
        if (savedKeys.isNotEmpty()) {
            selectedKeys.addAll(savedKeys)
        } else {
            selectedKeys.addAll(listOf("dumbbell", "barbell", "pull_up_bar", "flat_bench"))
        }

        val renderedCategories = mutableListOf<RenderedCategory>()
        val renderedRows = mutableListOf<RenderedRow>()

        fun syncRowVisual(row: RenderedRow, checked: Boolean) {
            row.checkBox.isChecked = checked
            OnboardingStyleHelper.applySelectableCardStyle(row.cardView, checked)
            row.iconView.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (checked) R.color.white else R.color.primary)
            )
            row.iconView.setBackgroundResource(
                if (checked) android.R.color.transparent else R.drawable.bg_icon_container_white
            )
            row.checkBox.buttonTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (checked) R.color.white else R.color.primary)
            )
        }

        val grouped = equipmentCatalog.groupBy { it.category }
        val cardHeightPx = WindowInsetsHelper.dpToPx(this, 56f)
        val gap8Px = WindowInsetsHelper.dpToPx(this, 8f)
        val gap16Px = WindowInsetsHelper.dpToPx(this, 16f)
        val pad16Px = WindowInsetsHelper.dpToPx(this, 16f)
        val iconSizePx = WindowInsetsHelper.dpToPx(this, 32f)
        val iconPadPx = WindowInsetsHelper.dpToPx(this, 4f)

        grouped.entries.forEachIndexed { catIndex, (categoryTitle, specs) ->
            val header = TextView(this).apply {
                text = categoryTitle
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@OnboardingEquipmentActivity, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = if (catIndex == 0) gap8Px else gap16Px
                    bottomMargin = gap8Px
                }
            }
            binding.llEquipmentContainer.addView(header)

            val catGroup = RenderedCategory(header, mutableListOf())
            specs.forEachIndexed { idx, spec ->
                val card = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        cardHeightPx
                    ).apply {
                        if (idx > 0) topMargin = gap8Px
                    }
                    background = ContextCompat.getDrawable(this@OnboardingEquipmentActivity, R.drawable.bg_card_selectable)
                    gravity = Gravity.CENTER_VERTICAL
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(pad16Px, 0, pad16Px, 0)
                    isClickable = true
                    isFocusable = true
                }

                val icon = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(iconSizePx, iconSizePx)
                    setPadding(iconPadPx, iconPadPx, iconPadPx, iconPadPx)
                    setImageResource(spec.iconRes)
                    contentDescription = spec.title
                }

                val tvTitle = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = WindowInsetsHelper.dpToPx(this@OnboardingEquipmentActivity, 12f)
                    }
                    text = spec.title
                    textSize = 14.5f
                    setTextColor(ContextCompat.getColor(this@OnboardingEquipmentActivity, R.color.text_primary))
                }

                val cb = CheckBox(this).apply {
                    isClickable = false
                    isFocusable = false
                    setButtonDrawable(R.drawable.bg_checkbox_state)
                }

                card.addView(icon)
                card.addView(tvTitle)
                card.addView(cb)
                binding.llEquipmentContainer.addView(card)

                val row = RenderedRow(spec, card, icon, cb)
                val isSelected = spec.key in selectedKeys
                syncRowVisual(row, isSelected)

                card.setOnClickListener {
                    val next = !(spec.key in selectedKeys)
                    if (next) selectedKeys.add(spec.key) else selectedKeys.remove(spec.key)
                    syncRowVisual(row, next)
                }

                catGroup.rows.add(row)
                renderedRows.add(row)
            }
            renderedCategories.add(catGroup)
        }

        fun applySearchFilter(rawQuery: String) {
            val normalizedQuery = foldAccents(rawQuery)
            val tokens = normalizedQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var totalVisible = 0

            renderedCategories.forEach { cat ->
                var catVisible = 0
                cat.rows.forEach { row ->
                    val haystack = foldAccents("${row.spec.title} ${row.spec.key} ${row.spec.keywords} ${row.spec.category}")
                    val matches = tokens.isEmpty() || tokens.all { haystack.contains(it) }
                    row.cardView.visibility = if (matches) View.VISIBLE else View.GONE
                    if (matches) {
                        catVisible++
                        totalVisible++
                    }
                }
                cat.headerView.visibility = if (catVisible > 0) View.VISIBLE else View.GONE
            }

            binding.tvEquipmentSearchEmpty.visibility = if (totalVisible == 0) View.VISIBLE else View.GONE
        }

        binding.btnClearEquipmentSearch.setOnClickListener {
            binding.edtSearchEquipment.setText("")
        }

        binding.edtSearchEquipment.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                binding.btnClearEquipmentSearch.visibility = if (query.isBlank()) View.GONE else View.VISIBLE
                applySearchFilter(query)
            }
        })

        binding.btnBack.setOnClickListener { finish() }

        binding.btnContinue.setOnClickListener {
            val orderedSelected = equipmentCatalog.map { it.key }.filter { it in selectedKeys }
            session.obEquipment = OnboardingInputValidator.normalizeEquipmentForApi(
                if (orderedSelected.isEmpty()) "bodyweight" else orderedSelected.joinToString(",")
            )
            startActivity(Intent(this, OnboardingLoadingActivity::class.java))
        }
    }

    companion object {
        fun foldAccents(input: String): String {
            val trimmed = input.trim().lowercase(Locale.US)
            if (trimmed.isEmpty()) return ""
            val nfd = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
            return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace('đ', 'd')
        }
    }
}
