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

    var themeMode: String = AppPrefs.THEME_GALAXY

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
    private val dayMonthFmt = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val fullDateFmt = SimpleDateFormat("dd MMM yy", Locale.getDefault())

    private val avatarPalette = listOf(
        "#D3E3FD" to "#0B57D0",
        "#C4EED0" to "#146C2E",
        "#E9D5FF" to "#6B21A8",
        "#FFE0B2" to "#B45309",
        "#CCFBF1" to "#0F766E",
        "#FCE7F3" to "#BE185D",
        "#E0E7FF" to "#3730A3",
        "#FEE2E2" to "#B91C1C"
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_sms, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = getItem(position)
        val item = row.representative
        val ctx = holder.itemView.context
        val density = ctx.resources.displayMetrics.density
        val selected = isRowSelectedProvider(row)
        val isLight = AppPrefs.isLightTheme(themeMode)
        val isCosmic = AppPrefs.isCosmicTheme(themeMode)
        val hasUnread = row.unreadCount > 0

        val baseTitle = item.displayName.ifBlank { item.address }
        val pinPrefix = if (row.isPinned) "📌 " else ""
        holder.tvSender.text = when {
            row.isGrouped && row.count > 1 -> "$pinPrefix$baseTitle (${row.count})"
            else -> "$pinPrefix$baseTitle"
        }
        holder.tvSender.setTextColor(Color.parseColor(if (isLight) "#142026" else "#F5F8FF"))
        holder.tvSender.typeface = AppPrefs.resolveTypeface(ctx, Typeface.BOLD)

        holder.tvBody.text = item.body.replace("\n", " ").trim().ifEmpty { "(Empty message)" }
        holder.tvBody.setTextColor(
            Color.parseColor(
                when {
                    isLight && hasUnread -> "#142026"
                    isLight -> "#4D6068"
                    hasUnread -> "#FFFFFF"
                    else -> "#C4CEE0"
                }
            )
        )
        holder.tvBody.typeface = AppPrefs.resolveTypeface(ctx, if (hasUnread) Typeface.BOLD else Typeface.NORMAL)

        val accentHex = when (themeMode) {
            AppPrefs.THEME_AURORA -> "#34D399"
            AppPrefs.THEME_CRIMSON -> "#FB7185"
            AppPrefs.THEME_OCEAN -> "#22D3EE"
            AppPrefs.THEME_GOLD -> "#FBBF24"
            AppPrefs.THEME_NEBULA -> "#A78BFA"
            AppPrefs.THEME_LIGHT -> "#0F5C6E"
            else -> "#7DD3FC"
        }

        holder.tvDate.text = formatDate(item.dateMillis)
        holder.tvDate.setTextColor(
            Color.parseColor(
                when {
                    hasUnread -> accentHex
                    isLight -> "#6C7D84"
                    else -> "#8A95A8"
                }
            )
        )

        val cardBg = when {
            selected && isLight -> Color.parseColor("#D4ECF1")
            selected && themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#D9162033")
            selected -> Color.parseColor("#CC1B2438")
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#9E0A0A0F")
            themeMode == AppPrefs.THEME_AURORA -> Color.parseColor("#9E061614")
            themeMode == AppPrefs.THEME_CRIMSON -> Color.parseColor("#9E1A070F")
            themeMode == AppPrefs.THEME_OCEAN -> Color.parseColor("#9E051526")
            themeMode == AppPrefs.THEME_GOLD -> Color.parseColor("#9E120E05")
            themeMode == AppPrefs.THEME_NEBULA -> Color.parseColor("#A80F1430")
            else -> Color.parseColor("#14191D")
        }
        val strokeColor = when {
            selected -> Color.parseColor(if (isLight) "#0F5C6E" else accentHex)
            isLight -> Color.parseColor("#DDE6E9")
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#33FFFFFF")
            themeMode == AppPrefs.THEME_AURORA -> Color.parseColor("#4034D399")
            themeMode == AppPrefs.THEME_CRIMSON -> Color.parseColor("#40FB7185")
            themeMode == AppPrefs.THEME_OCEAN -> Color.parseColor("#4022D3EE")
            themeMode == AppPrefs.THEME_GOLD -> Color.parseColor("#40FBBF24")
            themeMode == AppPrefs.THEME_NEBULA -> Color.parseColor("#407DD3FC")
            else -> Color.parseColor("#2A333A")
        }

        if (selected) {
            holder.tvAvatar.text = ""
            holder.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(accentHex))
            }
            holder.ivCheck.visibility = View.VISIBLE
            holder.rowLayout.background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(cardBg)
                setStroke((1.6f * density).toInt().coerceAtLeast(1), strokeColor)
            }
        } else {
            val idx = abs(row.senderKey.hashCode()) % avatarPalette.size
            val (bgHex, fgHex) = avatarPalette[idx]
            val initial = baseTitle.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
            holder.tvAvatar.text = initial
            holder.tvAvatar.setTextColor(Color.parseColor(fgHex))
            holder.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(bgHex))
            }
            holder.ivCheck.visibility = View.GONE
            holder.rowLayout.background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(cardBg)
                setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
            }
        }

        // Badge priority: Unread count -> OTP Copy shortcut -> Group count -> Category pill
        val otp = if (item.category == SmsClassifier.CAT_OTP) SmsClassifier.extractOtp(item.body) else null
        when {
            hasUnread -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "${row.unreadCount} new"
                holder.tvCategory.setTextColor(Color.parseColor(if (isLight) "#FFFFFF" else "#050A12"))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(Color.parseColor(accentHex))
                }
                holder.tvCategory.setOnClickListener(null)
            }
            otp != null -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "Copy $otp"
                holder.tvCategory.setTextColor(Color.parseColor(if (isLight) "#7C4300" else "#FDE047"))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(Color.parseColor(if (isLight) "#FEF3C7" else "#40FDE047"))
                }
                holder.tvCategory.setOnClickListener { onQuickCopyOtp(otp) }
            }
            row.isGrouped && row.count > 1 -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "${row.count} msgs"
                holder.tvCategory.setTextColor(Color.parseColor(if (isLight) "#07303A" else "#E2E8F0"))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(Color.parseColor(if (isLight) "#E0F0F4" else "#26FFFFFF"))
                }
                holder.tvCategory.setOnClickListener(null)
            }
            item.category == SmsClassifier.CAT_OTHER -> {
                holder.tvCategory.visibility = View.GONE
                holder.tvCategory.setOnClickListener(null)
            }
            else -> {
                val (fgRes, bgRes) = categoryColors(item.category)
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = item.category
                holder.tvCategory.setTextColor(ContextCompat.getColor(ctx, fgRes))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(ContextCompat.getColor(ctx, bgRes))
                }
                holder.tvCategory.setOnClickListener(null)
            }
        }

        if (!isCosmic) {
            holder.rowLayout.translationX = 0f
            holder.rowLayout.translationY = 0f
            holder.rowLayout.rotation = 0f
        }

        holder.avatarContainer.setOnClickListener { onToggleRow(row) }
        holder.rowLayout.setOnClickListener { onOpenThread(row) }
        holder.rowLayout.setOnLongClickListener {
            onToggleRow(row)
            true
        }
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
        val rowLayout: LinearLayout = view.findViewById(R.id.row_sms)
        val avatarContainer: View = view.findViewById(R.id.avatar_container)
        val tvAvatar: TextView = view.findViewById(R.id.tv_avatar)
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
