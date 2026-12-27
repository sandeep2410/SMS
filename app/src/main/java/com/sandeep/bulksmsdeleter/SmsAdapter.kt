package com.sandeep.bulksmsdeleter

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class SmsAdapter(
    private val isRowSelectedProvider: (SmsRow) -> Boolean,
    private val onOpenThread: (SmsRow) -> Unit,
    private val onToggleRow: (SmsRow) -> Unit,
    private val onQuickCopyOtp: (String) -> Unit
) : ListAdapter<SmsRow, SmsAdapter.ViewHolder>(DiffCallback) {

    var themeMode: String = AppPrefs.THEME_OBSIDIAN

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
    private val dayMonthFmt = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val fullDateFmt = SimpleDateFormat("dd MMM yy", Locale.getDefault())

    // Refined muted architectural avatar palette (gunmetal, slate, steel, bronze, pine)
    private val darkAvatars = listOf(
        "#1E2530" to "#C6D3E5",
        "#25222C" to "#CFC5DC",
        "#1C2624" to "#B7CFC9",
        "#28231D" to "#D4C6AE",
        "#22252C" to "#C4CBD6",
        "#2A2024" to "#D4B8C0"
    )
    private val lightAvatars = listOf(
        "#E5E9F0" to "#1F2C3D",
        "#EAE6E1" to "#3D342A",
        "#E2EAE8" to "#203632",
        "#E8E5EE" to "#322A40",
        "#E6E8EC" to "#252A33"
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_sms, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = getItem(position)
        val item = row.representative
        val ctx = holder.itemView.context
        val d = ctx.resources.displayMetrics.density
        val selected = isRowSelectedProvider(row)
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val isCosmic = info.isCosmic
        val accent = Color.parseColor(info.accentHex)
        val hasUnread = row.unreadCount > 0

        val baseTitle = item.displayName.ifBlank { item.address }
        holder.tvSender.text = if (row.isGrouped && row.count > 1) "$baseTitle  ·  ${row.count}" else baseTitle
        holder.tvSender.setTextColor(Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2"))
        holder.tvSender.typeface = AppPrefs.resolveTypeface(ctx, if (hasUnread) Typeface.BOLD else Typeface.NORMAL)

        // Show saved Draft prefix right inside the inbox row
        val draft = AppPrefs.getDraft(ctx, row.senderKey)
        val cleanPreview = item.body
            .replace(Regex("^\\[(?:NOTE|POLL|CONFETTI|SLAM|INK)]\\s*"), "")
            .replace("\n", " ")
            .trim()
            .ifEmpty { "Empty message" }
        holder.tvBody.text = if (draft.isNotEmpty()) "Draft: $draft" else cleanPreview
        holder.tvBody.setTextColor(
            when {
                draft.isNotEmpty() -> accent
                isLight && hasUnread -> Color.parseColor("#1B2432")
                isLight -> Color.parseColor("#5B6573")
                hasUnread -> Color.parseColor("#E8ECF2")
                else -> Color.parseColor("#8E96A4")
            }
        )
        holder.tvBody.typeface = AppPrefs.resolveTypeface(ctx, if (hasUnread || draft.isNotEmpty()) Typeface.BOLD else Typeface.NORMAL)

        holder.tvDate.text = formatDate(item.dateMillis)
        holder.tvDate.setTextColor(
            when {
                hasUnread -> accent
                isLight -> Color.parseColor("#757F8C")
                else -> Color.parseColor("#78808E")
            }
        )

        val rowBg = when {
            selected && isLight -> Color.parseColor("#E3E9F2")
            selected -> Color.parseColor("#1A2433")
            isCosmic -> Color.parseColor("#8807090D")
            else -> Color.TRANSPARENT
        }
        holder.rowLayout.setBackgroundColor(rowBg)
        holder.divider.setBackgroundColor(Color.parseColor(if (isLight) "#16000000" else "#17FFFFFF"))

        // Avatar: selected check -> contact photo -> muted initial circle
        if (selected) {
            holder.ivPhoto.visibility = View.GONE
            holder.tvAvatar.text = ""
            holder.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
            holder.ivCheck.visibility = View.VISIBLE
            holder.ivCheck.setColorFilter(Color.parseColor(if (isLight) "#FFFFFF" else "#0A0E14"))
        } else {
            holder.ivCheck.visibility = View.GONE
            val photoUri = if (AppPrefs.isShowContactsEnabled(ctx)) SmsRepository.resolveContactPhotoUri(ctx, item.address) else null
            if (photoUri != null) {
                holder.tvAvatar.text = ""
                holder.ivPhoto.setImageURI(photoUri)
                holder.ivPhoto.clipToOutline = true
                holder.ivPhoto.background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
                holder.ivPhoto.visibility = View.VISIBLE
            } else {
                holder.ivPhoto.visibility = View.GONE
                val pal = if (isLight) lightAvatars else darkAvatars
                val (bgHex, fgHex) = pal[abs(row.senderKey.hashCode()) % pal.size]
                holder.tvAvatar.text = baseTitle.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
                holder.tvAvatar.setTextColor(Color.parseColor(fgHex))
                holder.tvAvatar.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(bgHex))
                    setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#18000000" else "#22FFFFFF"))
                }
            }
        }

        // Refined understated trailing pill (zero neon, crisp typography)
        val otp = if (item.category == SmsClassifier.CAT_OTP) SmsClassifier.extractOtp(item.body) else null
        when {
            hasUnread -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "${row.unreadCount}"
                holder.tvCategory.setTextColor(Color.parseColor(if (isLight) "#FFFFFF" else "#0A0E14"))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * d
                    setColor(accent)
                }
                holder.tvCategory.setOnClickListener(null)
            }
            otp != null -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "COPY $otp"
                holder.tvCategory.setTextColor(Color.parseColor(if (isLight) "#6A542F" else "#C8B698"))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 6f * d
                    setColor(Color.parseColor(if (isLight) "#18C8B698" else "#1FC8B698"))
                    setStroke((0.75f * d).toInt().coerceAtLeast(1), Color.parseColor("#55C8B698"))
                }
                holder.tvCategory.setOnClickListener { onQuickCopyOtp(otp) }
            }
            row.isPinned -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "PIN"
                holder.tvCategory.setTextColor(accent)
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 6f * d
                    setColor(Color.TRANSPARENT)
                    setStroke((0.75f * d).toInt().coerceAtLeast(1), accent)
                }
                holder.tvCategory.setOnClickListener(null)
            }
            item.category == SmsClassifier.CAT_OTHER || item.category == SmsClassifier.CAT_PERSONAL -> {
                holder.tvCategory.visibility = View.GONE
                holder.tvCategory.setOnClickListener(null)
            }
            else -> {
                val (fgRes, bgRes) = categoryColors(item.category)
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = item.category
                holder.tvCategory.setTextColor(
                    if (isLight) Color.parseColor("#475569") else ContextCompat.getColor(ctx, fgRes)
                )
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 6f * d
                    setColor(if (isLight) Color.parseColor("#12000000") else ContextCompat.getColor(ctx, bgRes))
                }
                holder.tvCategory.setOnClickListener(null)
            }
        }

        if (!isCosmic || !AppPrefs.isFloatingCardsEnabled(ctx)) {
            holder.rowWrapper.translationX = 0f
            holder.rowWrapper.translationY = 0f
            holder.rowWrapper.rotation = 0f
        }

        holder.avatarContainer.setOnClickListener { onToggleRow(row) }
        holder.rowLayout.setOnClickListener { onOpenThread(row) }
        holder.rowLayout.setOnLongClickListener { onToggleRow(row); true }
    }

    private fun categoryColors(cat: String): Pair<Int, Int> = when (cat) {
        SmsClassifier.CAT_OTP -> R.color.cat_otp to R.color.cat_otp_bg
        SmsClassifier.CAT_BANK -> R.color.cat_bank to R.color.cat_bank_bg
        SmsClassifier.CAT_PROMO -> R.color.cat_promo to R.color.cat_promo_bg
        SmsClassifier.CAT_PERSONAL -> R.color.cat_personal to R.color.cat_personal_bg
        else -> R.color.cat_other to R.color.cat_other_bg
    }

    private fun formatDate(millis: Long): String {
        if (millis <= 0L) return ""
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val diffDays = ((now.timeInMillis - millis) / 86_400_000L).toInt()
        return when {
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) -> timeFmt.format(Date(millis))
            diffDays in 0..6 -> dayFmt.format(Date(millis))
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) -> dayMonthFmt.format(Date(millis))
            else -> fullDateFmt.format(Date(millis))
        }
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val rowWrapper: LinearLayout = view.findViewById(R.id.row_wrapper)
        val rowLayout: LinearLayout = view.findViewById(R.id.row_sms)
        val divider: View = view.findViewById(R.id.row_divider)
        val avatarContainer: View = view.findViewById(R.id.avatar_container)
        val tvAvatar: TextView = view.findViewById(R.id.tv_avatar)
        val ivPhoto: ImageView = view.findViewById(R.id.iv_avatar_photo)
        val ivCheck: ImageView = view.findViewById(R.id.iv_check)
        val tvSender: TextView = view.findViewById(R.id.tv_sender)
        val tvDate: TextView = view.findViewById(R.id.tv_date)
        val tvBody: TextView = view.findViewById(R.id.tv_body)
        val tvCategory: TextView = view.findViewById(R.id.tv_category)
    }

    private object DiffCallback : DiffUtil.ItemCallback<SmsRow>() {
        override fun areItemsTheSame(oldItem: SmsRow, newItem: SmsRow): Boolean = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: SmsRow, newItem: SmsRow): Boolean = oldItem == newItem
    }
}
