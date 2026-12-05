package com.fittrack.app.ui.admin

import com.fittrack.app.ui.BaseActivity
import android.net.Uri
import android.os.Bundle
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
import com.fittrack.app.data.models.AdminExerciseDto
import com.fittrack.app.data.models.AdminExerciseReportDto
import com.fittrack.app.data.models.AdminResolveReportRequest
import com.fittrack.app.data.models.AdminUpsertExerciseRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityAdminListBinding
import com.fittrack.app.util.loadUrl
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AdminExercisesActivity : BaseActivity() {

    private lateinit var binding: ActivityAdminListBinding
    private lateinit var session: SessionManager
    private val adapter = AdminRecordAdapter()

    private var activeFilter = "catalog"
    private var searchQuery = ""
    private var pendingMediaUri: Uri? = null
    private var onMediaPicked: ((Uri) -> Unit)? = null

    private val pickMediaLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pendingMediaUri = uri
            onMediaPicked?.invoke(uri)
        }
    }

    private val muscleOptions = listOf(
        "Cơ ngực",
        "Cơ lưng",
        "Cơ vai",
        "Bắp tay",
        "Cẳng tay",
        "Cơ bụng / Eo",
        "Đùi",
        "Bắp chân",
        "Cơ cổ",
        "Tim mạch (Cardio)"
    )

    private val equipmentOptions = listOf(
        "Trọng lượng cơ thể",
        "Tạ đơn (Dumbbell)",
        "Tạ đòn (Barbell)",
        "Tạ bình vôi (Kettlebell)",
        "Máy kéo cáp (Cable)",
        "Dây kháng lực (Band)",
        "Bóng thể lực",
        "Bóng thăng bằng",
        "Dây nhảy / Dây thừng",
        "Có thêm tạ"
    )

    private val filterOptions = listOf(
        "catalog" to "Kho bài tập",
        "pending" to "Chờ duyệt",
        "reports" to "Báo cáo lỗi",
        "trashed" to "Đã xóa"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = SessionManager.getInstance(this)
        if (!session.isAdmin) {
            finish()
            return
        }

        binding = ActivityAdminListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.initAdminListScreen(
            activity = this,
            tab = AdminNavTab.EXERCISES,
            title = "Bài tập & Kiểm duyệt",
            subtitle = "Quản lý kho bài tập, duyệt đóng góp và xử lý báo cáo",
            searchHint = "Tìm tên bài tập...",
            showAddButton = true,
            adapter = adapter,
            onSearchChanged = { q ->
                searchQuery = q
                loadData()
            },
            onAddClicked = { showExerciseDialog(null) }
        )

        renderFilters()
        loadData()
        if (intent.getBooleanExtra("OPEN_ADD_MODAL", false)) {
            showExerciseDialog(null)
        }
    }

    private fun renderFilters() {
        binding.renderFilterPills(this, filterOptions, activeFilter) { selected ->
            activeFilter = selected
            binding.etAdminSearch.visibility = if (selected == "reports") View.GONE else View.VISIBLE
            renderFilters()
            loadData()
        }
    }

    private fun loadData() {
        binding.pbLoading.visibility = View.VISIBLE
        binding.tvEmpty.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val api = ApiClient.getService(this@AdminExercisesActivity)
                if (activeFilter == "reports") {
                    val res = withContext(Dispatchers.IO) { api.getAdminExerciseReports(status = "pending", perPage = 50) }
                    if (res.isSuccessful) {
                        bindReports(res.body()?.data.orEmpty())
                    } else {
                        Toast.makeText(this@AdminExercisesActivity, "Lỗi tải báo cáo (${res.code()})", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val res = withContext(Dispatchers.IO) {
                        api.getAdminExercises(
                            q = if (activeFilter == "catalog") searchQuery.ifBlank { null } else null,
                            status = if (activeFilter == "pending") "under_review" else "all",
                            trashed = if (activeFilter == "trashed") "only" else null,
                            perPage = 50
                        )
                    }
                    if (res.isSuccessful) {
                        bindExercises(res.body()?.data.orEmpty())
                    } else {
                        Toast.makeText(this@AdminExercisesActivity, "Lỗi tải bài tập (${res.code()})", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this@AdminExercisesActivity, "Lỗi mạng: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.pbLoading.visibility = View.GONE
            }
        }
    }

    private fun bindExercises(list: List<AdminExerciseDto>) {
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        val blue = ContextCompat.getColor(this, R.color.primary_blue)
        val emerald = ContextCompat.getColor(this, R.color.admin_emerald)
        val emeraldBg = ContextCompat.getColor(this, R.color.admin_emerald_bg)
        val warnColor = ContextCompat.getColor(this, R.color.warning)
        val warnBg = ContextCompat.getColor(this, R.color.warning_bg)
        val errorColor = ContextCompat.getColor(this, R.color.error)
        val errorBg = ContextCompat.getColor(this, R.color.error_bg)
        val secondary = ContextCompat.getColor(this, R.color.admin_text_secondary)
        val surface = ContextCompat.getColor(this, R.color.admin_surface)
        val white = ContextCompat.getColor(this, R.color.white)

        val cards = list.map { ex ->
            val isTrashed = !ex.deletedAt.isNullOrBlank()
            val (badgeText, badgeBg, badgeFg) = when {
                isTrashed -> Triple("Đã xóa", surface, secondary)
                ex.status == "active" -> Triple("Hoạt động", emeraldBg, emerald)
                ex.status == "under_review" -> Triple("Chờ duyệt", warnBg, warnColor)
                else -> Triple("Từ chối", errorBg, errorColor)
            }

            val actions = when {
                isTrashed -> listOf(
                    AdminCardAction("Khôi phục", R.drawable.bg_admin_pill_active, white) {
                        runMutation { ApiClient.getService(this).restoreAdminExercise(ex.id) }
                    }
                )
                activeFilter == "pending" -> listOf(
                    AdminCardAction("Duyệt", R.drawable.bg_admin_pill_active, white) {
                        runMutation {
                            ApiClient.getService(this).updateAdminExercise(
                                ex.id,
                                AdminUpsertExerciseRequest(status = "active", verified = true)
                            )
                        }
                    },
                    AdminCardAction("Từ chối", R.drawable.bg_admin_pill_inactive, errorColor) {
                        runMutation {
                            ApiClient.getService(this).updateAdminExercise(
                                ex.id,
                                AdminUpsertExerciseRequest(status = "rejected", verified = false)
                            )
                        }
                    },
                    AdminCardAction("Sửa", R.drawable.bg_admin_badge_blue, blue) {
                        showExerciseDialog(ex)
                    }
                )
                else -> listOf(
                    AdminCardAction("Sửa", R.drawable.bg_admin_badge_blue, blue) {
                        showExerciseDialog(ex)
                    },
                    AdminCardAction("Xóa", R.drawable.bg_admin_pill_inactive, errorColor) {
                        confirmAdminAction(this, "Xóa mềm bài tập", "Xóa mềm \"${ex.name}\"?") {
                            runMutation { ApiClient.getService(this).deleteAdminExercise(ex.id) }
                        }
                    }
                )
            }

            AdminCardItem(
                id = ex.id,
                title = ex.name.toExerciseTitleCase(),
                badgeText = badgeText,
                badgeBgColor = badgeBg,
                badgeTextColor = badgeFg,
                subtitle = "${ex.muscleGroup ?: "general"} • ${ex.equipment ?: "body weight"} • ${ex.difficulty}",
                meta = if (ex.hasPoseCheck) "Hỗ trợ AI Pose Check" else null,
                thumbnailUrl = ex.gifUrl?.takeIf { it.isNotBlank() } ?: ex.thumbnailUrl,
                placeholderRes = R.drawable.ic_dumbbell_solid,
                actions = actions
            )
        }
        adapter.submitList(cards)
    }

    private fun bindReports(list: List<AdminExerciseReportDto>) {
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        val warnColor = ContextCompat.getColor(this, R.color.warning)
        val warnBg = ContextCompat.getColor(this, R.color.warning_bg)
        val errorColor = ContextCompat.getColor(this, R.color.error)
        val secondary = ContextCompat.getColor(this, R.color.admin_text_secondary)

        val cards = list.map { rep ->
            AdminCardItem(
                id = rep.id,
                title = rep.exercise?.name?.toExerciseTitleCase() ?: "Bài tập #${rep.exerciseId}",
                badgeText = "Chờ xử lý",
                badgeBgColor = warnBg,
                badgeTextColor = warnColor,
                subtitle = "Lý do: ${rep.reason}${if (!rep.detail.isNullOrBlank()) " — ${rep.detail}" else ""}",
                meta = "Báo cáo bởi: ${rep.reporter?.name ?: "Người dùng"}",
                actions = listOf(
                    AdminCardAction("Bỏ qua", R.drawable.bg_admin_pill_inactive, secondary) {
                        runMutation {
                            ApiClient.getService(this).resolveAdminExerciseReport(
                                rep.id,
                                AdminResolveReportRequest("dismiss")
                            )
                        }
                    },
                    AdminCardAction("Ẩn bài", R.drawable.bg_admin_pill_inactive, errorColor) {
                        confirmAdminAction(
                            this,
                            "Ẩn bài tập bị báo cáo",
                            "Ẩn và xóa mềm bài tập \"${rep.exercise?.name ?: ""}\"?"
                        ) {
                            runMutation {
                                ApiClient.getService(this).resolveAdminExerciseReport(
                                    rep.id,
                                    AdminResolveReportRequest("resolve_and_hide")
                                )
                            }
                        }
                    }
                )
            )
        }
        adapter.submitList(cards)
    }

    private fun showExerciseDialog(existing: AdminExerciseDto?) {
        val (dialog, view) = createAdminBottomSheet(this, R.layout.bottom_sheet_admin_exercise)
        val tvTitle = view.findViewById<TextView>(R.id.tv_sheet_title)
        val btnClose = view.findViewById<ImageView>(R.id.btn_close_sheet)
        val edtName = view.findViewById<EditText>(R.id.et_ex_name)
        val pickerMuscle = view.findViewById<LinearLayout>(R.id.picker_ex_muscle)
        val tvMuscle = view.findViewById<TextView>(R.id.tv_ex_muscle_value)
        val pickerEquipment = view.findViewById<LinearLayout>(R.id.picker_ex_equipment)
        val tvEquipment = view.findViewById<TextView>(R.id.tv_ex_equipment_value)
        val pillBeginner = view.findViewById<TextView>(R.id.pill_diff_beginner)
        val pillInter = view.findViewById<TextView>(R.id.pill_diff_intermediate)
        val pillAdvanced = view.findViewById<TextView>(R.id.pill_diff_advanced)
        val btnPickMedia = view.findViewById<LinearLayout>(R.id.btn_pick_ex_media)
        val cardPreview = view.findViewById<MaterialCardView>(R.id.card_ex_preview)
        val ivPreview = view.findViewById<ImageView>(R.id.iv_ex_preview)
        val ivUploadIcon = view.findViewById<ImageView>(R.id.iv_ex_upload_icon)
        val tvUploadTitle = view.findViewById<TextView>(R.id.tv_ex_upload_title)
        val tvUploadSub = view.findViewById<TextView>(R.id.tv_ex_upload_sub)
        val edtDesc = view.findViewById<EditText>(R.id.et_ex_desc)
        val btnCancel = view.findViewById<TextView>(R.id.btn_cancel)
        val btnSave = view.findViewById<TextView>(R.id.btn_save)

        pendingMediaUri = null
        tvTitle.text = if (existing == null) "Thêm bài tập" else "Cập nhật bài tập"
        val saveIdleText = if (existing == null) "Thêm bài tập" else "Lưu thay đổi"
        btnSave.text = saveIdleText

        edtName.setText(existing?.name?.toExerciseTitleCase().orEmpty())
        edtDesc.setText(existing?.description.orEmpty())

        var selectedMuscle = existing?.muscleGroup?.takeIf { it.isNotBlank() } ?: muscleOptions.first()
        var selectedEquipment = existing?.equipment?.takeIf { it.isNotBlank() } ?: equipmentOptions.first()
        tvMuscle.text = selectedMuscle
        tvEquipment.text = selectedEquipment

        val diffKeys = listOf("beginner", "intermediate", "advanced")
        val diffPills = listOf(pillBeginner, pillInter, pillAdvanced)
        var selectedDiff = existing?.difficulty?.lowercase()?.takeIf { it in diffKeys } ?: "beginner"
        updateAdminSegmentedPills(this, diffPills, diffKeys.indexOf(selectedDiff))
        diffPills.forEachIndexed { idx, pill ->
            pill.setOnClickListener {
                selectedDiff = diffKeys[idx]
                updateAdminSegmentedPills(this, diffPills, idx)
            }
        }

        val existingMediaUrl = existing?.gifUrl?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl?.takeIf { it.isNotBlank() }
        if (!existingMediaUrl.isNullOrBlank()) {
            cardPreview.visibility = View.VISIBLE
            ivUploadIcon.visibility = View.GONE
            ivPreview.loadUrl(existingMediaUrl, R.drawable.ic_dumbbell_solid)
            tvUploadTitle.text = "Đổi ảnh / GIF minh họa"
            tvUploadSub.text = "Chạm để tải ảnh mới thay thế"
        }

        onMediaPicked = { uri ->
            cardPreview.visibility = View.VISIBLE
            ivUploadIcon.visibility = View.GONE
            ivPreview.setImageURI(uri)
            tvUploadTitle.text = "Đã chọn ảnh mới từ thiết bị"
            tvUploadSub.text = "Chạm để đổi ảnh khác"
        }

        pickerMuscle.setOnClickListener {
            showAdminSelectionDialog(this, "Chọn nhóm cơ", muscleOptions, selectedMuscle) { chosen ->
                selectedMuscle = chosen
                tvMuscle.text = chosen
            }
        }
        pickerEquipment.setOnClickListener {
            showAdminSelectionDialog(this, "Chọn dụng cụ", equipmentOptions, selectedEquipment) { chosen ->
                selectedEquipment = chosen
                tvEquipment.text = chosen
            }
        }
        btnPickMedia.setOnClickListener { pickMediaLauncher.launch("image/*") }

        dialog.setOnDismissListener { onMediaPicked = null }
        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val name = edtName.text.toString().trim().toExerciseTitleCase()
            if (name.isBlank() || selectedMuscle.isBlank()) {
                Toast.makeText(this, "Vui lòng nhập tên bài tập và chọn nhóm cơ.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnSave.isEnabled = false
            btnCancel.isEnabled = false
            val pickedUri = pendingMediaUri
            btnSave.text = if (pickedUri != null) "Đang tải ảnh..." else "Đang lưu..."

            lifecycleScope.launch {
                var finalMediaUrl = existingMediaUrl
                if (pickedUri != null) {
                    val uploadRes = uploadUriToAdminMedia(this@AdminExercisesActivity, pickedUri, "exercises")
                    if (uploadRes.isFailure) {
                        btnSave.isEnabled = true
                        btnCancel.isEnabled = true
                        btnSave.text = saveIdleText
                        Toast.makeText(
                            this@AdminExercisesActivity,
                            uploadRes.exceptionOrNull()?.message ?: "Không thể tải ảnh lên.",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@launch
                    }
                    finalMediaUrl = uploadRes.getOrNull()
                }

                btnSave.text = "Đang lưu..."
                val req = AdminUpsertExerciseRequest(
                    name = name,
                    muscleGroup = selectedMuscle,
                    equipment = selectedEquipment,
                    difficulty = selectedDiff,
                    status = existing?.status ?: "active",
                    verified = existing?.verified ?: true,
                    thumbnailUrl = finalMediaUrl ?: existing?.thumbnailUrl,
                    gifUrl = finalMediaUrl ?: existing?.gifUrl,
                    description = edtDesc.text.toString().trim().ifBlank { null }
                )

                try {
                    val res = withContext(Dispatchers.IO) {
                        val api = ApiClient.getService(this@AdminExercisesActivity)
                        if (existing == null) api.createAdminExercise(req) else api.updateAdminExercise(existing.id, req)
                    }
                    if (res.isSuccessful) {
                        dialog.dismiss()
                        loadData()
                    } else {
                        btnSave.isEnabled = true
                        btnCancel.isEnabled = true
                        btnSave.text = saveIdleText
                        Toast.makeText(
                            this@AdminExercisesActivity,
                            "Thao tác thất bại (${res.code()})",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    btnSave.isEnabled = true
                    btnCancel.isEnabled = true
                    btnSave.text = saveIdleText
                    Toast.makeText(
                        this@AdminExercisesActivity,
                        "Lỗi: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        dialog.show()
    }

    private fun runMutation(call: suspend () -> retrofit2.Response<*>) {
        binding.pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) { call() }
                if (res.isSuccessful) {
                    loadData()
                } else {
                    Toast.makeText(this@AdminExercisesActivity, "Thao tác thất bại (${res.code()})", Toast.LENGTH_SHORT).show()
                    binding.pbLoading.visibility = View.GONE
                }
            } catch (e: Exception) {
                Toast.makeText(this@AdminExercisesActivity, "Lỗi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                binding.pbLoading.visibility = View.GONE
            }
        }
    }
}
