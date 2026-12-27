package com.sandeep.bulksmsdeleter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Telephony
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class ChatActivity : AppCompatActivity() {

    private lateinit var galaxyView: SpaceGalaxyView
    private lateinit var topBar: LinearLayout
    private lateinit var tvAvatar: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var recipientRow: LinearLayout
    private lateinit var etRecipient: EditText
    private lateinit var recycler: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnDeleteThread: ImageButton
    private lateinit var composer: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private var threadAddress: String = ""
    private var messages: List<SmsItem> = emptyList()
    private lateinit var bubbleAdapter: BubbleAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_chat)

        threadAddress = intent.getStringExtra(EXTRA_ADDRESS).orEmpty().trim()
        val prefillBody = intent.getStringExtra(EXTRA_BODY).orEmpty()

        galaxyView = findViewById(R.id.chat_galaxy)
        topBar = findViewById(R.id.chat_topbar)
        tvAvatar = findViewById(R.id.chat_tv_avatar)
        tvTitle = findViewById(R.id.chat_tv_title)
        tvSub = findViewById(R.id.chat_tv_sub)
        recipientRow = findViewById(R.id.chat_recipient_row)
        etRecipient = findViewById(R.id.chat_et_recipient)
        recycler = findViewById(R.id.chat_recycler)
        etMessage = findViewById(R.id.chat_et_message)
        btnSend = findViewById(R.id.chat_btn_send)
        btnDeleteThread = findViewById(R.id.chat_btn_delete_thread)
        composer = findViewById(R.id.chat_composer)

        btnSend.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@ChatActivity, R.color.gm_primary))
        }

        val root = findViewById<LinearLayout>(R.id.chat_root)
        val topBase = (8 * resources.displayMetrics.density).toInt()
        val botBase = (10 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            topBar.updatePadding(top = topBase + bars.top)
            composer.updatePadding(bottom = botBase + bars.bottom)
            insets
        }

        findViewById<ImageButton>(R.id.chat_btn_back).setOnClickListener { finish() }
        btnDeleteThread.setOnClickListener { confirmDeleteThread() }
        btnSend.setOnClickListener { sendCurrentMessage() }

        bubbleAdapter = BubbleAdapter { item -> showBubbleMenu(item) }
        recycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        recycler.adapter = bubbleAdapter

        if (prefillBody.isNotEmpty()) {
            etMessage.setText(prefillBody)
        }

        if (threadAddress.isEmpty()) {
            tvTitle.text = "New message"
            tvSub.text = "Send SMS"
            tvAvatar.text = "+"
            tvAvatar.setTextColor(ContextCompat.getColor(this, R.color.gm_on_primary))
            tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(this@ChatActivity, R.color.gm_primary))
            }
            recipientRow.visibility = View.VISIBLE
            btnDeleteThread.visibility = View.GONE
        } else {
            styleHeaderForAddress(threadAddress)
            loadThread()
        }
    }

    override fun onResume() {
        super.onResume()
        galaxyView.resumeAnimation()
    }

    override fun onPause() {
        super.onPause()
        galaxyView.pauseAnimation()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    private fun styleHeaderForAddress(addr: String) {
        tvTitle.text = addr
        val palette = listOf(
            "#D3E3FD" to "#0B57D0",
            "#C4EED0" to "#146C2E",
            "#E9D5FF" to "#6B21A8",
            "#FFE0B2" to "#B45309",
            "#CCFBF1" to "#0F766E"
        )
        val (bg, fg) = palette[abs(addr.lowercase(Locale.ROOT).hashCode()) % palette.size]
        tvAvatar.text = addr.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        tvAvatar.setTextColor(Color.parseColor(fg))
        tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(bg))
        }
        recipientRow.visibility = View.GONE
        btnDeleteThread.visibility = View.VISIBLE
    }

    private fun loadThread() {
        val target = threadAddress
        if (target.isEmpty()) return
        executor.execute {
            val loaded = try {
                SmsRepository.loadThreadMessages(contentResolver, target)
            } catch (_: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                messages = loaded
                tvSub.text = "${loaded.size} message${if (loaded.size == 1) "" else "s"}"
                bubbleAdapter.submit(loaded)
                if (loaded.isNotEmpty()) {
                    recycler.scrollToPosition(loaded.lastIndex)
                }
            }
        }
    }

    private fun sendCurrentMessage() {
        val to = if (threadAddress.isEmpty()) etRecipient.text.toString().trim() else threadAddress
        val body = etMessage.text.toString().trim()
        if (to.isEmpty()) {
            Toast.makeText(this, "Enter phone number", Toast.LENGTH_SHORT).show()
            return
        }
        if (body.isEmpty()) return

        btnSend.isEnabled = false
        executor.execute {
            val res = SmsRepository.sendSms(this, to, body)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnSend.isEnabled = true
                if (res.success) {
                    etMessage.text?.clear()
                    if (threadAddress.isEmpty()) {
                        threadAddress = to
                        styleHeaderForAddress(to)
                    }
                    galaxyView.triggerBurst()
                    Toast.makeText(this, "Message sent", Toast.LENGTH_SHORT).show()
                    loadThread()
                } else {
                    Toast.makeText(this, "Send failed: ${res.error ?: "unknown"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showBubbleMenu(item: SmsItem) {
        MaterialAlertDialogBuilder(this)
            .setTitle(if (item.type == Telephony.Sms.MESSAGE_TYPE_SENT) "Sent message" else item.address)
            .setMessage("${timeFmt.format(Date(item.dateMillis))}\n\n${item.body}")
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("SMS", item.body))
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Delete") { _, _ ->
                executor.execute {
                    val res = SmsRepository.deleteMessages(contentResolver, listOf(item.id))
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, if (res.deletedCount > 0) "Message deleted" else "Set SMS as default to delete", Toast.LENGTH_SHORT).show()
                        loadThread()
                    }
                }
            }
            .setNeutralButton("Close", null)
            .show()
    }

    private fun confirmDeleteThread() {
        val ids = messages.map { it.id }
        if (ids.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete ${ids.size} messages from $threadAddress?")
            .setMessage("This permanently removes the entire conversation.")
            .setPositiveButton("Delete all") { _, _ ->
                executor.execute {
                    val res = SmsRepository.deleteMessages(contentResolver, ids)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, "Deleted ${res.deletedCount} messages", Toast.LENGTH_SHORT).show()
                        if (res.deletedCount > 0) finish()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private inner class BubbleAdapter(
        private val onLongClick: (SmsItem) -> Unit
    ) : RecyclerView.Adapter<BubbleAdapter.VH>() {

        private var data: List<SmsItem> = emptyList()

        fun submit(list: List<SmsItem>) {
            data = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_bubble, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = data[position]
            val density = holder.itemView.resources.displayMetrics.density
            val isSent = item.type == Telephony.Sms.MESSAGE_TYPE_SENT

            holder.container.gravity = if (isSent) Gravity.END else Gravity.START
            val lp = holder.box.layoutParams as LinearLayout.LayoutParams
            lp.marginStart = if (isSent) (56 * density).toInt() else 0
            lp.marginEnd = if (isSent) 0 else (56 * density).toInt()
            holder.box.layoutParams = lp

            holder.box.background = GradientDrawable().apply {
                cornerRadius = 18f * density
                if (isSent) {
                    setColor(ContextCompat.getColor(this@ChatActivity, R.color.gm_primary))
                } else {
                    setColor(ContextCompat.getColor(this@ChatActivity, R.color.gm_surface_card))
                    setStroke((1f * density).toInt().coerceAtLeast(1), ContextCompat.getColor(this@ChatActivity, R.color.gm_outline))
                }
            }
            holder.text.text = item.body
            holder.text.setTextColor(
                ContextCompat.getColor(this@ChatActivity, if (isSent) R.color.gm_on_primary else R.color.gm_text_primary)
            )
            holder.time.text = timeFmt.format(Date(item.dateMillis))
            holder.time.setTextColor(
                ContextCompat.getColor(this@ChatActivity, if (isSent) R.color.gm_on_primary else R.color.gm_text_muted)
            )
            holder.time.alpha = if (isSent) 0.78f else 1f
            holder.box.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val container: LinearLayout = v.findViewById(R.id.bubble_container)
            val box: LinearLayout = v.findViewById(R.id.bubble_box)
            val text: TextView = v.findViewById(R.id.bubble_text)
            val time: TextView = v.findViewById(R.id.bubble_time)
        }
    }

    companion object {
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_BODY = "extra_body"
    }
}
