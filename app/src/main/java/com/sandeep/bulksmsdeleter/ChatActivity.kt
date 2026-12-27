package com.sandeep.bulksmsdeleter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.Telephony
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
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
import kotlin.math.sin

class ChatActivity : AppCompatActivity() {

    private lateinit var outerFrame: FrameLayout
    private lateinit var galaxyView: SpaceGalaxyView
    private lateinit var topBar: LinearLayout
    private lateinit var btnBack: ImageButton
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
    private lateinit var themeToast: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private var threadAddress: String = ""
    private var selectedSubId: Int? = null
    private var messages: List<SmsItem> = emptyList()
    private var themeMode: String = AppPrefs.THEME_GALAXY
    private lateinit var bubbleAdapter: BubbleAdapter
    private var shouldAnimateBatch = true
    private var latestMessageId: String? = null

    private val floatHandler = Handler(Looper.getMainLooper())
    private val toastHideRunnable = Runnable {
        themeToast.animate().alpha(0f).translationY(-10f).setDuration(260L).withEndAction {
            themeToast.visibility = View.GONE
        }.start()
    }
    private val bubbleFloatRunnable = object : Runnable {
        override fun run() {
            if (AppPrefs.isCosmicTheme(themeMode)) {
                val t = SystemClock.uptimeMillis() / 1000f
                val density = resources.displayMetrics.density
                for (i in 0 until recycler.childCount) {
                    val v = recycler.getChildAt(i) ?: continue
                    val phase = i * 0.9f
                    v.translationY = sin(t * 1.45f + phase) * 2.2f * density
                }
            }
            floatHandler.postDelayed(this, 40L)
        }
    }

    private lateinit var bgSwipeDetector: GestureDetector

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
        btnBack = findViewById(R.id.chat_btn_back)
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
        themeToast = findViewById(R.id.chat_theme_toast)

        setupSwipeThemeGesture()

        val root = findViewById<LinearLayout>(R.id.chat_root)
        val topBase = (8 * resources.displayMetrics.density).toInt()
        val botBase = (10 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            topBar.updatePadding(top = topBase + bars.top)
            composer.updatePadding(bottom = botBase + bars.bottom)
            insets
        }

        btnBack.setOnClickListener { finish() }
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

        bubbleAdapter = BubbleAdapter(
            onTap = { item, view -> popAndShowReactions(item, view) },
            onLongClick = { item -> showBubbleMenu(item) }
        )
        recycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        recycler.adapter = bubbleAdapter

        applyThemeMode(animate = false)

        if (prefillBody.isNotEmpty()) etMessage.setText(prefillBody)

        if (threadAddress.isEmpty()) {
            tvTitle.text = "New message"
            tvSub.text = "Swipe sky to change theme"
            tvAvatar.text = "+"
            tvAvatar.setTextColor(Color.parseColor("#050A12"))
            tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor())
            }
            recipientRow.visibility = View.VISIBLE
            btnDeleteThread.visibility = View.GONE
            btnPin.visibility = View.GONE
            btnBlock.visibility = View.GONE
        } else {
            styleHeaderForAddress(threadAddress)
            loadThread(animateIn = true)
        }
    }

    private fun setupSwipeThemeGesture() {
        bgSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = false

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > 95f && abs(dx) > abs(dy) * 1.4f && abs(velocityX) > 180f) {
                    cycleTheme(if (dx < 0) 1 else -1)
                    return true
                }
                return false
            }
        })

        // Swipe on the top header bar
        topBar.setOnTouchListener { _, ev ->
            bgSwipeDetector.onTouchEvent(ev)
            false
        }
        // Swipe anywhere on empty sky background inside the RecyclerView
        recycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            private var startedOnEmpty = false
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    startedOnEmpty = rv.findChildViewUnder(e.x, e.y) == null
                }
                if (startedOnEmpty) {
                    bgSwipeDetector.onTouchEvent(e)
                }
                return false
            }
        })
    }

    private fun cycleTheme(step: Int) {
        themeMode = AppPrefs.nextTheme(themeMode, step)
        AppPrefs.setThemeMode(this, themeMode)
        outerFrame.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        applyThemeMode(animate = true)
        showThemeToast()
    }

    private fun showThemeToast() {
        val info = AppPrefs.themeInfo(themeMode)
        val density = resources.displayMetrics.density
        val isLight = info.isLight
        themeToast.text = "✦ ${info.label}  (${AppPrefs.themeIndexDisplay(themeMode)})"
        themeToast.setTextColor(Color.parseColor(if (isLight) "#0F172A" else "#FFFFFF"))
        themeToast.background = GradientDrawable().apply {
            cornerRadius = 20f * density
            setColor(Color.parseColor(if (isLight) "#EEFFFFFF" else "#CC101420"))
            setStroke((1f * density).toInt().coerceAtLeast(1), accentColor())
        }
        themeToast.visibility = View.VISIBLE
        themeToast.animate().cancel()
        themeToast.translationY = -12f
        themeToast.alpha = 0f
        themeToast.animate().alpha(1f).translationY(0f).setDuration(190L).start()
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.postDelayed(toastHideRunnable, 1250L)
    }

    private fun accentColor(): Int = Color.parseColor(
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

    private fun applyThemeMode(animate: Boolean) {
        val density = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        val isCosmic = AppPrefs.isCosmicTheme(themeMode)
        val accent = accentColor()

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = isLight

        if (isCosmic) {
            galaxyView.visibility = View.VISIBLE
            galaxyView.setTheme(themeMode, animate = animate)
            galaxyView.resumeAnimation()
            outerFrame.setBackgroundColor(Color.BLACK)
            floatHandler.removeCallbacks(bubbleFloatRunnable)
            floatHandler.post(bubbleFloatRunnable)
        } else {
            galaxyView.pauseAnimation()
            galaxyView.visibility = View.GONE
            floatHandler.removeCallbacks(bubbleFloatRunnable)
            outerFrame.setBackgroundColor(Color.parseColor(if (isLight) "#F2F6F8" else "#0A0D10"))
            for (i in 0 until recycler.childCount) {
                recycler.getChildAt(i)?.translationY = 0f
            }
        }

        val topBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#B8000000")
            isCosmic -> Color.parseColor("#B0090D18")
            else -> Color.parseColor("#E6101519")
        }
        topBar.setBackgroundColor(topBg)
        val titleCol = Color.parseColor(if (isLight) "#142026" else "#F5F8FF")
        val subCol = Color.parseColor(if (isLight) "#5C6F76" else "#A2B0C7")
        tvTitle.setTextColor(titleCol)
        tvSub.setTextColor(subCol)
        btnBack.imageTintList = ColorStateList.valueOf(titleCol)
        btnPin.setTextColor(accent)

        val pillBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#CC0E0E14")
            isCosmic -> Color.parseColor("#C011162A")
            else -> Color.parseColor("#181E23")
        }
        val pillStroke = Color.parseColor(if (isLight) "#D0DCE0" else "#38FFFFFF")
        val pill = GradientDrawable().apply {
            cornerRadius = 24f * density
            setColor(pillBg)
            setStroke((1f * density).toInt().coerceAtLeast(1), pillStroke)
        }
        etMessage.background = pill
        etMessage.setTextColor(titleCol)
        etMessage.setHintTextColor(subCol)
        recipientRow.background = GradientDrawable().apply {
            cornerRadius = 24f * density
            setColor(pillBg)
            setStroke((1f * density).toInt().coerceAtLeast(1), pillStroke)
        }
        etRecipient.setTextColor(titleCol)
        etRecipient.setHintTextColor(subCol)

        btnSend.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        btnSend.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#FFFFFF" else "#050A12"))

        shouldAnimateBatch = false
        bubbleAdapter.notifyDataSetChanged()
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
        val latestTheme = AppPrefs.getThemeMode(this)
        if (latestTheme != themeMode) {
            themeMode = latestTheme
            applyThemeMode(animate = false)
        } else if (AppPrefs.isCosmicTheme(themeMode)) {
            galaxyView.resumeAnimation()
            floatHandler.removeCallbacks(bubbleFloatRunnable)
            floatHandler.post(bubbleFloatRunnable)
        }
    }

    override fun onPause() {
        super.onPause()
        floatHandler.removeCallbacks(bubbleFloatRunnable)
        galaxyView.pauseAnimation()
    }

    override fun onDestroy() {
        super.onDestroy()
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.removeCallbacks(bubbleFloatRunnable)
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

    private fun loadThread(animateIn: Boolean = false) {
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
                val prevLast = latestMessageId
                messages = loaded
                latestMessageId = loaded.lastOrNull()?.id
                tvSub.text = "${loaded.size} msg${if (loaded.size == 1) "" else "s"} · swipe sky"
                shouldAnimateBatch = animateIn || (prevLast != null && prevLast != latestMessageId)
                bubbleAdapter.submit(loaded, animateAll = animateIn)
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

        // Playful pop bounce on Send button
        btnSend.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        btnSend.animate().scaleX(0.8f).scaleY(0.8f).setDuration(90L).withEndAction {
            btnSend.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(2.2f)).setDuration(240L).start()
        }.start()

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
                    if (AppPrefs.isCosmicTheme(themeMode)) galaxyView.triggerBurst()
                    loadThread(animateIn = false)
                } else {
                    Toast.makeText(this, "Send failed: ${res.error ?: "unknown"}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun popAndShowReactions(item: SmsItem, bubbleView: View) {
        bubbleView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        bubbleView.animate().cancel()
        bubbleView.scaleX = 0.90f
        bubbleView.scaleY = 0.90f
        bubbleView.animate()
            .scaleX(1.04f)
            .scaleY(1.04f)
            .setDuration(130L)
            .withEndAction {
                bubbleView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setInterpolator(OvershootInterpolator(1.8f))
                    .setDuration(180L)
                    .start()
            }
            .start()

        val emojis = arrayOf("❤️", "😂", "👍", "😮", "🙏", "🔥")
        val current = AppPrefs.getReaction(this, item.id)
        val otp = SmsClassifier.extractOtp(item.body)
        val options = mutableListOf<String>()
        options.addAll(emojis.map { if (it == current) "$it  (remove)" else "React $it" })
        options.add(if (otp != null) "Copy OTP ($otp)" else "Copy text")
        options.add("Delete message")

        MaterialAlertDialogBuilder(this)
            .setTitle(if (item.type == Telephony.Sms.MESSAGE_TYPE_SENT) "Your message" else item.displayName)
            .setItems(options.toTypedArray()) { _, which ->
                when {
                    which < emojis.size -> {
                        val picked = emojis[which]
                        val next = if (picked == current) null else picked
                        AppPrefs.setReaction(this, item.id, next)
                        val idx = messages.indexOfFirst { it.id == item.id }
                        if (idx >= 0) bubbleAdapter.notifyItemChanged(idx)
                    }
                    which == emojis.size -> {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text = otp ?: item.body
                        cm?.setPrimaryClip(ClipData.newPlainText("SMS", text))
                        Toast.makeText(this, if (otp != null) "Copied OTP: $otp" else "Copied", Toast.LENGTH_SHORT).show()
                    }
                    else -> deleteSingleMessage(item)
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun deleteSingleMessage(item: SmsItem) {
        executor.execute {
            val res = SmsRepository.deleteMessages(contentResolver, listOf(item.id))
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                Toast.makeText(this, if (res.deletedCount > 0) "Deleted" else "Set SMS as default to delete", Toast.LENGTH_SHORT).show()
                loadThread(animateIn = false)
            }
        }
    }

    private fun showBubbleMenu(item: SmsItem) {
        val otp = SmsClassifier.extractOtp(item.body)
        MaterialAlertDialogBuilder(this)
            .setTitle(if (item.type == Telephony.Sms.MESSAGE_TYPE_SENT) "Sent message" else item.displayName)
            .setMessage("${timeFmt.format(Date(item.dateMillis))}\n\n${item.body}")
            .setPositiveButton(if (otp != null) "Copy OTP ($otp)" else "Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = otp ?: item.body
                cm?.setPrimaryClip(ClipData.newPlainText("SMS", text))
                Toast.makeText(this, if (otp != null) "Copied OTP: $otp" else "Copied", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Delete") { _, _ -> deleteSingleMessage(item) }
            .setNeutralButton("Close", null)
            .show()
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
        private val onTap: (SmsItem, View) -> Unit,
        private val onLongClick: (SmsItem) -> Unit
    ) : RecyclerView.Adapter<BubbleAdapter.VH>() {

        private var data: List<SmsItem> = emptyList()
        private val animatedIds = HashSet<String>()

        fun submit(list: List<SmsItem>, animateAll: Boolean) {
            data = list
            if (animateAll) {
                animatedIds.clear()
            }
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
            val isLight = AppPrefs.isLightTheme(themeMode)
            val isLatestIncoming = !isSent && position == data.lastIndex
            val accent = accentColor()

            holder.container.gravity = if (isSent) Gravity.END else Gravity.START
            val lp = holder.wrap.layoutParams as LinearLayout.LayoutParams
            lp.marginStart = if (isSent) (52 * density).toInt() else 0
            lp.marginEnd = if (isSent) 0 else (52 * density).toInt()
            holder.wrap.layoutParams = lp

            // Directional speech-bubble radii (sharp tail corner toward speaker!)
            val big = 20f * density
            val tail = 5f * density
            val radii = if (isSent) {
                floatArrayOf(big, big, big, big, tail, tail, big, big)
            } else {
                floatArrayOf(big, big, big, big, big, big, tail, tail)
            }

            holder.box.background = GradientDrawable().apply {
                cornerRadii = radii
                if (isSent) {
                    setColor(accent)
                } else {
                    val recvBg = when {
                        isLight -> Color.WHITE
                        themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#C7111118")
                        themeMode == AppPrefs.THEME_AURORA -> Color.parseColor("#C0081B18")
                        themeMode == AppPrefs.THEME_CRIMSON -> Color.parseColor("#C0200A14")
                        themeMode == AppPrefs.THEME_OCEAN -> Color.parseColor("#C0071B2E")
                        themeMode == AppPrefs.THEME_GOLD -> Color.parseColor("#C0171207")
                        else -> Color.parseColor("#C0131A38")
                    }
                    setColor(recvBg)
                    val strokeCol = if (isLatestIncoming) accent else Color.parseColor(if (isLight) "#D5E1E5" else "#40FFFFFF")
                    val strokeW = if (isLatestIncoming) (1.6f * density).toInt().coerceAtLeast(1) else (1f * density).toInt().coerceAtLeast(1)
                    setStroke(strokeW, strokeCol)
                }
            }

            val txtColor = when {
                isSent && isLight -> Color.WHITE
                isSent -> Color.parseColor("#040912")
                isLight -> Color.parseColor("#142026")
                else -> Color.parseColor("#F5F8FF")
            }
            holder.text.text = item.body
            holder.text.setTextColor(txtColor)
            holder.time.text = timeFmt.format(Date(item.dateMillis))
            holder.time.setTextColor(txtColor)
            holder.time.alpha = 0.72f

            // Floating emoji reaction pill
            val rxn = AppPrefs.getReaction(holder.itemView.context, item.id)
            if (rxn != null) {
                holder.reaction.text = rxn
                holder.reaction.background = GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(Color.parseColor(if (isLight) "#FFFFFF" else "#E6141926"))
                    setStroke((1f * density).toInt().coerceAtLeast(1), accent)
                }
                val rlp = holder.reaction.layoutParams as FrameLayout.LayoutParams
                rlp.gravity = if (isSent) Gravity.BOTTOM or Gravity.START else Gravity.BOTTOM or Gravity.END
                holder.reaction.layoutParams = rlp
                if (holder.reaction.visibility != View.VISIBLE) {
                    holder.reaction.visibility = View.VISIBLE
                    holder.reaction.scaleX = 0.2f
                    holder.reaction.scaleY = 0.2f
                    holder.reaction.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(OvershootInterpolator(2.2f))
                        .setDuration(260L).start()
                }
            } else {
                holder.reaction.visibility = View.GONE
            }

            // Popping speech-bubble entrance animation (as if someone is telling you!)
            if (shouldAnimateBatch && !animatedIds.contains(item.id) && position >= (data.size - 10).coerceAtLeast(0)) {
                animatedIds.add(item.id)
                val fromBottomIdx = (data.lastIndex - position).coerceIn(0, 9)
                val delayMs = (fromBottomIdx * 42L)
                val startOffset = (if (isSent) 28f else -28f) * density
                holder.box.pivotX = if (isSent) 100f * density else 16f * density
                holder.box.pivotY = 48f * density
                holder.box.alpha = 0f
                holder.box.scaleX = 0.68f
                holder.box.scaleY = 0.68f
                holder.box.translationX = startOffset
                holder.box.translationY = 18f * density
                holder.box.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationX(0f)
                    .translationY(0f)
                    .setStartDelay(delayMs)
                    .setDuration(360L)
                    .setInterpolator(OvershootInterpolator(1.38f))
                    .start()
            } else {
                holder.box.animate().cancel()
                holder.box.alpha = 1f
                holder.box.scaleX = 1f
                holder.box.scaleY = 1f
                holder.box.translationX = 0f
                holder.box.translationY = 0f
            }

            holder.box.setOnClickListener { onTap(item, holder.wrap) }
            holder.box.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val container: LinearLayout = v.findViewById(R.id.bubble_container)
            val wrap: FrameLayout = v.findViewById(R.id.bubble_wrap)
            val box: LinearLayout = v.findViewById(R.id.bubble_box)
            val text: TextView = v.findViewById(R.id.bubble_text)
            val time: TextView = v.findViewById(R.id.bubble_time)
            val reaction: TextView = v.findViewById(R.id.bubble_reaction)
        }
    }

    companion object {
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_BODY = "extra_body"
    }
}
