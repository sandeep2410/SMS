package com.sandeep.bulksmsdeleter

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Horizontal row of circular pinned contact avatars displayed above the chat list.
 * Tap to open conversation; long-press to unpin.
 */
class PinnedAvatarAdapter(
    private val onClick: (SmsRow) -> Unit,
    private val onLongClick: (SmsRow) -> Unit
) : RecyclerView.Adapter<PinnedAvatarAdapter.VH>() {

    var themeMode: String = AppPrefs.THEME_GALAXY
    private var items: List<SmsRow> = emptyList()

    private val palette = listOf(
        "#D3E3FD" to "#0B57D0",
        "#C4EED0" to "#146C2E",
        "#E9D5FF" to "#6B21A8",
        "#FFE0B2" to "#B45309",
        "#CCFBF1" to "#0F766E",
        "#FCE7F3" to "#BE185D",
        "#E0E7FF" to "#3730A3"
    )

    fun submit(list: List<SmsRow>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val d = ctx.resources.displayMetrics.density
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = RecyclerView.LayoutParams(
                (68 * d).toInt(),
                RecyclerView.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (6 * d).toInt()
            }
            setPadding((2 * d).toInt(), (4 * d).toInt(), (2 * d).toInt(), (4 * d).toInt())
        }
        val frame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams((50 * d).toInt(), (50 * d).toInt())
        }
        val avatar = TextView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            gravity = Gravity.CENTER
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        }
        val badge = TextView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                (18 * d).toInt(),
                (18 * d).toInt(),
                Gravity.BOTTOM or Gravity.END
            )
            gravity = Gravity.CENTER
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
        }
        frame.addView(avatar)
        frame.addView(badge)

        val label = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 11f
        }
        root.addView(frame)
        root.addView(label)
        return VH(root, avatar, badge, label)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        val d = holder.itemView.resources.displayMetrics.density
        val name = row.representative.displayName.ifBlank { row.representative.address }
        val (bgHex, fgHex) = palette[abs(row.senderKey.hashCode()) % palette.size]
        val isLight = AppPrefs.isLightTheme(themeMode)
        val accent = Color.parseColor(
            when (themeMode) {
                AppPrefs.THEME_AURORA -> "#34D399"
                AppPrefs.THEME_CRIMSON -> "#FB7185"
                AppPrefs.THEME_OCEAN -> "#22D3EE"
                AppPrefs.THEME_GOLD -> "#FBBF24"
                AppPrefs.THEME_NEBULA -> "#A78BFA"
                AppPrefs.THEME_LIGHT -> "#0F5C6E"
                else -> "#7DD3FC"
            }
        )

        holder.avatar.text = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        holder.avatar.setTextColor(Color.parseColor(fgHex))
        holder.avatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(bgHex))
            setStroke((1.8f * d).toInt().coerceAtLeast(1), accent)
        }

        if (row.unreadCount > 0) {
            holder.badge.visibility = android.view.View.VISIBLE
            holder.badge.text = row.unreadCount.coerceAtMost(9).toString()
            holder.badge.setTextColor(Color.parseColor(if (isLight) "#FFFFFF" else "#050A12"))
            holder.badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
        } else {
            holder.badge.visibility = android.view.View.GONE
        }

        holder.label.text = name.substringBefore(" ")
        holder.label.setTextColor(Color.parseColor(if (isLight) "#1E293B" else "#E2E8F0"))

        holder.itemView.setOnClickListener { onClick(row) }
        holder.itemView.setOnLongClickListener {
            onLongClick(row)
            true
        }
    }

    class VH(
        root: LinearLayout,
        val avatar: TextView,
        val badge: TextView,
        val label: TextView
    ) : RecyclerView.ViewHolder(root)
}
