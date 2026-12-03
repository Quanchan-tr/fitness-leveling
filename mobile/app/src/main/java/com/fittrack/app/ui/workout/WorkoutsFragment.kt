package com.fittrack.app.ui.workout

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CreateExerciseRequest
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.ExerciseDto
import com.fittrack.app.data.models.WorkoutRoutineDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityWorkoutsBinding
import com.fittrack.app.databinding.ItemExerciseCatalogCardBinding
import com.fittrack.app.ui.aipose.AiPoseCoachActivity
import com.fittrack.app.ui.modal.ExerciseDetailBottomSheet
import com.fittrack.app.ui.routine.CreateRoutineActivity
import com.fittrack.app.ui.routine.RoutineDetailActivity
import com.fittrack.app.util.ExerciseFilterHelper
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale

class WorkoutsFragment : Fragment() {

    private var _binding: ActivityWorkoutsBinding? = null
    private val binding get() = _binding!!

    private lateinit var session: SessionManager

    private val loadedRoutines = mutableListOf<WorkoutRoutineDto>()
    private val selectedRoutineIds = linkedSetOf<String>()
    private var isRoutineSelectionMode = false
    private var lastRoutinesFetchAtMs = 0L

    private val fullExerciseCatalog = mutableListOf<ExerciseDto>()
    private val selectedCatalogEquipments = linkedSetOf<String>()
    private val selectedCatalogMuscles = linkedSetOf<String>()
    private var catalogSearchJob: Job? = null
    private var isCatalogLoaded = false

    private var pendingCustomMediaLocalPath: String? = null
    private var customMediaPreviewView: ImageView? = null
    private var customMediaLabelView: TextView? = null

    private val routineActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (isAdded && _binding != null) {
            fetchRoutinesFromBackend()
        }
    }

    private val pickCustomExMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null || !isAdded) return@registerForActivityResult
        val copied = copyPickedMediaToInternal(uri)
        if (copied != null) {
            pendingCustomMediaLocalPath = copied.absolutePath
            customMediaPreviewView?.let { iv ->
                iv.visibility = View.VISIBLE
                iv.loadUrl(copied.absolutePath, R.drawable.ic_dumbbell_solid)
            }
            customMediaLabelView?.let { tv ->
                tv.visibility = View.VISIBLE
                tv.text = copied.name
            }
        }
    }

    private val dayMeta = listOf(
        Triple("T2", "monday", "Thứ 2"),
        Triple("T3", "tuesday", "Thứ 3"),
        Triple("T4", "wednesday", "Thứ 4"),
        Triple("T5", "thursday", "Thứ 5"),
        Triple("T6", "friday", "Thứ 6"),
        Triple("T7", "saturday", "Thứ 7"),
        Triple("CN", "sunday", "Chủ Nhật")
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityWorkoutsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.bottomNavigation.root.visibility = View.GONE
        WindowInsetsHelper.applyTopHeaderInsets(binding.layoutHeader)

        session = SessionManager.getInstance(requireContext())

        setupSubTabs()
        setupInteractions()
        setupExerciseCatalogControls()
        setupWeeklyScheduleCards()
        setupRefresh()

        selectRoutinesTab(animate = false)
        fetchRoutinesFromBackend()
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null || !isAdded) return
        setupWeeklyScheduleCards()
        if (System.currentTimeMillis() - lastRoutinesFetchAtMs > 20_000L) {
            fetchRoutinesFromBackend()
        }
    }

    override fun onDestroyView() {
        catalogSearchJob?.cancel()
        _binding = null
        super.onDestroyView()
    }

    private fun setupSubTabs() {
        val ctx = requireContext()
        MotionHelper.attachPressScale(binding.tabMyRoutines, binding.tabExerciseCatalog, binding.btnCreateRoutine)
        binding.tabMyRoutines.setOnClickListener { selectRoutinesTab(animate = true) }
        binding.tabExerciseCatalog.setOnClickListener {
            if (isRoutineSelectionMode) exitRoutineSelectionMode()
            MotionHelper.crossfade(binding.scrollExerciseCatalog, binding.scrollRoutines)

            binding.tabExerciseCatalog.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_active)
            binding.tabExerciseCatalog.setTextColor(ContextCompat.getColor(ctx, R.color.white))

            binding.tabMyRoutines.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_inactive)
            binding.tabMyRoutines.setTextColor(ContextCompat.getColor(ctx, R.color.subtab_pill_inactive_text))

            if (!isCatalogLoaded) {
                fetchExercisesFromBackend()
            }
        }
    }

    private fun selectRoutinesTab(animate: Boolean) {
        val b = _binding ?: return
        val ctx = context ?: return
        if (animate) {
            MotionHelper.crossfade(b.scrollRoutines, b.scrollExerciseCatalog)
        } else {
            b.scrollRoutines.visibility = View.VISIBLE
            b.scrollExerciseCatalog.visibility = View.GONE
        }

        b.tabMyRoutines.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_active)
        b.tabMyRoutines.setTextColor(ContextCompat.getColor(ctx, R.color.white))

        b.tabExerciseCatalog.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_inactive)
        b.tabExerciseCatalog.setTextColor(ContextCompat.getColor(ctx, R.color.subtab_pill_inactive_text))
    }

    private fun setupExerciseCatalogControls() {
        binding.etSearchExercise.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val b = _binding ?: return
                b.btnClearExerciseSearch.visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE
                updateCatalogFilterButtons()
                catalogSearchJob?.cancel()
                catalogSearchJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(180)
                    applyExerciseCatalogFilters()
                }
            }
        })

        binding.etSearchExercise.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                applyExerciseCatalogFilters()
                true
            } else {
                false
            }
        }

        binding.btnClearExerciseSearch.setOnClickListener {
            binding.etSearchExercise.setText("")
            applyExerciseCatalogFilters()
        }

        binding.btnCatalogFilterEquipment.setOnClickListener { showCatalogEquipmentDialog() }
        binding.btnCatalogFilterMuscle.setOnClickListener { showCatalogMuscleDialog() }
        binding.btnCatalogResetFilters.setOnClickListener { resetCatalogFilters() }
    }

    private fun resetCatalogFilters() {
        selectedCatalogEquipments.clear()
        selectedCatalogMuscles.clear()
        binding.etSearchExercise.setText("")
        updateCatalogFilterButtons()
        applyExerciseCatalogFilters()
    }

    private fun showCatalogEquipmentDialog() {
        val ctx = context ?: return
        val options = ExerciseFilterHelper.EQUIPMENT_TAXONOMY
        val initialIndices = options.mapIndexedNotNull { idx, item ->
            if (item in selectedCatalogEquipments) idx else null
        }.toSet()

        FitTrackDialogHelper.showMultiChoiceDialog(
            context = ctx,
            title = "Chọn dụng cụ (${options.size})",
            items = options,
            initiallySelected = initialIndices,
            positiveText = "Áp dụng",
            clearText = "Bỏ chọn hết",
            negativeText = "Hủy"
        ) { selectedIndices ->
            selectedCatalogEquipments.clear()
            selectedIndices.forEach { idx ->
                options.getOrNull(idx)?.let { selectedCatalogEquipments.add(it) }
            }
            updateCatalogFilterButtons()
            applyExerciseCatalogFilters()
        }
    }

    private fun showCatalogMuscleDialog() {
        val ctx = context ?: return
        val options = ExerciseFilterHelper.MUSCLE_TAXONOMY
        val initialIndices = options.mapIndexedNotNull { idx, item ->
            if (item in selectedCatalogMuscles) idx else null
        }.toSet()

        FitTrackDialogHelper.showMultiChoiceDialog(
            context = ctx,
            title = "Chọn nhóm cơ (${options.size})",
            items = options,
            initiallySelected = initialIndices,
            positiveText = "Áp dụng",
            clearText = "Bỏ chọn hết",
            negativeText = "Hủy"
        ) { selectedIndices ->
            selectedCatalogMuscles.clear()
            selectedIndices.forEach { idx ->
                options.getOrNull(idx)?.let { selectedCatalogMuscles.add(it) }
            }
            updateCatalogFilterButtons()
            applyExerciseCatalogFilters()
        }
    }

    private fun updateCatalogFilterButtons() {
        val b = _binding ?: return
        val ctx = context ?: return
        val eqActive = selectedCatalogEquipments.isNotEmpty()
        b.btnCatalogFilterEquipment.text = when {
            !eqActive -> "Dụng cụ: Tất cả"
            selectedCatalogEquipments.size == 1 -> selectedCatalogEquipments.first()
            else -> "Dụng cụ (${selectedCatalogEquipments.size})"
        }
        b.btnCatalogFilterEquipment.background = ContextCompat.getDrawable(
            ctx,
            if (eqActive) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
        )
        b.btnCatalogFilterEquipment.setTextColor(
            ContextCompat.getColor(ctx, if (eqActive) R.color.white else R.color.text_dark)
        )

        val msActive = selectedCatalogMuscles.isNotEmpty()
        b.btnCatalogFilterMuscle.text = when {
            !msActive -> "Nhóm cơ: Tất cả"
            selectedCatalogMuscles.size == 1 -> selectedCatalogMuscles.first()
            else -> "Nhóm cơ (${selectedCatalogMuscles.size})"
        }
        b.btnCatalogFilterMuscle.background = ContextCompat.getDrawable(
            ctx,
            if (msActive) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
        )
        b.btnCatalogFilterMuscle.setTextColor(
            ContextCompat.getColor(ctx, if (msActive) R.color.white else R.color.text_dark)
        )

        val hasAny = eqActive || msActive || !b.etSearchExercise.text.isNullOrBlank()
        b.btnCatalogResetFilters.visibility = if (hasAny) View.VISIBLE else View.GONE
    }

    private fun fetchExercisesFromBackend() {
        val b = _binding ?: return
        val ctx = context ?: return
        b.layoutExerciseCatalogStatus.visibility = View.VISIBLE
        b.tvExerciseCatalogStatus.text = "Đang tải thư viện bài tập từ máy chủ..."
        b.btnExerciseCatalogAction.visibility = View.GONE
        b.llExerciseCatalogList.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getExercises(perPage = 2000)
                }
                if (!isAdded || _binding == null) return@launch
                if (response.isSuccessful && response.body()?.data != null) {
                    isCatalogLoaded = true
                    fullExerciseCatalog.clear()
                    fullExerciseCatalog.addAll(response.body()!!.data!!)
                    applyExerciseCatalogFilters()
                } else {
                    showCatalogError("Không thể tải thư viện bài tập (${response.code()}).")
                }
            } catch (_: Exception) {
                if (isAdded && _binding != null) {
                    showCatalogError("Lỗi kết nối máy chủ. Không thể tải danh sách bài tập.")
                }
            }
        }
    }

    private fun showCatalogError(message: String) {
        val b = _binding ?: return
        b.llExerciseCatalogList.visibility = View.GONE
        b.layoutExerciseCatalogStatus.visibility = View.VISIBLE
        b.tvExerciseCatalogStatus.text = message
        b.btnExerciseCatalogAction.visibility = View.VISIBLE
        b.btnExerciseCatalogAction.text = "Thử lại"
        b.btnExerciseCatalogAction.setOnClickListener { fetchExercisesFromBackend() }
    }

    private fun applyExerciseCatalogFilters() {
        val b = _binding ?: return
        if (!isCatalogLoaded && fullExerciseCatalog.isEmpty()) return

        val query = b.etSearchExercise.text.toString()
        val filtered = ExerciseFilterHelper.filterExercises(
            exercises = fullExerciseCatalog,
            query = query,
            selectedEquipments = selectedCatalogEquipments,
            selectedMuscles = selectedCatalogMuscles
        )

        if (filtered.isEmpty()) {
            b.llExerciseCatalogList.removeAllViews()
            b.llExerciseCatalogList.visibility = View.GONE
            b.layoutExerciseCatalogStatus.visibility = View.VISIBLE
            val hasFilter = selectedCatalogEquipments.isNotEmpty() || selectedCatalogMuscles.isNotEmpty() || query.isNotBlank()
            b.tvExerciseCatalogStatus.text = if (hasFilter) {
                "Không tìm thấy bài tập phù hợp."
            } else {
                "Thư viện bài tập hiện đang trống."
            }
            b.btnExerciseCatalogAction.visibility = if (hasFilter) View.VISIBLE else View.GONE
            b.btnExerciseCatalogAction.text = "Đặt lại bộ lọc"
            b.btnExerciseCatalogAction.setOnClickListener { resetCatalogFilters() }
            return
        }

        b.layoutExerciseCatalogStatus.visibility = View.GONE
        b.llExerciseCatalogList.visibility = View.VISIBLE
        renderExerciseCatalog(filtered.take(120), filtered.size)
    }

    private fun renderExerciseCatalog(exercises: List<ExerciseDto>, totalMatches: Int) {
        val b = _binding ?: return
        val ctx = context ?: return
        b.llExerciseCatalogList.removeAllViews()
        val inflater = LayoutInflater.from(ctx)

        val countBanner = TextView(ctx).apply {
            text = if (totalMatches > exercises.size) {
                "Hiển thị ${exercises.size} / $totalMatches bài tập phù hợp"
            } else {
                "$totalMatches bài tập"
            }
            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            textSize = 12f
            setPadding(4, 0, 4, 8)
        }
        b.llExerciseCatalogList.addView(countBanner)

        for (ex in exercises) {
            val itemBinding = ItemExerciseCatalogCardBinding.inflate(inflater, b.llExerciseCatalogList, false)
            itemBinding.tvItemExerciseName.text = ex.name
            val muscle = ExerciseFilterHelper.displayPrimaryMuscle(ex)
            val equip = ExerciseFilterHelper.displayEquipment(ex)
            itemBinding.tvItemExerciseMuscle.text = "$muscle • $equip"
            itemBinding.tvItemExerciseCategory.text = muscle.uppercase(Locale.US)

            itemBinding.tvItemExerciseAiBadge.visibility =
                if (ex.hasAiCheck || ex.hasPoseCheck) View.VISIBLE else View.GONE

            val imgUrl = ex.gifUrl?.takeIf { it.isNotBlank() }
                ?: ex.thumbnailUrl?.takeIf { it.isNotBlank() }
                ?: session.getCustomExerciseMediaPath(ex.id)
            itemBinding.ivItemExerciseThumb.loadUrl(imgUrl, R.drawable.ic_dumbbell_solid)

            itemBinding.root.setOnClickListener {
                ExerciseDetailBottomSheet.newInstance(ex).show(childFragmentManager, "exercise_detail")
            }

            b.llExerciseCatalogList.addView(itemBinding.root)
        }
    }

    fun fetchRoutinesFromBackend(onFinished: (() -> Unit)? = null) {
        val b = _binding ?: return
        val ctx = context ?: return
        if (!session.isLoggedIn) {
            loadedRoutines.clear()
            renderFoldersAndRoutines()
            setupWeeklyScheduleCards()
            onFinished?.invoke()
            return
        }

        if (loadedRoutines.isEmpty()) {
            b.tvRoutinesStatus.visibility = View.VISIBLE
            b.tvRoutinesStatus.text = "Đang tải lịch tập..."
            b.layoutRoutinesEmpty.visibility = View.GONE
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getRoutines()
                }
                if (!isAdded || _binding == null) return@launch
                if (response.isSuccessful && response.body()?.data != null) {
                    lastRoutinesFetchAtMs = System.currentTimeMillis()
                    binding.tvRoutinesStatus.visibility = View.GONE
                    loadedRoutines.clear()
                    loadedRoutines.addAll(response.body()!!.data!!)
                    session.saveUserRoutines(loadedRoutines)
                    renderFoldersAndRoutines()
                    setupWeeklyScheduleCards()
                } else {
                    showRoutinesError("Không thể tải lịch tập (${response.code()}). Chạm để thử lại.")
                }
            } catch (_: Exception) {
                if (isAdded && _binding != null) {
                    showRoutinesError("Lỗi kết nối máy chủ. Chạm để thử lại.")
                }
            } finally {
                onFinished?.invoke()
            }
        }
    }

    private fun showRoutinesError(msg: String) {
        val b = _binding ?: return
        val ctx = context ?: return
        if (loadedRoutines.isEmpty()) {
            b.tvRoutinesStatus.visibility = View.VISIBLE
            b.tvRoutinesStatus.text = msg
            b.tvRoutinesStatus.setOnClickListener { fetchRoutinesFromBackend() }
            b.layoutRoutinesEmpty.visibility = View.GONE
        } else {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderFoldersAndRoutines() {
        val b = _binding ?: return
        val container = b.llRoutinesContainer
        container.removeAllViews()

        if (loadedRoutines.isEmpty()) {
            b.layoutRoutinesEmpty.visibility = View.VISIBLE
            if (isRoutineSelectionMode) exitRoutineSelectionMode()
            return
        }

        b.layoutRoutinesEmpty.visibility = View.GONE
        loadedRoutines.forEach { routine ->
            container.addView(buildRoutineCardView(routine))
        }
    }

    private fun enterRoutineSelectionMode(initialId: String) {
        isRoutineSelectionMode = true
        selectedRoutineIds.clear()
        selectedRoutineIds.add(initialId)
        updateSelectionBar()
        renderFoldersAndRoutines()
    }

    private fun exitRoutineSelectionMode() {
        isRoutineSelectionMode = false
        selectedRoutineIds.clear()
        _binding?.layoutRoutineSelectionBar?.visibility = View.GONE
        renderFoldersAndRoutines()
    }

    private fun updateSelectionBar() {
        val b = _binding ?: return
        if (!isRoutineSelectionMode) {
            b.layoutRoutineSelectionBar.visibility = View.GONE
            return
        }
        b.layoutRoutineSelectionBar.visibility = View.VISIBLE
        b.tvRoutineSelectionCount.text = "Đã chọn ${selectedRoutineIds.size} lịch tập"
        b.btnDeleteSelectedRoutines.isEnabled = selectedRoutineIds.isNotEmpty()
    }

    private fun buildRoutineCardView(routine: WorkoutRoutineDto): View {
        val ctx = requireContext()
        val isSelected = isRoutineSelectionMode && routine.id in selectedRoutineIds

        val card = LinearLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
            background = ContextCompat.getDrawable(
                ctx,
                if (isSelected) R.drawable.bg_card_selected_orange else R.drawable.bg_card_white
            )
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            isClickable = true
            isFocusable = true
        }

        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tvName = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = routine.title
            setTextColor(ContextCompat.getColor(ctx, if (isSelected) R.color.white else R.color.text_dark))
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        }

        val btnMore = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(64, 64)
            setPadding(12, 12, 12, 12)
            setImageResource(if (isSelected) R.drawable.ic_check_solid else R.drawable.ic_more_vert)
            setColorFilter(ContextCompat.getColor(ctx, if (isSelected) R.color.white else R.color.icon_tint))
            visibility = if (isRoutineSelectionMode && !isSelected) View.INVISIBLE else View.VISIBLE
            setOnClickListener { anchor ->
                if (!isRoutineSelectionMode) {
                    showRoutineActionMenu(anchor, routine)
                }
            }
        }

        headerRow.addView(tvName)
        headerRow.addView(btnMore)
        card.addView(headerRow)

        val isRestDay = (routine.routineData?.get("is_rest_day") as? Boolean) == true
        val savedExercises = extractRoutineExercises(routine.routineData).also { parsed ->
            if (parsed.isNotEmpty()) {
                session.saveRoutineExercises(routine.id, parsed)
            }
        }

        val daysLabel = routine.scheduleDays.orEmpty().mapNotNull { iso ->
            dayMeta.firstOrNull { it.second.equals(iso, ignoreCase = true) }?.first
        }.joinToString(", ")

        val statsText = when {
            isRestDay -> "Ngày nghỉ ngơi & phục hồi" + if (daysLabel.isNotBlank()) " • $daysLabel" else ""
            savedExercises.isNotEmpty() -> {
                val totalSets = savedExercises.sumOf { it.setsCount }
                "${savedExercises.size} bài tập • $totalSets hiệp" + if (daysLabel.isNotBlank()) " • $daysLabel" else ""
            }
            else -> routine.description?.takeIf { it.isNotBlank() } ?: "Chưa có bài tập"
        }

        val tvStats = TextView(ctx).apply {
            text = statsText
            setTextColor(ContextCompat.getColor(ctx, if (isSelected) R.color.white else R.color.text_secondary))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 4 }
        }
        card.addView(tvStats)

        if (savedExercises.isNotEmpty() && !isRestDay) {
            val previewBox = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 14 }
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                orientation = LinearLayout.VERTICAL
                setPadding(20, 14, 20, 14)
            }
            savedExercises.take(3).forEach { ex ->
                val tvEx = TextView(ctx).apply {
                    val repInfo = if (ex.reps > 0) " × ${ex.reps} reps" else ""
                    text = "• ${ex.name} — ${ex.setsCount} sets$repInfo"
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 11.5f
                    setPadding(0, 4, 0, 4)
                }
                previewBox.addView(tvEx)
            }
            if (savedExercises.size > 3) {
                val tvMore = TextView(ctx).apply {
                    text = "+ ${savedExercises.size - 3} bài tập khác"
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    textSize = 11f
                }
                previewBox.addView(tvMore)
            }
            card.addView(previewBox)
        }

        if (!isRoutineSelectionMode) {
            val openDetail = {
                routineActivityLauncher.launch(Intent(ctx, RoutineDetailActivity::class.java).apply {
                    putExtra("ROUTINE_TITLE", routine.title)
                    putExtra("ROUTINE_ID", routine.id)
                })
            }

            val btnOpen = MaterialButton(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    WindowInsetsHelper.dpToPx(ctx, 38f)
                ).apply { topMargin = 14 }
                text = getString(R.string.workouts_view_routine_detail_action)
                textSize = 12f
                isAllCaps = false
                setTextColor(ContextCompat.getColor(ctx, R.color.white))
                backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.primary)
                cornerRadius = WindowInsetsHelper.dpToPx(ctx, 10f)
                setOnClickListener { openDetail() }
            }
            card.addView(btnOpen)

            card.setOnClickListener { openDetail() }
        } else {
            card.setOnClickListener {
                if (routine.id in selectedRoutineIds) {
                    selectedRoutineIds.remove(routine.id)
                } else {
                    selectedRoutineIds.add(routine.id)
                }
                if (selectedRoutineIds.isEmpty()) {
                    exitRoutineSelectionMode()
                } else {
                    updateSelectionBar()
                    renderFoldersAndRoutines()
                }
            }
        }

        card.setOnLongClickListener {
            if (!isRoutineSelectionMode) {
                enterRoutineSelectionMode(routine.id)
            }
            true
        }

        return card
    }

    private fun setupInteractions() {
        val openCreateRoutine = {
            routineActivityLauncher.launch(Intent(requireContext(), CreateRoutineActivity::class.java))
        }
        binding.btnCreateRoutine.setOnClickListener { openCreateRoutine() }
        binding.btnEmptyCreateRoutine.setOnClickListener { openCreateRoutine() }

        binding.cardAiPoseCoachEntry.setOnClickListener {
            startActivity(Intent(requireContext(), AiPoseCoachActivity::class.java))
        }
        binding.cardAiPlannerEntry.setOnClickListener {
            routineActivityLauncher.launch(Intent(requireContext(), AiWorkoutPlannerActivity::class.java))
        }
        binding.btnOpenAiPlanner.setOnClickListener {
            routineActivityLauncher.launch(Intent(requireContext(), AiWorkoutPlannerActivity::class.java))
        }

        binding.btnAddCustomExercise.setOnClickListener {
            showCreateCustomExerciseDialog()
        }

        binding.btnCancelRoutineSelection.setOnClickListener {
            exitRoutineSelectionMode()
        }

        binding.btnDeleteSelectedRoutines.setOnClickListener {
            confirmBatchDeleteRoutines()
        }
    }

    private fun confirmBatchDeleteRoutines() {
        val ctx = context ?: return
        val count = selectedRoutineIds.size
        if (count == 0) return

        FitTrackDialogHelper.showConfirmDialog(
            context = ctx,
            title = "Xóa $count lịch tập?",
            message = "Các lịch tập đã chọn sẽ bị xóa khỏi tài khoản của bạn.",
            positiveText = "Xóa",
            negativeText = "Hủy",
            isDestructive = true
        ) {
            val idsToDelete = selectedRoutineIds.toList()
            _binding?.btnDeleteSelectedRoutines?.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                var failed = 0
                val api = ApiClient.getService(ctx)
                withContext(Dispatchers.IO) {
                    idsToDelete.forEach { id ->
                        try {
                            val res = api.deleteRoutine(id)
                            if (!res.isSuccessful) failed++
                        } catch (_: Exception) {
                            failed++
                        }
                    }
                }
                if (!isAdded || _binding == null) return@launch
                exitRoutineSelectionMode()
                fetchRoutinesFromBackend()
                val msg = if (failed == 0) {
                    "Đã xóa ${idsToDelete.size} lịch tập."
                } else {
                    "Đã xóa ${idsToDelete.size - failed}/${idsToDelete.size} lịch tập (lỗi $failed mục)."
                }
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun todayKey(): String {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "T2"
            Calendar.TUESDAY -> "T3"
            Calendar.WEDNESDAY -> "T4"
            Calendar.THURSDAY -> "T5"
            Calendar.FRIDAY -> "T6"
            Calendar.SATURDAY -> "T7"
            else -> "CN"
        }
    }

    private fun routinesForDay(isoDay: String): List<WorkoutRoutineDto> {
        return loadedRoutines.filter { r ->
            r.scheduleDays?.any { it.equals(isoDay, ignoreCase = true) } == true
        }
    }

    private fun setupWeeklyScheduleCards() {
        val b = _binding ?: return
        val ctx = context ?: return
        val cards = mapOf(
            "T2" to Triple(b.cardDayT2, b.badgeDayT2, b.tvDayT2Routine),
            "T3" to Triple(b.cardDayT3, b.badgeDayT3, b.tvDayT3Routine),
            "T4" to Triple(b.cardDayT4, b.badgeDayT4, b.tvDayT4Routine),
            "T5" to Triple(b.cardDayT5, b.badgeDayT5, b.tvDayT5Routine),
            "T6" to Triple(b.cardDayT6, b.badgeDayT6, b.tvDayT6Routine),
            "T7" to Triple(b.cardDayT7, b.badgeDayT7, b.tvDayT7Routine),
            "CN" to Triple(b.cardDayCn, b.badgeDayCn, b.tvDayCnRoutine)
        )
        val currentTodayKey = todayKey()

        dayMeta.forEach { (key, isoDay, dayName) ->
            val triple = cards[key] ?: return@forEach
            val (card, badge, tvRoutine) = triple
            val dayRoutines = routinesForDay(isoDay)
            val isToday = key == currentTodayKey
            val allRestDays = dayRoutines.isNotEmpty() &&
                dayRoutines.all { (it.routineData?.get("is_rest_day") as? Boolean) == true }

            if (isToday) {
                badge.text = "Hôm nay"
                badge.background = ContextCompat.getDrawable(ctx, R.drawable.bg_badge_streak)
                badge.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            } else if (dayRoutines.isEmpty() || allRestDays) {
                badge.text = "Nghỉ"
                badge.background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                badge.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            } else {
                badge.text = "${dayRoutines.size} buổi"
                badge.background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                badge.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            }

            if (dayRoutines.isEmpty()) {
                tvRoutine.text = "Nghỉ ngơi"
                tvRoutine.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            } else if (allRestDays) {
                tvRoutine.text = dayRoutines.joinToString("\n") { it.title }
                tvRoutine.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            } else {
                tvRoutine.text = dayRoutines.joinToString("\n") { it.title }
                tvRoutine.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            }

            card.setOnClickListener {
                showDayScheduleDialog(isoDay, dayName)
            }
        }
    }

    private fun showDayScheduleDialog(isoDay: String, dayName: String) {
        val ctx = context ?: return
        val dialogView = LayoutInflater.from(ctx).inflate(R.layout.dialog_day_schedule, null, false)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tv_day_dialog_title)
        val tvSub = dialogView.findViewById<TextView>(R.id.tv_day_dialog_subtitle)
        val llList = dialogView.findViewById<LinearLayout>(R.id.ll_day_routines_list)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btn_day_dialog_close)
        val btnRest = dialogView.findViewById<MaterialButton>(R.id.btn_day_dialog_rest)
        val btnAssign = dialogView.findViewById<MaterialButton>(R.id.btn_day_dialog_assign)

        val dayRoutines = routinesForDay(isoDay)
        val existingRestRoutine = dayRoutines.firstOrNull {
            (it.routineData?.get("is_rest_day") as? Boolean) == true
        }
        tvTitle.text = "Lịch tập $dayName"
        tvSub.text = when {
            existingRestRoutine != null -> "$dayName đang là ngày nghỉ phục hồi"
            dayRoutines.isEmpty() -> "Chưa có lịch tập nào được xếp vào $dayName."
            else -> "${dayRoutines.size} buổi tập đã lên lịch"
        }
        btnRest.text = if (existingRestRoutine != null) "Bỏ ngày nghỉ" else "Ngày nghỉ"

        val dialog = AlertDialog.Builder(ctx).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        if (dayRoutines.isEmpty()) {
            val emptyBox = LinearLayout(ctx).apply {
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                orientation = LinearLayout.VERTICAL
                setPadding(24, 24, 24, 24)
            }
            emptyBox.addView(TextView(ctx).apply {
                text = "Ngày nghỉ ngơi & phục hồi."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            })
            emptyBox.addView(TextView(ctx).apply {
                text = "Bạn có thể xếp một lịch tập có sẵn, tạo lịch mới hoặc đánh dấu ngày nghỉ."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                textSize = 12.5f
                setPadding(0, 6, 0, 0)
            })
            llList.addView(emptyBox)
        } else {
            dayRoutines.forEach { routine ->
                val routineExercises = extractRoutineExercises(routine.routineData)
                val isRest = (routine.routineData?.get("is_rest_day") as? Boolean) == true

                val rCard = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 14 }
                    background = ContextCompat.getDrawable(ctx, R.drawable.bg_card_selectable)
                    orientation = LinearLayout.VERTICAL
                    setPadding(22, 18, 22, 18)
                }

                rCard.addView(TextView(ctx).apply {
                    text = routine.title
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 15f
                    typeface = Typeface.DEFAULT_BOLD
                })

                if (isRest) {
                    rCard.addView(TextView(ctx).apply {
                        text = "Ngày nghỉ phục hồi"
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                        textSize = 12.5f
                        setPadding(0, 6, 0, 0)
                    })
                } else if (routineExercises.isEmpty()) {
                    rCard.addView(TextView(ctx).apply {
                        text = "Chưa có bài tập trong lịch này"
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                        textSize = 12.5f
                        setPadding(0, 6, 0, 0)
                    })
                } else {
                    routineExercises.forEachIndexed { idx, ex ->
                        val repsText = if (ex.reps > 0) " × ${ex.reps} reps" else ""
                        rCard.addView(TextView(ctx).apply {
                            text = "${idx + 1}. ${ex.name} (${ex.setsCount} hiệp$repsText)"
                            setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                            textSize = 12.5f
                            setPadding(0, 6, 0, 0)
                        })
                    }
                }

                val actionsRow = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 14 }
                    orientation = LinearLayout.HORIZONTAL
                }

                val btnDetail = MaterialButton(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(ctx, 40f), 1f)
                    text = "Chi tiết"
                    textSize = 12f
                    isAllCaps = false
                    setTextColor(ContextCompat.getColor(ctx, R.color.white))
                    backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.primary)
                    cornerRadius = WindowInsetsHelper.dpToPx(ctx, 10f)
                    setOnClickListener {
                        dialog.dismiss()
                        routineActivityLauncher.launch(Intent(ctx, RoutineDetailActivity::class.java).apply {
                            putExtra("ROUTINE_ID", routine.id)
                            putExtra("ROUTINE_TITLE", routine.title)
                        })
                    }
                }

                val btnRemoveDay = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(ctx, 40f), 1f).apply {
                        marginStart = 8
                    }
                    text = "Gỡ khỏi $dayName"
                    textSize = 12f
                    isAllCaps = false
                    setTextColor(ContextCompat.getColor(ctx, R.color.error))
                    strokeColor = ContextCompat.getColorStateList(ctx, R.color.border_card)
                    cornerRadius = WindowInsetsHelper.dpToPx(ctx, 10f)
                    setOnClickListener {
                        dialog.dismiss()
                        toggleRoutineDayOnServer(routine, isoDay, add = false)
                    }
                }

                actionsRow.addView(btnDetail)
                actionsRow.addView(btnRemoveDay)
                rCard.addView(actionsRow)
                llList.addView(rCard)
            }
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnRest.setOnClickListener {
            dialog.dismiss()
            toggleRestDayOnServer(isoDay, dayName, existingRestRoutine)
        }
        btnAssign.setOnClickListener {
            dialog.dismiss()
            showAssignRoutineToDayDialog(isoDay, dayName)
        }

        dialog.show()
    }

    private fun toggleRestDayOnServer(
        isoDay: String,
        dayName: String,
        existingRestRoutine: WorkoutRoutineDto?
    ) {
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val api = ApiClient.getService(ctx)
                val res = withContext(Dispatchers.IO) {
                    if (existingRestRoutine != null) {
                        val remainingDays = existingRestRoutine.scheduleDays.orEmpty()
                            .filterNot { it.equals(isoDay, ignoreCase = true) }
                        if (remainingDays.isEmpty()) {
                            api.deleteRoutine(existingRestRoutine.id)
                        } else {
                            api.updateRoutine(
                                existingRestRoutine.id,
                                CreateRoutineRequest(
                                    title = existingRestRoutine.title,
                                    description = existingRestRoutine.description,
                                    targetSplit = existingRestRoutine.targetSplit ?: "rest",
                                    scheduleDays = remainingDays,
                                    routineData = existingRestRoutine.routineData,
                                    isActive = existingRestRoutine.isActive
                                )
                            )
                        }
                    } else {
                        api.createRoutine(
                            java.util.UUID.randomUUID().toString(),
                            CreateRoutineRequest(
                                title = "Ngày nghỉ ($dayName)",
                                description = "Ngày nghỉ ngơi & phục hồi",
                                targetSplit = "rest",
                                scheduleDays = listOf(isoDay),
                                routineData = mapOf(
                                    "is_rest_day" to true,
                                    "exercises" to emptyList<Any>()
                                ),
                                isActive = true
                            )
                        )
                    }
                }
                if (!isAdded || _binding == null) return@launch
                if (res.isSuccessful) {
                    fetchRoutinesFromBackend()
                } else {
                    Toast.makeText(ctx, "Không thể cập nhật (${res.code()})", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAssignRoutineToDayDialog(isoDay: String, dayName: String) {
        val ctx = context ?: return
        val candidates = loadedRoutines.filter { r ->
            val isRest = (r.routineData?.get("is_rest_day") as? Boolean) == true
            !isRest && r.scheduleDays?.none { it.equals(isoDay, ignoreCase = true) } != false
        }
        if (candidates.isEmpty()) {
            FitTrackDialogHelper.showConfirmDialog(
                context = ctx,
                title = "Chưa có lịch tập khả dụng",
                message = "Bạn chưa có lịch tập nào để xếp vào $dayName. Tạo lịch tập mới ngay?",
                positiveText = "Tạo lịch tập",
                negativeText = "Đóng"
            ) {
                routineActivityLauncher.launch(Intent(ctx, CreateRoutineActivity::class.java).apply {
                    putExtra("INITIAL_DAY_ISO", isoDay)
                })
            }
            return
        }

        val titles = candidates.map { it.title }
        FitTrackDialogHelper.showSingleChoiceDialog(
            context = ctx,
            title = "Xếp lịch tập vào $dayName",
            items = titles,
            neutralText = "Tạo lịch mới",
            onNeutral = {
                routineActivityLauncher.launch(Intent(ctx, CreateRoutineActivity::class.java).apply {
                    putExtra("INITIAL_DAY_ISO", isoDay)
                })
            },
            closeText = "Đóng"
        ) { idx ->
            toggleRoutineDayOnServer(candidates[idx], isoDay, add = true)
        }
    }

    private fun toggleRoutineDayOnServer(routine: WorkoutRoutineDto, isoDay: String, add: Boolean) {
        val ctx = context ?: return
        val updatedDays = routine.scheduleDays.orEmpty().toMutableList()
        if (add) {
            if (updatedDays.none { it.equals(isoDay, ignoreCase = true) }) updatedDays.add(isoDay)
        } else {
            updatedDays.removeAll { it.equals(isoDay, ignoreCase = true) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).updateRoutine(
                        routine.id,
                        CreateRoutineRequest(
                            title = routine.title,
                            description = routine.description,
                            targetSplit = routine.targetSplit ?: "full_body",
                            scheduleDays = updatedDays,
                            routineData = routine.routineData,
                            isActive = routine.isActive
                        )
                    )
                }
                if (!isAdded || _binding == null) return@launch
                if (res.isSuccessful) {
                    fetchRoutinesFromBackend()
                    Toast.makeText(ctx, "Đã cập nhật lịch tuần.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "Không thể cập nhật (${res.code()})", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun copyPickedMediaToInternal(uri: Uri): File? {
        val ctx = context ?: return null
        return try {
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val ext = when {
                mime.contains("video") -> "mp4"
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }
            val dir = File(ctx.filesDir, "custom_exercise_media").apply { mkdirs() }
            val outFile = File(dir, "ex_${System.currentTimeMillis()}.$ext")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            outFile.takeIf { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            null
        }
    }

    private fun showCreateCustomExerciseDialog() {
        val ctx = context ?: return
        val view = LayoutInflater.from(ctx).inflate(R.layout.dialog_create_custom_exercise, null, false)
        val etName = view.findViewById<android.widget.EditText>(R.id.et_custom_ex_name)
        val etMuscle = view.findViewById<android.widget.EditText>(R.id.et_custom_ex_muscle)
        val etInstructions = view.findViewById<android.widget.EditText>(R.id.et_custom_ex_instructions)
        val btnPickMedia = view.findViewById<MaterialButton>(R.id.btn_pick_custom_ex_media)
        val ivPreview = view.findViewById<ImageView>(R.id.iv_custom_ex_preview)
        val tvMediaName = view.findViewById<TextView>(R.id.tv_custom_ex_media_name)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btn_cancel_custom_ex)
        val btnSave = view.findViewById<MaterialButton>(R.id.btn_save_custom_ex)

        pendingCustomMediaLocalPath = null
        customMediaPreviewView = ivPreview
        customMediaLabelView = tvMediaName

        val dialog = AlertDialog.Builder(ctx).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.setOnDismissListener {
            customMediaPreviewView = null
            customMediaLabelView = null
        }
        btnPickMedia.setOnClickListener {
            pickCustomExMediaLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) {
                Toast.makeText(ctx, "Vui lòng nhập tên bài tập!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!session.isLoggedIn) {
                Toast.makeText(ctx, "Vui lòng đăng nhập để tạo bài tập", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val rawMuscle = etMuscle.text.toString().trim().lowercase(Locale.US)
            val backendMuscleGroup = when {
                rawMuscle.contains("chest") || rawMuscle.contains("ngực") -> "chest"
                rawMuscle.contains("back") || rawMuscle.contains("lưng") || rawMuscle.contains("xô") -> "back"
                rawMuscle.contains("leg") || rawMuscle.contains("chân") || rawMuscle.contains("đùi") || rawMuscle.contains("mông") -> "legs"
                rawMuscle.contains("core") || rawMuscle.contains("abs") || rawMuscle.contains("bụng") -> "core"
                else -> "full_body"
            }
            val instructions = etInstructions.text.toString().trim()
                .ifEmpty { "Thực hiện đúng biên độ động tác và kiểm soát nhịp thở." }

            btnSave.isEnabled = false
            btnSave.text = "Đang lưu..."

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).createExercise(
                            CreateExerciseRequest(
                                name = name,
                                description = instructions,
                                muscleGroup = backendMuscleGroup,
                                equipment = "Bodyweight",
                                difficulty = "beginner"
                            )
                        )
                    }
                    if (!isAdded || _binding == null) return@launch
                    if (res.isSuccessful && res.body()?.data != null) {
                        val created = res.body()!!.data!!
                        pendingCustomMediaLocalPath?.let { localPath ->
                            session.saveCustomExerciseMediaPath(created.id, localPath)
                        }
                        if (fullExerciseCatalog.none { it.id == created.id || it.name.equals(created.name, ignoreCase = true) }) {
                            fullExerciseCatalog.add(0, created)
                        }
                        applyExerciseCatalogFilters()
                        Toast.makeText(
                            ctx,
                            "Đã lưu bài tập \"$name\".",
                            Toast.LENGTH_SHORT
                        ).show()
                        dialog.dismiss()
                    } else {
                        btnSave.isEnabled = true
                        btnSave.text = "Lưu bài tập"
                        Toast.makeText(ctx, "Không thể tạo bài tập (${res.code()})", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    if (isAdded) {
                        btnSave.isEnabled = true
                        btnSave.text = "Lưu bài tập"
                        Toast.makeText(ctx, "Lỗi kết nối máy chủ. Không thể lưu bài tập.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        dialog.show()
    }

    private fun showRoutineActionMenu(anchorView: View, routine: WorkoutRoutineDto) {
        val ctx = context ?: return
        FitTrackDialogHelper.showActionSheetDialog(
            context = ctx,
            title = routine.title,
            actions = listOf(
                "Xếp vào lịch tuần" to { showAddToScheduleDialog(routine) },
                "Chỉnh sửa lịch tập" to {
                    routineActivityLauncher.launch(Intent(ctx, CreateRoutineActivity::class.java).apply {
                        putExtra("ROUTINE_ID", routine.id)
                        putExtra("ROUTINE_TITLE", routine.title)
                    })
                },
                "Xóa lịch tập" to { showDeleteConfirmDialog(routine) }
            ),
            destructiveIndices = setOf(2),
            closeText = "Đóng"
        )
    }

    private fun showAddToScheduleDialog(routine: WorkoutRoutineDto) {
        val ctx = context ?: return
        val labels = dayMeta.map { it.third }
        val currentDays = routine.scheduleDays.orEmpty().map { it.lowercase(Locale.US) }.toSet()
        val initialIndices = dayMeta.mapIndexedNotNull { idx, (_, iso, _) ->
            if (iso in currentDays) idx else null
        }.toSet()

        FitTrackDialogHelper.showMultiChoiceDialog(
            context = ctx,
            title = "Chọn ngày tập cho \"${routine.title}\"",
            items = labels,
            initiallySelected = initialIndices,
            positiveText = "Lưu lịch",
            clearText = "Bỏ hết",
            negativeText = "Hủy"
        ) { selectedIndices ->
            val updatedDays = selectedIndices.mapNotNull { idx -> dayMeta.getOrNull(idx)?.second }
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).updateRoutine(
                            routine.id,
                            CreateRoutineRequest(
                                title = routine.title,
                                description = routine.description,
                                targetSplit = routine.targetSplit ?: "full_body",
                                scheduleDays = updatedDays,
                                routineData = routine.routineData,
                                isActive = routine.isActive
                            )
                        )
                    }
                    if (!isAdded || _binding == null) return@launch
                    if (res.isSuccessful) {
                        fetchRoutinesFromBackend()
                        Toast.makeText(ctx, "Đã cập nhật lịch tuần.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "Không thể cập nhật (${res.code()})", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showDeleteConfirmDialog(routine: WorkoutRoutineDto) {
        val ctx = context ?: return
        FitTrackDialogHelper.showConfirmDialog(
            context = ctx,
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa lịch tập \"${routine.title}\" không?",
            positiveText = "Xóa",
            negativeText = "Hủy",
            isDestructive = true
        ) {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).deleteRoutine(routine.id)
                    }
                    if (!isAdded || _binding == null) return@launch
                    if (res.isSuccessful) {
                        loadedRoutines.removeAll { it.id == routine.id }
                        renderFoldersAndRoutines()
                        setupWeeklyScheduleCards()
                        Toast.makeText(ctx, "Đã xóa \"${routine.title}\"", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "Không thể xóa (${res.code()})", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupRefresh() {
        binding.swipeRefreshWorkouts.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshWorkouts.setOnRefreshListener {
            fetchRoutinesFromBackend { _binding?.swipeRefreshWorkouts?.isRefreshing = false }
            fetchExercisesFromBackend()
        }
    }
}
