package com.fittrack.app.ui.community

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.PostLikeUserDto
import com.fittrack.app.databinding.ActivityCommunityLikesBinding
import com.fittrack.app.databinding.ItemCommunityLikeUserBinding
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CommunityLikesActivity : BaseActivity() {

    companion object {
        const val EXTRA_POST_ID = "EXTRA_POST_ID"
        const val EXTRA_LIKES_COUNT = "EXTRA_LIKES_COUNT"
    }

    private lateinit var binding: ActivityCommunityLikesBinding
    private lateinit var adapter: LikesUserAdapter

    private var postId: String = ""
    private var allLikers = mutableListOf<PostLikeUserDto>()
    private var displayedLikers = mutableListOf<PostLikeUserDto>()
    private var searchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityLikesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            null,
            includeIme = false
        )

        postId = intent.getStringExtra(EXTRA_POST_ID).orEmpty()
        val initialCount = intent.getIntExtra(EXTRA_LIKES_COUNT, 0)
        if (postId.isBlank()) {
            Toast.makeText(this, "Bài viết chưa đồng bộ với máy chủ.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.tvTitle.text = if (initialCount > 0) "Lượt thích ($initialCount)" else "Lượt thích"
        setupList()
        setupListeners()
        fetchLikes(null)
    }

    private fun setupList() {
        adapter = LikesUserAdapter { user -> toggleFollow(user) }
        binding.rvLikesUsers.layoutManager = LinearLayoutManager(this)
        binding.rvLikesUsers.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.swipeRefreshLikes.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshLikes.setOnRefreshListener {
            fetchLikes(binding.etSearchLikes.text.toString().trim().ifEmpty { null })
        }

        binding.etSearchLikes.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString().orEmpty().trim()
                filterLocal(q)
                searchJob?.cancel()
                searchJob = lifecycleScope.launch {
                    delay(300L)
                    fetchLikes(q.ifEmpty { null })
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun fetchLikes(query: String?) {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityLikesActivity).getPostLikes(postId, query)
                }
                if (res.isSuccessful && res.body()?.data != null) {
                    val list = res.body()!!.data!!
                    if (query.isNullOrBlank()) {
                        allLikers = list.toMutableList()
                        binding.tvTitle.text = "Lượt thích (${list.size})"
                    }
                    displayedLikers = list.toMutableList()
                    adapter.submitList(list)
                    binding.tvLikesEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                } else {
                    Toast.makeText(
                        this@CommunityLikesActivity,
                        "Không thể tải danh sách lượt thích (${res.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this@CommunityLikesActivity, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            } finally {
                binding.swipeRefreshLikes.isRefreshing = false
            }
        }
    }

    private fun filterLocal(query: String) {
        if (allLikers.isEmpty()) return
        val lower = query.lowercase()
        val filtered = if (lower.isEmpty()) {
            allLikers
        } else {
            allLikers.filter { it.name.lowercase().contains(lower) }
        }
        displayedLikers = filtered.toMutableList()
        adapter.submitList(filtered)
        binding.tvLikesEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toggleFollow(user: PostLikeUserDto) {
        val nextFollowing = !user.isFollowing
        updateUserFollowState(user.id, nextFollowing)

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CommunityLikesActivity).toggleFollowUser(user.id)
                }
                val dto = res.body()?.data
                if (res.isSuccessful && dto != null) {
                    updateUserFollowState(user.id, dto.following)
                } else {
                    updateUserFollowState(user.id, user.isFollowing)
                    Toast.makeText(this@CommunityLikesActivity, "Không thể cập nhật theo dõi.", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                updateUserFollowState(user.id, user.isFollowing)
                Toast.makeText(this@CommunityLikesActivity, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateUserFollowState(userId: String, isFollowing: Boolean) {
        allLikers = allLikers.map {
            if (it.id == userId) it.copy(isFollowing = isFollowing) else it
        }.toMutableList()
        displayedLikers = displayedLikers.map {
            if (it.id == userId) it.copy(isFollowing = isFollowing) else it
        }.toMutableList()
        adapter.submitList(displayedLikers.toList())
    }

    private class LikesUserAdapter(
        private val onFollowClick: (PostLikeUserDto) -> Unit
    ) : RecyclerView.Adapter<LikesUserAdapter.LikeUserViewHolder>() {

        private var items: List<PostLikeUserDto> = emptyList()

        fun submitList(newItems: List<PostLikeUserDto>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LikeUserViewHolder {
            val binding = ItemCommunityLikeUserBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return LikeUserViewHolder(binding)
        }

        override fun onBindViewHolder(holder: LikeUserViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class LikeUserViewHolder(
            private val itemBinding: ItemCommunityLikeUserBinding
        ) : RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(user: PostLikeUserDto) {
                val ctx = itemBinding.root.context
                itemBinding.ivLikeUserAvatar.loadAvatar(user.avatarUrl)
                itemBinding.tvLikeUserName.text = user.name.ifBlank { "Người dùng FitTrack" }
                itemBinding.tvLikeUserMeta.text = "Cấp ${user.level}"

                if (user.isSelf) {
                    itemBinding.btnLikeUserFollow.visibility = View.GONE
                } else {
                    itemBinding.btnLikeUserFollow.visibility = View.VISIBLE
                    if (user.isFollowing) {
                        itemBinding.btnLikeUserFollow.text = "Đang theo dõi"
                        itemBinding.btnLikeUserFollow.backgroundTintList =
                            ContextCompat.getColorStateList(ctx, R.color.surface_secondary)
                        itemBinding.btnLikeUserFollow.setTextColor(
                            ContextCompat.getColor(ctx, R.color.text_dark)
                        )
                        itemBinding.btnLikeUserFollow.strokeWidth = WindowInsetsHelper.dpToPx(ctx, 1f)
                        itemBinding.btnLikeUserFollow.strokeColor =
                            ContextCompat.getColorStateList(ctx, R.color.border_card)
                    } else {
                        itemBinding.btnLikeUserFollow.text = "Theo dõi"
                        itemBinding.btnLikeUserFollow.backgroundTintList =
                            ContextCompat.getColorStateList(ctx, R.color.primary)
                        itemBinding.btnLikeUserFollow.setTextColor(
                            ContextCompat.getColor(ctx, R.color.on_primary)
                        )
                        itemBinding.btnLikeUserFollow.strokeWidth = 0
                    }
                    itemBinding.btnLikeUserFollow.setOnClickListener { onFollowClick(user) }
                }
            }
        }
    }
}
