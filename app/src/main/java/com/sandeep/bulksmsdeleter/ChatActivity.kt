package com.sandeep.bulksmsdeleter

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.TextWatcher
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
import android.view.animation.DecelerateInterpolator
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
import com.google.android.material.snackbar.Snackbar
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
    private lateinit var tvSegmentCount: TextView
    private lateinit var btnAttach: ImageButton
    private lateinit var etMessage: EditText
    private lateinit var btnVoice: ImageButton
    private lateinit var btnSend: ImageButton
    private lateinit var btnDeleteThread: ImageButton
    private lateinit var composer: LinearLayout
    private var pendingSendRunnable: Runnable? = null
    private val mmsThumbCache = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    private lateinit var themeToast: TextView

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
    private var themeMode: String = AppPrefs.THEME_OBSIDIAN
    private lateinit var bubbleAdapter: BubbleAdapter
    private var shouldAnimateBatch = true
    private var latestMessageId: String? = null
    private var showSideMeta = false
    private var replyPrefix: String? = null
    private var isKnownContact = false
    private val revealedInkIds = HashSet<String>()
    private var messageSentJustNow = false

    private val floatHandler = Handler(Looper.getMainLooper())
    private val toastHideRunnable = Runnable {
        themeToast.animate().alpha(0f).translationY(-8f).setDuration(240L).withEndAction {
            themeToast.visibility = View.GONE
        }.start()
    }
    private val bubbleFloatRunnable = object : Runnable {
        override fun run() {
            if (!isReduceMotion() && AppPrefs.isCosmicTheme(themeMode) &&
                AppPrefs.isFloatingCardsEnabled(this@ChatActivity) && AppPrefs.isChatAnimationsEnabled(this@ChatActivity)) {
                val t = SystemClock.uptimeMillis() / 1000f
                val d = resources.displayMetrics.density
                for (i in 0 until recycler.childCount) {
                    recycler.getChildAt(i)?.translationY = sin(t * 1.15f + i * 0.7f) * 1.6f * d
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
                contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                    if (c.moveToFirst()) etRecipient.setText(c.getString(0).orEmpty())
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Could not read contact", Toast.LENGTH_SHORT).show()
            }
        }

    private val wallpaperPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null || senderKey.isEmpty()) return@registerForActivityResult
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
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
        tvSegmentCount = findViewById(R.id.chat_segment_count)
        btnAttach = findViewById(R.id.chat_btn_attach)
        etMessage = findViewById(R.id.chat_et_message)
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val txt = s?.toString().orEmpty()
                if (txt.isEmpty()) {
                    tvSegmentCount.visibility = View.GONE
                } else {
                    val info = SmsSegmentCalculator.measure(txt)
                    val tag = if (info.isUnicode) "Unicode · " else ""
                    tvSegmentCount.text = "$tag${info.formatLabel()}"
                    tvSegmentCount.visibility = View.VISIBLE
                }
            }
        })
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
        floatingCard.setOnClickListener { }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (floatingOverlay.visibility == View.VISIBLE) dismissFloatingMenu()
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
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
        btnSend.setOnClickListener { sendCurrentMessage("") }
        btnSend.setOnLongClickListener { showSendOptionsMenu(); true }
        btnAttach.setOnClickListener { showAttachSheet() }
        btnVoice.setOnClickListener { showVoiceOptionsSheet() }
        replyClose.setOnClickListener { clearReplyBanner() }
        unknownSave.setOnClickListener { saveUnknownContact() }
        unknownSpam.setOnClickListener {
            if (threadAddress.isNotEmpty()) {
                AppPrefs.toggleBlocked(this, threadAddress)
                AppPrefs.dismissUnknown(this, senderKey)
                unknownBanner.visibility = View.GONE
                Toast.makeText(this, "Sender blocked", Toast.LENGTH_SHORT).show()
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

        if (prefillBody.isNotEmpty()) {
            etMessage.setText(prefillBody)
        } else if (senderKey.isNotEmpty()) {
            val savedDraft = AppPrefs.getDraft(this, senderKey)
            if (savedDraft.isNotEmpty()) {
                etMessage.setText(savedDraft)
                etMessage.setSelection(savedDraft.length)
            }
        }

        if (threadAddress.isEmpty()) {
            tvTitle.text = "New Message"
            tvSub.text = "SMS"
            tvAvatar.text = "+"
            tvAvatar.setTextColor(if (AppPrefs.isLightTheme(themeMode)) Color.WHITE else Color.parseColor("#0A0E14"))
            tvAvatar.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accentColor()) }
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

    private fun accentColor(): Int = Color.parseColor(AppPrefs.accentHex(themeMode))

    private fun applyComposePrefs() {
        btnVoice.visibility = if (FeatureFlags.HIDE_VOICE_BUTTON_OPTION && AppPrefs.isHideVoiceButton(this)) View.GONE else View.VISIBLE
        if (FeatureFlags.WALLPAPERS_AND_FONTS) {
            AppPrefs.applyGlobalFont(etMessage, this)
            AppPrefs.applyGlobalFont(tvTitle, this, Typeface.BOLD)
        }
    }

    private fun applyChatWallpaper() {
        if (!FeatureFlags.WALLPAPERS_AND_FONTS || senderKey.isEmpty()) { wallpaperView.visibility = View.GONE; return }
        val uriStr = AppPrefs.getChatWallpaperUri(this, senderKey)
        if (uriStr.isNullOrEmpty()) { wallpaperView.visibility = View.GONE; return }
        try {
            wallpaperView.setImageURI(Uri.parse(uriStr))
            wallpaperView.alpha = AppPrefs.getChatWallpaperOpacity(this, senderKey)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                wallpaperView.setRenderEffect(
                    if (AppPrefs.isChatWallpaperBlur(this, senderKey)) RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP) else null
                )
            }
            wallpaperView.visibility = View.VISIBLE
        } catch (_: Exception) {
            wallpaperView.visibility = View.GONE
        }
    }

    private fun showWallpaperTuneDialog() {
        if (senderKey.isEmpty()) return
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val tvOp = TextView(this).apply { text = "Opacity: ${(AppPrefs.getChatWallpaperOpacity(this@ChatActivity, senderKey) * 100).toInt()}%" }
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
        wrap.addView(tvOp); wrap.addView(seek)
        MaterialAlertDialogBuilder(this)
            .setTitle("Wallpaper")
            .setView(wrap)
            .setPositiveButton("Done", null)
            .setNeutralButton(if (AppPrefs.isChatWallpaperBlur(this, senderKey)) "Blur: ON" else "Blur: OFF") { _, _ ->
                AppPrefs.setChatWallpaperBlur(this, senderKey, !AppPrefs.isChatWallpaperBlur(this, senderKey))
                applyChatWallpaper()
            }
            .setNegativeButton("Remove") { _, _ ->
                AppPrefs.setChatWallpaperUri(this, senderKey, null)
                applyChatWallpaper()
            }.show()
    }

    private fun openDateJumpPicker() {
        if (messages.isEmpty()) { Toast.makeText(this, "No messages", Toast.LENGTH_SHORT).show(); return }
        val cal = Calendar.getInstance()
        DatePickerDialog(this, { _, year, month, day ->
            val target = Calendar.getInstance().apply { set(year, month, day, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            val idx = messages.indexOfFirst { it.dateMillis >= target }
            if (idx >= 0) {
                (recycler.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(idx, 60)
                Toast.makeText(this, timeFmt.format(Date(messages[idx].dateMillis)), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "No messages on or after that date", Toast.LENGTH_SHORT).show()
            }
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun showChatOptionsMenu() {
        if (threadAddress.isEmpty()) return
        val pinned = AppPrefs.getPinnedKeys(this).contains(senderKey)
        val archived = AppPrefs.isArchived(this, senderKey)
        val blocked = AppPrefs.isBlocked(this, threadAddress)
        val locked = AppPrefs.isLocked(this, senderKey)
        val hidePrev = AppPrefs.isHidePreviewForSender(this, senderKey)
        val smsOnly = AppPrefs.isSmsOnlyForSender(this, senderKey)

        val options = arrayOf(
            if (pinned) "Unpin conversation" else "Pin conversation",
            if (archived) "Unarchive conversation" else "Archive conversation",
            "Assign to folder",
            "Chat wallpaper",
            if (locked) "Unlock conversation" else "Move to Locked Chats",
            if (hidePrev) "Show notification preview" else "Hide notification preview",
            if (smsOnly) "Disable SMS-only mode" else "Plain SMS-only mode",
            if (blocked) "Unblock sender" else "Block sender"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(tvTitle.text)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { val n = AppPrefs.togglePinned(this, senderKey); Toast.makeText(this, if (n) "Pinned" else "Unpinned", Toast.LENGTH_SHORT).show() }
                    1 -> { val n = AppPrefs.toggleArchived(this, senderKey); Toast.makeText(this, if (n) "Archived" else "Moved to Inbox", Toast.LENGTH_SHORT).show(); if (n) finish() }
                    2 -> showAssignFolderDialog()
                    3 -> {
                        if (!AppPrefs.getChatWallpaperUri(this, senderKey).isNullOrEmpty()) {
                            MaterialAlertDialogBuilder(this).setTitle("Wallpaper")
                                .setItems(arrayOf("Choose image", "Adjust opacity / blur / remove")) { _, w ->
                                    if (w == 0) wallpaperPicker.launch(arrayOf("image/*")) else showWallpaperTuneDialog()
                                }.show()
                        } else wallpaperPicker.launch(arrayOf("image/*"))
                    }
                    4 -> { val n = AppPrefs.toggleLocked(this, senderKey); Toast.makeText(this, if (n) "Locked" else "Unlocked", Toast.LENGTH_SHORT).show(); if (n) finish() }
                    5 -> { val n = AppPrefs.toggleHidePreviewForSender(this, senderKey); Toast.makeText(this, if (n) "Preview hidden" else "Preview shown", Toast.LENGTH_SHORT).show() }
                    6 -> { val n = AppPrefs.toggleSmsOnlyForSender(this, senderKey); Toast.makeText(this, if (n) "SMS-only enabled" else "SMS-only disabled", Toast.LENGTH_SHORT).show(); shouldAnimateBatch = false; bubbleAdapter.notifyDataSetChanged() }
                    7 -> { val n = AppPrefs.toggleBlocked(this, threadAddress); Toast.makeText(this, if (n) "Blocked" else "Unblocked", Toast.LENGTH_SHORT).show() }
                }
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showAssignFolderDialog() {
        val db = FoldersDb.get(this)
        val folders = db.getAllFolders()
        if (folders.isEmpty()) { Toast.makeText(this, "Create a folder from Inbox → Filters", Toast.LENGTH_SHORT).show(); return }
        val assigned = db.getFolderIdsForThread(senderKey)
        MaterialAlertDialogBuilder(this)
            .setTitle("Assign to Folders")
            .setMultiChoiceItems(folders.map { it.name }.toTypedArray(), folders.map { assigned.contains(it.id) }.toBooleanArray()) { _, w, c ->
                db.assignThread(senderKey, folders[w].id, c)
            }
            .setPositiveButton("Done") { _, _ -> Toast.makeText(this, "Updated", Toast.LENGTH_SHORT).show() }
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
            unknownBanner.visibility = View.GONE; return
        }
        val limit = AppPrefs.getUnknownPromptLimit(this)
        if (limit == 0 || AppPrefs.isUnknownDismissed(this, senderKey) || messages.size > limit) {
            unknownBanner.visibility = View.GONE; return
        }
        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        unknownBanner.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(Color.parseColor(if (isLight) "#EAECEF" else "#161920"))
            setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#20000000" else "#24FFFFFF"))
        }
        unknownText.text = "Unknown number · ${threadAddress.take(16)}"
        unknownText.setTextColor(Color.parseColor(if (isLight) "#334155" else "#C2C8D4"))
        unknownDismiss.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#475569" else "#9DA4B2"))
        unknownBanner.visibility = View.VISIBLE
    }

    private fun setupSwipeGestures() {
        bgSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = false
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x; val dy = e2.y - e1.y
                if (abs(dx) > 95f && abs(dx) > abs(dy) * 1.4f && abs(vx) > 180f) {
                    cycleTheme(if (dx < 0) 1 else -1); return true
                }
                return false
            }
        })
        metaSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = false
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x; val dy = e2.y - e1.y
                if (abs(dx) > 95f && abs(dx) > abs(dy) * 1.5f && abs(vx) > 220f) {
                    if (dx < 0 && !showSideMeta) { showSideMeta = true; recycler.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); shouldAnimateBatch = false; bubbleAdapter.notifyDataSetChanged(); return true }
                    if (dx > 0 && showSideMeta) { showSideMeta = false; recycler.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); shouldAnimateBatch = false; bubbleAdapter.notifyDataSetChanged(); return true }
                }
                return false
            }
        })
        topBar.setOnTouchListener { _, ev -> bgSwipeDetector.onTouchEvent(ev); false }
        recycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            private var startedOnEmpty = false
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) startedOnEmpty = rv.findChildViewUnder(e.x, e.y) == null
                if (startedOnEmpty) bgSwipeDetector.onTouchEvent(e) else metaSwipeDetector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun attachSwipeToReply() {
        val d = resources.displayMetrics.density
        val replyIconDrawable = ContextCompat.getDrawable(this, R.drawable.ic_reply)?.mutate()
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val pos = vh.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && pos < messages.size) startReplyTo(messages[pos])
                bubbleAdapter.notifyItemChanged(pos)
            }
            override fun onChildDraw(c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder, dX: Float, dY: Float, actionState: Int, isActive: Boolean) {
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX > 0f) {
                    val clamped = dX.coerceAtMost(72f * d)
                    replyIconDrawable?.let { icon ->
                        icon.setTint(accentColor())
                        val sz = (20 * d).toInt()
                        val top = vh.itemView.top + (vh.itemView.height - sz) / 2
                        icon.alpha = ((clamped / (60f * d)) * 255).toInt().coerceIn(0, 255)
                        icon.setBounds((14 * d).toInt(), top, (14 * d).toInt() + sz, top + sz)
                        icon.draw(c)
                    }
                    super.onChildDraw(c, rv, vh, clamped, dY, actionState, isActive)
                } else super.onChildDraw(c, rv, vh, dX, dY, actionState, isActive)
            }
        }).attachToRecyclerView(recycler)
    }

    private fun startReplyTo(item: SmsItem) {
        val snippet = item.body.replace("\n", " ").trim().take(54)
        replyPrefix = "> $snippet"
        replyText.text = "Reply: \"$snippet\""
        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        replyBar.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(Color.parseColor(if (isLight) "#EAECEF" else "#161920"))
            setStroke((0.8f * d).toInt().coerceAtLeast(1), accentColor())
        }
        replyIcon.imageTintList = ColorStateList.valueOf(accentColor())
        replyClose.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#1B2432" else "#DCE2EC"))
        replyText.setTextColor(Color.parseColor(if (isLight) "#1B2432" else "#DCE2EC"))
        replyBar.visibility = View.VISIBLE
        etMessage.requestFocus()
    }

    private fun clearReplyBanner() { replyPrefix = null; replyBar.visibility = View.GONE }

    private fun popAndShowFloatingMenu(item: SmsItem, anchor: View) {
        anchor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val d = resources.displayMetrics.density
        val isLight = AppPrefs.isLightTheme(themeMode)
        val accent = accentColor()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            chatRoot.setRenderEffect(RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP))
        }

        floatingCard.background = GradientDrawable().apply {
            cornerRadius = 18f * d
            setColor(Color.parseColor(if (isLight) "#FAFFFFFF" else "#F012151C"))
            setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#20000000" else "#33FFFFFF"))
        }
        floatPreview.text = item.body
        floatPreview.setTextColor(Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2"))

        floatEmojis.removeAllViews()
        val currentRxn = AppPrefs.getReaction(this, item.id)
        listOf("❤️", "👍", "😂", "😮", "🙏", "✓").forEach { emoji ->
            floatEmojis.addView(TextView(this).apply {
                text = emoji; textSize = 20f; gravity = Gravity.CENTER
                val sz = (38 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (4 * d).toInt() }
                if (emoji == currentRxn) background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(if (isLight) "#E2E8F0" else "#2A3446")) }
                setOnClickListener {
                    AppPrefs.setReaction(this@ChatActivity, item.id, if (emoji == currentRxn) null else emoji)
                    val idx = messages.indexOfFirst { it.id == item.id }
                    if (idx >= 0) bubbleAdapter.notifyItemChanged(idx)
                    dismissFloatingMenu()
                }
            })
        }

        floatActions.removeAllViews()
        val otp = SmsClassifier.extractOtp(item.body)
        val isStarred = AppPrefs.isStarred(this, item.id)
        val isFailed = item.type == Telephony.Sms.MESSAGE_TYPE_FAILED || item.status == Telephony.Sms.STATUS_FAILED
        val textCol = Color.parseColor(if (isLight) "#151E2B" else "#E2E6ED")
        val addAction: (String, Int, () -> Unit) -> Unit = { label, col, onClick ->
            floatActions.addView(TextView(this).apply {
                text = label; textSize = 14f; setTextColor(col)
                typeface = AppPrefs.resolveTypeface(this@ChatActivity)
                setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
                setOnClickListener { dismissFloatingMenu(); onClick() }
            })
        }
        if (isFailed) {
            addAction("Retry sending", accent) { etMessage.setText(item.body); sendCurrentMessage("") }
        }
        addAction("Select & copy part of text", accent) { showPartialCopyDialog(item.body) }
        if (otp != null) addAction("Copy code ($otp)", Color.parseColor("#C8B698")) { copyText("OTP", otp, "Copied $otp") }
        addAction("Copy entire message", textCol) { copyText("SMS", item.body, "Copied") }
        addAction("Forward message", textCol) {
            startActivity(Intent(this, ChatActivity::class.java).apply { putExtra(EXTRA_BODY, item.body) })
        }
        addAction(if (isStarred) "Remove star" else "Star message", textCol) {
            val n = AppPrefs.toggleStarred(this, item.id)
            Toast.makeText(this, if (n) "Starred" else "Unstarred", Toast.LENGTH_SHORT).show()
            shouldAnimateBatch = false; bubbleAdapter.notifyDataSetChanged()
        }
        addAction("Reply", textCol) { startReplyTo(item) }
        addAction("Remind me in 1 hour", textCol) {
            MessageReminderReceiver.schedule(this, item.address, tvTitle.text.toString(), item.body, 3_600_000L)
            Toast.makeText(this, "Reminder set for 1 hour", Toast.LENGTH_SHORT).show()
        }
        addAction("Delete message", Color.parseColor("#D9777F")) { deleteSingleMessage(item) }

        floatingOverlay.visibility = View.VISIBLE
        floatingOverlay.alpha = 0f
        floatingCard.scaleX = 0.94f; floatingCard.scaleY = 0.94f
        floatingOverlay.animate().alpha(1f).setDuration(140L).start()
        floatingCard.animate().scaleX(1f).scaleY(1f).setInterpolator(DecelerateInterpolator(1.6f)).setDuration(180L).start()
    }

    private fun dismissFloatingMenu() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) chatRoot.setRenderEffect(null)
        floatingOverlay.animate().alpha(0f).setDuration(110L).withEndAction { floatingOverlay.visibility = View.GONE }.start()
    }

    private fun showPartialCopyDialog(body: String) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val tv = TextView(this).apply { text = body; textSize = 15f; setTextIsSelectable(true); setPadding(pad, pad / 2, pad, pad / 2) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Select Text")
            .setMessage("Long-press to highlight and copy a snippet.")
            .setView(tv)
            .setPositiveButton("Done", null).show()
    }

    private fun copyText(label: String, text: String, toast: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, toast, Toast.LENGTH_SHORT).show()
    }

    /** Long-press Send: Schedule SMS + subtle send effects. */
    private fun showSendOptionsMenu() {
        val items = mutableListOf("Schedule SMS for later")
        if (FeatureFlags.MESSAGE_EFFECTS && !isReduceMotion()) {
            items.add("Send with Confetti")
            items.add("Send with Slam")
            items.add("Send with Invisible Ink")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Send Options")
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showSchedulePicker()
                    1 -> sendCurrentMessage(EFFECT_CONFETTI)
                    2 -> sendCurrentMessage(EFFECT_SLAM)
                    3 -> sendCurrentMessage(EFFECT_INK)
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showSchedulePicker() {
        val to = if (threadAddress.isEmpty()) etRecipient.text.toString().trim() else threadAddress
        val body = etMessage.text.toString().trim()
        if (to.isEmpty() || body.isEmpty()) { Toast.makeText(this, "Enter recipient and message first", Toast.LENGTH_SHORT).show(); return }
        val cal = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, day ->
            TimePickerDialog(this, { _, h, min ->
                val target = Calendar.getInstance().apply { set(y, m, day, h, min, 0); set(Calendar.MILLISECOND, 0) }
                if (target.timeInMillis <= System.currentTimeMillis() + 5000L) {
                    Toast.makeText(this, "Pick a future time", Toast.LENGTH_SHORT).show()
                } else {
                    val id = (System.currentTimeMillis() % 100_000L).toInt().coerceAtLeast(1)
                    ScheduledSmsReceiver.schedule(this, ScheduledSms(id, to, body, target.timeInMillis, selectedSubId))
                    etMessage.text?.clear()
                    AppPrefs.clearDraft(this, senderKey)
                    Toast.makeText(this, "Scheduled for ${timeFmt.format(target.time)}", Toast.LENGTH_LONG).show()
                }
            }, cal.get(Calendar.HOUR_OF_DAY), (cal.get(Calendar.MINUTE) + 5).coerceAtMost(59), true).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun showAttachSheet() {
        val items = arrayOf(
            "Quick Reply template",
            "Create Note card",
            "Create Poll card",
            "Format: Bold (**text**)",
            "Format: Italic (*text*)",
            "Format: Strikethrough (~~text~~)",
            "Format: Monospace (`code`)",
            "Format: Bullet list (- item)",
            "Voice dictation"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Compose")
            .setItems(items) { _, w ->
                when (w) {
                    0 -> showTemplatesPicker()
                    1 -> showCreateNoteDialog()
                    2 -> showCreatePollDialog()
                    3 -> insertSnippet("**text**")
                    4 -> insertSnippet("*text*")
                    5 -> insertSnippet("~~text~~")
                    6 -> insertSnippet("`code`")
                    7 -> insertSnippet("\n- item")
                    8 -> launchVoiceDictation()
                }
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showTemplatesPicker() {
        val list = AppPrefs.getTemplates(this)
        MaterialAlertDialogBuilder(this)
            .setTitle("Quick Replies")
            .setItems(list.toTypedArray()) { _, w -> insertSnippet(list[w]) }
            .setNegativeButton("Close", null).show()
    }

    private fun insertSnippet(snippet: String) {
        val cur = etMessage.text?.toString().orEmpty()
        val next = if (cur.isEmpty() || cur.endsWith(" ") || snippet.startsWith("\n")) cur + snippet else "$cur $snippet"
        etMessage.setText(next); etMessage.setSelection(next.length)
    }

    private fun showVoiceOptionsSheet() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Voice")
            .setItems(arrayOf("Voice dictation", "Quick Reply template", "Nearby Walkie-Talkie")) { _, w ->
                when (w) {
                    0 -> launchVoiceDictation()
                    1 -> showTemplatesPicker()
                    2 -> startActivity(Intent(this, WalkieTalkieActivity::class.java))
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun launchVoiceDictation() {
        try {
            voiceDictationLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your message")
            })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Voice dictation unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCreateNoteDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val etTitle = EditText(this).apply { hint = "Note title" }
        val etBody = EditText(this).apply { hint = "Note details"; minLines = 3 }
        wrap.addView(etTitle); wrap.addView(etBody)
        MaterialAlertDialogBuilder(this).setTitle("Note Card").setView(wrap)
            .setPositiveButton("Send") { _, _ ->
                val body = etBody.text?.toString()?.trim().orEmpty()
                if (body.isNotEmpty()) {
                    etMessage.setText("$NOTE_PREFIX${etTitle.text?.toString()?.trim().orEmpty().ifEmpty { "Note" }}\n$body")
                    sendCurrentMessage("")
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showCreatePollDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val etQ = EditText(this).apply { hint = "Question" }
        val etO1 = EditText(this).apply { hint = "Option 1" }
        val etO2 = EditText(this).apply { hint = "Option 2" }
        val etO3 = EditText(this).apply { hint = "Option 3 (optional)" }
        wrap.addView(etQ); wrap.addView(etO1); wrap.addView(etO2); wrap.addView(etO3)
        MaterialAlertDialogBuilder(this).setTitle("Poll Card").setView(wrap)
            .setPositiveButton("Send") { _, _ ->
                val q = etQ.text?.toString()?.trim().orEmpty()
                val opts = listOf(etO1, etO2, etO3).map { it.text?.toString()?.trim().orEmpty() }.filter { it.isNotEmpty() }
                if (q.isNotEmpty() && opts.size >= 2) {
                    etMessage.setText("$POLL_PREFIX$q|${opts.joinToString("|")}")
                    sendCurrentMessage("")
                } else Toast.makeText(this, "Enter a question and 2+ options", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun handleLinkTap(rawUrl: String, item: SmsItem) {
        val safeUrl = LinkSafety.normalizeUrl(rawUrl)
        if (!AppPrefs.isLinkProtectionEnabled(this)) { openExternalUrl(safeUrl); return }
        val risk = LinkSafety.assess(rawUrl, item.address, item.body, isKnownContact)
        val badge = when (risk.level) {
            LinkSafety.RiskLevel.HIGH -> "High Risk Link"
            LinkSafety.RiskLevel.MEDIUM -> "Verify Link"
            LinkSafety.RiskLevel.LOW -> "External Link"
        }
        val reasonsText = if (risk.reasons.isEmpty()) "No obvious scam markers." else risk.reasons.joinToString("\n") { "• $it" }
        MaterialAlertDialogBuilder(this)
            .setTitle("$badge — ${risk.domain}")
            .setMessage("Pause before opening:\n\n$safeUrl\n\n$reasonsText")
            .setPositiveButton("Cancel", null)
            .setNegativeButton("Open anyway") { _, _ -> openExternalUrl(safeUrl) }.show()
    }

    private fun openExternalUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show()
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
        val d = resources.displayMetrics.density
        themeToast.text = "${info.label}  ·  ${AppPrefs.themeIndexDisplay(themeMode)}"
        themeToast.setTextColor(Color.parseColor(if (info.isLight) "#151E2B" else "#ECEEF2"))
        themeToast.background = GradientDrawable().apply {
            cornerRadius = 18f * d
            setColor(Color.parseColor(if (info.isLight) "#F2FFFFFF" else "#E6111419"))
            setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor(if (info.isLight) "#22000000" else "#33FFFFFF"))
        }
        themeToast.visibility = View.VISIBLE
        themeToast.animate().cancel()
        themeToast.translationY = -8f; themeToast.alpha = 0f
        themeToast.animate().alpha(1f).translationY(0f).setDuration(180L).start()
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.postDelayed(toastHideRunnable, 1200L)
    }

    private fun applyThemeMode(animate: Boolean) {
        val d = resources.displayMetrics.density
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val isCosmic = info.isCosmic
        val accent = Color.parseColor(info.accentHex)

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
            outerFrame.setBackgroundColor(
                when (themeMode) {
                    AppPrefs.THEME_SILVER -> Color.parseColor("#F4F5F7")
                    AppPrefs.THEME_GRAPHITE -> Color.parseColor("#111418")
                    else -> Color.BLACK
                }
            )
            for (i in 0 until recycler.childCount) recycler.getChildAt(i)?.translationY = 0f
        }

        topBar.setBackgroundColor(
            when {
                isLight -> Color.parseColor("#F5F4F5F7")
                themeMode == AppPrefs.THEME_GRAPHITE -> Color.parseColor("#EE14181D")
                else -> Color.parseColor("#E60B0D11")
            }
        )
        val titleCol = Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2")
        val subCol = Color.parseColor(if (isLight) "#647080" else "#8D94A1")
        tvTitle.setTextColor(titleCol)
        tvSub.setTextColor(subCol)
        btnBack.imageTintList = ColorStateList.valueOf(titleCol)
        btnAttach.imageTintList = ColorStateList.valueOf(subCol)
        btnVoice.imageTintList = ColorStateList.valueOf(subCol)
        btnDate.setTextColor(accent)
        btnOptions.setTextColor(titleCol)

        val pillBg = Color.parseColor(if (isLight) "#FFFFFF" else "#141820")
        val pillStroke = Color.parseColor(if (isLight) "#1F000000" else "#26FFFFFF")
        etMessage.background = GradientDrawable().apply { cornerRadius = 22f * d; setColor(pillBg); setStroke((0.8f * d).toInt().coerceAtLeast(1), pillStroke) }
        etMessage.setTextColor(titleCol); etMessage.setHintTextColor(subCol)
        recipientRow.background = GradientDrawable().apply { cornerRadius = 22f * d; setColor(pillBg); setStroke((0.8f * d).toInt().coerceAtLeast(1), pillStroke) }
        etRecipient.setTextColor(titleCol); etRecipient.setHintTextColor(subCol)
        btnSend.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
        btnSend.imageTintList = ColorStateList.valueOf(Color.parseColor(if (isLight) "#FFFFFF" else "#0A0E14"))

        shouldAnimateBatch = false
        bubbleAdapter.notifyDataSetChanged()
    }

    private fun setupDualSimSelector() {
        val sims = SmsRepository.getActiveSims(this)
        if (sims.size < 2) { simGroup.visibility = View.GONE; selectedSubId = sims.firstOrNull()?.subscriptionId; return }
        simGroup.visibility = View.VISIBLE; simGroup.removeAllViews()
        val savedSub = AppPrefs.getDefaultSimSubId(this)
        val defaultIdx = sims.indexOfFirst { it.subscriptionId == savedSub }.coerceAtLeast(0)
        selectedSubId = sims[defaultIdx].subscriptionId
        sims.forEachIndexed { idx, sim ->
            simGroup.addView(Chip(this).apply {
                id = View.generateViewId(); text = sim.label; isCheckable = true; isChecked = idx == defaultIdx
                chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.chip_bg_selector)
                setTextColor(ContextCompat.getColorStateList(context, R.color.chip_text_selector))
                chipStrokeWidth = 0f; setEnsureMinTouchTargetSize(false); textSize = 11.5f
                setOnClickListener { selectedSubId = sim.subscriptionId }
            })
        }
    }

    override fun onResume() {
        super.onResume()
        applyComposePrefs()
        applyChatWallpaper()
        val latest = AppPrefs.getThemeMode(this)
        if (latest != themeMode) { themeMode = latest; applyThemeMode(animate = false) }
        else if (AppPrefs.isCosmicTheme(themeMode)) { galaxyView.resumeAnimation(); floatHandler.removeCallbacks(bubbleFloatRunnable); floatHandler.post(bubbleFloatRunnable) }
    }

    override fun onPause() {
        super.onPause()
        // Auto-save unsent draft cleanly
        if (!messageSentJustNow && senderKey.isNotEmpty()) {
            AppPrefs.saveDraft(this, senderKey, etMessage.text?.toString().orEmpty())
        }
        messageSentJustNow = false
        floatHandler.removeCallbacks(bubbleFloatRunnable)
        galaxyView.pauseAnimation()
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingSendRunnable?.let { floatHandler.removeCallbacks(it) }
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.removeCallbacks(bubbleFloatRunnable)
        executor.shutdownNow()
    }

    private fun styleHeaderForAddress(addr: String) {
        val display = SmsRepository.resolveContactName(this, addr)
        isKnownContact = display != addr && display.isNotBlank()
        tvTitle.text = display
        val isLight = AppPrefs.isLightTheme(themeMode)
        tvAvatar.text = display.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        tvAvatar.setTextColor(Color.parseColor(if (isLight) "#1F2C3D" else "#C6D3E5"))
        tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (isLight) "#E5E9F0" else "#1E2530"))
            setStroke((0.8f * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#18000000" else "#26FFFFFF"))
        }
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
            val unreadIds = loaded.filter { !it.isRead && !it.isMms && it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }.map { it.id }
            if (unreadIds.isNotEmpty()) SmsRepository.markMessagesRead(contentResolver, unreadIds)
            SmsWidgetProvider.refreshAll(this)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val prevLast = latestMessageId
                messages = loaded
                latestMessageId = loaded.lastOrNull()?.id
                val smsOnlyTag = if (AppPrefs.isSmsOnlyForSender(this, senderKey)) " · SMS only" else ""
                tvSub.text = "${loaded.size} message${if (loaded.size == 1) "" else "s"}$smsOnlyTag"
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
        val sig = AppPrefs.getSmsSignature(this)
        val bodyWithSig = if (sig.isNotEmpty() && !rawBody.endsWith(sig) && !rawBody.startsWith(NOTE_PREFIX) && !rawBody.startsWith(POLL_PREFIX)) {
            "$rawBody\n$sig"
        } else rawBody
        val prepared = if (smsOnly) RichTextFormatter.stripFormatting(bodyWithSig) else {
            val withEffect = if (effectPrefix.isNotEmpty() && !bodyWithSig.startsWith(effectPrefix)) "$effectPrefix$bodyWithSig" else bodyWithSig
            if (replyPrefix != null) "$replyPrefix\n$withEffect" else withEffect
        }

        val delaySec = AppPrefs.getSendDelaySeconds(this)
        if (delaySec > 0) {
            pendingSendRunnable?.let { floatHandler.removeCallbacks(it) }
            val restoreText = rawBody
            messageSentJustNow = true
            etMessage.text?.clear()
            AppPrefs.clearDraft(this, key)
            clearReplyBanner()
            val run = Runnable {
                pendingSendRunnable = null
                executeSmsSend(to, key, prepared, effectPrefix)
            }
            pendingSendRunnable = run
            floatHandler.postDelayed(run, delaySec * 1000L)
            Snackbar.make(chatRoot, "Sending in ${delaySec}s…", delaySec * 1000)
                .setAction("UNDO") {
                    pendingSendRunnable?.let { floatHandler.removeCallbacks(it) }
                    pendingSendRunnable = null
                    messageSentJustNow = false
                    etMessage.setText(restoreText)
                    etMessage.setSelection(restoreText.length)
                    Toast.makeText(this, "Send canceled", Toast.LENGTH_SHORT).show()
                }
                .show()
            return
        }
        executeSmsSend(to, key, prepared, effectPrefix)
    }

    private fun executeSmsSend(to: String, key: String, prepared: String, effectPrefix: String) {
        btnSend.isEnabled = false
        executor.execute {
            val res = SmsRepository.sendSms(this, to, prepared, selectedSubId)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnSend.isEnabled = true
                if (res.success) {
                    messageSentJustNow = true
                    if (pendingSendRunnable == null && etMessage.text?.isNotEmpty() == true) {
                        etMessage.text?.clear()
                    }
                    AppPrefs.clearDraft(this, key)
                    clearReplyBanner()
                    if (threadAddress.isEmpty()) {
                        threadAddress = to
                        senderKey = key
                        styleHeaderForAddress(to)
                    }
                    if (!isReduceMotion() && effectPrefix == EFFECT_CONFETTI) galaxyView.triggerBurst()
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
            .setPositiveButton("Delete") { _, _ ->
                executor.execute {
                    val res = SmsRepository.deleteMessages(contentResolver, ids)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, "Deleted ${res.deletedCount}", Toast.LENGTH_SHORT).show()
                        if (res.deletedCount > 0) finish()
                    }
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private inner class BubbleAdapter(
        private val onTap: (SmsItem, View) -> Unit,
        private val onLongClick: (SmsItem, View) -> Unit
    ) : RecyclerView.Adapter<BubbleAdapter.VH>() {

        private var data: List<SmsItem> = emptyList()
        private val animatedIds = HashSet<String>()

        fun submit(list: List<SmsItem>, animateAll: Boolean) {
            data = list; if (animateAll) animatedIds.clear(); notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_chat_bubble, parent, false))

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = data[position]
            val d = holder.itemView.resources.displayMetrics.density
            val isSent = item.type == Telephony.Sms.MESSAGE_TYPE_SENT || item.type == Telephony.Sms.MESSAGE_TYPE_FAILED
            val isFailed = item.type == Telephony.Sms.MESSAGE_TYPE_FAILED || item.status == Telephony.Sms.STATUS_FAILED
            val info = AppPrefs.themeInfo(themeMode)
            val isLight = info.isLight
            val accent = Color.parseColor(info.accentHex)
            val isStarred = AppPrefs.isStarred(holder.itemView.context, item.id)
            val smsOnly = AppPrefs.isSmsOnlyForSender(holder.itemView.context, senderKey)

            holder.alignRow.gravity = if (isSent) Gravity.END else Gravity.START
            val lp = holder.wrap.layoutParams as LinearLayout.LayoutParams
            lp.marginStart = if (isSent) (52 * d).toInt() else 0
            lp.marginEnd = if (isSent) 0 else (52 * d).toInt()
            holder.wrap.layoutParams = lp

            val isNote = !smsOnly && item.body.startsWith(NOTE_PREFIX)
            val isPoll = !smsOnly && FeatureFlags.IN_CHAT_POLLS && item.body.startsWith(POLL_PREFIX)
            val isInk = !smsOnly && item.body.startsWith(EFFECT_INK) && !revealedInkIds.contains(item.id)
            val isSlam = !smsOnly && item.body.startsWith(EFFECT_SLAM)
            val cleanRaw = item.body.removePrefix(EFFECT_CONFETTI).removePrefix(EFFECT_SLAM).removePrefix(EFFECT_INK)

            val noteTitle: String?
            val displayBody: String
            when {
                isNote -> {
                    val stripped = cleanRaw.removePrefix(NOTE_PREFIX)
                    val nl = stripped.indexOf('\n')
                    noteTitle = if (nl >= 0) stripped.substring(0, nl).ifBlank { "NOTE" } else "NOTE"
                    displayBody = if (nl >= 0) stripped.substring(nl + 1).trim() else stripped
                }
                isPoll -> {
                    val parts = cleanRaw.removePrefix(POLL_PREFIX).split("|").map { it.trim() }.filter { it.isNotEmpty() }
                    noteTitle = "POLL"
                    val vote = AppPrefs.getPollVote(holder.itemView.context, item.id)
                    displayBody = (parts.firstOrNull() ?: "Poll") + "\n" + parts.drop(1).mapIndexed { idx, o ->
                        if (idx == vote) "●  $o  (selected)" else "○  $o"
                    }.joinToString("\n")
                }
                isInk -> {
                    noteTitle = "HIDDEN MESSAGE"
                    displayBody = "Tap to reveal"
                }
                else -> { noteTitle = null; displayBody = cleanRaw }
            }

            // Refined rounded-rectangle bubbles (14dp + subtle 4dp tail)
            val big = 14f * d
            val tail = 4f * d
            val radii = if (isSent) floatArrayOf(big, big, big, big, tail, tail, big, big) else floatArrayOf(big, big, big, big, big, big, tail, tail)
            holder.box.background = GradientDrawable().apply {
                cornerRadii = radii
                when {
                    isFailed -> {
                        setColor(Color.parseColor(if (isLight) "#FBECEE" else "#2B1619"))
                        setStroke((0.9f * d).toInt().coerceAtLeast(1), Color.parseColor("#D9777F"))
                    }
                    isNote -> {
                        setColor(Color.parseColor(if (isLight) "#F7F4ED" else "#1A1916"))
                        setStroke((0.9f * d).toInt().coerceAtLeast(1), Color.parseColor("#88C8B698"))
                    }
                    isPoll -> {
                        setColor(Color.parseColor(if (isLight) "#EEF1F6" else "#151B26"))
                        setStroke((0.9f * d).toInt().coerceAtLeast(1), accent)
                    }
                    isInk -> {
                        setColor(Color.parseColor(if (isLight) "#E5E8EE" else "#191E26"))
                        setStroke((0.9f * d).toInt().coerceAtLeast(1), accent)
                    }
                    isSent -> {
                        val sentBg = when {
                            isLight -> Color.parseColor("#1D2D44")
                            themeMode == AppPrefs.THEME_GRAPHITE -> Color.parseColor("#2A2620")
                            themeMode == AppPrefs.THEME_PINE -> Color.parseColor("#182926")
                            else -> Color.parseColor("#1B283B")
                        }
                        setColor(sentBg)
                        setStroke((0.75f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#10000000" else "#26FFFFFF"))
                    }
                    else -> {
                        val recvBg = if (isLight) Color.WHITE else Color.parseColor("#13161C")
                        setColor(recvBg)
                        setStroke((0.75f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#16000000" else "#1FFFFFFF"))
                    }
                }
            }

            if (noteTitle != null) {
                holder.noteHeader.visibility = View.VISIBLE
                holder.noteTitle.text = noteTitle.uppercase(Locale.ROOT)
                holder.noteTitle.setTextColor(accent)
                holder.noteIcon.imageTintList = ColorStateList.valueOf(accent)
            } else {
                holder.noteHeader.visibility = View.GONE
            }

            val txtColor = when {
                isSent && isLight -> Color.parseColor("#F5F7FA")
                isLight -> Color.parseColor("#18202C")
                else -> Color.parseColor("#E6E9EF")
            }

            val spannable: SpannableStringBuilder = if (!smsOnly && !isInk && FeatureFlags.RICH_TEXT_MARKDOWN) {
                RichTextFormatter.formatToSpannable(displayBody, if (isLight) 0x1A000000 else 0x26FFFFFF)
            } else {
                SpannableStringBuilder(displayBody)
            }

            if (!isInk && !isPoll) {
                val plain = spannable.toString()
                val linkMatches = LinkSafety.URL_REGEX.findAll(plain).toList()
                if (linkMatches.isNotEmpty()) {
                    val linkCol = if (isSent && isLight) Color.parseColor("#BDD0EB") else accent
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
                } else holder.text.movementMethod = null
            } else holder.text.movementMethod = null

            if (FeatureFlags.WALLPAPERS_AND_FONTS) AppPrefs.applyGlobalFont(holder.text, holder.itemView.context)
            holder.text.text = spannable
            holder.text.setTextColor(txtColor)
            val starPrefix = if (isStarred) "Starred · " else ""
            holder.time.text = "$starPrefix${timeFmt.format(Date(item.dateMillis))}"
            holder.time.setTextColor(txtColor)
            holder.time.alpha = 0.56f

            // Compact corner read-receipt ring
            if (isSent) {
                holder.receipt.visibility = View.VISIBLE
                val (symbol, filled, ringColor) = when {
                    isFailed -> Triple("!", true, Color.parseColor("#D9777F"))
                    item.status == Telephony.Sms.STATUS_PENDING -> Triple("…", false, accent)
                    item.status == Telephony.Sms.STATUS_COMPLETE && item.isRead -> Triple("✓✓", true, accent)
                    item.status == Telephony.Sms.STATUS_COMPLETE -> Triple("✓✓", false, accent)
                    else -> Triple("✓", false, accent)
                }
                holder.receipt.text = symbol
                holder.receipt.setTextColor(if (filled) Color.parseColor("#0A0E14") else Color.parseColor(if (isLight) "#1B2432" else "#DCE2EC"))
                holder.receipt.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (filled) ringColor else Color.parseColor(if (isLight) "#FFFFFF" else "#111419"))
                    setStroke((1.1f * d).toInt().coerceAtLeast(1), ringColor)
                }
            } else {
                holder.receipt.visibility = View.GONE
            }

            if (showSideMeta) {
                holder.sideMeta.visibility = View.VISIBLE
                holder.sideTime.text = shortTimeFmt.format(Date(item.dateMillis))
                holder.sideTime.setTextColor(Color.parseColor(if (isLight) "#5B6573" else "#9DA4B2"))
                holder.sideStatus.text = if (smsOnly) "SMS only" else "SMS"
                holder.sideLock.imageTintList = ColorStateList.valueOf(Color.parseColor("#7D8492"))
            } else {
                holder.sideMeta.visibility = View.GONE
            }

            val rxn = AppPrefs.getReaction(holder.itemView.context, item.id)
            if (rxn != null) {
                holder.reaction.text = rxn
                holder.reaction.background = GradientDrawable().apply {
                    cornerRadius = 10f * d
                    setColor(Color.parseColor(if (isLight) "#FFFFFF" else "#181C24"))
                    setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#22000000" else "#33FFFFFF"))
                }
                holder.reaction.visibility = View.VISIBLE
            } else holder.reaction.visibility = View.GONE

            // Calm, refined entrance glide (zero cartoonish bounce)
            if (shouldAnimateBatch && !isReduceMotion() && AppPrefs.isChatAnimationsEnabled(holder.itemView.context) &&
                !animatedIds.contains(item.id) && position >= (data.size - 10).coerceAtLeast(0)) {
                animatedIds.add(item.id)
                val fromBottom = (data.lastIndex - position).coerceIn(0, 9)
                holder.box.alpha = 0f
                if (isSlam) {
                    holder.box.scaleX = 1.35f; holder.box.scaleY = 1.35f; holder.box.translationY = 0f
                    holder.box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260L).setInterpolator(OvershootInterpolator(1.25f)).start()
                } else {
                    holder.box.scaleX = 1f; holder.box.scaleY = 1f
                    holder.box.translationY = 12f * d
                    holder.box.animate().alpha(1f).translationY(0f).setStartDelay(fromBottom * 28L)
                        .setDuration(240L).setInterpolator(DecelerateInterpolator(1.8f)).start()
                }
            } else {
                holder.box.animate().cancel()
                holder.box.alpha = 1f; holder.box.scaleX = 1f; holder.box.scaleY = 1f
                holder.box.translationX = 0f; holder.box.translationY = 0f
            }

            val mediaUriStr = item.mediaUri
            val isImageMms = item.isMms && !mediaUriStr.isNullOrEmpty() && item.mediaMimeType?.startsWith("image/") == true
            if (isImageMms && mediaUriStr != null) {
                holder.mediaImage.visibility = View.VISIBLE
                holder.mediaImage.tag = mediaUriStr
                val cached = mmsThumbCache[mediaUriStr]
                if (cached != null) {
                    holder.mediaImage.setImageBitmap(cached)
                } else {
                    holder.mediaImage.setImageDrawable(null)
                    executor.execute {
                        val bmp = MmsReader.decodeThumbnail(contentResolver, mediaUriStr, maxSizePx = 560)
                        if (bmp != null) {
                            mmsThumbCache[mediaUriStr] = bmp
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed && holder.mediaImage.tag == mediaUriStr) {
                                    holder.mediaImage.setImageBitmap(bmp)
                                }
                            }
                        }
                    }
                }
                holder.mediaImage.setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(mediaUriStr), item.mediaMimeType ?: "image/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    } catch (_: Exception) {
                        Toast.makeText(this@ChatActivity, "No viewer app found", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                holder.mediaImage.visibility = View.GONE
                holder.mediaImage.setImageDrawable(null)
                holder.mediaImage.setOnClickListener(null)
            }

            holder.box.setOnClickListener {
                when {
                    isInk -> { revealedInkIds.add(item.id); notifyItemChanged(position) }
                    isPoll -> {
                        val parts = cleanRaw.removePrefix(POLL_PREFIX).split("|").map { it.trim() }.filter { it.isNotEmpty() }
                        val opts = parts.drop(1).toTypedArray()
                        if (opts.isNotEmpty()) {
                            MaterialAlertDialogBuilder(this@ChatActivity).setTitle(parts.firstOrNull() ?: "Poll")
                                .setItems(opts) { _, w -> AppPrefs.setPollVote(this@ChatActivity, item.id, w); notifyItemChanged(position) }
                                .setNegativeButton("Close", null).show()
                        }
                    }
                    else -> onTap(item, holder.wrap)
                }
            }
            holder.box.setOnLongClickListener { onLongClick(item, holder.wrap); true }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val alignRow: LinearLayout = v.findViewById(R.id.bubble_align_row)
            val wrap: FrameLayout = v.findViewById(R.id.bubble_wrap)
            val box: LinearLayout = v.findViewById(R.id.bubble_box)
            val noteHeader: LinearLayout = v.findViewById(R.id.bubble_note_header)
            val noteIcon: ImageView = v.findViewById(R.id.bubble_note_icon)
            val noteTitle: TextView = v.findViewById(R.id.bubble_note_title)
            val mediaImage: ImageView = v.findViewById(R.id.bubble_media_image)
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
