package com.fittrack.app.ui.community

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CommunityMealSnapshotDto
import com.fittrack.app.data.models.CommunityMediaItemDto
import com.fittrack.app.data.models.CommunityWorkoutSnapshotDto
import com.fittrack.app.data.models.CreateCommentRequest
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.PostCommentDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCommunityCommentsBinding
import com.fittrack.app.databinding.ItemCommunityCommentBinding
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadAvatar
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CommunityCommentsActivity : BaseActivity() {

    companion object {
        const val EXTRA_POST_ID = "EXTRA_POST_ID"
        const val EXTRA_AUTHOR_NAME = "EXTRA_AUTHOR_NAME"
        const val EXTRA_AUTHOR_AVATAR = "EXTRA_AUTHOR_AVATAR"
        const val EXTRA_POST_TIME = "EXTRA_POST_TIME"
        const val EXTRA_POST_CONTENT = "EXTRA_POST_CONTENT"
        const val EXTRA_MEDIA_URL = "EXTRA_MEDIA_URL"
        const val EXTRA_IS_VIDEO = "EXTRA_IS_VIDEO"
        const val EXTRA_MEDIA_ITEMS_JSON = "EXTRA_MEDIA_ITEMS_JSON"
        const val EXTRA_WORKOUT_SNAPSHOT_JSON = "EXTRA_WORKOUT_SNAPSHOT_JSON"
        const val EXTRA_MEAL_SNAPSHOT_JSON = "EXTRA_MEAL_SNAPSHOT_JSON"
        const val EXTRA_LIKES_COUNT = "EXTRA_LIKES_COUNT"
        const val EXTRA_COMMENTS_COUNT = "EXTRA_COMMENTS_COUNT"
    }

    private val gson = Gson()

    private lateinit var binding: ActivityCommunityCommentsBinding
    private lateinit var adapter: CommentsAdapter

    private var postId: String = ""
    private var likesCount: Int = 0
    private var commentsCount: Int = 0
    private var rawComments = mutableListOf<PostCommentDto>()
    private var replyingTo: CommentTarget? = null
    private var hasMutated = false

    private data class CommentTarget(
        val parentCommentId: String,
        val authorName: String
    )

    private data class DisplayComment(
        val comment: PostCommentDto,
        val isReply: Boolean
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityCommentsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.layoutBottomBar,
            includeIme = true
        )

        postId = intent.getStringExtra(EXTRA_POST_ID).orEmpty()
        likesCount = intent.getIntExtra(EXTRA_LIKES_COUNT, 0)
        commentsCount = intent.getIntExtra(EXTRA_COMMENTS_COUNT, 0)

        if (postId.isBlank()) {
            Toast.makeText(this, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        bindPostSummary()
        setupEmojiBar()
        setupCommentsList()
        setupListeners()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finishWithResult()
            }
        })
        fetchComments()
    }

    private fun bindPostSummary() {
        binding.tvSummaryAuthor.text = intent.getStringExtra(EXTRA_AUTHOR_NAME).orEmpty().ifBlank { "Người dùng FitTrack" }
        binding.ivSummaryAvatar.loadAvatar(intent.getStringExtra(EXTRA_AUTHOR_AVATAR))
        binding.tvSummaryTime.text = intent.getStringExtra(EXTRA_POST_TIME).orEmpty().ifBlank { "Cộng đồng FitTrack" }
        val content = intent.getStringExtra(EXTRA_POST_CONTENT).orEmpty()
        binding.tvSummaryContent.visibility = if (content.isBlank()) View.GONE else View.VISIBLE
        binding.tvSummaryContent.text = content

        val mediaItemsJson = intent.getStringExtra(EXTRA_MEDIA_ITEMS_JSON)
        val parsedItems: List<CommunityMediaItemDto> = if (!mediaItemsJson.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<List<CommunityMediaItemDto>>() {}.type
                gson.fromJson<List<CommunityMediaItemDto>>(mediaItemsJson, type)
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val mediaItems = if (parsedItems.isNotEmpty()) {
            parsedItems
        } else {
            val mediaUrl = intent.getStringExtra(EXTRA_MEDIA_URL)
            val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
            if (!mediaUrl.isNullOrBlank()) {
                listOf(CommunityMediaItemDto(url = mediaUrl, type = if (isVideo) "video" else "image"))
            } else {
                emptyList()
            }
        }
        CommunityAttachmentDetailHelper.renderMediaCollage(binding.flSummaryMedia, mediaItems) { idx ->
            CommunityMediaViewer.openGallery(this, mediaItems, idx)
        }

        val workoutSnapshot = intent.getStringExtra(EXTRA_WORKOUT_SNAPSHOT_JSON)?.takeIf { it.isNotBlank() }?.let {
            runCatching { gson.fromJson(it, CommunityWorkoutSnapshotDto::class.java) }.getOrNull()
        }
        val mealSnapshot = intent.getStringExtra(EXTRA_MEAL_SNAPSHOT_JSON)?.takeIf { it.isNotBlank() }?.let {
            runCatching { gson.fromJson(it, CommunityMealSnapshotDto::class.java) }.getOrNull()
        }
        CommunityAttachmentDetailHelper.renderAttachmentCards(
            container = binding.llSummaryAttachments,
            workout = workoutSnapshot,
            meal = mealSnapshot,
            onWorkoutClick = { w ->
                CommunityAttachmentDetailHelper.showWorkoutDetailDialog(this, w) { snapshot ->
                    saveSharedWorkoutToRoutine(snapshot)
                }
            },
            onMealClick = { m ->
                CommunityAttachmentDetailHelper.showMealDetailDialog(this, m)
            }
        )

        updateStatsSummary()
    }

    private fun saveSharedWorkoutToRoutine(snapshot: CommunityWorkoutSnapshotDto) {
        val session = SessionManager.getInstance(this)
        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để lưu buổi tập.", Toast.LENGTH_SHORT).show()
            return
        }
        val exercises = CommunityAttachmentDetailHelper.toRoutineExercises(snapshot)
        if (exercises.isEmpty()) {
            Toast.makeText(this, "Buổi tập này chưa có danh sách bài tập để lưu.", Toast.LENGTH_SHORT).show()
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
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityCommentsActivity)
                        .createRoutine(UUID.randomUUID().toString(), request)
                }
                val saved = res.body()?.data
                if (res.isSuccessful && saved != null) {
                    session.saveRoutineExercises(saved.id, exercises)
                    val cur = session.getUserRoutinesList().toMutableList()
                    cur.add(0, saved)
                    session.saveUserRoutines(cur)
                    Toast.makeText(this@CommunityCommentsActivity, "Đã lưu \"${saved.title}\" vào Lịch tập của bạn!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@CommunityCommentsActivity, "Không thể lưu buổi tập (${res.code()}).", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this@CommunityCommentsActivity, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateStatsSummary() {
        binding.tvSummaryLikes.text = "$likesCount lượt thích"
        binding.tvSummaryCommentsCount.text = "$commentsCount bình luận"
    }

    private fun setupEmojiBar() {
        val emojis = listOf("💪", "🔥", "👏", "🏋️", "👊", "🥵", "🏆")
        val padH = WindowInsetsHelper.dpToPx(this, 10f)
        val padV = WindowInsetsHelper.dpToPx(this, 6f)
        val gap = WindowInsetsHelper.dpToPx(this, 6f)

        emojis.forEachIndexed { idx, emoji ->
            val tv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) marginStart = gap
                }
                background = ContextCompat.getDrawable(this@CommunityCommentsActivity, R.drawable.bg_tag_chip)
                setPadding(padH, padV, padH, padV)
                text = emoji
                textSize = 15f
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val editable = binding.etCommentInput.text
                    val pos = binding.etCommentInput.selectionStart.coerceIn(0, editable.length)
                    editable.insert(pos, emoji)
                    binding.etCommentInput.setSelection(pos + emoji.length)
                }
            }
            binding.llQuickEmojis.addView(tv)
        }
    }

    private fun setupCommentsList() {
        adapter = CommentsAdapter(
            onLikeClick = { comment -> toggleCommentLike(comment) },
            onReplyClick = { comment, rootParentId ->
                val targetName = comment.user?.name?.ifBlank { "Thành viên" } ?: "Thành viên"
                replyingTo = CommentTarget(parentCommentId = rootParentId, authorName = targetName)
                binding.layoutReplyBanner.visibility = View.VISIBLE
                binding.tvReplyTarget.text = "Đang trả lời $targetName"
                binding.etCommentInput.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(binding.etCommentInput, InputMethodManager.SHOW_IMPLICIT)
            }
        )
        binding.rvComments.layoutManager = LinearLayoutManager(this)
        binding.rvComments.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finishWithResult() }

        binding.tvSummaryLikes.setOnClickListener {
            startActivity(Intent(this, CommunityLikesActivity::class.java).apply {
                putExtra(CommunityLikesActivity.EXTRA_POST_ID, postId)
                putExtra(CommunityLikesActivity.EXTRA_LIKES_COUNT, likesCount)
            })
        }

        binding.swipeRefreshComments.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshComments.setOnRefreshListener { fetchComments() }

        binding.btnCancelReply.setOnClickListener { clearReplyTarget() }

        binding.btnSendComment.setOnClickListener { submitComment() }
        binding.etCommentInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitComment()
                true
            } else {
                false
            }
        }
    }

    private fun clearReplyTarget() {
        replyingTo = null
        binding.layoutReplyBanner.visibility = View.GONE
    }

    private fun fetchComments() {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityCommentsActivity).getPostComments(postId)
                }
                if (res.isSuccessful && res.body()?.data != null) {
                    rawComments = res.body()!!.data!!.toMutableList()
                    commentsCount = rawComments.size
                    updateStatsSummary()
                    renderGroupedComments()
                } else {
                    Toast.makeText(
                        this@CommunityCommentsActivity,
                        "Không thể tải bình luận (${res.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this@CommunityCommentsActivity, "Lỗi kết nối khi tải bình luận.", Toast.LENGTH_SHORT).show()
            } finally {
                binding.swipeRefreshComments.isRefreshing = false
            }
        }
    }

    private fun renderGroupedComments() {
        val roots = rawComments.filter { it.parentId.isNullOrBlank() }
        val repliesByParent = rawComments.filter { !it.parentId.isNullOrBlank() }.groupBy { it.parentId!! }
        val knownRootIds = roots.map { it.id }.toSet()

        val displayList = mutableListOf<DisplayComment>()
        roots.forEach { root ->
            displayList.add(DisplayComment(root, isReply = false))
            repliesByParent[root.id].orEmpty().forEach { reply ->
                displayList.add(DisplayComment(reply, isReply = true))
            }
        }
        // Fallback if any reply's parent wasn't present
        rawComments.filter { !it.parentId.isNullOrBlank() && it.parentId !in knownRootIds }.forEach { orphan ->
            displayList.add(DisplayComment(orphan, isReply = true))
        }

        adapter.submitList(displayList)
        binding.tvCommentsEmpty.visibility = if (displayList.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun submitComment() {
        val text = binding.etCommentInput.text.toString().trim()
        if (text.isEmpty()) return

        val parentId = replyingTo?.parentCommentId
        binding.btnSendComment.isEnabled = false
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityCommentsActivity).addPostComment(
                        postId,
                        CreateCommentRequest(content = text, parentId = parentId)
                    )
                }
                val created = res.body()?.data
                if (res.isSuccessful && created != null) {
                    rawComments.add(created)
                    commentsCount = rawComments.size
                    hasMutated = true
                    updateStatsSummary()
                    renderGroupedComments()
                    binding.etCommentInput.setText("")
                    clearReplyTarget()
                    binding.scrollComments.post { binding.scrollComments.fullScroll(View.FOCUS_DOWN) }
                } else {
                    Toast.makeText(
                        this@CommunityCommentsActivity,
                        "Không thể gửi bình luận (${res.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this@CommunityCommentsActivity, "Không thể gửi bình luận lúc này.", Toast.LENGTH_SHORT).show()
            } finally {
                binding.btnSendComment.isEnabled = true
            }
        }
    }

    private fun toggleCommentLike(comment: PostCommentDto) {
        val idx = rawComments.indexOfFirst { it.id == comment.id }
        if (idx < 0) return

        val optimisticLiked = !comment.isLiked
        val optimisticCount = (comment.likesCount + if (optimisticLiked) 1 else -1).coerceAtLeast(0)
        rawComments[idx] = comment.copy(isLiked = optimisticLiked, likesCount = optimisticCount)
        renderGroupedComments()

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityCommentsActivity).toggleCommentLike(comment.id)
                }
                val dto = res.body()?.data
                if (res.isSuccessful && dto != null) {
                    val curIdx = rawComments.indexOfFirst { it.id == comment.id }
                    if (curIdx >= 0) {
                        rawComments[curIdx] = rawComments[curIdx].copy(
                            isLiked = dto.liked,
                            likesCount = dto.likesCount
                        )
                        renderGroupedComments()
                    }
                    hasMutated = true
                } else {
                    rawComments[idx] = comment
                    renderGroupedComments()
                    Toast.makeText(this@CommunityCommentsActivity, "Không thể thích bình luận.", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                rawComments[idx] = comment
                renderGroupedComments()
                Toast.makeText(this@CommunityCommentsActivity, "Không thể thích bình luận.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun finishWithResult() {
        if (hasMutated) {
            setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_POST_ID, postId))
        }
        finish()
    }

    private class CommentsAdapter(
        private val onLikeClick: (PostCommentDto) -> Unit,
        private val onReplyClick: (PostCommentDto, rootParentId: String) -> Unit
    ) : RecyclerView.Adapter<CommentsAdapter.CommentViewHolder>() {

        private var items: List<DisplayComment> = emptyList()

        fun submitList(newItems: List<DisplayComment>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommentViewHolder {
            val binding = ItemCommunityCommentBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return CommentViewHolder(binding)
        }

        override fun onBindViewHolder(holder: CommentViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class CommentViewHolder(
            private val itemBinding: ItemCommunityCommentBinding
        ) : RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(item: DisplayComment) {
                val ctx = itemBinding.root.context
                val comment = item.comment

                val startPad = WindowInsetsHelper.dpToPx(ctx, if (item.isReply) 48f else 16f)
                val endPad = WindowInsetsHelper.dpToPx(ctx, 16f)
                val topPad = WindowInsetsHelper.dpToPx(ctx, 12f)
                val bottomPad = WindowInsetsHelper.dpToPx(ctx, 10f)
                itemBinding.layoutCommentRow.setPadding(startPad, topPad, endPad, bottomPad)

                itemBinding.ivCommentAvatar.loadAvatar(comment.user?.avatarUrl)
                itemBinding.tvCommentAuthor.text = comment.user?.name?.ifBlank { "Thành viên" } ?: "Thành viên"
                itemBinding.tvCommentTime.text = comment.createdAt?.take(10) ?: "Vừa xong"
                itemBinding.tvCommentContent.text = comment.content

                itemBinding.ivCommentLike.setColorFilter(
                    ContextCompat.getColor(
                        ctx,
                        if (comment.isLiked) R.color.primary else R.color.text_slate
                    )
                )
                itemBinding.tvCommentLikeLabel.text = if (comment.likesCount > 0) {
                    "Thích (${comment.likesCount})"
                } else {
                    "Thích"
                }
                itemBinding.tvCommentLikeLabel.setTextColor(
                    ContextCompat.getColor(
                        ctx,
                        if (comment.isLiked) R.color.primary else R.color.text_secondary
                    )
                )

                itemBinding.btnCommentLike.setOnClickListener {
                    MotionHelper.pop(itemBinding.ivCommentLike, 1.25f)
                    onLikeClick(comment)
                }

                val rootId = comment.parentId?.takeIf { it.isNotBlank() } ?: comment.id
                itemBinding.btnCommentReply.setOnClickListener {
                    onReplyClick(comment, rootId)
                }
            }
        }
    }
}
