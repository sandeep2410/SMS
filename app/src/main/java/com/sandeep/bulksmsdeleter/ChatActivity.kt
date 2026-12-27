package com.sandeep.bulksmsdeleter

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import android.speech.RecognizerIntent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sin

class ChatActivity : AppCompatActivity() {

    private lateinit var outerFrame: FrameLayout
    private lateinit var galaxyView: SpaceGalaxyView
    private lateinit var wallpaperView: ImageView
    private lateinit var chatRoot: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var btnBack: ImageButton
    private lateinit var tvAvatar: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var btnDate: MaterialButton
    private lateinit var btnOptions: MaterialButton
    private lateinit var unknownBanner: LinearLayout
    private lateinit var unknownText: TextView
    private lateinit var unknownSave: MaterialButton
    private lateinit var unknownSpam: MaterialButton
    private lateinit var unknownDismiss: ImageButton
    private lateinit var recipientRow: LinearLayout
    private lateinit var etRecipient: EditText
    private lateinit var btnPickContact: MaterialButton
    private lateinit var recycler: RecyclerView
    private lateinit var replyBar: LinearLayout
    private lateinit var replyIcon: ImageView
    private lateinit var replyText: TextView
    private lateinit var replyClose: ImageButton
    private lateinit var simGroup: ChipGroup
    private lateinit var btnAttach: ImageButton
    private lateinit var etMessage: EditText
    private lateinit var btnVoice: ImageButton
    private lateinit var btnSend: ImageButton
    private lateinit var btnDeleteThread: ImageButton
    private lateinit var composer: LinearLayout
    private lateinit var themeToast: TextView

    // Floating blurred long-press menu
    private lateinit var floatingOverlay: FrameLayout
    private lateinit var floatingCard: LinearLayout
    private lateinit var floatPreview: TextView
    private lateinit var floatEmojis: LinearLayout
    private lateinit var floatActions: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private val shortTimeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private var threadAddress: String = ""
    private var senderKey: String = ""
    private var selectedSubId: Int? = null
    private var messages: List<SmsItem> = emptyList()
    private var themeMode: String = AppPrefs.THEME_GALAXY
    private lateinit var bubbleAdapter: BubbleAdapter
    private var shouldAnimateBatch = true
    private var latestMessageId: String? = null
    private var showSideMeta = false
    private var replyPrefix: String? = null
    private var isKnownContact = false
    private var pendingEffectPrefix: String = ""
    private val revealedInkIds = HashSet<String>()

    private val floatHandler = Handler(Looper.getMainLooper())
    private val toastHideRunnable = Runnable {
        themeToast.animate().alpha(0f).translationY(-10f).setDuration(260L).withEndAction {
            themeToast.visibility = View.GONE
        }.start()
    }
    private val bubbleFloatRunnable = object : Runnable {
        override fun run() {
            if (!isReduceMotion() && AppPrefs.isCosmicTheme(themeMode) && AppPrefs.isChatAnimationsEnabled(this@ChatActivity)) {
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
    private lateinit var metaSwipeDetector: GestureDetector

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
                    if (c.moveToFirst()) etRecipient.setText(c.getString(0).orEmpty())
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Could not read selected contact", Toast.LENGTH_SHORT).show()
            }
        }

    private val wallpaperPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null || senderKey.isEmpty()) return@registerForActivityResult
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            AppPrefs.setChatWallpaperUri(this, senderKey, uri.toString())
            applyChatWallpaper()
            showWallpaperTuneDialog()
        }

    private val voiceDictationLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode != RESULT_OK) return@registerForActivityResult
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotEmpty()) {
                val existing = etMessage.text?.toString().orEmpty()
                val next = if (existing.isBlank()) spoken else "$existing $spoken"
                etMessage.setText(next)
                etMessage.setSelection(next.length)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_chat)

        threadAddress = intent.getStringExtra(EXTRA_ADDRESS).orEmpty().trim()
        senderKey = if (threadAddress.isNotEmpty()) SmsClassifier.normalizeSenderKey(threadAddress) else ""
        val prefillBody = intent.getStringExtra(EXTRA_BODY).orEmpty()
        themeMode = AppPrefs.getThemeMode(this)

        outerFrame = findViewById(R.id.chat_outer)
        galaxyView = findViewById(R.id.chat_galaxy)
        wallpaperView = findViewById(R.id.chat_wallpaper)
        chatRoot = findViewById(R.id.chat_root)
        topBar = findViewById(R.id.chat_topbar)
        btnBack = findViewById(R.id.chat_btn_back)
        tvAvatar = findViewById(R.id.chat_tv_avatar)
        tvTitle = findViewById(R.id.chat_tv_title)
        tvSub = findViewById(R.id.chat_tv_sub)
        btnDate = findViewById(R.id.chat_btn_pin)
        btnOptions = findViewById(R.id.chat_btn_block)
        unknownBanner = findViewById(R.id.chat_unknown_banner)
        unknownText = findViewById(R.id.chat_unknown_text)
        unknownSave = findViewById(R.id.chat_unknown_save)
        unknownSpam = findViewById(R.id.chat_unknown_spam)
        unknownDismiss = findViewById(R.id.chat_unknown_dismiss)
        recipientRow = findViewById(R.id.chat_recipient_row)
        etRecipient = findViewById(R.id.chat_et_recipient)
        btnPickContact = findViewById(R.id.chat_btn_pick_contact)
        recycler = findViewById(R.id.chat_recycler)
        replyBar = findViewById(R.id.chat_reply_bar)
        replyIcon = findViewById(R.id.chat_reply_icon)
        replyText = findViewById(R.id.chat_reply_text)
        replyClose = findViewById(R.id.chat_reply_close)
        simGroup = findViewById(R.id.chat_sim_group)
        btnAttach = findViewById(R.id.chat_btn_attach)
        etMessage = findViewById(R.id.chat_et_message)
        btnVoice = findViewById(R.id.chat_btn_voice)
        btnSend = findViewById(R.id.chat_btn_send)
        btnDeleteThread = findViewById(R.id.chat_btn_delete_thread)
        composer = findViewById(R.id.chat_composer)
        themeToast = findViewById(R.id.chat_theme_toast)

        floatingOverlay = findViewById(R.id.chat_floating_overlay)
        floatingCard = findViewById(R.id.chat_floating_card)
        floatPreview = findViewById(R.id.chat_float_preview)
        floatEmojis = findViewById(R.id.chat_float_emojis)
        floatActions = findViewById(R.id.chat_float_actions)

        setupSwipeGestures()
        floatingOverlay.setOnClickListener { dismissFloatingMenu() }
        floatingCard.setOnClickListener { /* absorb tap inside */ }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (floatingOverlay.visibility == View.VISIBLE) {
                    dismissFloatingMenu()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        val topBase = (8 * resources.displayMetrics.density).toInt()
        val botBase = (10 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(chatRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            topBar.updatePadding(top = topBase + bars.top)
            composer.updatePadding(bottom = botBase + bars.bottom)
            insets
        }

        btnBack.setOnClickListener { finish() }
        btnDeleteThread.setOnClickListener { confirmDeleteThread() }
        btnDate.setOnClickListener { openDateJumpPicker() }
        btnOptions.setOnClickListener { showChatOptionsMenu() }
        btnSend.setOnClickListener { sendCurrentMessage(pendingEffectPrefix) }
        btnSend.setOnLongClickListener {
            if (FeatureFlags.MESSAGE_EFFECTS) showSendEffectsMenu()
            true
        }
        btnAttach.setOnClickListener { showAttachSheet() }
        btnVoice.setOnClickListener { showVoiceOptionsSheet() }
        replyClose.setOnClickListener { clearReplyBanner() }
        unknownSave.setOnClickListener { saveUnknownContact() }
        unknownSpam.setOnClickListener {
            if (threadAddress.isNotEmpty()) {
                AppPrefs.toggleBlocked(this, threadAddress)
                AppPrefs.dismissUnknown(this, senderKey)
                unknownBanner.visibility = View.GONE
                Toast.makeText(this, "Sender blocked & muted", Toast.LENGTH_SHORT).show()
            }
        }
        unknownDismiss.setOnClickListener {
            if (senderKey.isNotEmpty()) AppPrefs.dismissUnknown(this, senderKey)
            unknownBanner.visibility = View.GONE
        }
        btnPickContact.setOnClickListener {
            try { contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) } catch (_: Exception) {}
        }

        setupDualSimSelector()

        bubbleAdapter = BubbleAdapter(
            onTap = { item, view -> popAndShowFloatingMenu(item, view) },
            onLongClick = { item, view -> popAndShowFloatingMenu(item, view) }
        )
        recycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        recycler.adapter = bubbleAdapter
        attachSwipeToReply()

        applyThemeMode(animate = false)
        applyChatWallpaper()
        applyComposePrefs()

        if (prefillBody.isNotEmpty()) etMessage.setText(prefillBody)

        if (threadAddress.isEmpty()) {
            tvTitle.text = "New message"
            tvSub.text = "Swipe sky for themes"
            tvAvatar.text = "+"
            tvAvatar.setTextColor(Color.parseColor("#050A12"))
            tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor())
            }
            recipientRow.visibility = View.VISIBLE
            btnDeleteThread.visibility = View.GONE
            btnDate.visibility = View.GONE
            btnOptions.visibility = View.GONE
        } else {
            styleHeaderForAddress(threadAddress)
            loadThread(animateIn = true)
        }
    }

    private fun isReduceMotion(): Boolean = try {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }

    private fun applyComposePrefs() {
        btnVoice.visibility = if (FeatureFlags.HIDE_VOICE_BUTTON_OPTION && AppPrefs.isHideVoiceButton(this)) {
            View.GONE
        } else {
            View.VISIBLE
        }
        if (FeatureFlags.WALLPAPERS_AND_FONTS) {
            AppPrefs.applyGlobalFont(etMessage, this)
            AppPrefs.applyGlobalFont(tvTitle, this, Typeface.BOLD)
        }
    }

    private fun applyChatWallpaper() {
        if (!FeatureFlags.WALLPAPERS_AND_FONTS || senderKey.isEmpty()) {
            wallpaperView.visibility = View.GONE
            return
        }
        val uriStr = AppPrefs.getChatWallpaperUri(this, senderKey)
        if (uriStr.isNullOrEmpty()) {
            wallpaperView.visibility = View.GONE
            return
        }
        try {
            wallpaperView.setImageURI(Uri.parse(uriStr))
            wallpaperView.alpha = AppPrefs.getChatWallpaperOpacity(this, senderKey)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                wallpaperView.setRenderEffect(
                    if (AppPrefs.isChatWallpaperBlur(this, senderKey)) {
                        RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP)
                    } else null
                )
            }
            wallpaperView.visibility = View.VISIBLE
        } catch (_: Exception) {
            wallpaperView.visibility = View.GONE
        }
    }

    private fun showWallpaperTuneDialog() {
        if (senderKey.isEmpty()) return
        val d = resources.displayMetrics.density
        val pad = (18 * d).toInt()
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val tvOp = TextView(this).apply {
            text = "Opacity: ${(AppPrefs.getChatWallpaperOpacity(this@ChatActivity, senderKey) * 100).toInt()}%"
        }
        val seek = SeekBar(this).apply {
            max = 95
            progress = ((AppPrefs.getChatWallpaperOpacity(this@ChatActivity, senderKey) - 0.05f) * 100).toInt().coerceIn(0, 95)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val alpha = (p + 5) / 100f
                    tvOp.text = "Opacity: ${(alpha * 100).toInt()}%"
                    AppPrefs.setChatWallpaperOpacity(this@ChatActivity, senderKey, alpha)
                    wallpaperView.alpha = alpha
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        wrap.addView(tvOp)
        wrap.addView(seek)
        MaterialAlertDialogBuilder(this)
            .setTitle("Wallpaper Settings")
            .setView(wrap)
            .setPositiveButton("Done", null)
            .setNeutralButton(if (AppPrefs.isChatWallpaperBlur(this, senderKey)) "Blur: ON" else "Blur: OFF") { _, _ ->
                AppPrefs.setChatWallpaperBlur(this, senderKey, !AppPrefs.isChatWallpaperBlur(this, senderKey))
                applyChatWallpaper()
            }
            .setNegativeButton("Remove") { _, _ ->
                AppPrefs.setChatWallpaperUri(this, senderKey, null)
                applyChatWallpaper()
            }
            .show()
    }

    /** #5 Calendar date-picker jumping to first message on or after chosen date. */
    private fun openDateJumpPicker() {
        if (messages.isEmpty()) {
            Toast.makeText(this, "No messages to jump to", Toast.LENGTH_SHORT).show()
            return
        }
        val cal = Calendar.getInstance()
        DatePickerDialog(this, { _, year, month, day ->
            val target = Calendar.getInstance().apply {
                set(year, month, day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val idx = messages.indexOfFirst { it.dateMillis >= target }
            if (idx >= 0) {
                (recycler.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(idx, 60)
                Toast.makeText(this, "Jumped to ${timeFmt.format(Date(messages[idx].dateMillis))}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "No messages on or after that date", Toast.LENGTH_SHORT).show()
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    /** Per-conversation options: Pin, Folder, Wallpaper, Lock, Hide Preview, SMS-only, Block. */
    private fun showChatOptionsMenu() {
        if (threadAddress.isEmpty()) return
        val pinned = AppPrefs.getPinnedKeys(this).contains(senderKey)
        val blocked = AppPrefs.isBlocked(this, threadAddress)
        val locked = AppPrefs.isLocked(this, senderKey)
        val hidePrev = AppPrefs.isHidePreviewForSender(this, senderKey)
        val smsOnly = AppPrefs.isSmsOnlyForSender(this, senderKey)

        val options = arrayOf(
            if (pinned) "Unpin conversation" else "Pin to top avatars",
            "Assign to folder…",
            "Custom chat wallpaper…",
            if (locked) "Unlock & unhide chat" else "Move to Locked Chats",
            if (hidePrev) "Show preview in notifications" else "Hide preview in notifications",
            if (smsOnly) "Disable SMS-only plain text" else "Only send as plain SMS",
            if (blocked) "Unblock notifications" else "Block & mute sender"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(tvTitle.text)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val now = AppPrefs.togglePinned(this, senderKey)
                        Toast.makeText(this, if (now) "Pinned to top avatars" else "Unpinned", Toast.LENGTH_SHORT).show()
                    }
                    1 -> showAssignFolderDialog()
                    2 -> {
                        val hasWp = !AppPrefs.getChatWallpaperUri(this, senderKey).isNullOrEmpty()
                        if (hasWp) {
                            MaterialAlertDialogBuilder(this)
                                .setTitle("Chat Wallpaper")
                                .setItems(arrayOf("Choose new image", "Adjust opacity / blur / remove")) { _, w ->
                                    if (w == 0) wallpaperPicker.launch(arrayOf("image/*")) else showWallpaperTuneDialog()
                                }.show()
                        } else {
                            wallpaperPicker.launch(arrayOf("image/*"))
                        }
                    }
                    3 -> {
                        val now = AppPrefs.toggleLocked(this, senderKey)
                        Toast.makeText(this, if (now) "Moved to Locked Chats" else "Unlocked chat", Toast.LENGTH_SHORT).show()
                        if (now) finish()
                    }
                    4 -> {
                        val now = AppPrefs.toggleHidePreviewForSender(this, senderKey)
                        Toast.makeText(this, if (now) "Notification text hidden for sender" else "Notification preview restored", Toast.LENGTH_SHORT).show()
                    }
                    5 -> {
                        val now = AppPrefs.toggleSmsOnlyForSender(this, senderKey)
                        Toast.makeText(this, if (now) "Plain SMS-only mode ON" else "Rich features ON", Toast.LENGTH_SHORT).show()
                        shouldAnimateBatch = false
                        bubbleAdapter.notifyDataSetChanged()
                    }
                    6 -> {
                        val now = AppPrefs.toggleBlocked(this, threadAddress)
                        Toast.makeText(this, if (now) "Notifications muted" else "Unblocked", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showAssignFolderDialog() {
        val db = FoldersDb.get(this)
        val folders = db.getAllFolders()
        if (folders.isEmpty()) {
            Toast.makeText(this, "Create a folder from Inbox → Filters", Toast.LENGTH_SHORT).show()
            return
        }
        val assigned = db.getFolderIdsForThread(senderKey)
        val names = folders.map { it.name }.toTypedArray()
        val checked = folders.map { assigned.contains(it.id) }.toBooleanArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Assign to Folders")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                db.assignThread(senderKey, folders[which].id, isChecked)
            }
            .setPositiveButton("Done") { _, _ ->
                Toast.makeText(this, "Folders updated", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun saveUnknownContact() {
        try {
            startActivity(Intent(ContactsContract.Intents.Insert.ACTION).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.PHONE, threadAddress)
            })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Contacts app unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateUnknownBannerVisibility() {
        if (!FeatureFlags.AUTO_DISMISS_UNKNOWN_PROMPT || threadAddress.isEmpty() || isKnownContact) {
            unknownBanner.visibility = View.GONE
            return
        }
        val limit = AppPrefs.getUnknownPromptLimit(this)
        if (limit == 0 || AppPrefs.isUnknownDismissed(this, senderKey) || messages.size > limit) {
            unknownBanner.visibility = View.GONE
            return
        }
        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        unknownBanner.background = GradientDrawable().apply {
            cornerRadius = 14f * d
            setColor(Color.parseColor(if (isLight) "#FEF3C7" else "#B8261B0A"))
            setStroke((1f * d).toInt().coerceAtLeast(1), Color.parseColor("#80FBBF24"))
        }
        unknownText.text = "Unknown number · ${threadAddress.take(16)}"
        unknownText.setTextColor(Color.parseColor(if (isLight) "#92400E" else "#FDE68A"))
        unknownDismiss.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#92400E" else "#FDE68A"))
        unknownBanner.visibility = View.VISIBLE
    }

    private fun setupSwipeGestures() {
        bgSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = false
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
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
        metaSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = false
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > 95f && abs(dx) > abs(dy) * 1.5f && abs(velocityX) > 220f) {
                    if (dx < 0 && !showSideMeta) {
                        showSideMeta = true
                        recycler.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        shouldAnimateBatch = false
                        bubbleAdapter.notifyDataSetChanged()
                        return true
                    } else if (dx > 0 && showSideMeta) {
                        showSideMeta = false
                        recycler.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        shouldAnimateBatch = false
                        bubbleAdapter.notifyDataSetChanged()
                        return true
                    }
                }
                return false
            }
        })

        topBar.setOnTouchListener { _, ev -> bgSwipeDetector.onTouchEvent(ev); false }
        recycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            private var startedOnEmpty = false
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    startedOnEmpty = rv.findChildViewUnder(e.x, e.y) == null
                }
                if (startedOnEmpty) bgSwipeDetector.onTouchEvent(e) else metaSwipeDetector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun attachSwipeToReply() {
        val density = resources.displayMetrics.density
        val replyIconDrawable = ContextCompat.getDrawable(this, R.drawable.ic_reply)?.mutate()
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val pos = vh.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && pos < messages.size) startReplyTo(messages[pos])
                bubbleAdapter.notifyItemChanged(pos)
            }
            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX > 0f) {
                    val clampedDx = dX.coerceAtMost(72f * density)
                    replyIconDrawable?.let { icon ->
                        icon.setTint(accentColor())
                        val size = (22 * density).toInt()
                        val top = vh.itemView.top + (vh.itemView.height - size) / 2
                        val left = (14 * density).toInt()
                        icon.alpha = ((clampedDx / (64f * density)) * 255).toInt().coerceIn(0, 255)
                        icon.setBounds(left, top, left + size, top + size)
                        icon.draw(c)
                    }
                    super.onChildDraw(c, rv, vh, clampedDx, dY, actionState, isCurrentlyActive)
                } else {
                    super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
                }
            }
        }).attachToRecyclerView(recycler)
    }

    private fun startReplyTo(item: SmsItem) {
        val snippet = item.body.replace("\n", " ").trim().take(54)
        replyPrefix = "> $snippet"
        replyText.text = "Replying: \"$snippet\""
        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        replyBar.background = GradientDrawable().apply {
            cornerRadius = 14f * d
            setColor(Color.parseColor(if (isLight) "#E2F1F5" else "#B8141B2D"))
            setStroke((1f * d).toInt().coerceAtLeast(1), accentColor())
        }
        replyIcon.imageTintList = ColorStateList.valueOf(accentColor())
        replyClose.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#142026" else "#E2E8F0"))
        replyText.setTextColor(Color.parseColor(if (isLight) "#142026" else "#E2E8F0"))
        replyBar.visibility = View.VISIBLE
        recycler.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        etMessage.requestFocus()
    }

    private fun clearReplyBanner() {
        replyPrefix = null
        replyBar.visibility = View.GONE
    }

    private fun popAndShowFloatingMenu(item: SmsItem, anchor: View) {
        anchor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (!isReduceMotion()) {
            anchor.animate().cancel()
            anchor.scaleX = 0.92f
            anchor.scaleY = 0.92f
            anchor.animate().scaleX(1.03f).scaleY(1.03f).setDuration(110L).withEndAction {
                anchor.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(1.7f)).setDuration(160L).start()
            }.start()
        }

        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        val accent = accentColor()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            chatRoot.setRenderEffect(RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP))
        }

        floatingCard.background = GradientDrawable().apply {
            cornerRadius = 24f * d
            setColor(Color.parseColor(if (isLight) "#F7FFFFFF" else "#EC111522"))
            setStroke((1.2f * d).toInt().coerceAtLeast(1), accent)
        }
        floatPreview.text = item.body
        floatPreview.setTextColor(Color.parseColor(if (isLight) "#0F172A" else "#F8FAFC"))

        floatEmojis.removeAllViews()
        val currentRxn = AppPrefs.getReaction(this, item.id)
        listOf("❤️", "😂", "👍", "😮", "🙏", "🔥").forEach { emoji ->
            floatEmojis.addView(TextView(this).apply {
                text = emoji
                textSize = 22f
                gravity = Gravity.CENTER
                val sz = (40 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (4 * d).toInt() }
                if (emoji == currentRxn) {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(if (isLight) "#DDEFF4" else "#337DD3FC"))
                    }
                }
                setOnClickListener {
                    val next = if (emoji == currentRxn) null else emoji
                    AppPrefs.setReaction(this@ChatActivity, item.id, next)
                    val idx = messages.indexOfFirst { it.id == item.id }
                    if (idx >= 0) bubbleAdapter.notifyItemChanged(idx)
                    dismissFloatingMenu()
                }
            })
        }

        floatActions.removeAllViews()
        val otp = SmsClassifier.extractOtp(item.body)
        val isStarred = AppPrefs.isStarred(this, item.id)
        val textCol = Color.parseColor(if (isLight) "#0F172A" else "#F1F5F9")
        val addAction: (String, Int, () -> Unit) -> Unit = { label, col, onClick ->
            floatActions.addView(TextView(this).apply {
                text = label
                textSize = 14.5f
                setTextColor(col)
                setTypeface(null, Typeface.BOLD)
                setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
                setOnClickListener {
                    dismissFloatingMenu()
                    onClick()
                }
            })
        }
        addAction("Select & copy part of text", accent) { showPartialCopyDialog(item.body) }
        addAction(if (isStarred) "Unstar message" else "★ Star message", Color.parseColor("#FBBF24")) {
            val now = AppPrefs.toggleStarred(this, item.id)
            Toast.makeText(this, if (now) "Starred" else "Unstarred", Toast.LENGTH_SHORT).show()
            shouldAnimateBatch = false
            bubbleAdapter.notifyDataSetChanged()
        }
        if (otp != null) {
            addAction("Copy OTP ($otp)", Color.parseColor("#FBBF24")) { copyText("OTP", otp, "Copied OTP: $otp") }
        }
        addAction("Copy entire message", textCol) { copyText("SMS", item.body, "Copied") }
        addAction("Reply to this message", textCol) { startReplyTo(item) }
        addAction("Delete message", Color.parseColor("#F87171")) { deleteSingleMessage(item) }

        floatingOverlay.visibility = View.VISIBLE
        floatingOverlay.alpha = 0f
        floatingCard.scaleX = 0.86f
        floatingCard.scaleY = 0.86f
        floatingOverlay.animate().alpha(1f).setDuration(150L).start()
        floatingCard.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(1.35f)).setDuration(200L).start()
    }

    private fun dismissFloatingMenu() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) chatRoot.setRenderEffect(null)
        floatingOverlay.animate().alpha(0f).setDuration(120L).withEndAction {
            floatingOverlay.visibility = View.GONE
        }.start()
    }

    private fun showPartialCopyDialog(body: String) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val tv = TextView(this).apply {
            text = body
            textSize = 15.5f
            setTextIsSelectable(true)
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Highlight & copy text")
            .setMessage("Long-press any word to select just the part you need.")
            .setView(tv)
            .setPositiveButton("Done", null)
            .show()
    }

    private fun copyText(label: String, text: String, toast: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, toast, Toast.LENGTH_SHORT).show()
    }

    /** #3 Expressive Send Effects menu (long-press Send). */
    private fun showSendEffectsMenu() {
        if (isReduceMotion()) {
            Toast.makeText(this, "Reduce Motion is enabled on your phone", Toast.LENGTH_SHORT).show()
            return
        }
        val items = arrayOf(
            "✨ Confetti burst",
            "💥 Slam / Bounce",
            "🫧 Invisible Ink (tap to reveal)",
            "Normal send"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Send with Effect")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> sendCurrentMessage(EFFECT_CONFETTI)
                    1 -> sendCurrentMessage(EFFECT_SLAM)
                    2 -> sendCurrentMessage(EFFECT_INK)
                    else -> sendCurrentMessage("")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Combined Attach sheet: Note, Poll (#10), Formatting (#2), Voice. */
    private fun showAttachSheet() {
        val items = arrayOf(
            "Create Live Note card",
            "Create quick Poll card",
            "Insert **Bold**",
            "Insert *Italic*",
            "Insert ~~Strikethrough~~",
            "Insert `Monospace`",
            "Insert - Bullet list",
            "Voice dictation"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Attach & Format")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showCreateNoteDialog()
                    1 -> showCreatePollDialog()
                    2 -> insertSnippet("**bold**")
                    3 -> insertSnippet("*italic*")
                    4 -> insertSnippet("~~strike~~")
                    5 -> insertSnippet("`code`")
                    6 -> insertSnippet("\n- item")
                    7 -> launchVoiceDictation()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun insertSnippet(snippet: String) {
        val cur = etMessage.text?.toString().orEmpty()
        val next = if (cur.isEmpty() || cur.endsWith(" ") || snippet.startsWith("\n")) cur + snippet else "$cur $snippet"
        etMessage.setText(next)
        etMessage.setSelection(next.length)
    }

    private fun showVoiceOptionsSheet() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Voice & Attachments")
            .setItems(arrayOf("Voice dictation → type into box", "Create Live Note card", "Open Nearby Walkie-Talkie")) { _, w ->
                when (w) {
                    0 -> launchVoiceDictation()
                    1 -> showCreateNoteDialog()
                    2 -> startActivity(Intent(this, WalkieTalkieActivity::class.java))
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchVoiceDictation() {
        try {
            voiceDictationLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your message…")
            })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Voice dictation not available on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCreateNoteDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etTitle = EditText(this).apply { hint = "Note title" }
        val etBody = EditText(this).apply { hint = "Write note details…"; minLines = 3 }
        wrap.addView(etTitle); wrap.addView(etBody)
        MaterialAlertDialogBuilder(this)
            .setTitle("Share Live Note Card")
            .setView(wrap)
            .setPositiveButton("Send Note") { _, _ ->
                val title = etTitle.text?.toString()?.trim().orEmpty().ifEmpty { "Quick Note" }
                val body = etBody.text?.toString()?.trim().orEmpty()
                if (body.isNotEmpty()) {
                    etMessage.setText("$NOTE_PREFIX$title\n$body")
                    sendCurrentMessage("")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** #10 Local interactive in-chat Poll card creator. */
    private fun showCreatePollDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etQ = EditText(this).apply { hint = "Poll question" }
        val etO1 = EditText(this).apply { hint = "Option 1" }
        val etO2 = EditText(this).apply { hint = "Option 2" }
        val etO3 = EditText(this).apply { hint = "Option 3 (optional)" }
        wrap.addView(etQ); wrap.addView(etO1); wrap.addView(etO2); wrap.addView(etO3)
        MaterialAlertDialogBuilder(this)
            .setTitle("Create In-Chat Poll")
            .setView(wrap)
            .setPositiveButton("Send Poll") { _, _ ->
                val q = etQ.text?.toString()?.trim().orEmpty()
                val opts = listOf(etO1, etO2, etO3).map { it.text?.toString()?.trim().orEmpty() }.filter { it.isNotEmpty() }
                if (q.isEmpty() || opts.size < 2) {
                    Toast.makeText(this, "Enter a question and at least 2 options", Toast.LENGTH_SHORT).show()
                } else {
                    etMessage.setText("$POLL_PREFIX$q|${opts.joinToString("|")}")
                    sendCurrentMessage("")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun handleLinkTap(rawUrl: String, item: SmsItem) {
        val safeUrl = LinkSafety.normalizeUrl(rawUrl)
        if (!AppPrefs.isLinkProtectionEnabled(this)) {
            openExternalUrl(safeUrl)
            return
        }
        val risk = LinkSafety.assess(rawUrl, item.address, item.body, isKnownContact)
        val badge = when (risk.level) {
            LinkSafety.RiskLevel.HIGH -> "⚠ HIGH RISK"
            LinkSafety.RiskLevel.MEDIUM -> "⚠ Pause & check"
            LinkSafety.RiskLevel.LOW -> "Verify link"
        }
        val reasonsText = if (risk.reasons.isEmpty()) "• No obvious scam markers" else risk.reasons.joinToString("\n") { "• $it" }
        MaterialAlertDialogBuilder(this)
            .setTitle("$badge — ${risk.domain}")
            .setMessage("Pause before opening this link:\n\n$safeUrl\n\n$reasonsText")
            .setPositiveButton("Cancel", null)
            .setNegativeButton("Open anyway") { _, _ -> openExternalUrl(safeUrl) }
            .show()
    }

    private fun openExternalUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No app found to open link", Toast.LENGTH_SHORT).show()
        }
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
            for (i in 0 until recycler.childCount) recycler.getChildAt(i)?.translationY = 0f
        }

        topBar.setBackgroundColor(
            when {
                isLight -> Color.WHITE
                themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#B8000000")
                isCosmic -> Color.parseColor("#B0090D18")
                else -> Color.parseColor("#E6101519")
            }
        )
        val titleCol = Color.parseColor(if (isLight) "#142026" else "#F5F8FF")
        val subCol = Color.parseColor(if (isLight) "#5C6F76" else "#A2B0C7")
        tvTitle.setTextColor(titleCol)
        tvSub.setTextColor(subCol)
        btnBack.imageTintList = ColorStateList.valueOf(titleCol)
        btnAttach.imageTintList = ColorStateList.valueOf(accent)
        btnVoice.imageTintList = ColorStateList.valueOf(accent)
        btnDate.setTextColor(accent)
        btnOptions.setTextColor(titleCol)

        val pillBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#CC0E0E14")
            isCosmic -> Color.parseColor("#C011162A")
            else -> Color.parseColor("#181E23")
        }
        val pillStroke = Color.parseColor(if (isLight) "#D0DCE0" else "#38FFFFFF")
        etMessage.background = GradientDrawable().apply {
            cornerRadius = 24f * density; setColor(pillBg); setStroke((1f * density).toInt().coerceAtLeast(1), pillStroke)
        }
        etMessage.setTextColor(titleCol)
        etMessage.setHintTextColor(subCol)
        recipientRow.background = GradientDrawable().apply {
            cornerRadius = 24f * density; setColor(pillBg); setStroke((1f * density).toInt().coerceAtLeast(1), pillStroke)
        }
        etRecipient.setTextColor(titleCol)
        etRecipient.setHintTextColor(subCol)
        btnSend.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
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
            simGroup.addView(Chip(this).apply {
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
            })
        }
    }

    override fun onResume() {
        super.onResume()
        applyComposePrefs()
        applyChatWallpaper()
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
        isKnownContact = display != addr && display.isNotBlank()
        tvTitle.text = display
        val palette = listOf("#D3E3FD" to "#0B57D0", "#C4EED0" to "#146C2E", "#E9D5FF" to "#6B21A8", "#FFE0B2" to "#B45309", "#CCFBF1" to "#0F766E")
        val (bg, fg) = palette[abs(display.lowercase(Locale.ROOT).hashCode()) % palette.size]
        tvAvatar.text = display.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        tvAvatar.setTextColor(Color.parseColor(fg))
        tvAvatar.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(bg)) }
        recipientRow.visibility = View.GONE
        btnDeleteThread.visibility = View.VISIBLE
        btnDate.visibility = View.VISIBLE
        btnOptions.visibility = View.VISIBLE
    }

    private fun loadThread(animateIn: Boolean = false) {
        val target = threadAddress
        if (target.isEmpty()) return
        executor.execute {
            val loaded = try { SmsRepository.loadThreadMessages(contentResolver, target, this) } catch (_: Exception) { emptyList() }
            val unreadIds = loaded.filter { !it.isRead && it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }.map { it.id }
            if (unreadIds.isNotEmpty()) SmsRepository.markMessagesRead(contentResolver, unreadIds)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val prevLast = latestMessageId
                messages = loaded
                latestMessageId = loaded.lastOrNull()?.id
                val smsOnlyTag = if (AppPrefs.isSmsOnlyForSender(this, senderKey)) " · SMS only" else ""
                tvSub.text = "${loaded.size} msg${if (loaded.size == 1) "" else "s"}$smsOnlyTag"
                updateUnknownBannerVisibility()
                shouldAnimateBatch = animateIn || (prevLast != null && prevLast != latestMessageId)
                bubbleAdapter.submit(loaded, animateAll = animateIn)
                if (loaded.isNotEmpty()) recycler.scrollToPosition(loaded.lastIndex)
            }
        }
    }

    private fun sendCurrentMessage(effectPrefix: String) {
        val to = if (threadAddress.isEmpty()) etRecipient.text.toString().trim() else threadAddress
        val rawBody = etMessage.text.toString().trim()
        if (to.isEmpty()) { Toast.makeText(this, "Enter phone number", Toast.LENGTH_SHORT).show(); return }
        if (rawBody.isEmpty()) return

        val key = SmsClassifier.normalizeSenderKey(to)
        val smsOnly = FeatureFlags.PER_CONTACT_SMS_ONLY && AppPrefs.isSmsOnlyForSender(this, key)
        val prepared = if (smsOnly) {
            RichTextFormatter.stripFormatting(rawBody)
        } else {
            val withEffect = if (effectPrefix.isNotEmpty() && !rawBody.startsWith(effectPrefix)) "$effectPrefix$rawBody" else rawBody
            if (replyPrefix != null) "$replyPrefix\n$withEffect" else withEffect
        }

        if (!isReduceMotion()) {
            btnSend.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            btnSend.animate().scaleX(0.78f).scaleY(0.78f).setDuration(85L).withEndAction {
                btnSend.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(2.2f)).setDuration(220L).start()
            }.start()
        }

        pendingEffectPrefix = ""
        btnSend.isEnabled = false
        executor.execute {
            val res = SmsRepository.sendSms(this, to, prepared, selectedSubId)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnSend.isEnabled = true
                if (res.success) {
                    etMessage.text?.clear()
                    clearReplyBanner()
                    if (threadAddress.isEmpty()) {
                        threadAddress = to
                        senderKey = SmsClassifier.normalizeSenderKey(to)
                        styleHeaderForAddress(to)
                    }
                    if (!isReduceMotion() && (effectPrefix == EFFECT_CONFETTI || AppPrefs.isCosmicTheme(themeMode))) {
                        galaxyView.triggerBurst()
                    }
                    loadThread(animateIn = false)
                } else {
                    Toast.makeText(this, "Send failed: ${res.error ?: "unknown"}", Toast.LENGTH_LONG).show()
                }
            }
        }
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
        private val onLongClick: (SmsItem, View) -> Unit
    ) : RecyclerView.Adapter<BubbleAdapter.VH>() {

        private var data: List<SmsItem> = emptyList()
        private val animatedIds = HashSet<String>()

        fun submit(list: List<SmsItem>, animateAll: Boolean) {
            data = list
            if (animateAll) animatedIds.clear()
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_chat_bubble, parent, false))

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = data[position]
            val density = holder.itemView.resources.displayMetrics.density
            val isSent = item.type == Telephony.Sms.MESSAGE_TYPE_SENT
            val isLight = AppPrefs.isLightTheme(themeMode)
            val isLatestIncoming = !isSent && position == data.lastIndex
            val isStarred = AppPrefs.isStarred(holder.itemView.context, item.id)
            val smsOnly = AppPrefs.isSmsOnlyForSender(holder.itemView.context, senderKey)
            val accent = accentColor()

            holder.alignRow.gravity = if (isSent) Gravity.END else Gravity.START
            val lp = holder.wrap.layoutParams as LinearLayout.LayoutParams
            lp.marginStart = if (isSent) (46 * density).toInt() else 0
            lp.marginEnd = if (isSent) 0 else (46 * density).toInt()
            holder.wrap.layoutParams = lp

            // Detect special card prefixes (#3 Effects, #5 Note, #10 Poll)
            val isNote = !smsOnly && item.body.startsWith(NOTE_PREFIX)
            val isPoll = !smsOnly && FeatureFlags.IN_CHAT_POLLS && item.body.startsWith(POLL_PREFIX)
            val isInk = !smsOnly && item.body.startsWith(EFFECT_INK) && !revealedInkIds.contains(item.id)
            val isSlam = !smsOnly && item.body.startsWith(EFFECT_SLAM)
            val cleanRaw = item.body
                .removePrefix(EFFECT_CONFETTI)
                .removePrefix(EFFECT_SLAM)
                .removePrefix(EFFECT_INK)

            val noteTitle: String?
            val displayBody: String
            when {
                isNote -> {
                    val stripped = cleanRaw.removePrefix(NOTE_PREFIX)
                    val nl = stripped.indexOf('\n')
                    noteTitle = if (nl >= 0) stripped.substring(0, nl).ifBlank { "Note" } else "Note"
                    displayBody = if (nl >= 0) stripped.substring(nl + 1).trim() else stripped
                }
                isPoll -> {
                    val parts = cleanRaw.removePrefix(POLL_PREFIX).split("|").map { it.trim() }.filter { it.isNotEmpty() }
                    noteTitle = "POLL"
                    val vote = AppPrefs.getPollVote(holder.itemView.context, item.id)
                    val q = parts.firstOrNull() ?: "Poll"
                    val opts = parts.drop(1)
                    displayBody = q + "\n" + opts.mapIndexed { idx, o ->
                        if (idx == vote) "◉ $o  (voted)" else "○ $o"
                    }.joinToString("\n")
                }
                isInk -> {
                    noteTitle = "Invisible Ink"
                    displayBody = "Tap bubble to reveal message"
                }
                else -> {
                    noteTitle = null
                    displayBody = cleanRaw
                }
            }

            val big = if (isNote || isPoll) 16f * density else 20f * density
            val tail = if (isNote || isPoll) 16f * density else 5f * density
            val radii = if (isSent) floatArrayOf(big, big, big, big, tail, tail, big, big) else floatArrayOf(big, big, big, big, big, big, tail, tail)

            holder.box.background = GradientDrawable().apply {
                cornerRadii = radii
                when {
                    isNote -> {
                        setColor(Color.parseColor(if (isLight) "#FFFBEB" else "#D91C1910"))
                        setStroke((1.5f * density).toInt().coerceAtLeast(1), Color.parseColor("#FBBF24"))
                    }
                    isPoll -> {
                        setColor(Color.parseColor(if (isLight) "#EEF2FF" else "#D9141830"))
                        setStroke((1.5f * density).toInt().coerceAtLeast(1), Color.parseColor("#818CF8"))
                    }
                    isInk -> {
                        setColor(Color.parseColor("#CC1E293B"))
                        setStroke((1.3f * density).toInt().coerceAtLeast(1), accent)
                    }
                    isSent -> setColor(accent)
                    else -> {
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
                        setStroke(
                            if (isLatestIncoming) (1.6f * density).toInt().coerceAtLeast(1) else (1f * density).toInt().coerceAtLeast(1),
                            if (isLatestIncoming) accent else Color.parseColor(if (isLight) "#D5E1E5" else "#40FFFFFF")
                        )
                    }
                }
            }

            if (noteTitle != null) {
                holder.noteHeader.visibility = View.VISIBLE
                holder.noteTitle.text = noteTitle
                holder.noteTitle.setTextColor(Color.parseColor(if (isPoll) "#A5B4FC" else if (isInk) "#BAE6FD" else if (isLight) "#92400E" else "#FDE68A"))
                holder.noteIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isPoll) "#818CF8" else "#FBBF24"))
            } else {
                holder.noteHeader.visibility = View.GONE
            }

            val txtColor = when {
                isNote && isLight -> Color.parseColor("#1F2937")
                isNote -> Color.parseColor("#FEF3C7")
                isPoll && isLight -> Color.parseColor("#1E1B4B")
                isPoll -> Color.parseColor("#E0E7FF")
                isInk -> Color.parseColor("#CBD5E1")
                isSent && isLight -> Color.WHITE
                isSent -> Color.parseColor("#040912")
                isLight -> Color.parseColor("#142026")
                else -> Color.parseColor("#F5F8FF")
            }

            // #2 Inline Markdown Rich Text Formatting + #6 Guarded Link Spans
            val spannable: SpannableStringBuilder = if (!smsOnly && !isInk && FeatureFlags.RICH_TEXT_MARKDOWN) {
                RichTextFormatter.formatToSpannable(
                    displayBody,
                    if (isSent && !isLight) 0x33000000 else 0x337DD3FC
                )
            } else {
                SpannableStringBuilder(displayBody)
            }

            if (!isInk && !isPoll) {
                val plain = spannable.toString()
                val linkMatches = LinkSafety.URL_REGEX.findAll(plain).toList()
                if (linkMatches.isNotEmpty()) {
                    val linkCol = if (isSent && !isLight) Color.parseColor("#0F172A") else Color.parseColor("#FBBF24")
                    for (m in linkMatches) {
                        val raw = m.value.trimEnd('.', ',', ';', ':', '!', '?')
                        val endIdx = m.range.first + raw.length
                        if (endIdx <= spannable.length) {
                            spannable.setSpan(object : ClickableSpan() {
                                override fun onClick(widget: View) { handleLinkTap(raw, item) }
                                override fun updateDrawState(ds: TextPaint) { ds.color = linkCol; ds.isUnderlineText = true }
                            }, m.range.first, endIdx, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                    holder.text.movementMethod = LinkMovementMethod.getInstance()
                } else {
                    holder.text.movementMethod = null
                }
            } else {
                holder.text.movementMethod = null
            }

            if (FeatureFlags.WALLPAPERS_AND_FONTS) {
                AppPrefs.applyGlobalFont(holder.text, holder.itemView.context)
            }
            holder.text.text = spannable
            holder.text.setTextColor(txtColor)
            val starPrefix = if (isStarred) "★ " else ""
            holder.time.text = "$starPrefix${timeFmt.format(Date(item.dateMillis))}"
            holder.time.setTextColor(txtColor)
            holder.time.alpha = 0.72f

            // #2 Corner Read Receipts
            if (isSent) {
                holder.receipt.visibility = View.VISIBLE
                val (symbol, filled, ringColor) = when {
                    item.status == Telephony.Sms.STATUS_PENDING -> Triple("…", false, accent)
                    item.status == Telephony.Sms.STATUS_FAILED -> Triple("!", true, Color.parseColor("#EF4444"))
                    item.status == Telephony.Sms.STATUS_COMPLETE && item.isRead -> Triple("✓✓", true, accent)
                    item.status == Telephony.Sms.STATUS_COMPLETE -> Triple("✓✓", false, accent)
                    else -> Triple("✓", false, accent)
                }
                holder.receipt.text = symbol
                holder.receipt.setTextColor(if (filled) Color.parseColor("#050A12") else Color.parseColor(if (isLight) "#0F5C6E" else "#E2E8F0"))
                holder.receipt.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (filled) ringColor else Color.parseColor(if (isLight) "#FFFFFF" else "#E60C111E"))
                    setStroke((1.3f * density).toInt().coerceAtLeast(1), ringColor)
                }
            } else {
                holder.receipt.visibility = View.GONE
            }

            // #2 Swipe-left Revealed Metadata
            if (showSideMeta) {
                holder.sideMeta.visibility = View.VISIBLE
                holder.sideTime.text = shortTimeFmt.format(Date(item.dateMillis))
                holder.sideTime.setTextColor(Color.parseColor(if (isLight) "#475569" else "#CBD5E1"))
                holder.sideStatus.text = if (smsOnly) "SMS-only" else "SMS"
                holder.sideLock.imageTintList = ColorStateList.valueOf(Color.parseColor("#94A3B8"))
            } else {
                holder.sideMeta.visibility = View.GONE
            }

            // Reaction Pill
            val rxn = AppPrefs.getReaction(holder.itemView.context, item.id)
            if (rxn != null) {
                holder.reaction.text = rxn
                holder.reaction.background = GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(Color.parseColor(if (isLight) "#FFFFFF" else "#E6141926"))
                    setStroke((1f * density).toInt().coerceAtLeast(1), accent)
                }
                holder.reaction.visibility = View.VISIBLE
            } else {
                holder.reaction.visibility = View.GONE
            }

            // Pop-in / Slam entrance animation (respects Reduce Motion!)
            if (shouldAnimateBatch && !isReduceMotion() && AppPrefs.isChatAnimationsEnabled(holder.itemView.context) &&
                !animatedIds.contains(item.id) && position >= (data.size - 10).coerceAtLeast(0)) {
                animatedIds.add(item.id)
                val fromBottomIdx = (data.lastIndex - position).coerceIn(0, 9)
                holder.box.alpha = 0f
                if (isSlam) {
                    holder.box.scaleX = 1.9f
                    holder.box.scaleY = 1.9f
                    holder.box.translationX = 0f
                    holder.box.translationY = 0f
                    holder.box.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(300L).setInterpolator(OvershootInterpolator(1.9f)).start()
                } else {
                    holder.box.scaleX = 0.68f
                    holder.box.scaleY = 0.68f
                    holder.box.translationX = (if (isSent) 28f else -28f) * density
                    holder.box.translationY = 18f * density
                    holder.box.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f).translationY(0f)
                        .setStartDelay(fromBottomIdx * 42L).setDuration(350L)
                        .setInterpolator(OvershootInterpolator(1.38f)).start()
                }
            } else {
                holder.box.animate().cancel()
                holder.box.alpha = 1f; holder.box.scaleX = 1f; holder.box.scaleY = 1f
                holder.box.translationX = 0f; holder.box.translationY = 0f
            }

            holder.box.setOnClickListener {
                when {
                    isInk -> {
                        revealedInkIds.add(item.id)
                        notifyItemChanged(position)
                        holder.box.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    isPoll -> {
                        val parts = cleanRaw.removePrefix(POLL_PREFIX).split("|").map { it.trim() }.filter { it.isNotEmpty() }
                        val q = parts.firstOrNull() ?: "Poll"
                        val opts = parts.drop(1).toTypedArray()
                        if (opts.isNotEmpty()) {
                            MaterialAlertDialogBuilder(this@ChatActivity)
                                .setTitle(q)
                                .setItems(opts) { _, which ->
                                    AppPrefs.setPollVote(this@ChatActivity, item.id, which)
                                    notifyItemChanged(position)
                                    Toast.makeText(this@ChatActivity, "Voted: ${opts[which]}", Toast.LENGTH_SHORT).show()
                                }
                                .setNegativeButton("Close", null)
                                .show()
                        }
                    }
                    else -> onTap(item, holder.wrap)
                }
            }
            holder.box.setOnLongClickListener {
                onLongClick(item, holder.wrap)
                true
            }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val alignRow: LinearLayout = v.findViewById(R.id.bubble_align_row)
            val wrap: FrameLayout = v.findViewById(R.id.bubble_wrap)
            val box: LinearLayout = v.findViewById(R.id.bubble_box)
            val noteHeader: LinearLayout = v.findViewById(R.id.bubble_note_header)
            val noteIcon: ImageView = v.findViewById(R.id.bubble_note_icon)
            val noteTitle: TextView = v.findViewById(R.id.bubble_note_title)
            val text: TextView = v.findViewById(R.id.bubble_text)
            val time: TextView = v.findViewById(R.id.bubble_time)
            val receipt: TextView = v.findViewById(R.id.bubble_receipt)
            val reaction: TextView = v.findViewById(R.id.bubble_reaction)
            val sideMeta: LinearLayout = v.findViewById(R.id.bubble_side_meta)
            val sideTime: TextView = v.findViewById(R.id.bubble_side_time)
            val sideLock: ImageView = v.findViewById(R.id.bubble_side_lock)
            val sideStatus: TextView = v.findViewById(R.id.bubble_side_status)
        }
    }

    companion object {
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_BODY = "extra_body"
        private const val NOTE_PREFIX = "[NOTE] "
        private const val POLL_PREFIX = "[POLL] "
        private const val EFFECT_CONFETTI = "[CONFETTI] "
        private const val EFFECT_SLAM = "[SLAM] "
        private const val EFFECT_INK = "[INK] "
    }
}
