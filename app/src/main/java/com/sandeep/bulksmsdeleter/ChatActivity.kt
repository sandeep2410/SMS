package com.sandeep.bulksmsdeleter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Telephony
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class ChatActivity : AppCompatActivity() {

    private lateinit var outerFrame: FrameLayout
    private lateinit var galaxyView: SpaceGalaxyView
    private lateinit var topBar: LinearLayout
    private lateinit var tvAvatar: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var btnPin: MaterialButton
    private lateinit var btnBlock: MaterialButton
    private lateinit var recipientRow: LinearLayout
    private lateinit var etRecipient: EditText
    private lateinit var btnPickContact: MaterialButton
    private lateinit var recycler: RecyclerView
    private lateinit var simGroup: ChipGroup
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnDeleteThread: ImageButton
    private lateinit var composer: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private var threadAddress: String = ""
    private var selectedSubId: Int? = null
    private var messages: List<SmsItem> = emptyList()
    private var themeMode: String = AppPrefs.THEME_GALAXY
    private lateinit var bubbleAdapter: BubbleAdapter

    private val contactPicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode != RESULT_OK) return@registerForActivityResult
            val uri = res.data?.data ?: return@registerForActivityResult
            try {
                contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        etRecipient.setText(c.getString(0).orEmpty())
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Could not read selected contact", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_chat)

        threadAddress = intent.getStringExtra(EXTRA_ADDRESS).orEmpty().trim()
        val prefillBody = intent.getStringExtra(EXTRA_BODY).orEmpty()
        themeMode = AppPrefs.getThemeMode(this)

        outerFrame = findViewById(R.id.chat_outer)
        galaxyView = findViewById(R.id.chat_galaxy)
        topBar = findViewById(R.id.chat_topbar)
        tvAvatar = findViewById(R.id.chat_tv_avatar)
        tvTitle = findViewById(R.id.chat_tv_title)
        tvSub = findViewById(R.id.chat_tv_sub)
        btnPin = findViewById(R.id.chat_btn_pin)
        btnBlock = findViewById(R.id.chat_btn_block)
        recipientRow = findViewById(R.id.chat_recipient_row)
        etRecipient = findViewById(R.id.chat_et_recipient)
        btnPickContact = findViewById(R.id.chat_btn_pick_contact)
        recycler = findViewById(R.id.chat_recycler)
        simGroup = findViewById(R.id.chat_sim_group)
        etMessage = findViewById(R.id.chat_et_message)
        btnSend = findViewById(R.id.chat_btn_send)
        btnDeleteThread = findViewById(R.id.chat_btn_delete_thread)
        composer = findViewById(R.id.chat_composer)

        applyThemeMode()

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
        btnPickContact.setOnClickListener {
            val pick = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            try { contactPicker.launch(pick) } catch (_: Exception) {}
        }
        btnPin.setOnClickListener {
            if (threadAddress.isEmpty()) return@setOnClickListener
            val key = SmsClassifier.normalizeSenderKey(threadAddress)
            val pinned = AppPrefs.togglePinned(this, key)
            updatePinBlockLabels()
            Toast.makeText(this, if (pinned) "Thread pinned & protected" else "Unpinned", Toast.LENGTH_SHORT).show()
        }
        btnBlock.setOnClickListener {
            if (threadAddress.isEmpty()) return@setOnClickListener
            val blocked = AppPrefs.toggleBlocked(this, threadAddress)
            updatePinBlockLabels()
            Toast.makeText(this, if (blocked) "Notifications muted for sender" else "Unblocked", Toast.LENGTH_SHORT).show()
        }

        setupDualSimSelector()

        bubbleAdapter = BubbleAdapter { item -> showBubbleMenu(item) }
        recycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        recycler.adapter = bubbleAdapter

        if (prefillBody.isNotEmpty()) etMessage.setText(prefillBody)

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
            btnPin.visibility = View.GONE
            btnBlock.visibility = View.GONE
        } else {
            styleHeaderForAddress(threadAddress)
            loadThread()
        }
    }

    private fun applyThemeMode() {
        when (themeMode) {
            AppPrefs.THEME_LIGHT -> {
                galaxyView.visibility = View.GONE
                outerFrame.setBackgroundColor(Color.parseColor("#F4F7F8"))
                topBar.setBackgroundColor(Color.WHITE)
                tvTitle.setTextColor(Color.parseColor("#142026"))
                tvSub.setTextColor(Color.parseColor("#5C6F76"))
            }
            AppPrefs.THEME_DARK -> {
                galaxyView.visibility = View.GONE
                outerFrame.setBackgroundColor(Color.parseColor("#101417"))
            }
            else -> {
                galaxyView.visibility = View.VISIBLE
            }
        }
    }

    private fun setupDualSimSelector() {
        val sims = SmsRepository.getActiveSims(this)
        if (sims.size < 2) {
            simGroup.visibility = View.GONE
            selectedSubId = sims.firstOrNull()?.subscriptionId
            return
        }
        simGroup.visibility = View.VISIBLE
        simGroup.removeAllViews()
        selectedSubId = sims.first().subscriptionId
        sims.forEachIndexed { idx, sim ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = sim.label
                isCheckable = true
                isChecked = idx == 0
                chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.chip_bg_selector)
                setTextColor(ContextCompat.getColorStateList(context, R.color.chip_text_selector))
                chipStrokeWidth = 0f
                setEnsureMinTouchTargetSize(false)
                textSize = 11.5f
                setOnClickListener { selectedSubId = sim.subscriptionId }
            }
            simGroup.addView(chip)
        }
    }

    private fun updatePinBlockLabels() {
        val key = SmsClassifier.normalizeSenderKey(threadAddress)
        btnPin.text = if (AppPrefs.getPinnedKeys(this).contains(key)) "Unpin" else "Pin"
        btnBlock.text = if (AppPrefs.isBlocked(this, threadAddress)) "Unblock" else "Block"
    }

    override fun onResume() {
        super.onResume()
        if (themeMode == AppPrefs.THEME_GALAXY) galaxyView.resumeAnimation()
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
        val display = SmsRepository.resolveContactName(this, addr)
        tvTitle.text = display
        val palette = listOf(
            "#D3E3FD" to "#0B57D0",
            "#C4EED0" to "#146C2E",
            "#E9D5FF" to "#6B21A8",
            "#FFE0B2" to "#B45309",
            "#CCFBF1" to "#0F766E"
        )
        val (bg, fg) = palette[abs(display.lowercase(Locale.ROOT).hashCode()) % palette.size]
        tvAvatar.text = display.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        tvAvatar.setTextColor(Color.parseColor(fg))
        tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(bg))
        }
        recipientRow.visibility = View.GONE
        btnDeleteThread.visibility = View.VISIBLE
        btnPin.visibility = View.VISIBLE
        btnBlock.visibility = View.VISIBLE
        updatePinBlockLabels()
    }

    private fun loadThread() {
        val target = threadAddress
        if (target.isEmpty()) return
        executor.execute {
            val loaded = try {
                SmsRepository.loadThreadMessages(contentResolver, target, this)
            } catch (_: Exception) {
                emptyList()
            }
            val unreadIds = loaded.filter { !it.isRead && it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }.map { it.id }
            if (unreadIds.isNotEmpty()) {
                SmsRepository.markMessagesRead(contentResolver, unreadIds)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                messages = loaded
                tvSub.text = "${loaded.size} message${if (loaded.size == 1) "" else "s"}"
                bubbleAdapter.submit(loaded)
                if (loaded.isNotEmpty()) recycler.scrollToPosition(loaded.lastIndex)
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
            val res = SmsRepository.sendSms(this, to, body, selectedSubId)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnSend.isEnabled = true
                if (res.success) {
                    etMessage.text?.clear()
                    if (threadAddress.isEmpty()) {
                        threadAddress = to
                        styleHeaderForAddress(to)
                    }
                    if (themeMode == AppPrefs.THEME_GALAXY) galaxyView.triggerBurst()
                    Toast.makeText(this, "Message sent", Toast.LENGTH_SHORT).show()
                    loadThread()
                } else {
                    Toast.makeText(this, "Send failed: ${res.error ?: "unknown"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showBubbleMenu(item: SmsItem) {
        val otp = SmsClassifier.extractOtp(item.body)
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(if (item.type == Telephony.Sms.MESSAGE_TYPE_SENT) "Sent message" else item.displayName)
            .setMessage("${timeFmt.format(Date(item.dateMillis))}\n\n${item.body}")
            .setPositiveButton(if (otp != null) "Copy OTP ($otp)" else "Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = otp ?: item.body
                cm?.setPrimaryClip(ClipData.newPlainText("SMS", text))
                Toast.makeText(this, if (otp != null) "Copied OTP: $otp" else "Copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Delete") { _, _ ->
                executor.execute {
                    val res = SmsRepository.deleteMessages(contentResolver, listOf(item.id))
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, if (res.deletedCount > 0) "Deleted" else "Set SMS as default to delete", Toast.LENGTH_SHORT).show()
                        loadThread()
                    }
                }
            }
            .setNeutralButton("Close", null)
        builder.show()
    }

    private fun confirmDeleteThread() {
        val ids = messages.map { it.id }
        if (ids.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete ${ids.size} messages from ${tvTitle.text}?")
            .setMessage("This permanently removes the entire conversation.")
            .setPositiveButton("Delete all") { _, _ ->
                executor.execute {
                    val res = SmsRepository.deleteMessages(contentResolver, ids)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, "Deleted ${res.deletedCount}", Toast.LENGTH_SHORT).show()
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
            val isLight = themeMode == AppPrefs.THEME_LIGHT

            holder.container.gravity = if (isSent) Gravity.END else Gravity.START
            val lp = holder.box.layoutParams as LinearLayout.LayoutParams
            lp.marginStart = if (isSent) (56 * density).toInt() else 0
            lp.marginEnd = if (isSent) 0 else (56 * density).toInt()
            holder.box.layoutParams = lp

            holder.box.background = GradientDrawable().apply {
                cornerRadius = 18f * density
                if (isSent) {
                    setColor(Color.parseColor(if (isLight) "#0F5C6E" else "#67C8FF"))
                } else {
                    setColor(Color.parseColor(if (isLight) "#FFFFFF" else "#BF141D3C"))
                    setStroke(
                        (1f * density).toInt().coerceAtLeast(1),
                        Color.parseColor(if (isLight) "#D5E1E5" else "#4D7DD3FC")
                    )
                }
            }
            val txtColor = when {
                isSent && isLight -> Color.WHITE
                isSent -> Color.parseColor("#071836")
                isLight -> Color.parseColor("#142026")
                else -> Color.parseColor("#F1F6FF")
            }
            holder.text.text = item.body
            holder.text.setTextColor(txtColor)
            holder.time.text = timeFmt.format(Date(item.dateMillis))
            holder.time.setTextColor(txtColor)
            holder.time.alpha = 0.72f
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
