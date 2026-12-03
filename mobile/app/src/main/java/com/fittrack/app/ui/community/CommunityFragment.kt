package com.fittrack.app.ui.community

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CommunityPostDto
import com.fittrack.app.data.models.CreateCommentRequest
import com.fittrack.app.data.models.CreatePostRequest
import com.fittrack.app.data.models.SuggestedAthleteDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCommunityBinding
import com.fittrack.app.databinding.ItemCommunityPostBinding
import com.fittrack.app.ui.MainHubActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CommunityFragment : Fragment() {

    private var _binding: ActivityCommunityBinding? = null
    private val binding get() = _binding!!

    private lateinit var session: SessionManager
    private lateinit var feedAdapter: CommunityPostAdapter

    private val allPosts = mutableListOf<CommunityPostDto>()
    private var activeCategory = "all"
    private var searchQuery = ""

    private var suggestedAthletes: List<SuggestedAthleteDto> = emptyList()
    private var lastFeedFetchAtMs = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityCommunityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.bottomNavigation.root.visibility = View.GONE
        WindowInsetsHelper.applyTopHeaderInsets(binding.layoutHeader)

        session = SessionManager.getInstance(requireContext())

        setupRefresh()
        setupFeedRecycler()
        setupSearchAndFilters()
        setupComposerInteractions()
        setupSuggestedUsers()

        val pending = (activity as? MainHubActivity)?.consumePendingCommunityShare()
        if (pending != null) {
            handlePendingShare(pending.first, pending.second)
        }

        fetchCommunityFeed()
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null || !isAdded) return
        val pending = (activity as? MainHubActivity)?.consumePendingCommunityShare()
        if (pending != null) {
            handlePendingShare(pending.first, pending.second)
        }
        if (System.currentTimeMillis() - lastFeedFetchAtMs > 20_000L) {
            fetchCommunityFeed()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    fun handlePendingShare(shareContent: String?, highlightPost: String?) {
        if (!isAdded || _binding == null) return
        if (!shareContent.isNullOrBlank()) {
            showComposerBottomSheet(shareContent)
        }
        if (!highlightPost.isNullOrBlank()) {
            Toast.makeText(requireContext(), "Đang xem bài viết: ${highlightPost.take(40)}...", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupFeedRecycler() {
        feedAdapter = CommunityPostAdapter(
            currentUserId = session.userId,
            onLikeClick = { post -> toggleLikeOnPost(post) },
            onCommentClick = { post -> showCommentsDialog(post) },
            onShareClick = { post -> showSharePostOptions(post) },
            onDeleteClick = { post -> confirmDeletePost(post) }
        )
        binding.rvCommunityPosts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCommunityPosts.adapter = feedAdapter
    }

    private fun confirmDeletePost(post: CommunityPostDto) {
        val ctx = context ?: return
        if (!session.isLoggedIn || post.id.isBlank()) return
        FitTrackDialogHelper.showConfirmDialog(
            context = ctx,
            title = "Xóa bài viết?",
            message = "Bài viết này sẽ bị xóa vĩnh viễn khỏi Cộng đồng.",
            positiveText = "Xóa",
            negativeText = "Hủy",
            isDestructive = true
        ) {
            viewLifecycleOwner.lifecycleScope.launch {
                val ok = try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).deleteCommunityPost(post.id)
                    }
                    res.isSuccessful
                } catch (_: Exception) {
                    false
                }
                if (!isAdded || _binding == null) return@launch
                if (ok) {
                    Toast.makeText(ctx, "Đã xóa bài viết.", Toast.LENGTH_SHORT).show()
                    fetchCommunityFeed()
                } else {
                    Toast.makeText(ctx, "Không thể xóa bài viết.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun fetchCommunityFeed() {
        val b = _binding ?: return
        val ctx = context ?: return
        if (!session.isLoggedIn) {
            b.swipeRefreshCommunity.isRefreshing = false
            return
        }

        lastFeedFetchAtMs = System.currentTimeMillis()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getCommunityPosts(perPage = 50)
                }
                if (!isAdded || _binding == null) return@launch
                if (response.isSuccessful && response.body()?.data != null) {
                    allPosts.clear()
                    allPosts.addAll(response.body()!!.data!!)
                    binding.tvEmptyFeed.text = "Chưa có bài viết nào phù hợp."
                    binding.tvEmptyFeed.setOnClickListener(null)
                    applyFilters()
                } else if (allPosts.isEmpty()) {
                    binding.tvEmptyFeed.text = "Không thể tải bảng tin (${response.code()}). Chạm để thử lại."
                    binding.tvEmptyFeed.visibility = View.VISIBLE
                    binding.tvEmptyFeed.setOnClickListener { fetchCommunityFeed() }
                } else {
                    Toast.makeText(ctx, "Không thể làm mới bảng tin (${response.code()}).", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                if (!isAdded || _binding == null) return@launch
                if (allPosts.isEmpty()) {
                    binding.tvEmptyFeed.text = "Mất kết nối máy chủ. Chạm để thử lại."
                    binding.tvEmptyFeed.visibility = View.VISIBLE
                    binding.tvEmptyFeed.setOnClickListener { fetchCommunityFeed() }
                }
            } finally {
                _binding?.swipeRefreshCommunity?.isRefreshing = false
            }
        }
    }

    private fun applyFilters() {
        val b = _binding ?: return
        val q = searchQuery.trim().lowercase()
        val filtered = allPosts.filter { post ->
            val contentLower = post.content.lowercase()
            val authorLower = post.displayAuthor.lowercase()

            val matchesSearch = q.isEmpty() || contentLower.contains(q) || authorLower.contains(q)
            val matchesCategory = when (activeCategory) {
                "chest" -> contentLower.contains("ngực") || contentLower.contains("bench") ||
                    contentLower.contains("push") || contentLower.contains("chest")
                "back" -> contentLower.contains("lưng") || contentLower.contains("xô") ||
                    contentLower.contains("pull") || contentLower.contains("row") || contentLower.contains("back")
                "legs" -> contentLower.contains("chân") || contentLower.contains("đùi") ||
                    contentLower.contains("squat") || contentLower.contains("deadlift") || contentLower.contains("leg")
                "pr" -> contentLower.contains("pr") || contentLower.contains("kỷ lục") ||
                    contentLower.contains("record") || contentLower.contains("kg")
                else -> true
            }
            matchesSearch && matchesCategory
        }

        feedAdapter.submitList(filtered)
        b.tvEmptyFeed.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toggleLikeOnPost(post: CommunityPostDto) {
        val ctx = context ?: return
        val idx = allPosts.indexOfFirst { it.id == post.id }
        if (idx >= 0) {
            val nextLiked = !post.isLiked
            val nextCount = (post.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            allPosts[idx] = post.copy(isLiked = nextLiked, likesCount = nextCount)
            applyFilters()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val ok = try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).togglePostLike(post.id)
                }
                res.isSuccessful
            } catch (_: Exception) {
                false
            }
            if (!isAdded || _binding == null) return@launch
            if (!ok && idx >= 0) {
                allPosts[idx] = post
                applyFilters()
                Toast.makeText(ctx, "Không thể cập nhật lượt thích.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupSearchAndFilters() {
        val ctx = requireContext()
        var isSearchExpanded = false
        binding.btnHeaderAction.setOnClickListener {
            isSearchExpanded = !isSearchExpanded
            if (isSearchExpanded) {
                binding.layoutHeaderTitles.visibility = View.GONE
                binding.layoutHeaderSearch.visibility = View.VISIBLE
                binding.btnHeaderAction.setImageResource(R.drawable.ic_close)
                binding.etSearchCommunity.requestFocus()
                val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(binding.etSearchCommunity, InputMethodManager.SHOW_IMPLICIT)
            } else {
                binding.layoutHeaderTitles.visibility = View.VISIBLE
                binding.layoutHeaderSearch.visibility = View.GONE
                binding.btnHeaderAction.setImageResource(R.drawable.ic_search)
                binding.etSearchCommunity.setText("")
            }
        }

        binding.etSearchCommunity.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val b = _binding ?: return
                searchQuery = s?.toString().orEmpty()
                b.cardSuggestedUsers.visibility =
                    if (searchQuery.isBlank() || searchQuery.contains("bạn", ignoreCase = true)) {
                        if (suggestedAthletes.isNotEmpty()) View.VISIBLE else View.GONE
                    } else {
                        View.GONE
                    }
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val chips = listOf(
            binding.chipFilterAll to "all",
            binding.chipFilterChest to "chest",
            binding.chipFilterBack to "back",
            binding.chipFilterLegs to "legs",
            binding.chipFilterPr to "pr"
        )

        fun selectChip(selectedChip: TextView, categoryKey: String) {
            activeCategory = categoryKey
            chips.forEach { (chip, _) ->
                if (chip == selectedChip) {
                    chip.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_active)
                    chip.setTextColor(ContextCompat.getColor(ctx, R.color.white))
                } else {
                    chip.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_inactive)
                    chip.setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                }
            }
            applyFilters()
        }

        chips.forEach { (chip, key) ->
            chip.setOnClickListener { selectChip(chip, key) }
        }
    }

    private fun setupComposerInteractions() {
        val openComposer = { showComposerBottomSheet() }
        binding.cardCreatePost.setOnClickListener { openComposer() }
        binding.tvComposerPrompt.setOnClickListener { openComposer() }
        binding.btnOpenComposer.setOnClickListener { openComposer() }
    }

    private fun showComposerBottomSheet(prefillText: String? = null) {
        val ctx = context ?: return
        val dialog = BottomSheetDialog(ctx, R.style.ThemeOverlay_FitTrack_BottomSheet)
        val sheetView = layoutInflater.inflate(R.layout.sheet_community_post_composer, null, false)
        dialog.setContentView(sheetView)

        val btnClose = sheetView.findViewById<ImageView>(R.id.btn_sheet_close)
        val etContent = sheetView.findViewById<EditText>(R.id.et_sheet_post_content)
        val layoutAttachment = sheetView.findViewById<LinearLayout>(R.id.layout_sheet_attachment)
        val tvAttachLabel = sheetView.findViewById<TextView>(R.id.tv_sheet_attachment_label)
        val btnRemoveAttach = sheetView.findViewById<ImageView>(R.id.btn_sheet_remove_attachment)
        val btnAttachWorkout = sheetView.findViewById<LinearLayout>(R.id.btn_sheet_attach_workout)
        val btnAttachMeal = sheetView.findViewById<LinearLayout>(R.id.btn_sheet_attach_meal)
        val btnSubmit = sheetView.findViewById<MaterialButton>(R.id.btn_sheet_submit_post)

        if (!prefillText.isNullOrBlank()) {
            etContent.setText(prefillText)
        }

        var attachedType: String? = null
        var attachedSummary: String? = null

        fun refreshAttachmentUi() {
            if (attachedType == null || attachedSummary.isNullOrBlank()) {
                layoutAttachment.visibility = View.GONE
            } else {
                layoutAttachment.visibility = View.VISIBLE
                tvAttachLabel.text = attachedSummary
            }
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnRemoveAttach.setOnClickListener {
            attachedType = null
            attachedSummary = null
            refreshAttachmentUi()
        }

        btnAttachWorkout.setOnClickListener {
            val routines = session.getUserRoutinesList()
            if (routines.isEmpty()) {
                Toast.makeText(ctx, "Bạn chưa có buổi tập nào được lưu.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val options = routines.map { it.title }
            FitTrackDialogHelper.showSingleChoiceDialog(
                context = ctx,
                title = "Chọn buổi tập để đính kèm",
                items = options,
                closeText = "Hủy"
            ) { which ->
                val chosen = options[which]
                attachedType = "WORKOUT"
                attachedSummary = "Buổi tập: $chosen"
                refreshAttachmentUi()
            }
        }

        btnAttachMeal.setOnClickListener {
            if (!session.isLoggedIn) {
                Toast.makeText(ctx, "Vui lòng đăng nhập để đính kèm bữa ăn đã ghi nhận.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).getNutritionLogs()
                    }
                    if (!isAdded) return@launch
                    val logs = res.body()?.data.orEmpty()
                    if (logs.isEmpty()) {
                        Toast.makeText(ctx, "Bạn chưa ghi nhận bữa ăn nào.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val mealOptions = logs.take(10).map { log ->
                        "${log.foodName} (${log.calories} kcal • ${log.proteinGrams.toInt()}g P)"
                    }

                    FitTrackDialogHelper.showSingleChoiceDialog(
                        context = ctx,
                        title = "Chọn bữa ăn đã ghi nhận",
                        items = mealOptions,
                        closeText = "Hủy"
                    ) { which ->
                        attachedType = "MEAL"
                        attachedSummary = "Bữa ăn: ${mealOptions[which]}"
                        refreshAttachmentUi()
                    }
                } catch (_: Exception) {
                    if (isAdded) Toast.makeText(ctx, "Không thể tải nhật ký dinh dưỡng.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnSubmit.setOnClickListener {
            val rawText = etContent.text.toString().trim()
            if (rawText.isEmpty() && attachedSummary.isNullOrBlank()) {
                Toast.makeText(ctx, "Vui lòng nhập nội dung hoặc đính kèm buổi tập/bữa ăn", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!session.isLoggedIn) {
                Toast.makeText(ctx, "Vui lòng đăng nhập để đăng bài lên Cộng đồng", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val finalContent = when {
                rawText.isNotEmpty() && !attachedSummary.isNullOrBlank() -> "$rawText\n[$attachedSummary]"
                rawText.isNotEmpty() -> rawText
                else -> "Chia sẻ từ FitTrack AI: $attachedSummary"
            }

            btnSubmit.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val success = try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(ctx).createCommunityPost(
                            idempotencyKey = UUID.randomUUID().toString(),
                            request = CreatePostRequest(content = finalContent)
                        )
                    }
                    res.isSuccessful
                } catch (_: Exception) {
                    false
                }
                if (!isAdded) return@launch
                btnSubmit.isEnabled = true
                if (success) {
                    dialog.dismiss()
                    Toast.makeText(ctx, "Đã đăng bài viết thành công!", Toast.LENGTH_SHORT).show()
                    fetchCommunityFeed()
                } else {
                    Toast.makeText(ctx, "Không thể đăng bài viết. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        dialog.show()
    }

    private fun bindSuggestedCarousel() {
        val b = _binding ?: return
        val ctx = context ?: return
        val hiddenIds = session.hiddenSuggestedAthleteIds
        val visible = suggestedAthletes.filter { it.id !in hiddenIds }
        if (visible.isEmpty()) {
            b.cardSuggestedUsers.visibility = View.GONE
            return
        }
        b.cardSuggestedUsers.visibility = View.VISIBLE

        val slots = listOf(
            Triple(b.cardSuggestedUser1, b.tvSuggestedName1 to b.tvSuggestedMeta1, b.btnFollowUser1),
            Triple(b.cardSuggestedUser2, b.tvSuggestedName2 to b.tvSuggestedMeta2, b.btnFollowUser2),
            Triple(b.cardSuggestedUser3, b.tvSuggestedName3 to b.tvSuggestedMeta3, b.btnFollowUser3)
        )

        slots.forEachIndexed { idx, (card, nameMeta, btnFollow) ->
            val athlete = visible.getOrNull(idx)
            if (athlete == null) {
                card.visibility = View.GONE
            } else {
                card.visibility = View.VISIBLE
                nameMeta.first.text = athlete.name
                nameMeta.second.text = "Cấp ${athlete.level} • ${athlete.badge ?: "Vận động viên"}"
                fun renderBtn() {
                    btnFollow.text = if (athlete.isFollowing) "Đang theo dõi" else "Theo dõi"
                    btnFollow.background = ContextCompat.getDrawable(
                        ctx,
                        if (athlete.isFollowing) R.drawable.bg_tag_chip else R.drawable.bg_primary_button
                    )
                    btnFollow.setTextColor(
                        ContextCompat.getColor(
                            ctx,
                            if (athlete.isFollowing) R.color.text_dark else R.color.white
                        )
                    )
                }
                renderBtn()
                btnFollow.setOnClickListener {
                    btnFollow.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        try {
                            val followRes = withContext(Dispatchers.IO) {
                                ApiClient.getService(ctx).toggleFollowUser(athlete.id)
                            }
                            if (!isAdded) return@launch
                            if (followRes.isSuccessful && followRes.body()?.data != null) {
                                val nextFollow = followRes.body()!!.data!!.following
                                suggestedAthletes = suggestedAthletes.map {
                                    if (it.id == athlete.id) it.copy(isFollowing = nextFollow) else it
                                }
                                bindSuggestedCarousel()
                            }
                        } catch (_: Exception) {
                            if (isAdded) Toast.makeText(ctx, "Không thể cập nhật theo dõi.", Toast.LENGTH_SHORT).show()
                        } finally {
                            btnFollow.isEnabled = true
                        }
                    }
                }
            }
        }
    }

    private fun setupSuggestedUsers() {
        val ctx = context ?: return
        binding.cardSuggestedUsers.visibility = View.GONE
        if (!session.isLoggedIn) return

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getSuggestedAthletes(limit = 12)
                }
                if (!isAdded || _binding == null) return@launch
                val list = res.body()?.data.orEmpty()
                if (!res.isSuccessful || list.isEmpty()) {
                    binding.cardSuggestedUsers.visibility = View.GONE
                    return@launch
                }
                suggestedAthletes = list
                bindSuggestedCarousel()
            } catch (_: Exception) {
                _binding?.cardSuggestedUsers?.visibility = View.GONE
            }
        }

        binding.btnSeeAllSuggestions.setOnClickListener {
            showSuggestedAthletesSheet()
        }
    }

    private fun showSuggestedAthletesSheet() {
        val ctx = context ?: return
        val hiddenIds = session.hiddenSuggestedAthleteIds.toMutableSet()
        val visible = suggestedAthletes.filter { it.id !in hiddenIds }
        if (visible.isEmpty()) {
            Toast.makeText(ctx, "Không còn gợi ý nào.", Toast.LENGTH_SHORT).show()
            return
        }

        val dialog = BottomSheetDialog(ctx, R.style.ThemeOverlay_FitTrack_BottomSheet)
        val sheetView = layoutInflater.inflate(R.layout.sheet_suggested_athletes, null, false)
        dialog.setContentView(sheetView)

        val btnClose = sheetView.findViewById<ImageView>(R.id.btn_suggestions_close)
        val container = sheetView.findViewById<LinearLayout>(R.id.ll_suggested_athletes_list)
        btnClose.setOnClickListener { dialog.dismiss() }

        fun renderList() {
            container.removeAllViews()
            val curHidden = session.hiddenSuggestedAthleteIds
            val activeList = suggestedAthletes.filter { it.id !in curHidden }
            if (activeList.isEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = "Đã ẩn tất cả gợi ý."
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    textSize = 13f
                    setPadding(0, 24, 0, 24)
                })
                return
            }

            activeList.forEach { athlete ->
                val row = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = WindowInsetsHelper.dpToPx(ctx, 10f) }
                    background = ContextCompat.getDrawable(ctx, R.drawable.bg_card_selectable)
                    gravity = Gravity.CENTER_VERTICAL
                    orientation = LinearLayout.HORIZONTAL
                    val pad = WindowInsetsHelper.dpToPx(ctx, 12f)
                    setPadding(pad, pad, pad, pad)
                }

                val infoCol = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    orientation = LinearLayout.VERTICAL
                }
                infoCol.addView(TextView(ctx).apply {
                    text = athlete.name
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                })
                infoCol.addView(TextView(ctx).apply {
                    text = "Cấp ${athlete.level} • ${athlete.badge ?: "Vận động viên"}"
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    textSize = 11.5f
                })

                val btnFollow = MaterialButton(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        WindowInsetsHelper.dpToPx(ctx, 36f)
                    )
                    text = if (athlete.isFollowing) "Đang theo dõi" else "Theo dõi"
                    textSize = 12f
                    isAllCaps = false
                    cornerRadius = WindowInsetsHelper.dpToPx(ctx, 10f)
                    if (athlete.isFollowing) {
                        backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.segment_bg)
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    } else {
                        backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.primary)
                        setTextColor(ContextCompat.getColor(ctx, R.color.white))
                    }
                    setOnClickListener {
                        isEnabled = false
                        viewLifecycleOwner.lifecycleScope.launch {
                            try {
                                val res = withContext(Dispatchers.IO) {
                                    ApiClient.getService(ctx).toggleFollowUser(athlete.id)
                                }
                                if (!isAdded) return@launch
                                if (res.isSuccessful && res.body()?.data != null) {
                                    val nextFollow = res.body()!!.data!!.following
                                    suggestedAthletes = suggestedAthletes.map {
                                        if (it.id == athlete.id) it.copy(isFollowing = nextFollow) else it
                                    }
                                    bindSuggestedCarousel()
                                    renderList()
                                }
                            } catch (_: Exception) {
                                if (isAdded) Toast.makeText(ctx, "Không thể cập nhật theo dõi.", Toast.LENGTH_SHORT).show()
                            } finally {
                                isEnabled = true
                            }
                        }
                    }
                }

                val btnHide = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        WindowInsetsHelper.dpToPx(ctx, 36f)
                    ).apply { marginStart = WindowInsetsHelper.dpToPx(ctx, 6f) }
                    text = "Ẩn"
                    textSize = 12f
                    isAllCaps = false
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    strokeColor = ContextCompat.getColorStateList(ctx, R.color.border_card)
                    cornerRadius = WindowInsetsHelper.dpToPx(ctx, 10f)
                    setOnClickListener {
                        val updated = session.hiddenSuggestedAthleteIds.toMutableSet().apply { add(athlete.id) }
                        session.hiddenSuggestedAthleteIds = updated
                        bindSuggestedCarousel()
                        renderList()
                    }
                }

                row.addView(infoCol)
                row.addView(btnFollow)
                row.addView(btnHide)
                container.addView(row)
            }
        }

        renderList()
        dialog.show()
    }

    private fun showSharePostOptions(post: CommunityPostDto) {
        val ctx = context ?: return
        FitTrackDialogHelper.showActionSheetDialog(
            context = ctx,
            title = "Chia sẻ bài viết",
            subtitle = "Bài viết của ${post.displayAuthor}",
            actions = listOf(
                "Chia sẻ qua ứng dụng khác" to {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${post.displayAuthor}: ${post.content}")
                    }
                    startActivity(Intent.createChooser(shareIntent, "Chia sẻ bài viết"))
                },
                "Sao chép nội dung" to {
                    val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("FitTrack Post", "${post.displayAuthor}: ${post.content}"))
                    Toast.makeText(ctx, "Đã sao chép nội dung bài viết.", Toast.LENGTH_SHORT).show()
                },
                "Đăng lại lên Cộng đồng" to {
                    showComposerBottomSheet("Chia sẻ lại từ ${post.displayAuthor}:\n\"${post.content}\"")
                }
            ),
            closeText = "Đóng"
        )
    }

    private fun showCommentsDialog(post: CommunityPostDto) {
        val ctx = context ?: return
        val postId = post.id
        if (postId.isBlank()) {
            Toast.makeText(ctx, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            var commentsLoadError: String? = null
            val commentsList = try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getPostComments(postId)
                }
                if (res.isSuccessful && res.body()?.data != null) {
                    res.body()!!.data!!
                } else {
                    commentsLoadError = "Không thể tải bình luận (${res.code()})."
                    emptyList()
                }
            } catch (_: Exception) {
                commentsLoadError = "Lỗi kết nối khi tải bình luận."
                emptyList()
            }
            if (!isAdded || _binding == null) return@launch

            val dialog = BottomSheetDialog(ctx, R.style.ThemeOverlay_FitTrack_BottomSheet)
            val sheetView = layoutInflater.inflate(R.layout.sheet_community_comments, null, false)
            dialog.setContentView(sheetView)

            val tvTitle = sheetView.findViewById<TextView>(R.id.tv_comments_sheet_title)
            val btnClose = sheetView.findViewById<ImageView>(R.id.btn_comments_close)
            val scrollView = sheetView.findViewById<NestedScrollView>(R.id.scroll_comments_list)
            val container = sheetView.findViewById<LinearLayout>(R.id.ll_comments_list)
            val etInput = sheetView.findViewById<EditText>(R.id.et_comment_input)
            val btnSend = sheetView.findViewById<MaterialButton>(R.id.btn_send_comment)

            tvTitle.text = "Bình luận • ${post.displayAuthor}"
            btnClose.setOnClickListener { dialog.dismiss() }

            fun addCommentBubble(author: String, content: String, timestamp: String? = null) {
                val bubble = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = WindowInsetsHelper.dpToPx(ctx, 8f) }
                    background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                    orientation = LinearLayout.VERTICAL
                    val pH = WindowInsetsHelper.dpToPx(ctx, 12f)
                    val pV = WindowInsetsHelper.dpToPx(ctx, 9f)
                    setPadding(pH, pV, pH, pV)
                }
                bubble.addView(TextView(ctx).apply {
                    text = if (!timestamp.isNullOrBlank()) "$author • ${timestamp.take(10)}" else author
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                })
                bubble.addView(TextView(ctx).apply {
                    text = content
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 13.5f
                    setPadding(0, WindowInsetsHelper.dpToPx(ctx, 3f), 0, 0)
                })
                container.addView(bubble)
            }

            if (commentsLoadError != null) {
                container.addView(TextView(ctx).apply {
                    text = commentsLoadError
                    setTextColor(ContextCompat.getColor(ctx, R.color.error))
                    textSize = 12.5f
                })
            } else if (commentsList.isEmpty()) {
                container.addView(TextView(ctx).apply {
                    tag = "empty_placeholder"
                    text = "Chưa có bình luận nào. Hãy là người đầu tiên!"
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    textSize = 12.5f
                })
            } else {
                commentsList.forEach { c ->
                    addCommentBubble(c.user?.name ?: "Thành viên", c.content, c.createdAt)
                }
            }

            fun submitComment() {
                val text = etInput.text.toString().trim()
                if (text.isEmpty()) return
                btnSend.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val res = withContext(Dispatchers.IO) {
                            ApiClient.getService(ctx).addPostComment(
                                postId,
                                CreateCommentRequest(content = text)
                            )
                        }
                        if (!isAdded || _binding == null) return@launch
                        if (res.isSuccessful) {
                            container.findViewWithTag<View>("empty_placeholder")?.let { container.removeView(it) }
                            addCommentBubble(session.userName, text, "Vừa xong")
                            etInput.setText("")
                            scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
                            val idx = allPosts.indexOfFirst { it.id == postId }
                            if (idx >= 0) {
                                allPosts[idx] = allPosts[idx].copy(commentsCount = allPosts[idx].commentsCount + 1)
                                applyFilters()
                            }
                        } else {
                            Toast.makeText(ctx, "Không thể gửi bình luận (${res.code()}).", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        if (isAdded) Toast.makeText(ctx, "Không thể gửi bình luận lúc này.", Toast.LENGTH_SHORT).show()
                    } finally {
                        btnSend.isEnabled = true
                    }
                }
            }

            btnSend.setOnClickListener { submitComment() }
            etInput.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitComment()
                    true
                } else {
                    false
                }
            }

            dialog.show()
        }
    }

    private fun setupRefresh() {
        binding.swipeRefreshCommunity.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshCommunity.setOnRefreshListener {
            fetchCommunityFeed()
        }
    }

    private class CommunityPostAdapter(
        private val currentUserId: String?,
        private val onLikeClick: (CommunityPostDto) -> Unit,
        private val onCommentClick: (CommunityPostDto) -> Unit,
        private val onShareClick: (CommunityPostDto) -> Unit,
        private val onDeleteClick: (CommunityPostDto) -> Unit
    ) : RecyclerView.Adapter<CommunityPostAdapter.PostViewHolder>() {

        private var items: List<CommunityPostDto> = emptyList()

        fun submitList(newItems: List<CommunityPostDto>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PostViewHolder {
            val binding = ItemCommunityPostBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return PostViewHolder(binding)
        }

        override fun onBindViewHolder(holder: PostViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class PostViewHolder(
            private val itemBinding: ItemCommunityPostBinding
        ) : RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(post: CommunityPostDto) {
                val ctx = itemBinding.root.context
                itemBinding.tvPostAuthor.text = post.displayAuthor
                itemBinding.tvPostTime.text = post.createdAt?.take(10) ?: "Cộng đồng FitTrack"
                itemBinding.tvPostContent.text = post.content
                itemBinding.tvPostStats.text = "${post.likesCount} lượt thích • ${post.commentsCount} bình luận"

                itemBinding.ivLike.setColorFilter(
                    ContextCompat.getColor(
                        ctx,
                        if (post.isLiked) R.color.primary else R.color.text_slate
                    )
                )
                itemBinding.tvLikeLabel.text = if (post.isLiked) "Đã thích" else "Thích"
                itemBinding.tvLikeLabel.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (post.isLiked) R.color.primary else R.color.text_dark
                    )
                )

                val isOwner = !currentUserId.isNullOrBlank() && post.userId == currentUserId
                itemBinding.btnDeletePost.visibility = if (isOwner) View.VISIBLE else View.GONE
                itemBinding.btnDeletePost.setOnClickListener { onDeleteClick(post) }

                itemBinding.btnLike.setOnClickListener {
                    MotionHelper.pop(itemBinding.ivLike, 1.25f)
                    onLikeClick(post)
                }
                itemBinding.btnComment.setOnClickListener { onCommentClick(post) }
                itemBinding.btnShare.setOnClickListener { onShareClick(post) }
            }
        }
    }
}
