package com.fittrack.app.ui.community

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CommunityPostDto
import com.fittrack.app.data.models.CommunityWorkoutSnapshotDto
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.SuggestedAthleteDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCommunityBinding
import com.fittrack.app.databinding.ItemCommunityPostBinding
import com.fittrack.app.ui.MainHubActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadAvatar
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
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

    private val postActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && isAdded && _binding != null) {
            fetchCommunityFeed()
        }
    }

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
        binding.ivComposerBarAvatar.loadAvatar(session.userAvatarUrl)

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
        binding.ivComposerBarAvatar.loadAvatar(session.userAvatarUrl)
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
            openCreatePost(shareContent)
        }
        if (!highlightPost.isNullOrBlank()) {
            Toast.makeText(requireContext(), "Đang xem bài viết: ${highlightPost.take(40)}...", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupFeedRecycler() {
        feedAdapter = CommunityPostAdapter(
            currentUserId = session.userId,
            onLikeClick = { post -> toggleLikeOnPost(post) },
            onLikesInspect = { post -> openLikesScreen(post) },
            onCommentClick = { post -> openCommentsScreen(post) },
            onShareClick = { post -> copyPostShareLink(post) },
            onDeleteClick = { post -> confirmDeletePost(post) },
            onSaveRoutine = { snapshot -> saveSharedWorkoutToRoutine(snapshot) }
        )
        binding.rvCommunityPosts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCommunityPosts.adapter = feedAdapter
    }

    private fun saveSharedWorkoutToRoutine(snapshot: CommunityWorkoutSnapshotDto) {
        val ctx = context ?: return
        if (!session.isLoggedIn) {
            Toast.makeText(ctx, "Vui lòng đăng nhập để lưu buổi tập.", Toast.LENGTH_SHORT).show()
            return
        }
        val exercises = CommunityAttachmentDetailHelper.toRoutineExercises(snapshot)
        if (exercises.isEmpty()) {
            Toast.makeText(ctx, "Buổi tập này chưa có danh sách bài tập để lưu.", Toast.LENGTH_SHORT).show()
            return
        }
        val request = CreateRoutineRequest(
            title = snapshot.title,
            description = "${exercises.size} bài tập • ${exercises.sumOf { it.setsCount }} hiệp",
            targetSplit = "custom",
            scheduleDays = emptyList(),
            routineData = mapOf("exercises" to exercises, "is_rest_day" to false),
            isActive = true
        )
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).createRoutine(UUID.randomUUID().toString(), request)
                }
                if (!isAdded) return@launch
                val saved = res.body()?.data
                if (res.isSuccessful && saved != null) {
                    session.saveRoutineExercises(saved.id, exercises)
                    val cur = session.getUserRoutinesList().toMutableList()
                    cur.add(0, saved)
                    session.saveUserRoutines(cur)
                    Toast.makeText(ctx, "Đã lưu \"${saved.title}\" vào Lịch tập của bạn!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "Không thể lưu buổi tập (${res.code()}).", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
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
        val openComposer = { openCreatePost() }
        binding.cardCreatePost.setOnClickListener { openComposer() }
        binding.tvComposerPrompt.setOnClickListener { openComposer() }
        binding.btnOpenComposer.setOnClickListener { openComposer() }
    }

    private fun openCreatePost(prefillText: String? = null) {
        val ctx = context ?: return
        postActivityLauncher.launch(Intent(ctx, CreateCommunityPostActivity::class.java).apply {
            if (!prefillText.isNullOrBlank()) {
                putExtra(CreateCommunityPostActivity.EXTRA_PREFILL_CONTENT, prefillText)
            }
        })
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
            Triple(b.cardSuggestedUser1, Triple(b.ivSuggestedAvatar1, b.tvSuggestedName1, b.tvSuggestedMeta1), b.btnFollowUser1),
            Triple(b.cardSuggestedUser2, Triple(b.ivSuggestedAvatar2, b.tvSuggestedName2, b.tvSuggestedMeta2), b.btnFollowUser2),
            Triple(b.cardSuggestedUser3, Triple(b.ivSuggestedAvatar3, b.tvSuggestedName3, b.tvSuggestedMeta3), b.btnFollowUser3)
        )

        slots.forEachIndexed { idx, (card, avatarNameMeta, btnFollow) ->
            val athlete = visible.getOrNull(idx)
            if (athlete == null) {
                card.visibility = View.GONE
            } else {
                card.visibility = View.VISIBLE
                val defaultTint = when (idx) {
                    1 -> R.color.primary_blue
                    2 -> R.color.badge_streak_text
                    else -> R.color.primary
                }
                avatarNameMeta.first.loadAvatar(athlete.avatarUrl, defaultTint)
                avatarNameMeta.second.text = athlete.name
                avatarNameMeta.third.text = "Cấp ${athlete.level} • ${athlete.badge ?: "Vận động viên"}"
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

            activeList.forEachIndexed { idx, athlete ->
                if (idx > 0) {
                    container.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            WindowInsetsHelper.dpToPx(ctx, 1f)
                        )
                        setBackgroundColor(ContextCompat.getColor(ctx, R.color.divider))
                    })
                }
                val row = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    gravity = Gravity.CENTER_VERTICAL
                    orientation = LinearLayout.HORIZONTAL
                    val padH = WindowInsetsHelper.dpToPx(ctx, 16f)
                    val padV = WindowInsetsHelper.dpToPx(ctx, 12f)
                    setPadding(padH, padV, padH, padV)
                }

                    val avatarSize = WindowInsetsHelper.dpToPx(ctx, 40f)
                    val avatarPad = WindowInsetsHelper.dpToPx(ctx, 7f)
                    val ivAvatar = ImageView(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize).apply {
                            marginEnd = WindowInsetsHelper.dpToPx(ctx, 10f)
                        }
                        background = ContextCompat.getDrawable(ctx, R.drawable.bg_avatar_circle_border)
                        setPadding(avatarPad, avatarPad, avatarPad, avatarPad)
                    }
                    ivAvatar.loadAvatar(athlete.avatarUrl)

                    val infoCol = LinearLayout(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = WindowInsetsHelper.dpToPx(ctx, 8f)
                        }
                        orientation = LinearLayout.VERTICAL
                    }
                infoCol.addView(TextView(ctx).apply {
                    text = athlete.name
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                })
                infoCol.addView(TextView(ctx).apply {
                    text = "Cấp ${athlete.level} • ${athlete.badge ?: "Vận động viên"}"
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    textSize = 11.5f
                })

                val btnFollow = MaterialButton(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = WindowInsetsHelper.dpToPx(ctx, 36f)
                    minimumHeight = minHeight
                    insetTop = 0
                    insetBottom = 0
                    setPadding(
                        WindowInsetsHelper.dpToPx(ctx, 12f),
                        WindowInsetsHelper.dpToPx(ctx, 6f),
                        WindowInsetsHelper.dpToPx(ctx, 12f),
                        WindowInsetsHelper.dpToPx(ctx, 6f)
                    )
                    text = if (athlete.isFollowing) "Đang theo dõi" else "Theo dõi"
                    textSize = 12f
                    isAllCaps = false
                    cornerRadius = WindowInsetsHelper.dpToPx(ctx, 8f)
                    if (athlete.isFollowing) {
                        backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.segment_bg)
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    } else {
                        backgroundTintList = ContextCompat.getColorStateList(ctx, R.color.primary)
                        setTextColor(ContextCompat.getColor(ctx, R.color.on_primary))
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

                row.addView(ivAvatar)
                row.addView(infoCol)
                row.addView(btnFollow)
                row.addView(btnHide)
                container.addView(row)
            }
        }

        renderList()
        dialog.show()
    }

    private fun copyPostShareLink(post: CommunityPostDto) {
        val ctx = context ?: return
        if (post.id.isBlank()) {
            Toast.makeText(ctx, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }
        val link = "https://myfittrack.io.vn/community/posts/${post.id}"
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("FitTrack Post Link", link))
        Toast.makeText(ctx, "Đã sao chép liên kết bài viết", Toast.LENGTH_SHORT).show()
    }

    private fun openLikesScreen(post: CommunityPostDto) {
        val ctx = context ?: return
        if (post.id.isBlank()) {
            Toast.makeText(ctx, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(ctx, CommunityLikesActivity::class.java).apply {
            putExtra(CommunityLikesActivity.EXTRA_POST_ID, post.id)
            putExtra(CommunityLikesActivity.EXTRA_LIKES_COUNT, post.likesCount)
        })
    }

    private fun openCommentsScreen(post: CommunityPostDto) {
        val ctx = context ?: return
        if (post.id.isBlank()) {
            Toast.makeText(ctx, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }
        val gson = Gson()
        postActivityLauncher.launch(Intent(ctx, CommunityCommentsActivity::class.java).apply {
            putExtra(CommunityCommentsActivity.EXTRA_POST_ID, post.id)
            putExtra(CommunityCommentsActivity.EXTRA_AUTHOR_NAME, post.displayAuthor)
            putExtra(CommunityCommentsActivity.EXTRA_AUTHOR_AVATAR, post.user?.avatarUrl)
            putExtra(CommunityCommentsActivity.EXTRA_POST_TIME, post.createdAt?.take(10) ?: "Cộng đồng FitTrack")
            putExtra(CommunityCommentsActivity.EXTRA_POST_CONTENT, post.content)
            putExtra(CommunityCommentsActivity.EXTRA_MEDIA_URL, post.mediaUrl)
            putExtra(CommunityCommentsActivity.EXTRA_IS_VIDEO, post.isVideoMedia)
            putExtra(CommunityCommentsActivity.EXTRA_MEDIA_ITEMS_JSON, gson.toJson(post.resolvedMediaItems))
            post.workoutSnapshot?.let { putExtra(CommunityCommentsActivity.EXTRA_WORKOUT_SNAPSHOT_JSON, gson.toJson(it)) }
            post.mealSnapshot?.let { putExtra(CommunityCommentsActivity.EXTRA_MEAL_SNAPSHOT_JSON, gson.toJson(it)) }
            putExtra(CommunityCommentsActivity.EXTRA_LIKES_COUNT, post.likesCount)
            putExtra(CommunityCommentsActivity.EXTRA_COMMENTS_COUNT, post.commentsCount)
        })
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
        private val onLikesInspect: (CommunityPostDto) -> Unit,
        private val onCommentClick: (CommunityPostDto) -> Unit,
        private val onShareClick: (CommunityPostDto) -> Unit,
        private val onDeleteClick: (CommunityPostDto) -> Unit,
        private val onSaveRoutine: (CommunityWorkoutSnapshotDto) -> Unit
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
                itemBinding.ivPostAvatar.loadAvatar(post.user?.avatarUrl)
                itemBinding.tvPostAuthor.text = post.displayAuthor
                itemBinding.tvPostTime.text = post.createdAt?.take(10) ?: "Cộng đồng FitTrack"

                itemBinding.tvPostContent.visibility = if (post.content.isBlank()) View.GONE else View.VISIBLE
                itemBinding.tvPostContent.text = post.content

                // Media collage / video rendering + swipeable fullscreen gallery
                val mediaItems = post.resolvedMediaItems
                CommunityAttachmentDetailHelper.renderMediaCollage(itemBinding.flPostMedia, mediaItems) { idx ->
                    CommunityMediaViewer.openGallery(ctx, mediaItems, idx)
                }

                // Clickable attached Workout & Meal summary cards
                CommunityAttachmentDetailHelper.renderAttachmentCards(
                    container = itemBinding.llPostAttachments,
                    workout = post.workoutSnapshot,
                    meal = post.mealSnapshot,
                    onWorkoutClick = { w ->
                        CommunityAttachmentDetailHelper.showWorkoutDetailDialog(ctx, w, onSaveRoutine)
                    },
                    onMealClick = { m ->
                        CommunityAttachmentDetailHelper.showMealDetailDialog(ctx, m)
                    }
                )

                itemBinding.tvPostLikesCount.text = "${post.likesCount} lượt thích"
                itemBinding.tvPostCommentsCount.text = "${post.commentsCount} bình luận"
                itemBinding.tvPostLikesCount.setOnClickListener { onLikesInspect(post) }
                itemBinding.tvPostCommentsCount.setOnClickListener { onCommentClick(post) }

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
                itemBinding.btnLike.setOnLongClickListener {
                    onLikesInspect(post)
                    true
                }
                itemBinding.btnComment.setOnClickListener { onCommentClick(post) }
                itemBinding.btnShare.setOnClickListener { onShareClick(post) }

                // Preview up to 2 comments directly on feed
                val previews = post.safePreviewComments.take(2)
                itemBinding.llPreviewComments.removeAllViews()
                if (previews.isEmpty()) {
                    itemBinding.dividerPreviewComments.visibility = View.GONE
                    itemBinding.llPreviewComments.visibility = View.GONE
                    itemBinding.llPreviewComments.setOnClickListener(null)
                } else {
                    itemBinding.dividerPreviewComments.visibility = View.VISIBLE
                    itemBinding.llPreviewComments.visibility = View.VISIBLE
                    previews.forEachIndexed { idx, comment ->
                        val author = comment.user?.name?.ifBlank { "Thành viên" } ?: "Thành viên"
                        val line = SpannableStringBuilder("$author  ${comment.content}").apply {
                            setSpan(StyleSpan(Typeface.BOLD), 0, author.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        itemBinding.llPreviewComments.addView(TextView(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                if (idx > 0) topMargin = WindowInsetsHelper.dpToPx(ctx, 4f)
                            }
                            text = line
                            textSize = 12.5f
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                            setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                        })
                    }
                    if (post.commentsCount > previews.size) {
                        itemBinding.llPreviewComments.addView(TextView(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = WindowInsetsHelper.dpToPx(ctx, 4f) }
                            text = "Xem tất cả ${post.commentsCount} bình luận"
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                        })
                    }
                    itemBinding.llPreviewComments.setOnClickListener { onCommentClick(post) }
                }
            }
        }
    }
}
