package com.fittrack.app.ui.community

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.setupBottomNav
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID

class CommunityActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCommunityBinding
    private lateinit var session: SessionManager
    private lateinit var feedAdapter: CommunityPostAdapter

    private val allPosts = mutableListOf<CommunityPostDto>()
    private var activeCategory = "all"
    private var searchQuery = ""

    private var suggestedAthletes: List<SuggestedAthleteDto> = emptyList()

    private var attachedMediaType: String? = null // null, "IMAGE", "VIDEO", "WORKOUT", "MEAL"
    private var attachedWorkoutTitle: String? = null
    private var attachedMealTitle: String? = null
    private var selectedImageUri: Uri? = null
    private var selectedVideoUri: Uri? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedImageUri = it
            attachedMediaType = "IMAGE"
            binding.layoutMediaPreview.visibility = View.VISIBLE
            binding.layoutPreviewImage.visibility = View.VISIBLE
            binding.layoutPreviewVideo.visibility = View.GONE
            binding.ivPreviewImage.setImageURI(it)
            Snackbar.make(binding.root, "Đã chọn ảnh từ thiết bị", Snackbar.LENGTH_SHORT).show()
        }
    }

    private val pickVideoLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            attachedMediaType = "VIDEO"
            binding.layoutMediaPreview.visibility = View.VISIBLE
            binding.layoutPreviewVideo.visibility = View.VISIBLE
            binding.layoutPreviewImage.visibility = View.GONE
            val fileName = it.lastPathSegment ?: "video.mp4"
            binding.tvVideoFilename.text = fileName
            Snackbar.make(binding.root, "Đã chọn video từ thiết bị", Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(this, binding.root, binding.layoutHeader, binding.bottomNavigation.root)

        session = SessionManager.getInstance(this)

        setupBottomNav()
        setupFeedRecycler()
        setupSearchAndFilters()
        setupComposerInteractions()
        setupSuggestedUsers()

        fetchCommunityFeed()
    }

    override fun onResume() {
        super.onResume()
        fetchCommunityFeed()
    }

    private fun setupFeedRecycler() {
        feedAdapter = CommunityPostAdapter(
            onLikeClick = { post -> toggleLikeOnPost(post) },
            onCommentClick = { post -> showCommentsDialog(post.id, post.displayAuthor) },
            onShareClick = { post -> copyPostToClipboard(post.displayAuthor, post.content) }
        )
        binding.rvCommunityPosts.layoutManager = LinearLayoutManager(this)
        binding.rvCommunityPosts.adapter = feedAdapter
    }

    private fun fetchCommunityFeed() {
        if (!session.isLoggedIn) return

        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityActivity).getCommunityPosts()
                }
                if (response.isSuccessful && response.body()?.data != null) {
                    allPosts.clear()
                    allPosts.addAll(response.body()!!.data!!)
                    applyFilters()
                }
            } catch (_: Exception) {
                // Keep current list on transient network error
            }
        }
    }

    private fun applyFilters() {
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
        binding.tvEmptyFeed.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toggleLikeOnPost(post: CommunityPostDto) {
        val idx = allPosts.indexOfFirst { it.id == post.id }
        if (idx >= 0) {
            val nextLiked = !post.isLiked
            val nextCount = (post.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            allPosts[idx] = post.copy(isLiked = nextLiked, likesCount = nextCount)
            applyFilters()
        }

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityActivity).togglePostLike(post.id)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun setupSearchAndFilters() {
        val prefillShare = intent.getStringExtra("SHARE_CONTENT")
        if (!prefillShare.isNullOrBlank()) {
            binding.etCreatePost.setText(prefillShare)
        }
        val highlightContent = intent.getStringExtra("HIGHLIGHT_POST_CONTENT")
        if (!highlightContent.isNullOrBlank()) {
            Toast.makeText(this, "Đang xem bài viết: ${highlightContent.take(40)}...", Toast.LENGTH_SHORT).show()
        }

        var isSearchExpanded = false
        binding.btnHeaderAction.setOnClickListener {
            isSearchExpanded = !isSearchExpanded
            if (isSearchExpanded) {
                binding.layoutHeaderTitles.visibility = View.GONE
                binding.layoutHeaderSearch.visibility = View.VISIBLE
                binding.btnHeaderAction.setImageResource(R.drawable.ic_close)
                binding.etSearchCommunity.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.showSoftInput(binding.etSearchCommunity, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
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
                searchQuery = s?.toString().orEmpty()
                binding.cardSuggestedUsers.visibility =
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
                    chip.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_active)
                    chip.setTextColor(ContextCompat.getColor(this, R.color.white))
                } else {
                    chip.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_inactive)
                    chip.setTextColor(ContextCompat.getColor(this, R.color.text_dark))
                }
            }
            applyFilters()
        }

        chips.forEach { (chip, key) ->
            chip.setOnClickListener { selectChip(chip, key) }
        }
    }

    private fun setupComposerInteractions() {
        binding.btnAttachPhoto.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnAttachVideo.setOnClickListener {
            pickVideoLauncher.launch("video/*")
        }

        binding.btnAttachWorkout.setOnClickListener {
            val calendar = Calendar.getInstance()
            val dayKey = when (calendar.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "T2"
                Calendar.TUESDAY -> "T3"
                Calendar.WEDNESDAY -> "T4"
                Calendar.THURSDAY -> "T5"
                Calendar.FRIDAY -> "T6"
                Calendar.SATURDAY -> "T7"
                else -> "CN"
            }
            val todayRoutines = session.getScheduleForDay(dayKey)
            if (todayRoutines.isEmpty()) {
                Toast.makeText(this, "Bạn chưa lên lịch buổi tập cho hôm nay ($dayKey).", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val options = todayRoutines.toTypedArray()

            AlertDialog.Builder(this)
                .setTitle("Chọn buổi tập hôm nay để đính kèm")
                .setItems(options) { _, which ->
                    val chosen = options[which]
                    attachedMediaType = "WORKOUT"
                    attachedWorkoutTitle = chosen
                    binding.layoutMediaPreview.visibility = View.VISIBLE
                    binding.layoutPreviewImage.visibility = View.VISIBLE
                    binding.layoutPreviewVideo.visibility = View.GONE
                    Toast.makeText(this, "🏋️ Đã đính kèm: $chosen", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        binding.btnAttachMeal.setOnClickListener {
            if (!session.isLoggedIn) {
                Toast.makeText(this, "Vui lòng đăng nhập để đính kèm bữa ăn đã ghi nhận.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(this@CommunityActivity).getNutritionLogs()
                    }
                    val logs = res.body()?.data.orEmpty()
                    if (logs.isEmpty()) {
                        Toast.makeText(this@CommunityActivity, "Bạn chưa ghi nhận bữa ăn nào hôm nay.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val mealOptions = logs.take(10).map { log ->
                        "${log.foodName} (${log.calories} kcal • ${log.proteinGrams.toInt()}g P)"
                    }.toTypedArray()

                    AlertDialog.Builder(this@CommunityActivity)
                        .setTitle("Chọn bữa ăn đã ghi nhận")
                        .setItems(mealOptions) { _, which ->
                            val chosen = mealOptions[which]
                            attachedMediaType = "MEAL"
                            attachedMealTitle = chosen
                            binding.layoutMediaPreview.visibility = View.VISIBLE
                            binding.layoutPreviewImage.visibility = View.VISIBLE
                            binding.layoutPreviewVideo.visibility = View.GONE
                            Toast.makeText(this@CommunityActivity, "🥗 Đã đính kèm: $chosen", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Hủy", null)
                        .show()
                } catch (_: Exception) {
                    Toast.makeText(this@CommunityActivity, "Không thể tải nhật ký dinh dưỡng.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnRemoveImage.setOnClickListener {
            attachedMediaType = null
            attachedWorkoutTitle = null
            attachedMealTitle = null
            selectedImageUri = null
            binding.layoutMediaPreview.visibility = View.GONE
            binding.layoutPreviewImage.visibility = View.GONE
        }

        binding.btnRemoveVideo.setOnClickListener {
            attachedMediaType = null
            selectedVideoUri = null
            binding.layoutMediaPreview.visibility = View.GONE
            binding.layoutPreviewVideo.visibility = View.GONE
        }

        binding.btnSubmitPost.setOnClickListener {
            val content = binding.etCreatePost.text.toString().trim()
            if (content.isEmpty() && attachedMediaType == null) {
                Toast.makeText(this, "Vui lòng nhập nội dung hoặc đính kèm ảnh/buổi tập/bữa ăn", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!session.isLoggedIn) {
                Toast.makeText(this, "Vui lòng đăng nhập để đăng bài lên Bang hội", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val finalContent = when {
                content.isNotEmpty() -> content
                attachedMediaType == "WORKOUT" -> "Vừa hoàn thành buổi tập hôm nay: ${attachedWorkoutTitle ?: "Buổi tập cá nhân"}!"
                attachedMediaType == "MEAL" -> "Nạp năng lượng bữa ăn: ${attachedMealTitle ?: "Bữa ăn dinh dưỡng"}."
                else -> "Vừa hoàn thành buổi tập với thành tích mới!"
            }

            binding.btnSubmitPost.isEnabled = false
            val api = ApiClient.getService(this)
            lifecycleScope.launch {
                val success = try {
                    val res = withContext(Dispatchers.IO) {
                        api.createCommunityPost(
                            idempotencyKey = UUID.randomUUID().toString(),
                            request = CreatePostRequest(content = finalContent, mediaUrl = null)
                        )
                    }
                    res.isSuccessful
                } catch (_: Exception) {
                    false
                }

                binding.btnSubmitPost.isEnabled = true
                if (success) {
                    binding.etCreatePost.text.clear()
                    attachedMediaType = null
                    attachedWorkoutTitle = null
                    attachedMealTitle = null
                    selectedImageUri = null
                    selectedVideoUri = null
                    binding.layoutMediaPreview.visibility = View.GONE
                    binding.layoutPreviewImage.visibility = View.GONE
                    binding.layoutPreviewVideo.visibility = View.GONE
                    Toast.makeText(this@CommunityActivity, "✓ Đã đăng bài viết lên Bang hội thành công!", Toast.LENGTH_SHORT).show()
                    fetchCommunityFeed()
                } else {
                    Toast.makeText(this@CommunityActivity, "Không thể đăng bài viết. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupSuggestedUsers() {
        binding.cardSuggestedUsers.visibility = View.GONE
        if (!session.isLoggedIn) return

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityActivity).getSuggestedAthletes(limit = 6)
                }
                val list = res.body()?.data.orEmpty()
                if (!res.isSuccessful || list.isEmpty()) {
                    binding.cardSuggestedUsers.visibility = View.GONE
                    return@launch
                }
                suggestedAthletes = list
                binding.cardSuggestedUsers.visibility = View.VISIBLE

                val slots = listOf(
                    Triple(binding.cardSuggestedUser1, binding.tvSuggestedName1 to binding.tvSuggestedMeta1, binding.btnFollowUser1),
                    Triple(binding.cardSuggestedUser2, binding.tvSuggestedName2 to binding.tvSuggestedMeta2, binding.btnFollowUser2),
                    Triple(binding.cardSuggestedUser3, binding.tvSuggestedName3 to binding.tvSuggestedMeta3, binding.btnFollowUser3)
                )

                slots.forEachIndexed { idx, (card, nameMeta, btnFollow) ->
                    val athlete = list.getOrNull(idx)
                    if (athlete == null) {
                        card.visibility = View.GONE
                    } else {
                        card.visibility = View.VISIBLE
                        nameMeta.first.text = athlete.name
                        nameMeta.second.text = "Lv. ${athlete.level} • ${athlete.badge ?: "Vận động viên"}"
                        var isFollowed = athlete.isFollowing
                        fun renderBtn() {
                            btnFollow.text = if (isFollowed) "✓ Đang theo dõi" else "Theo dõi"
                            btnFollow.background = ContextCompat.getDrawable(
                                this@CommunityActivity,
                                if (isFollowed) R.drawable.bg_tag_chip else R.drawable.bg_primary_button
                            )
                            btnFollow.setTextColor(
                                ContextCompat.getColor(
                                    this@CommunityActivity,
                                    if (isFollowed) R.color.text_dark else R.color.white
                                )
                            )
                        }
                        renderBtn()
                        btnFollow.setOnClickListener {
                            lifecycleScope.launch {
                                try {
                                    val followRes = withContext(Dispatchers.IO) {
                                        ApiClient.getService(this@CommunityActivity).toggleFollowUser(athlete.id)
                                    }
                                    if (followRes.isSuccessful && followRes.body()?.data != null) {
                                        isFollowed = followRes.body()!!.data!!.following
                                        renderBtn()
                                    }
                                } catch (_: Exception) {
                                    Toast.makeText(this@CommunityActivity, "Không thể cập nhật theo dõi.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                binding.cardSuggestedUsers.visibility = View.GONE
            }
        }

        binding.btnSeeAllSuggestions.setOnClickListener {
            if (suggestedAthletes.isEmpty()) return@setOnClickListener
            val items = suggestedAthletes.map { "${it.name} (Lv. ${it.level})" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Vận động viên nổi bật")
                .setItems(items, null)
                .setPositiveButton("Đóng", null)
                .show()
        }
    }

    private fun copyPostToClipboard(author: String, content: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("FitTrack Post", "$author: $content"))
        Toast.makeText(this, "Đã sao chép nội dung bài viết vào bộ nhớ tạm!", Toast.LENGTH_SHORT).show()
    }

    private fun showCommentsDialog(postId: String?, authorName: String) {
        if (postId.isNullOrBlank()) {
            Toast.makeText(this, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            val commentsList = try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityActivity).getPostComments(postId)
                }
                res.body()?.data.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            val container = LinearLayout(this@CommunityActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(48, 24, 48, 12)
            }
            if (commentsList.isEmpty()) {
                container.addView(TextView(this@CommunityActivity).apply {
                    text = "Chưa có bình luận nào. Hãy là người đầu tiên!"
                    setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.text_slate))
                    textSize = 12f
                })
            } else {
                commentsList.forEach { c ->
                    container.addView(TextView(this@CommunityActivity).apply {
                        text = "• ${c.user?.name ?: "Thành viên"}: ${c.content}"
                        setTextColor(ContextCompat.getColor(this@CommunityActivity, R.color.text_dark))
                        textSize = 13f
                        setPadding(0, 6, 0, 6)
                    })
                }
            }

            val input = EditText(this@CommunityActivity).apply {
                hint = "Viết bình luận của bạn..."
            }
            container.addView(input)

            AlertDialog.Builder(this@CommunityActivity)
                .setTitle("Bình luận bài viết của $authorName")
                .setView(container)
                .setPositiveButton("Gửi") { _, _ ->
                    val text = input.text.toString().trim()
                    if (text.isNotEmpty()) {
                        lifecycleScope.launch {
                            try {
                                val res = withContext(Dispatchers.IO) {
                                    ApiClient.getService(this@CommunityActivity).addPostComment(
                                        postId,
                                        CreateCommentRequest(content = text)
                                    )
                                }
                                if (res.isSuccessful) {
                                    Snackbar.make(binding.root, "Đã gửi bình luận", Snackbar.LENGTH_SHORT).show()
                                    fetchCommunityFeed()
                                }
                            } catch (_: Exception) {
                                Toast.makeText(this@CommunityActivity, "Không thể gửi bình luận lúc này.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNegativeButton("Đóng", null)
                .show()
        }
    }

    private fun setupBottomNav() {
        binding.bottomNavigation.setupBottomNav(this, BottomNavTab.COMMUNITY)
    }

    private class CommunityPostAdapter(
        private val onLikeClick: (CommunityPostDto) -> Unit,
        private val onCommentClick: (CommunityPostDto) -> Unit,
        private val onShareClick: (CommunityPostDto) -> Unit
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
                itemBinding.tvPostAuthor.text = post.displayAuthor
                itemBinding.tvPostTime.text = post.createdAt?.take(10) ?: "Cộng đồng FitTrack"
                itemBinding.tvPostContent.text = post.content
                itemBinding.tvLikeCount.text = post.likesCount.toString()
                itemBinding.tvCommentCount.text = post.commentsCount.toString()
                itemBinding.ivLike.setColorFilter(
                    ContextCompat.getColor(
                        itemBinding.root.context,
                        if (post.isLiked) R.color.primary else R.color.text_slate
                    )
                )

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
