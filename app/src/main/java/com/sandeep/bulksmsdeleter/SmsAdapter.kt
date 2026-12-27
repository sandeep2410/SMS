package com.sandeep.bulksmsdeleter

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SmsAdapter(
    private val isSelectedProvider: (String) -> Boolean,
    private val onToggleSelection: (SmsItem) -> Unit,
    private val onOpenDetail: (SmsItem) -> Unit
) : ListAdapter<SmsItem, SmsAdapter.ViewHolder>(DiffCallback) {

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayMonthFmt = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val fullDateFmt = SimpleDateFormat("dd MMM yy", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_sms, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val ctx = holder.itemView.context
        val selected = isSelectedProvider(item.id)

        // Detach listener before setting checked state to avoid recycled-view flicker
        holder.cbSelect.setOnCheckedChangeListener(null)
        holder.cbSelect.isChecked = selected

        val (fgRes, bgRes) = categoryColors(item.category)
        val fgColor = ContextCompat.getColor(ctx, fgRes)
        val bgColor = ContextCompat.getColor(ctx, bgRes)

        holder.tvSender.text = item.address
        holder.tvBody.text = item.body.replace("\n", " ").trim().ifEmpty { "(Empty message)" }
        holder.tvDate.text = formatDate(item.dateMillis)

        // Sender initial avatar
        val initial = item.address.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        holder.tvAvatar.text = initial
        holder.tvAvatar.setTextColor(fgColor)
        holder.tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }

        // Category pill
        holder.tvCategory.text = item.category
        holder.tvCategory.setTextColor(fgColor)
        holder.tvCategory.background = GradientDrawable().apply {
            cornerRadius = 10f * ctx.resources.displayMetrics.density
            setColor(bgColor)
        }

        // Card highlight when selected
        holder.card.setCardBackgroundColor(
            ContextCompat.getColor(ctx, if (selected) R.color.surface_selected else R.color.surface_card)
        )
        holder.card.strokeColor = ContextCompat.getColor(
            ctx,
            if (selected) R.color.outline_selected else R.color.outline_subtle
        )
        holder.card.strokeWidth = (if (selected) 2 else 1) * ctx.resources.displayMetrics.density.toInt().coerceAtLeast(1)

        holder.cbSelect.setOnClickListener {
            onToggleSelection(item)
        }
        holder.card.setOnClickListener {
            onToggleSelection(item)
        }
        holder.card.setOnLongClickListener {
            onOpenDetail(item)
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
        return when {
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) -> timeFmt.format(Date(millis))
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) -> dayMonthFmt.format(Date(millis))
            else -> fullDateFmt.format(Date(millis))
        }
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.card_sms)
        val cbSelect: MaterialCheckBox = view.findViewById(R.id.cb_select)
        val tvAvatar: TextView = view.findViewById(R.id.tv_avatar)
        val tvSender: TextView = view.findViewById(R.id.tv_sender)
        val tvDate: TextView = view.findViewById(R.id.tv_date)
        val tvBody: TextView = view.findViewById(R.id.tv_body)
        val tvCategory: TextView = view.findViewById(R.id.tv_category)
    }

    private object DiffCallback : DiffUtil.ItemCallback<SmsItem>() {
        override fun areItemsTheSame(oldItem: SmsItem, newItem: SmsItem): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: SmsItem, newItem: SmsItem): Boolean = oldItem == newItem
    }
}
