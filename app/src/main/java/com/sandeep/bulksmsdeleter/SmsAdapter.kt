package com.sandeep.bulksmsdeleter

import android.graphics.Color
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
    private val onOpenDetail: (SmsRow) -> Unit
) : ListAdapter<SmsRow, SmsAdapter.ViewHolder>(DiffCallback) {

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

        holder.tvSender.text = if (row.isGrouped && row.count > 1) {
            "${item.address} (${row.count})"
        } else {
            item.address
        }
        holder.tvBody.text = item.body.replace("\n", " ").trim().ifEmpty { "(Empty message)" }
        holder.tvDate.text = formatDate(item.dateMillis)

        // Frosted floating space glass card (golden halo border when selected)
        if (selected) {
            holder.tvAvatar.text = ""
            holder.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(ctx, R.color.gm_primary))
            }
            holder.ivCheck.visibility = View.VISIBLE
            holder.rowLayout.background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(ContextCompat.getColor(ctx, R.color.gm_row_selected))
                setStroke((1.6f * density).toInt().coerceAtLeast(1), ContextCompat.getColor(ctx, R.color.gm_halo_gold))
            }
        } else {
            val idx = abs(item.address.lowercase(Locale.ROOT).hashCode()) % avatarPalette.size
            val (bgHex, fgHex) = avatarPalette[idx]
            val initial = item.address.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
            holder.tvAvatar.text = initial
            holder.tvAvatar.setTextColor(Color.parseColor(fgHex))
            holder.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(bgHex))
            }
            holder.ivCheck.visibility = View.GONE
            holder.rowLayout.background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(ContextCompat.getColor(ctx, R.color.gm_surface_card))
                setStroke((1f * density).toInt().coerceAtLeast(1), ContextCompat.getColor(ctx, R.color.gm_outline))
            }
        }

        // Subtle organic zero-gravity tilt so cards feel suspended in space
        val seed = abs(row.key.hashCode())
        val baseTilt = ((seed % 5) - 2) * 0.45f
        holder.rowLayout.rotation = baseTilt
        holder.rowLayout.translationX = 0f
        holder.rowLayout.translationY = 0f

        // Badge: show message count pill when grouped, else subtle category badge
        when {
            row.isGrouped && row.count > 1 -> {
                holder.tvCategory.visibility = View.VISIBLE
                holder.tvCategory.text = "${row.count} msgs"
                holder.tvCategory.setTextColor(ContextCompat.getColor(ctx, R.color.gm_on_primary_container))
                holder.tvCategory.background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(ContextCompat.getColor(ctx, R.color.gm_primary_container))
                }
            }
            item.category == SmsClassifier.CAT_OTHER -> {
                holder.tvCategory.visibility = View.GONE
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
            }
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
