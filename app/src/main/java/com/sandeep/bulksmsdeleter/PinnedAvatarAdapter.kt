package com.sandeep.bulksmsdeleter

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Refined horizontal strip of pinned contact avatars above the inbox list.
 * Supports real contact photos with muted monochrome initial fallbacks.
 */
class PinnedAvatarAdapter(
    private val onClick: (SmsRow) -> Unit,
    private val onLongClick: (SmsRow) -> Unit
) : RecyclerView.Adapter<PinnedAvatarAdapter.VH>() {

    var themeMode: String = AppPrefs.THEME_OBSIDIAN
    private var items: List<SmsRow> = emptyList()

    private val darkPalette = listOf("#1E2530" to "#C6D3E5", "#25222C" to "#CFC5DC", "#1C2624" to "#B7CFC9", "#28231D" to "#D4C6AE")
    private val lightPalette = listOf("#E5E9F0" to "#1F2C3D", "#EAE6E1" to "#3D342A", "#E2EAE8" to "#203632", "#E8E5EE" to "#322A40")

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
            layoutParams = RecyclerView.LayoutParams((64 * d).toInt(), RecyclerView.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (6 * d).toInt()
            }
            setPadding((2 * d).toInt(), (4 * d).toInt(), (2 * d).toInt(), (4 * d).toInt())
        }
        val frame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams((46 * d).toInt(), (46 * d).toInt())
        }
        val avatar = TextView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            gravity = Gravity.CENTER
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        }
        val photo = ImageView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            visibility = android.view.View.GONE
        }
        val badge = TextView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt(), Gravity.BOTTOM or Gravity.END)
            gravity = Gravity.CENTER
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
        }
        frame.addView(avatar)
        frame.addView(photo)
        frame.addView(badge)

        val label = TextView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (5 * d).toInt()
            }
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 10.5f
        }
        root.addView(frame)
        root.addView(label)
        return VH(root, avatar, photo, badge, label)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        val ctx = holder.itemView.context
        val d = ctx.resources.displayMetrics.density
        val name = row.representative.displayName.ifBlank { row.representative.address }
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val accent = Color.parseColor(info.accentHex)

        val photoUri = if (AppPrefs.isShowContactsEnabled(ctx)) SmsRepository.resolveContactPhotoUri(ctx, row.representative.address) else null
        if (photoUri != null) {
            holder.avatar.text = ""
            holder.photo.setImageURI(photoUri)
            holder.photo.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke((1.2f * d).toInt().coerceAtLeast(1), accent)
            }
            holder.photo.visibility = android.view.View.VISIBLE
        } else {
            holder.photo.visibility = android.view.View.GONE
            val pal = if (isLight) lightPalette else darkPalette
            val (bgHex, fgHex) = pal[abs(row.senderKey.hashCode()) % pal.size]
            holder.avatar.text = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
            holder.avatar.setTextColor(Color.parseColor(fgHex))
            holder.avatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(bgHex))
                setStroke((1.1f * d).toInt().coerceAtLeast(1), accent)
            }
        }

        if (row.unreadCount > 0) {
            holder.badge.visibility = android.view.View.VISIBLE
            holder.badge.text = row.unreadCount.coerceAtMost(9).toString()
            holder.badge.setTextColor(Color.parseColor(if (isLight) "#FFFFFF" else "#0A0E14"))
            holder.badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
            }
        } else {
            holder.badge.visibility = android.view.View.GONE
        }

        holder.label.text = name.substringBefore(" ")
        holder.label.setTextColor(Color.parseColor(if (isLight) "#334155" else "#B8C0CE"))
        holder.label.typeface = AppPrefs.resolveTypeface(ctx)

        holder.itemView.setOnClickListener { onClick(row) }
        holder.itemView.setOnLongClickListener { onLongClick(row); true }
    }

    class VH(root: LinearLayout, val avatar: TextView, val photo: ImageView, val badge: TextView, val label: TextView) : RecyclerView.ViewHolder(root)
}
