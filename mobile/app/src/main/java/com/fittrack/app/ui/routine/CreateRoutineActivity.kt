package com.fittrack.app.ui.routine

import com.fittrack.app.ui.BaseActivity
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.RoutineSetLocal
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCreateRoutineBinding
import com.fittrack.app.ui.modal.ExercisePickerModalActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CreateRoutineActivity : BaseActivity() {

    private lateinit var binding: ActivityCreateRoutineBinding
    private lateinit var session: SessionManager
    private val gson = Gson()

    private var editingRoutineId: String? = null
    private var pendingIdempotencyKey: String? = null
    private val selectedExercises = mutableListOf<RoutineExerciseLocal>()
    private val selectedDayIsos = linkedSetOf<String>()
    private val restOptions = listOf(15, 30, 45, 60, 90, 120, 150, 180, 240, 300)

    private val exercisePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val json = result.data?.getStringExtra("SELECTED_EXERCISES_JSON") ?: return@registerForActivityResult
            val type = object : TypeToken<List<RoutineExerciseLocal>>() {}.type
            val picked: List<RoutineExerciseLocal> = gson.fromJson(json, type) ?: emptyList()
            picked.forEach { newEx ->
                if (selectedExercises.none { it.exerciseId == newEx.exerciseId }) {
                    ensureSetsInitialized(newEx)
                    selectedExercises.add(newEx)
                }
            }
            renderExercisesList()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCreateRoutineBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this, binding.root, binding.layoutHeader, binding.layoutBottomCta, includeIme = true
        )

        session = SessionManager.getInstance(this)
        editingRoutineId = intent.getStringExtra("ROUTINE_ID")?.takeIf { it.isNotBlank() }
        val initialTitle = intent.getStringExtra("ROUTINE_TITLE")
        val initialDayIso = intent.getStringExtra("INITIAL_DAY_ISO")

        if (!initialDayIso.isNullOrBlank()) {
            selectedDayIsos.add(initialDayIso)
        }

        if (editingRoutineId != null) {
            binding.tvTitle.text = "Chỉnh sửa lịch tập"
            binding.btnSaveRoutine.text = "Cập nhật lịch tập"
            if (!initialTitle.isNullOrBlank()) {
                binding.etRoutineName.setText(initialTitle)
            }
            loadExistingRoutine(editingRoutineId!!)
        }

        renderExercisesList()

        binding.btnBack.setOnClickListener { finish() }

        val openPicker = {
            exercisePickerLauncher.launch(Intent(this, ExercisePickerModalActivity::class.java))
        }
        binding.btnCenterAddExercise.setOnClickListener { openPicker() }
        binding.btnAddExerciseBottom.setOnClickListener { openPicker() }

        binding.btnSaveRoutine.setOnClickListener { handleSaveRoutine() }
    }

    private fun loadExistingRoutine(routineId: String) {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CreateRoutineActivity).getRoutineDetail(routineId)
                }
                val dto = res.body()?.data
                if (res.isSuccessful && dto != null) {
                    if (binding.etRoutineName.text.isNullOrBlank()) {
                        binding.etRoutineName.setText(dto.title)
                    }
                    selectedDayIsos.clear()
                    dto.scheduleDays?.forEach { selectedDayIsos.add(it.lowercase()) }

                    val parsed = extractRoutineExercises(dto.routineData)
                    if (parsed.isNotEmpty()) {
                        parsed.forEach { ensureSetsInitialized(it) }
                        selectedExercises.clear()
                        selectedExercises.addAll(parsed)
                    }
                    renderExercisesList()
                }
            } catch (_: Exception) {
                val saved = session.getRoutineExercises(routineId)
                if (saved.isNotEmpty() && selectedExercises.isEmpty()) {
                    saved.forEach { ensureSetsInitialized(it) }
                    selectedExercises.addAll(saved)
                    renderExercisesList()
                }
            }
        }
    }

    private fun ensureSetsInitialized(ex: RoutineExerciseLocal) {
        if (ex.sets.isEmpty()) {
            ex.sets.add(
                RoutineSetLocal(
                    setNumber = 1,
                    weightKg = ex.weightKg.takeIf { it > 0f },
                    reps = ex.reps.takeIf { it > 0 }
                )
            )
        }
        syncLegacySetSummary(ex)
    }

    private fun syncLegacySetSummary(ex: RoutineExerciseLocal) {
        ex.sets.forEachIndexed { idx, s -> s.setNumber = idx + 1 }
        ex.setsCount = ex.sets.size
        ex.weightKg = ex.sets.firstOrNull()?.weightKg ?: 0f
        ex.reps = ex.sets.firstOrNull()?.reps ?: 0
    }

    private fun renderExercisesList() {
        binding.llRoutineExercises.removeAllViews()
        val isEmpty = selectedExercises.isEmpty()
        binding.layoutEmptyAddExercise.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.btnAddExerciseBottom.visibility = if (isEmpty) View.GONE else View.VISIBLE

        if (isEmpty) return

        selectedExercises.forEachIndexed { index, ex ->
            ensureSetsInitialized(ex)

            if (index > 0) {
                binding.llRoutineExercises.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 1f)
                    )
                    setBackgroundColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.divider))
                })
            }

            val card = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setBackgroundColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.surface))
                orientation = LinearLayout.VERTICAL
                val padH = WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 16f)
                val padV = WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 14f)
                setPadding(padH, padV, padH, padV)
            }

            // 1. Header Row: Name + Move Up/Down + Delete
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvName = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${index + 1}. ${ex.name}"
                setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_dark))
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            }

            val btnUp = TextView(this).apply {
                text = "▲"
                textSize = 13f
                setTextColor(
                    ContextCompat.getColor(
                        this@CreateRoutineActivity,
                        if (index > 0) R.color.primary else R.color.text_muted
                    )
                )
                setPadding(12, 8, 12, 8)
                isEnabled = index > 0
                setOnClickListener {
                    if (index > 0) {
                        val item = selectedExercises.removeAt(index)
                        selectedExercises.add(index - 1, item)
                        renderExercisesList()
                    }
                }
            }

            val btnDown = TextView(this).apply {
                text = "▼"
                textSize = 13f
                setTextColor(
                    ContextCompat.getColor(
                        this@CreateRoutineActivity,
                        if (index < selectedExercises.lastIndex) R.color.primary else R.color.text_muted
                    )
                )
                setPadding(12, 8, 12, 8)
                isEnabled = index < selectedExercises.lastIndex
                setOnClickListener {
                    if (index < selectedExercises.lastIndex) {
                        val item = selectedExercises.removeAt(index)
                        selectedExercises.add(index + 1, item)
                        renderExercisesList()
                    }
                }
            }

            val btnDelete = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(48, 48)
                setPadding(10, 10, 10, 10)
                setImageResource(R.drawable.ic_trash_solid)
                setColorFilter(ContextCompat.getColor(this@CreateRoutineActivity, R.color.error))
                setOnClickListener {
                    selectedExercises.removeAt(index)
                    renderExercisesList()
                }
            }

            headerRow.addView(tvName)
            headerRow.addView(btnUp)
            headerRow.addView(btnDown)
            headerRow.addView(btnDelete)
            card.addView(headerRow)

            // 2. Rest Timer + Icon-only rounded Note button (P4 rule)
            val metaRow = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 12 }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val btnRest = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 10
                }
                background = ContextCompat.getDrawable(this@CreateRoutineActivity, R.drawable.bg_tag_chip)
                text = "Nghỉ: ${ex.restSeconds}s"
                setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_dark))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(14, 12, 14, 12)
                setOnClickListener { showRestTimerDialog(ex) }
            }

            val iconBoxSize = WindowInsetsHelper.dpToPx(this, 40f)
            val iconPad = WindowInsetsHelper.dpToPx(this, 9f)
            val btnNoteIcon = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(iconBoxSize, iconBoxSize)
                background = ContextCompat.getDrawable(
                    this@CreateRoutineActivity,
                    if (ex.note.isNotBlank()) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
                )
                setImageResource(R.drawable.ic_edit_solid)
                setColorFilter(
                    ContextCompat.getColor(
                        this@CreateRoutineActivity,
                        if (ex.note.isNotBlank()) R.color.white else R.color.text_dark
                    )
                )
                setPadding(iconPad, iconPad, iconPad, iconPad)
                contentDescription = "Ghi chú bài tập"
                setOnClickListener { showNoteDialog(ex) }
            }

            metaRow.addView(btnRest)
            metaRow.addView(btnNoteIcon)
            card.addView(metaRow)

            // 3. Sets Table Header
            val tableHeader = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 14 }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            listOf("HIỆP" to 0.6f, "KG" to 1f, "REPS" to 1f, "" to 0.5f).forEach { (label, weight) ->
                val tv = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
                    text = label
                    setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_secondary))
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }
                tableHeader.addView(tv)
            }
            card.addView(tableHeader)

            // 4. Individual Set Rows (Empty by default so user actively inputs kg & reps)
            ex.sets.forEachIndexed { setIndex, setItem ->
                val setRow = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 10 }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val tvSetNum = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.6f)
                    text = "${setIndex + 1}"
                    setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_dark))
                    textSize = 13.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                }

                val etKg = EditText(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 42f), 1f).apply {
                        marginStart = 6
                        marginEnd = 6
                    }
                    background = ContextCompat.getDrawable(this@CreateRoutineActivity, R.drawable.bg_input_field)
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    gravity = Gravity.CENTER
                    hint = "kg"
                    setHintTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_placeholder))
                    setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_primary))
                    textSize = 14f
                    val existingKg = setItem.weightKg
                    if (existingKg != null) {
                        val displayKg = if (existingKg % 1f == 0f) existingKg.toInt().toString() else existingKg.toString()
                        setText(displayKg)
                    }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            setItem.weightKg = s?.toString()?.replace(',', '.')?.toFloatOrNull()?.coerceAtLeast(0f)
                            syncLegacySetSummary(ex)
                        }
                    })
                }

                val etReps = EditText(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 42f), 1f).apply {
                        marginStart = 6
                        marginEnd = 6
                    }
                    background = ContextCompat.getDrawable(this@CreateRoutineActivity, R.drawable.bg_input_field)
                    inputType = InputType.TYPE_CLASS_NUMBER
                    gravity = Gravity.CENTER
                    hint = "reps"
                    setHintTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_placeholder))
                    setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.text_primary))
                    textSize = 14f
                    val existingReps = setItem.reps
                    if (existingReps != null && existingReps > 0) {
                        setText(existingReps.toString())
                    }
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            setItem.reps = s?.toString()?.toIntOrNull()?.coerceAtLeast(1)
                            syncLegacySetSummary(ex)
                        }
                    })
                }

                val btnRemoveSet = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.5f)
                    text = "✕"
                    textSize = 15f
                    gravity = Gravity.CENTER
                    setTextColor(
                        ContextCompat.getColor(
                            this@CreateRoutineActivity,
                            if (ex.sets.size > 1) R.color.error else R.color.text_muted
                        )
                    )
                    setOnClickListener {
                        if (ex.sets.size > 1) {
                            ex.sets.removeAt(setIndex)
                            syncLegacySetSummary(ex)
                            renderExercisesList()
                        } else {
                            Toast.makeText(this@CreateRoutineActivity, "Cần ít nhất 1 hiệp tập", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                setRow.addView(tvSetNum)
                setRow.addView(etKg)
                setRow.addView(etReps)
                setRow.addView(btnRemoveSet)
                card.addView(setRow)
            }

            // 5. Add Set Button
            val btnAddSet = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 40f)
                ).apply { topMargin = 14 }
                text = "+ Thêm hiệp"
                textSize = 12.5f
                isAllCaps = false
                setTextColor(ContextCompat.getColor(this@CreateRoutineActivity, R.color.white))
                backgroundTintList = ContextCompat.getColorStateList(this@CreateRoutineActivity, R.color.primary)
                cornerRadius = WindowInsetsHelper.dpToPx(this@CreateRoutineActivity, 10f)
                setOnClickListener {
                    ex.sets.add(RoutineSetLocal(setNumber = ex.sets.size + 1, weightKg = null, reps = null))
                    syncLegacySetSummary(ex)
                    renderExercisesList()
                }
            }
            card.addView(btnAddSet)

            binding.llRoutineExercises.addView(card)
        }
    }

    private fun showRestTimerDialog(ex: RoutineExerciseLocal) {
        val labels = restOptions.map { "$it giây" }
        val checked = restOptions.indexOf(ex.restSeconds).let { if (it >= 0) it else 3 }
        FitTrackDialogHelper.showSingleChoiceDialog(
            context = this,
            title = "Thời gian nghỉ giữa hiệp",
            items = labels,
            selectedIndex = checked,
            closeText = "Đóng"
        ) { which ->
            ex.restSeconds = restOptions[which]
            renderExercisesList()
        }
    }

    private fun showNoteDialog(ex: RoutineExerciseLocal) {
        FitTrackDialogHelper.showInputDialog(
            context = this,
            title = "Ghi chú: ${ex.name}",
            hint = "Nhập ghi chú cho bài tập...",
            initialValue = ex.note,
            positiveText = "Lưu",
            negativeText = "Hủy"
        ) { text ->
            ex.note = text.trim()
            renderExercisesList()
        }
    }

    private fun handleSaveRoutine() {
        val title = binding.etRoutineName.text.toString().trim()
        if (title.isBlank()) {
            Toast.makeText(this, "Vui lòng nhập tên lịch tập", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedExercises.isEmpty()) {
            Toast.makeText(this, "Vui lòng thêm ít nhất 1 bài tập", Toast.LENGTH_SHORT).show()
            return
        }

        selectedExercises.forEach { syncLegacySetSummary(it) }

        binding.btnSaveRoutine.isEnabled = false
        val originalText = binding.btnSaveRoutine.text
        binding.btnSaveRoutine.text = "Đang lưu..."

        val desc = "${selectedExercises.size} bài tập • ${selectedExercises.sumOf { it.setsCount }} hiệp"
        val request = CreateRoutineRequest(
            title = title,
            description = desc,
            targetSplit = "custom",
            scheduleDays = selectedDayIsos.toList(),
            routineData = mapOf(
                "exercises" to selectedExercises,
                "is_rest_day" to false
            ),
            isActive = true
        )

        val idemKey = pendingIdempotencyKey ?: UUID.randomUUID().toString().also { pendingIdempotencyKey = it }
        lifecycleScope.launch {
            try {
                val api = ApiClient.getService(this@CreateRoutineActivity)
                val response = withContext(Dispatchers.IO) {
                    if (editingRoutineId != null) {
                        api.updateRoutine(editingRoutineId!!, request)
                    } else {
                        api.createRoutine(idemKey, request)
                    }
                }

                if (response.isSuccessful && response.body()?.data != null) {
                    pendingIdempotencyKey = null
                    val savedId = response.body()!!.data!!.id
                    session.saveRoutineExercises(savedId, selectedExercises)
                    Toast.makeText(
                        this@CreateRoutineActivity,
                        if (editingRoutineId != null) "Đã cập nhật lịch tập \"$title\"" else "Đã lưu lịch tập \"$title\"",
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    val errMsg = com.fittrack.app.util.ApiErrorParser.extractMessage(
                        response,
                        "Không thể lưu lịch tập (${response.code()})"
                    )
                    Toast.makeText(this@CreateRoutineActivity, errMsg, Toast.LENGTH_LONG).show()
                    binding.btnSaveRoutine.isEnabled = true
                    binding.btnSaveRoutine.text = originalText
                }
            } catch (_: Exception) {
                Toast.makeText(this@CreateRoutineActivity, "Lỗi kết nối máy chủ. Dữ liệu của bạn vẫn được giữ nguyên.", Toast.LENGTH_LONG).show()
                binding.btnSaveRoutine.isEnabled = true
                binding.btnSaveRoutine.text = originalText
            }
        }
    }
}
