package com.fittrack.app.ui.modal

import com.fittrack.app.ui.BaseActivity
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.ExerciseDto
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.RoutineSetLocal
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityModalExercisePickerBinding
import com.fittrack.app.util.ExerciseFilterHelper
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExercisePickerModalActivity : BaseActivity() {

    private lateinit var binding: ActivityModalExercisePickerBinding
    private val selectedMap = linkedMapOf<String, ExerciseDto>()
    private var fullDataset: List<ExerciseDto> = emptyList()
    private var filteredList: List<ExerciseDto> = emptyList()

    private val selectedEquipments = linkedSetOf<String>()
    private val selectedMuscles = linkedSetOf<String>()
    private var searchJob: Job? = null

    private lateinit var adapter: ExercisePickerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModalExercisePickerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(this, binding.root, binding.layoutHeader, binding.layoutBottomCta, includeIme = true)

        adapter = ExercisePickerAdapter()
        binding.rvExerciseList.layoutManager = LinearLayoutManager(this)
        binding.rvExerciseList.adapter = adapter

        setupListeners()
        setupSearch()
        updateFilterButtonLabels()
        fetchDatasetExercises()
    }

    private fun setupListeners() {
        binding.btnClosePicker.setOnClickListener { finish() }
        binding.btnFilterEquipment.setOnClickListener { showEquipmentMultiSelectDialog() }
        binding.btnFilterMuscle.setOnClickListener { showMuscleMultiSelectDialog() }
        binding.btnClearSearch.setOnClickListener {
            binding.etSearchExercise.setText("")
            applyFiltersAndRender()
        }
        binding.btnResetFilters.setOnClickListener {
            selectedEquipments.clear()
            selectedMuscles.clear()
            binding.etSearchExercise.setText("")
            updateFilterButtonLabels()
            applyFiltersAndRender()
        }
        binding.tvPickerStatus.setOnClickListener {
            if (fullDataset.isEmpty()) fetchDatasetExercises()
        }

        binding.btnAddToWorkout.setOnClickListener {
            if (selectedMap.isEmpty()) {
                Toast.makeText(this, "Vui lòng chọn ít nhất 1 bài tập", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // Default: 1 set, empty weightKg/reps so user enters actively (P4 rule)
            val resultList = selectedMap.values.map { ex ->
                RoutineExerciseLocal(
                    exerciseId = ex.id,
                    name = ex.name,
                    targetMuscle = ExerciseFilterHelper.displayPrimaryMuscle(ex),
                    equipment = ExerciseFilterHelper.displayEquipment(ex),
                    gifUrl = ex.gifUrl ?: ex.thumbnailUrl,
                    instructions = ex.instructions,
                    setsCount = 1,
                    reps = 0,
                    weightKg = 0f,
                    restSeconds = 60,
                    note = "",
                    sets = mutableListOf(RoutineSetLocal(1, null, null))
                )
            }
            val resultIntent = Intent().apply {
                putExtra("SELECTED_EXERCISES_JSON", Gson().toJson(resultList))
            }
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun fetchDatasetExercises() {
        binding.tvPickerStatus.visibility = View.VISIBLE
        binding.tvPickerStatus.text = "Đang tải thư viện bài tập từ máy chủ..."
        binding.rvExerciseList.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@ExercisePickerModalActivity).getExercises(perPage = 2000)
                }
                if (res.isSuccessful && res.body()?.data != null) {
                    fullDataset = res.body()!!.data!!
                    applyFiltersAndRender()
                } else {
                    showErrorState("Không thể tải dữ liệu bài tập (${res.code()}). Chạm để thử lại.")
                }
            } catch (e: Exception) {
                showErrorState("Lỗi kết nối máy chủ: ${e.localizedMessage ?: "Không xác định"}. Chạm để thử lại.")
            }
        }
    }

    private fun showErrorState(msg: String) {
        binding.rvExerciseList.visibility = View.GONE
        binding.tvPickerStatus.visibility = View.VISIBLE
        binding.tvPickerStatus.text = msg
    }

    private fun showEquipmentMultiSelectDialog() {
        if (fullDataset.isEmpty()) {
            Toast.makeText(this, "Dữ liệu bài tập chưa sẵn sàng", Toast.LENGTH_SHORT).show()
            return
        }
        val options = ExerciseFilterHelper.EQUIPMENT_TAXONOMY
        val initialIndices = options.mapIndexedNotNull { idx, item ->
            if (item in selectedEquipments) idx else null
        }.toSet()

        FitTrackDialogHelper.showMultiChoiceDialog(
            context = this,
            title = "Chọn dụng cụ (${options.size})",
            items = options,
            initiallySelected = initialIndices,
            positiveText = "Áp dụng",
            clearText = "Bỏ chọn hết",
            negativeText = "Hủy"
        ) { selectedIndices ->
            selectedEquipments.clear()
            selectedIndices.forEach { idx ->
                options.getOrNull(idx)?.let { selectedEquipments.add(it) }
            }
            updateFilterButtonLabels()
            applyFiltersAndRender()
        }
    }

    private fun showMuscleMultiSelectDialog() {
        if (fullDataset.isEmpty()) {
            Toast.makeText(this, "Dữ liệu bài tập chưa sẵn sàng", Toast.LENGTH_SHORT).show()
            return
        }
        val options = ExerciseFilterHelper.MUSCLE_TAXONOMY
        val initialIndices = options.mapIndexedNotNull { idx, item ->
            if (item in selectedMuscles) idx else null
        }.toSet()

        FitTrackDialogHelper.showMultiChoiceDialog(
            context = this,
            title = "Chọn nhóm cơ (${options.size})",
            items = options,
            initiallySelected = initialIndices,
            positiveText = "Áp dụng",
            clearText = "Bỏ chọn hết",
            negativeText = "Hủy"
        ) { selectedIndices ->
            selectedMuscles.clear()
            selectedIndices.forEach { idx ->
                options.getOrNull(idx)?.let { selectedMuscles.add(it) }
            }
            updateFilterButtonLabels()
            applyFiltersAndRender()
        }
    }

    private fun updateFilterButtonLabels() {
        val equipActive = selectedEquipments.isNotEmpty()
        binding.btnFilterEquipment.text = if (!equipActive) {
            "Dụng cụ: Tất cả"
        } else if (selectedEquipments.size == 1) {
            selectedEquipments.first()
        } else {
            "Dụng cụ (${selectedEquipments.size})"
        }
        binding.btnFilterEquipment.background = ContextCompat.getDrawable(
            this,
            if (equipActive) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
        )
        binding.btnFilterEquipment.setTextColor(
            ContextCompat.getColor(this, if (equipActive) R.color.white else R.color.text_dark)
        )

        val muscleActive = selectedMuscles.isNotEmpty()
        binding.btnFilterMuscle.text = if (!muscleActive) {
            "Nhóm cơ: Tất cả"
        } else if (selectedMuscles.size == 1) {
            selectedMuscles.first()
        } else {
            "Nhóm cơ (${selectedMuscles.size})"
        }
        binding.btnFilterMuscle.background = ContextCompat.getDrawable(
            this,
            if (muscleActive) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
        )
        binding.btnFilterMuscle.setTextColor(
            ContextCompat.getColor(this, if (muscleActive) R.color.white else R.color.text_dark)
        )

        val hasAnyFilter = equipActive || muscleActive || !binding.etSearchExercise.text.isNullOrBlank()
        binding.btnResetFilters.visibility = if (hasAnyFilter) View.VISIBLE else View.GONE
    }

    private fun setupSearch() {
        binding.etSearchExercise.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                binding.btnClearSearch.visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE
                updateFilterButtonLabels()
                searchJob?.cancel()
                searchJob = lifecycleScope.launch {
                    delay(180)
                    applyFiltersAndRender()
                }
            }
        })
    }

    private fun applyFiltersAndRender() {
        val query = binding.etSearchExercise.text.toString()
        filteredList = ExerciseFilterHelper.filterExercises(
            exercises = fullDataset,
            query = query,
            selectedEquipments = selectedEquipments,
            selectedMuscles = selectedMuscles
        )

        if (filteredList.isEmpty()) {
            binding.rvExerciseList.visibility = View.GONE
            binding.tvPickerStatus.visibility = View.VISIBLE
            binding.tvPickerStatus.text = if (fullDataset.isEmpty()) {
                "Thư viện bài tập trống."
            } else {
                "Không tìm thấy bài tập phù hợp với bộ lọc."
            }
        } else {
            binding.tvPickerStatus.visibility = View.GONE
            binding.rvExerciseList.visibility = View.VISIBLE
        }
        adapter.notifyDataSetChanged()
    }

    private inner class ExercisePickerAdapter : RecyclerView.Adapter<ExercisePickerAdapter.ExViewHolder>() {

        inner class ExViewHolder(
            val row: LinearLayout,
            val thumb: ImageView,
            val tvName: TextView,
            val tvSub: TextView,
            val btnCheck: ImageView
        ) : RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ExViewHolder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.surface))
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
            }

            val contentRow = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val padH = WindowInsetsHelper.dpToPx(ctx, 16f)
                val padV = WindowInsetsHelper.dpToPx(ctx, 12f)
                setPadding(padH, padV, padH, padV)
            }

            val thumb = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(96, 96).apply { marginEnd = 20 }
                scaleType = ImageView.ScaleType.CENTER_CROP
            }

            val infoCol = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 16
                }
                orientation = LinearLayout.VERTICAL
            }

            val tvName = TextView(ctx).apply {
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            }

            val tvSub = TextView(ctx).apply {
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                textSize = 12f
            }

            infoCol.addView(tvName)
            infoCol.addView(tvSub)

            val btnCheck = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(56, 56)
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_modal_circle_primary)
                setPadding(12, 12, 12, 12)
                setColorFilter(ContextCompat.getColor(ctx, R.color.on_primary))
            }

            val divider = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    WindowInsetsHelper.dpToPx(ctx, 1f)
                )
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.divider))
            }

            contentRow.addView(thumb)
            contentRow.addView(infoCol)
            contentRow.addView(btnCheck)
            row.addView(contentRow)
            row.addView(divider)
            return ExViewHolder(row, thumb, tvName, tvSub, btnCheck)
        }

        override fun getItemCount(): Int = filteredList.size

        override fun onBindViewHolder(holder: ExViewHolder, position: Int) {
            val ex = filteredList[position]
            val isSelected = selectedMap.containsKey(ex.id)

            holder.tvName.text = ex.name
            val muscle = ExerciseFilterHelper.displayPrimaryMuscle(ex)
            val equip = ExerciseFilterHelper.displayEquipment(ex)
            holder.tvSub.text = "$muscle • $equip"
            val thumbUrl = ex.gifUrl?.takeIf { it.isNotBlank() }
                ?: ex.thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: SessionManager.getInstance(this@ExercisePickerModalActivity).getCustomExerciseMediaPath(ex.id)
            holder.thumb.loadUrl(thumbUrl, R.drawable.ic_dumbbell_solid)

            holder.row.setBackgroundColor(
                ContextCompat.getColor(
                    this@ExercisePickerModalActivity,
                    if (isSelected) R.color.primary else R.color.surface
                )
            )
            holder.tvName.setTextColor(
                ContextCompat.getColor(this@ExercisePickerModalActivity, if (isSelected) R.color.on_primary else R.color.text_dark)
            )
            holder.tvSub.setTextColor(
                ContextCompat.getColor(this@ExercisePickerModalActivity, if (isSelected) R.color.on_primary else R.color.text_secondary)
            )
            holder.btnCheck.setImageResource(if (isSelected) R.drawable.ic_check_solid else R.drawable.ic_plus_solid)

            val toggle = {
                if (selectedMap.containsKey(ex.id)) {
                    selectedMap.remove(ex.id)
                } else {
                    selectedMap[ex.id] = ex
                }
                val pos = holder.adapterPosition
                if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos)
                val count = selectedMap.size
                binding.btnAddToWorkout.text = if (count > 0) {
                    "Thêm $count bài tập vào lịch"
                } else {
                    getString(R.string.modal_picker_btn_add)
                }
            }

            holder.row.setOnClickListener { toggle() }
            holder.btnCheck.setOnClickListener { toggle() }
        }
    }
}
