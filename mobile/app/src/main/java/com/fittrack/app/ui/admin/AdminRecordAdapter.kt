package com.fittrack.app.ui.admin

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.databinding.ActivityAdminListBinding
import com.fittrack.app.databinding.ItemAdminRecordBinding
import com.fittrack.app.ui.dashboard.DashboardActivity
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

data class AdminCardAction(
    val label: String,
    val bgRes: Int,
    val textColor: Int,
    val onClick: () -> Unit
)

data class AdminCardItem(
    val id: String,
    val title: String,
    val badgeText: String?,
    val badgeBgColor: Int,
    val badgeTextColor: Int,
    val subtitle: String,
    val meta: String? = null,
    val thumbnailUrl: String? = null,
    val placeholderRes: Int? = null,
    val actions: List<AdminCardAction> = emptyList()
)

class AdminRecordAdapter : RecyclerView.Adapter<AdminRecordAdapter.ViewHolder>() {

    private val items = mutableListOf<AdminCardItem>()

    fun submitList(newItems: List<AdminCardItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAdminRecordBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(private val binding: ItemAdminRecordBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AdminCardItem) {
            binding.tvItemTitle.text = item.title
            binding.tvItemSubtitle.text = item.subtitle

            if (!item.thumbnailUrl.isNullOrBlank() || item.placeholderRes != null) {
                binding.cardItemThumb.visibility = View.VISIBLE
                binding.ivItemThumb.loadUrl(item.thumbnailUrl, item.placeholderRes)
            } else {
                binding.cardItemThumb.visibility = View.GONE
            }

            if (item.badgeText.isNullOrBlank()) {
                binding.tvItemBadge.visibility = View.GONE
            } else {
                binding.tvItemBadge.visibility = View.VISIBLE
                binding.tvItemBadge.text = item.badgeText
                binding.tvItemBadge.setTextColor(item.badgeTextColor)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 24f
                    setColor(item.badgeBgColor)
                }
                binding.tvItemBadge.background = bg
            }

            if (item.meta.isNullOrBlank()) {
                binding.tvItemMeta.visibility = View.GONE
            } else {
                binding.tvItemMeta.visibility = View.VISIBLE
                binding.tvItemMeta.text = item.meta
            }

            val actionViews = listOf(binding.btnAction1, binding.btnAction2, binding.btnAction3)
            actionViews.forEachIndexed { idx, tv ->
                val action = item.actions.getOrNull(idx)
                if (action == null) {
                    tv.visibility = View.GONE
                    tv.setOnClickListener(null)
                } else {
                    tv.visibility = View.VISIBLE
                    tv.text = action.label
                    tv.setBackgroundResource(action.bgRes)
                    tv.setTextColor(action.textColor)
                    tv.setOnClickListener { action.onClick() }
                }
            }
            binding.layoutItemActions.visibility =
                if (item.actions.isEmpty()) View.GONE else View.VISIBLE
        }
    }
}

fun ActivityAdminListBinding.initAdminListScreen(
    activity: AppCompatActivity,
    tab: AdminNavTab,
    title: String,
    subtitle: String,
    searchHint: String,
    showAddButton: Boolean,
    adapter: AdminRecordAdapter,
    onSearchChanged: (String) -> Unit,
    onAddClicked: (() -> Unit)? = null
) {
    WindowInsetsHelper.applySystemInsets(
        activity,
        root,
        layoutHeader,
        adminBottomNav.root
    )
    adminBottomNav.setupAdminBottomNav(activity, tab)

    tvAdminTitle.text = title
    tvAdminSubtitle.text = subtitle
    etAdminSearch.hint = searchHint

    btnAdminAdd.visibility = if (showAddButton) View.VISIBLE else View.GONE
    btnAdminAdd.setOnClickListener { onAddClicked?.invoke() }

    btnBackToUser.setOnClickListener {
        val intent = Intent(activity, DashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        activity.startActivity(intent)
        activity.finish()
    }

    rvAdminItems.layoutManager = LinearLayoutManager(activity)
    rvAdminItems.adapter = adapter

    var searchJob: Job? = null
    etAdminSearch.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            searchJob?.cancel()
            searchJob = activity.lifecycleScope.launch {
                delay(300)
                onSearchChanged(s?.toString()?.trim().orEmpty())
            }
        }
    })
}

fun ActivityAdminListBinding.renderFilterPills(
    activity: AppCompatActivity,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelected: (String) -> Unit
) {
    containerFilterPills.removeAllViews()
    val white = ContextCompat.getColor(activity, R.color.white)
    val secondary = ContextCompat.getColor(activity, R.color.admin_text_secondary)

    options.forEachIndexed { idx, (key, label) ->
        val pill = TextView(activity).apply {
            text = label
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(32, 16, 32, 16)
            isClickable = true
            isFocusable = true
            val isSelected = key == selectedKey
            setBackgroundResource(
                if (isSelected) R.drawable.bg_admin_pill_active else R.drawable.bg_admin_pill_inactive
            )
            setTextColor(if (isSelected) white else secondary)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            if (idx > 0) lp.marginStart = 16
            layoutParams = lp
            setOnClickListener { onSelected(key) }
        }
        containerFilterPills.addView(pill)
    }
}

fun confirmAdminAction(
    context: Context,
    title: String,
    message: String,
    confirmLabel: String = "Xác nhận",
    onConfirm: () -> Unit
) {
    AlertDialog.Builder(context, R.style.ThemeOverlay_FitTrack_Dialog_Alert)
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton(confirmLabel) { _, _ -> onConfirm() }
        .setNegativeButton("Hủy", null)
        .show()
}

fun wrapDialogContainer(context: Context): Pair<ScrollView, LinearLayout> {
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(48, 24, 48, 12)
    }
    val scroll = ScrollView(context).apply {
        addView(container)
    }
    return scroll to container
}

fun String.toExerciseTitleCase(): String {
    val viLocale = java.util.Locale("vi", "VN")
    return trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
            val firstIdx = word.indexOfFirst { it.isLetter() }
            if (firstIdx < 0) {
                word
            } else {
                word.substring(0, firstIdx) +
                    word[firstIdx].toString().uppercase(viLocale) +
                    word.substring(firstIdx + 1)
            }
        }
}

fun createAdminBottomSheet(
    activity: AppCompatActivity,
    @LayoutRes layoutRes: Int
): Pair<BottomSheetDialog, View> {
    val dialog = BottomSheetDialog(activity, R.style.ThemeOverlay_FitTrack_BottomSheet)
    val view = LayoutInflater.from(activity).inflate(layoutRes, null, false)
    dialog.setContentView(view)
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    dialog.setOnShowListener { d ->
        val sheet = (d as? BottomSheetDialog)
            ?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        sheet?.let {
            it.setBackgroundResource(android.R.color.transparent)
            val behavior = BottomSheetBehavior.from(it)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }
    }
    return dialog to view
}

fun updateAdminSegmentedPills(
    context: Context,
    pills: List<TextView>,
    selectedIndex: Int
) {
    val white = ContextCompat.getColor(context, R.color.white)
    val secondary = ContextCompat.getColor(context, R.color.admin_text_secondary)
    pills.forEachIndexed { idx, pill ->
        val isSelected = idx == selectedIndex
        pill.setBackgroundResource(
            if (isSelected) R.drawable.bg_admin_pill_active else R.drawable.bg_admin_pill_inactive
        )
        pill.setTextColor(if (isSelected) white else secondary)
    }
}

fun showAdminSelectionDialog(
    context: Context,
    title: String,
    options: List<String>,
    currentValue: String,
    onSelected: (String) -> Unit
) {
    val checkedIdx = options.indexOfFirst { it.equals(currentValue, ignoreCase = true) }
    AlertDialog.Builder(context, R.style.ThemeOverlay_FitTrack_Dialog_Alert)
        .setTitle(title)
        .setSingleChoiceItems(options.toTypedArray(), checkedIdx) { dialog, which ->
            onSelected(options[which])
            dialog.dismiss()
        }
        .setNegativeButton("Đóng", null)
        .show()
}

suspend fun uploadUriToAdminMedia(
    context: Context,
    uri: Uri,
    folder: String
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "image/jpeg"
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
        val ext = when {
            extFromMime in listOf("jpg", "jpeg", "png", "webp", "gif") -> extFromMime!!
            mimeType.contains("gif") -> "gif"
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            else -> "jpg"
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext Result.failure(IllegalStateException("Không thể đọc tệp ảnh đã chọn."))

        val filePart = MultipartBody.Part.createFormData(
            "file",
            "upload_${System.currentTimeMillis()}.$ext",
            bytes.toRequestBody(mimeType.toMediaTypeOrNull())
        )
        val folderBody = folder.toRequestBody("text/plain".toMediaTypeOrNull())
        val res = ApiClient.getService(context).uploadAdminMedia(filePart, folderBody)
        val uploadedUrl = res.body()?.data?.url
        if (res.isSuccessful && !uploadedUrl.isNullOrBlank()) {
            Result.success(uploadedUrl)
        } else {
            Result.failure(IllegalStateException("Tải ảnh lên thất bại (${res.code()})"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
