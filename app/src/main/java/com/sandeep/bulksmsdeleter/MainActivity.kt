package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.provider.Telephony
import android.view.inputmethod.InputMethodManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var rootLayout: FrameLayout
    private lateinit var galaxyView: SpaceGalaxyView
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var lastShakeMs = 0L
    private var lastAccelMag = SensorManager.GRAVITY_EARTH
    private var isScrambling = false
    private var isSwiping = false

    private val floatHandler = Handler(Looper.getMainLooper())
    private val toastHideRunnable = Runnable {
        tvThemeToast.animate().alpha(0f).translationY(-10f).setDuration(260L).withEndAction {
            tvThemeToast.visibility = View.GONE
        }.start()
    }
    private val floatRunnable = object : Runnable {
        override fun run() {
            if (AppPrefs.isCosmicTheme(themeMode) && AppPrefs.isFloatingCardsEnabled(this@MainActivity) &&
                !isScrambling && !isSwiping && !isBusy) {
                val t = SystemClock.uptimeMillis() / 1000f
                val density = resources.displayMetrics.density
                for (i in 0 until recyclerSms.childCount) {
                    val v = recyclerSms.getChildAt(i) ?: continue
                    val phase = i * 1.15f
                    v.translationY = sin(t * 1.35f + phase) * 5.2f * density
                    v.translationX = sin(t * 0.85f + phase * 0.7f) * 2.4f * density
                    v.rotation = sin(t * 0.95f + phase) * 1.25f
                }
            }
            floatHandler.postDelayed(this, 33L)
        }
    }

    private lateinit var bgSwipeDetector: GestureDetector
    private lateinit var topContainer: FrameLayout
    private lateinit var titleStrip: LinearLayout
    private lateinit var headerSearch: LinearLayout
    private lateinit var headerSelection: LinearLayout
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var btnWalkie: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnSwitchDefault: ImageButton
    private lateinit var btnAi: ImageButton
    private lateinit var btnHelp: ImageButton
    private lateinit var btnSelClose: ImageButton
    private lateinit var tvSelCount: TextView
    private lateinit var btnSelAll: ImageButton
    private lateinit var btnSelDelete: ImageButton
    private lateinit var tvTitleMain: TextView
    private lateinit var tvSubtitleMeta: TextView
    private lateinit var tvThemeToast: TextView
    private lateinit var chipToggleFilters: Chip
    private lateinit var panelFilters: MaterialCardView
    private lateinit var chipGroupSenders: Chip
    private lateinit var chipQuickClean: Chip
    private lateinit var chipTheme: Chip
    private lateinit var btnResetFilters: TextView

    private lateinit var cardSetup: MaterialCardView
    private lateinit var tvSetupTitle: TextView
    private lateinit var tvSetupDesc: TextView
    private lateinit var btnSetupPrimary: MaterialButton
    private lateinit var btnSetupSettings: MaterialButton

    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var chipGroupAge: ChipGroup
    private lateinit var recyclerPinned: RecyclerView
    private lateinit var pinnedAdapter: PinnedAvatarAdapter
    private lateinit var recyclerSms: RecyclerView
    private lateinit var layoutLoading: LinearLayout
    private lateinit var tvLoading: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var fabPair: LinearLayout
    private lateinit var btnFabSearch: MaterialButton
    private lateinit var fabPairDivider: View
    private lateinit var fabAction: ExtendedFloatingActionButton

    private lateinit var adapter: SmsAdapter
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var allSms: List<SmsItem> = emptyList()
    private var displayedRows: List<SmsRow> = emptyList()
    private val selectedIds = linkedSetOf<String>()

    private var activeCategory = SmsClassifier.CAT_ALL
    private var activeGranularFilter: String? = null // "LINKS", "FILES", "STARRED"
    private var activeFolderId: Long? = null
    private var activeMinAgeDays = 0
    private var groupBySender = true // Default to conversation threads (one card per number)
    private var themeMode = AppPrefs.THEME_GALAXY
    private var isBusy = false
    private var autoPrompted = false
    private var appUnlockedThisSession = false
    private var hadLoadedOnce = false
    private var autoCleanOtpDone = false
    private var pendingBackupPassphrase: String? = null

    private val lockedChatsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) showLockedChatsDialog()
        }

    private val backupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pass = pendingBackupPassphrase
            pendingBackupPassphrase = null
            if (uri == null || pass.isNullOrEmpty()) return@registerForActivityResult
            writeEncryptedBackup(uri, pass)
        }

    private val ageOptions = listOf(
        0 to "Any time",
        7 to "> 7d",
        30 to "> 30d",
        90 to "> 90d",
        365 to "> 1y"
    )

    private val unlockLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                appUnlockedThisSession = true
                proceedAfterUnlock()
            } else {
                Toast.makeText(this, "Unlock required to open SMS", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            updateSetupCard()
            if (hasSmsPermissions()) {
                loadSmsMessages()
                if (!isDefaultSmsApp()) requestDefaultSmsRole()
            } else {
                showPermissionHelpHint()
                renderEmptyState()
            }
        }

    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateSetupCard()
            if (isDefaultSmsApp()) {
                Toast.makeText(this, "Default SMS enabled", Toast.LENGTH_SHORT).show()
                if (hasSmsPermissions() && allSms.isEmpty()) loadSmsMessages()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        if (!AppSecurity.isPackageNameValid(this)) {
            Toast.makeText(this, "Warning: App package verification failed", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        autoPrompted = savedInstanceState?.getBoolean(KEY_AUTO_PROMPTED, false) ?: false
        groupBySender = savedInstanceState?.getBoolean(KEY_GROUP_SENDERS, true) ?: true
        themeMode = AppPrefs.getThemeMode(this)

        bindViews()
        applyWindowInsets()
        setupHeaderActions()
        setupFilterDrawer()
        setupList()
        attachSwipeToDelete()
        setupSearch()
        setupAgeChips()
        setupCategoryChips()
        setupButtons()
        setupBackHandling()
        setupSwipeThemeGesture()
        applyThemeMode(animate = false)

        handleIncomingSendIntent(intent)

        if (isAppLockEnabled() && !appUnlockedThisSession) {
            val unlockIntent = AppSecurity.createUnlockIntent(this, "Unlock SMS", "Verify your identity to view messages")
            if (unlockIntent != null) {
                unlockLauncher.launch(unlockIntent)
                return
            }
        }
        proceedAfterUnlock()
    }

    private fun isAppLockEnabled(): Boolean = AppPrefs.isAppLockEnabled(this)

    private fun proceedAfterUnlock() {
        updateSetupCard()
        if (hasSmsPermissions()) {
            loadSmsMessages()
            if (!isDefaultSmsApp() && !autoPrompted) {
                autoPrompted = true
                requestDefaultSmsRole()
            }
        } else if (!autoPrompted) {
            autoPrompted = true
            requestSmsPermissions()
        } else {
            renderEmptyState()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingSendIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AUTO_PROMPTED, autoPrompted)
        outState.putBoolean(KEY_GROUP_SENDERS, groupBySender)
    }

    override fun onResume() {
        super.onResume()
        themeMode = AppPrefs.getThemeMode(this)
        applyThemeMode(animate = false)
        updateSetupCard()
        if (hadLoadedOnce && hasSmsPermissions() && !isBusy) {
            loadSmsMessages(silent = true)
        }
        if (AppPrefs.isCosmicTheme(themeMode)) {
            galaxyView.resumeAnimation()
            floatHandler.removeCallbacks(floatRunnable)
            floatHandler.post(floatRunnable)
            accelerometer?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        floatHandler.removeCallbacks(floatRunnable)
        galaxyView.pauseAnimation()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent?) {
        if (!AppPrefs.isCosmicTheme(themeMode)) return
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        galaxyView.setTilt(ax, ay)

        val mag = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat()
        val delta = mag - lastAccelMag
        lastAccelMag = mag

        val now = System.currentTimeMillis()
        if (AppPrefs.isShakeScrambleEnabled(this) &&
            delta > SHAKE_DELTA_THRESHOLD && now - lastShakeMs > SHAKE_COOLDOWN_MS) {
            lastShakeMs = now
            scrambleFloatingCards()
        }
    }

    private fun scrambleFloatingCards() {
        if (!AppPrefs.isCosmicTheme(themeMode) || isBusy || recyclerSms.childCount == 0) return
        isScrambling = true
        galaxyView.triggerBurst()
        recyclerSms.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val density = resources.displayMetrics.density
        val count = recyclerSms.childCount
        for (i in 0 until count) {
            val child = recyclerSms.getChildAt(i) ?: continue
            val dx = (Random.nextFloat() * 2f - 1f) * 95f * density
            val dy = (Random.nextFloat() * 2f - 1f) * 52f * density
            val rot = (Random.nextFloat() * 2f - 1f) * 22f

            child.animate().cancel()
            child.animate()
                .translationX(dx)
                .translationY(dy)
                .rotation(rot)
                .setDuration(280L)
                .withEndAction {
                    child.animate()
                        .translationX(0f)
                        .translationY(0f)
                        .rotation(0f)
                        .setInterpolator(OvershootInterpolator(1.25f))
                        .setDuration(750L)
                        .withEndAction {
                            if (i == count - 1) isScrambling = false
                        }
                        .start()
                }
                .start()
        }
        floatHandler.postDelayed({ isScrambling = false }, 1150L)
        Toast.makeText(this, "Scrambled in space!", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.removeCallbacks(floatRunnable)
        ioExecutor.shutdownNow()
    }

    private fun bindViews() {
        rootLayout = findViewById(R.id.root_layout)
        galaxyView = findViewById(R.id.galaxy_view)
        sensorManager = getSystemService(SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        topContainer = findViewById(R.id.top_container)
        titleStrip = findViewById(R.id.title_strip)
        headerSearch = findViewById(R.id.header_search)
        headerSelection = findViewById(R.id.header_selection)
        etSearch = findViewById(R.id.et_search)
        btnClearSearch = findViewById(R.id.btn_clear_search)
        btnWalkie = findViewById(R.id.btn_walkie)
        btnRefresh = findViewById(R.id.btn_refresh)
        btnSwitchDefault = findViewById(R.id.btn_switch_default)
        btnAi = findViewById(R.id.btn_ai)
        btnHelp = findViewById(R.id.btn_help)
        btnSelClose = findViewById(R.id.btn_sel_close)
        tvSelCount = findViewById(R.id.tv_sel_count)
        btnSelAll = findViewById(R.id.btn_sel_all)
        btnSelDelete = findViewById(R.id.btn_sel_delete)
        tvTitleMain = findViewById(R.id.tv_title_main)
        tvSubtitleMeta = findViewById(R.id.tv_subtitle_meta)
        tvThemeToast = findViewById(R.id.tv_theme_toast)
        chipToggleFilters = findViewById(R.id.chip_toggle_filters)
        panelFilters = findViewById(R.id.panel_filters)
        chipGroupSenders = findViewById(R.id.chip_group_senders)
        chipQuickClean = findViewById(R.id.chip_quick_clean)
        chipTheme = findViewById(R.id.chip_theme)
        btnResetFilters = findViewById(R.id.btn_reset_filters)

        cardSetup = findViewById(R.id.card_setup)
        tvSetupTitle = findViewById(R.id.tv_setup_title)
        tvSetupDesc = findViewById(R.id.tv_setup_desc)
        btnSetupPrimary = findViewById(R.id.btn_setup_primary)
        btnSetupSettings = findViewById(R.id.btn_setup_settings)

        chipGroupCategory = findViewById(R.id.chip_group_category)
        chipGroupAge = findViewById(R.id.chip_group_age)
        recyclerPinned = findViewById(R.id.recycler_pinned)
        recyclerSms = findViewById(R.id.recycler_sms)
        layoutLoading = findViewById(R.id.layout_loading)
        tvLoading = findViewById(R.id.tv_loading)
        tvEmpty = findViewById(R.id.tv_empty)
        fabPair = findViewById(R.id.fab_pair)
        btnFabSearch = findViewById(R.id.btn_fab_search)
        fabPairDivider = findViewById(R.id.fab_pair_divider)
        fabAction = findViewById(R.id.fab_action)
    }

    private fun applyWindowInsets() {
        val baseFabMargin = (20 * resources.displayMetrics.density).toInt()
        val baseListBottom = (104 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topContainer.updatePadding(top = sysBars.top)
            recyclerSms.updatePadding(bottom = baseListBottom + sysBars.bottom)
            fabPair.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = baseFabMargin + sysBars.bottom
            }
            insets
        }
    }

    private fun setupHeaderActions() {
        btnWalkie.setOnClickListener {
            startActivity(Intent(this, WalkieTalkieActivity::class.java))
        }
        btnRefresh.setOnClickListener {
            if (hasSmsPermissions()) loadSmsMessages() else requestSmsPermissions()
        }
        btnSwitchDefault.setOnClickListener { openDefaultAppsSettings() }
        btnAi.setOnClickListener { showSmartAssistantDialog() }
        btnHelp.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        btnFabSearch.setOnClickListener {
            headerSelection.visibility = View.GONE
            headerSearch.visibility = View.VISIBLE
            etSearch.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }

        btnSelClose.setOnClickListener {
            selectedIds.clear()
            adapter.notifyDataSetChanged()
            updateSelectionUi()
        }
        btnSelAll.setOnClickListener { toggleSelectAll() }
        btnSelDelete.setOnClickListener { confirmDeleteSelected() }
    }

    private fun setupFilterDrawer() {
        chipToggleFilters.setOnCheckedChangeListener { _, checked ->
            panelFilters.visibility = if (checked) View.VISIBLE else View.GONE
        }
        chipGroupSenders.isChecked = groupBySender
        chipGroupSenders.setOnCheckedChangeListener { _, checked ->
            groupBySender = checked
            applyFilters()
        }
        chipQuickClean.setOnClickListener { showQuickCleanDialog() }
        findViewById<Chip>(R.id.chip_folders).setOnClickListener { showFoldersManagerDialog() }
        chipTheme.setOnClickListener { showThemePicker() }
        btnResetFilters.setOnClickListener {
            activeCategory = SmsClassifier.CAT_ALL
            activeGranularFilter = null
            activeFolderId = null
            activeMinAgeDays = 0
            groupBySender = true
            chipGroupSenders.isChecked = true
            setupCategoryChips()
            setupAgeChips()
            applyFilters()
        }
    }

    private fun updateFilterBadge() {
        var active = 0
        if (activeCategory != SmsClassifier.CAT_ALL) active++
        if (activeGranularFilter != null) active++
        if (activeFolderId != null) active++
        if (activeMinAgeDays > 0) active++
        if (!groupBySender) active++
        chipToggleFilters.text = if (active > 0) "Filters • $active" else "Filters"
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    selectedIds.isNotEmpty() -> {
                        selectedIds.clear()
                        adapter.notifyDataSetChanged()
                        updateSelectionUi()
                    }
                    panelFilters.visibility == View.VISIBLE -> {
                        chipToggleFilters.isChecked = false
                    }
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun setupList() {
        adapter = SmsAdapter(
            isRowSelectedProvider = { row -> row.ids.isNotEmpty() && row.ids.all { selectedIds.contains(it) } },
            onOpenThread = { row ->
                if (selectedIds.isNotEmpty()) {
                    toggleRow(row)
                } else {
                    val intent = Intent(this, ChatActivity::class.java).apply {
                        putExtra(ChatActivity.EXTRA_ADDRESS, row.representative.address)
                    }
                    startActivity(intent)
                }
            },
            onToggleRow = { row -> toggleRow(row) },
            onQuickCopyOtp = { otp -> copyOtp(otp) }
        )
        adapter.themeMode = themeMode
        recyclerSms.layoutManager = LinearLayoutManager(this)
        recyclerSms.adapter = adapter

        pinnedAdapter = PinnedAvatarAdapter(
            onClick = { row ->
                startActivity(Intent(this, ChatActivity::class.java).apply {
                    putExtra(ChatActivity.EXTRA_ADDRESS, row.representative.address)
                })
            },
            onLongClick = { row ->
                AppPrefs.togglePinned(this, row.senderKey)
                Toast.makeText(this, "Unpinned ${row.representative.displayName}", Toast.LENGTH_SHORT).show()
                applyFilters()
            }
        )
        pinnedAdapter.themeMode = themeMode
        recyclerPinned.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recyclerPinned.adapter = pinnedAdapter
    }

    private fun attachSwipeToDelete() {
        val density = resources.displayMetrics.density
        val deleteIcon = ContextCompat.getDrawable(this, R.drawable.ic_delete)?.mutate()
        deleteIcon?.setTint(ContextCompat.getColor(this, R.color.gm_on_danger))
        val bg = GradientDrawable().apply {
            cornerRadius = 20f * density
            setColor(ContextCompat.getColor(this@MainActivity, R.color.gm_danger))
        }

        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int {
                return if (AppPrefs.isSwipeDeleteEnabled(this@MainActivity)) {
                    super.getSwipeDirs(rv, vh)
                } else {
                    0
                }
            }

            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                isSwiping = actionState == ItemTouchHelper.ACTION_STATE_SWIPE
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                isSwiping = false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                isSwiping = false
                val pos = viewHolder.bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION || pos >= displayedRows.size) {
                    adapter.notifyDataSetChanged()
                    return
                }
                val row = displayedRows[pos]
                adapter.notifyItemChanged(pos)
                confirmDeleteIds(row.ids, if (row.isGrouped && row.count > 1) "from ${row.representative.address}" else null)
            }

            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0f) {
                    val v = vh.itemView
                    val padH = (16 * density).toInt()
                    val padV = (8 * density).toInt()
                    if (dX > 0) {
                        bg.setBounds(v.left + padH, v.top + padV, (v.left + dX.toInt()).coerceAtMost(v.right - padH), v.bottom - padV)
                    } else {
                        bg.setBounds((v.right + dX.toInt()).coerceAtLeast(v.left + padH), v.top + padV, v.right - padH, v.bottom - padV)
                    }
                    bg.draw(c)

                    deleteIcon?.let { icon ->
                        val iconSize = (24 * density).toInt()
                        val top = v.top + (v.height - iconSize) / 2
                        val margin = (30 * density).toInt()
                        if (dX > iconSize + margin) {
                            icon.setBounds(v.left + margin, top, v.left + margin + iconSize, top + iconSize)
                            icon.draw(c)
                        } else if (-dX > iconSize + margin) {
                            icon.setBounds(v.right - margin - iconSize, top, v.right - margin, top + iconSize)
                            icon.draw(c)
                        }
                    }
                }
                super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerSms)
    }

    private fun setupSearch() {
        btnClearSearch.setOnClickListener { etSearch.text?.clear() }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun makePillChip(label: String, checked: Boolean, onClick: () -> Unit): Chip {
        return Chip(this, null, com.google.android.material.R.attr.chipStyle).apply {
            id = View.generateViewId()
            text = label
            isCheckable = true
            isChecked = checked
            chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.chip_bg_selector)
            setTextColor(ContextCompat.getColorStateList(context, R.color.chip_text_selector))
            chipStrokeWidth = 0f
            shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                .setAllCornerSizes(18f * resources.displayMetrics.density)
                .build()
            isCheckedIconVisible = false
            setEnsureMinTouchTargetSize(false)
            textSize = 12.5f
            setOnClickListener { onClick() }
        }
    }

    private fun setupCategoryChips() {
        chipGroupCategory.removeAllViews()
        SmsClassifier.ALL_CATEGORIES.forEach { cat ->
            val count = if (cat == SmsClassifier.CAT_ALL) allSms.size else allSms.count { it.category == cat }
            val nice = cat.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
            val text = if (allSms.isEmpty()) nice else "$nice $count"
            val chip = makePillChip(text, cat == activeCategory && activeGranularFilter == null && activeFolderId == null) {
                activeCategory = cat
                activeGranularFilter = null
                activeFolderId = null
                applyFilters()
            }
            chipGroupCategory.addView(chip)
        }
        if (FeatureFlags.DATE_AND_GRANULAR_SEARCH) {
            listOf("LINKS" to "Links", "FILES" to "Files", "STARRED" to "Starred", "ARCHIVE" to "Archive", "SPAM" to "Spam").forEach { (key, label) ->
                chipGroupCategory.addView(makePillChip(label, activeGranularFilter == key) {
                    activeCategory = SmsClassifier.CAT_ALL
                    activeFolderId = null
                    activeGranularFilter = key
                    applyFilters()
                })
            }
        }
        if (FeatureFlags.CUSTOM_FOLDERS) {
            FoldersDb.get(this).getAllFolders().forEach { folder ->
                chipGroupCategory.addView(makePillChip(folder.name, activeFolderId == folder.id) {
                    activeCategory = SmsClassifier.CAT_ALL
                    activeGranularFilter = null
                    activeFolderId = folder.id
                    applyFilters()
                })
            }
        }
    }

    private fun setupAgeChips() {
        chipGroupAge.removeAllViews()
        ageOptions.forEach { (days, label) ->
            val chip = makePillChip(label, days == activeMinAgeDays) {
                activeMinAgeDays = days
                applyFilters()
            }
            chipGroupAge.addView(chip)
        }
    }

    private fun setupButtons() {
        btnSetupPrimary.setOnClickListener {
            if (!hasSmsPermissions()) requestSmsPermissions() else requestDefaultSmsRole()
        }
        btnSetupSettings.setOnClickListener { openAppSettings() }

        fabAction.setOnClickListener {
            if (selectedIds.isNotEmpty()) {
                confirmDeleteSelected()
            } else {
                startActivity(Intent(this, ChatActivity::class.java))
            }
        }
    }

    private fun requiredSmsPermissions(): Array<String> {
        val perms = mutableListOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_MMS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return perms.toTypedArray()
    }

    private fun hasSmsPermissions(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun isDefaultSmsApp(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(this) == packageName
        }

    private fun requestSmsPermissions() {
        try {
            permissionLauncher.launch(requiredSmsPermissions())
        } catch (_: Exception) {
            openAppSettings()
        }
    }

    private fun requestDefaultSmsRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                if (!rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                    try {
                        roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
                        return
                    } catch (_: ActivityNotFoundException) {}
                } else {
                    return
                }
            }
            openDefaultAppsSettings()
        } else {
            try {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
                }
                roleLauncher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                openDefaultAppsSettings()
            }
        }
    }

    private fun openAppSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Open Android Settings → Apps → SMS", Toast.LENGTH_LONG).show()
        }
    }

    private fun openDefaultAppsSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun updateSetupCard() {
        val permOk = hasSmsPermissions()
        val roleOk = isDefaultSmsApp()
        val permLine = if (permOk) "✓ SMS access allowed" else "✕ SMS access needed"
        val roleLine = if (roleOk) "✓ Default SMS active" else "✕ Default SMS app not set"

        when {
            permOk && roleOk -> {
                cardSetup.visibility = View.GONE
                tvSubtitleMeta.text = if (allSms.isEmpty()) "v3.5 · Swipe sky" else "${displayedRows.size} ${if (groupBySender) "threads" else "msgs"} · v3.5"
            }
            !permOk -> {
                cardSetup.visibility = View.VISIBLE
                tvSubtitleMeta.text = "v3.5 · Step 1/2"
                tvSetupTitle.text = getString(R.string.setup_title)
                tvSetupDesc.text = "$permLine\n$roleLine\n\nOn Android 13+, if greyed out: App Settings → ⋮ → Allow restricted settings."
                btnSetupPrimary.text = getString(R.string.btn_grant_perm)
            }
            else -> {
                cardSetup.visibility = View.VISIBLE
                tvSubtitleMeta.text = "v3.5 · Step 2/2"
                tvSetupTitle.text = "Set as default to delete"
                tvSetupDesc.text = "$permLine\n$roleLine\n\nAndroid requires default SMS status to delete messages."
                btnSetupPrimary.text = getString(R.string.btn_set_default)
            }
        }
    }

    private fun showPermissionHelpHint() {
        MaterialAlertDialogBuilder(this)
            .setTitle("SMS Permission Needed")
            .setMessage("If blocked as a \"Restricted setting\":\n1. App Settings\n2. Tap ⋮ (top-right)\n3. Allow restricted settings\n4. Return & allow SMS access")
            .setPositiveButton("App Settings") { _, _ -> openAppSettings() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help_title)
            .setMessage(
                "• Swipe background or header left/right to switch 8 themes!\n" +
                    "• Tap a chat to see popping speech bubbles & tap for emoji reactions.\n" +
                    "• Tap Copy <code> on OTP cards or notifications.\n" +
                    "• Tap Filters for categories, Quick Clean & Theme.\n" +
                    "• Swipe a message card to delete; shake phone in cosmic themes!"
            )
            .setPositiveButton("Security & Tools") { _, _ -> showSecurityDialog() }
            .setNeutralButton("App Settings") { _, _ -> openAppSettings() }
            .setNegativeButton("OK", null)
            .show()
    }

    private fun showSecurityDialog() {
        val lockOn = isAppLockEnabled()
        val certShort = AppSecurity.getSigningCertSha256(this).take(23) + "…"
        val items = arrayOf(
            if (lockOn) "Disable App Lock (currently ON)" else "Enable App Lock (currently OFF)",
            "Export Encrypted SMS Backup (.smsenc)",
            "Quick Clean (Old OTPs / Promos)",
            "Theme: ${themeDisplayName(themeMode)}",
            "Check for App Updates",
            "Switch Default SMS App"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Security & Tools · v3.5")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        if (!lockOn && !AppSecurity.isDeviceLockAvailable(this)) {
                            Toast.makeText(this, "Set a phone PIN/fingerprint first", Toast.LENGTH_LONG).show()
                        } else {
                            AppPrefs.setAppLockEnabled(this, !lockOn)
                            Toast.makeText(this, "App Lock ${if (!lockOn) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> promptEncryptedBackup()
                    2 -> showQuickCleanDialog()
                    3 -> showThemePicker()
                    4 -> checkForUpdates()
                    5 -> openDefaultAppsSettings()
                }
            }
            .setNegativeButton("Close", null)
            .setNeutralButton("Sig Info") { _, _ ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("Security Summary")
                    .setMessage(
                        "✓ FLAG_SECURE (no screenshots/recents)\n" +
                            "✓ Cloud backups & transfer disabled\n" +
                            "✓ Tapjacking protection active\n" +
                            "✓ 100% local SMS · zero tracking\n" +
                            "✓ AES-256-GCM Walkie-Talkie & Backup\n" +
                            "Sig: $certShort"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
            .show()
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

        // Swipe left/right on the "Messages" title strip even when inbox is full
        titleStrip.setOnTouchListener { _, ev ->
            bgSwipeDetector.onTouchEvent(ev)
            false
        }
        // Swipe left/right on empty background area inside RecyclerView (keeps card swipe-to-delete intact)
        recyclerSms.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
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
        // Also work on empty inbox state text
        tvEmpty.setOnTouchListener { _, ev ->
            bgSwipeDetector.onTouchEvent(ev)
            false
        }
    }

    private fun cycleTheme(step: Int) {
        themeMode = AppPrefs.nextTheme(themeMode, step)
        AppPrefs.setThemeMode(this, themeMode)
        rootLayout.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        applyThemeMode(animate = true)
        showThemeToast()
    }

    private fun showThemeToast() {
        val info = AppPrefs.themeInfo(themeMode)
        val density = resources.displayMetrics.density
        val isLight = info.isLight
        tvThemeToast.text = "${info.label}  ·  ${AppPrefs.themeIndexDisplay(themeMode)}"
        tvThemeToast.setTextColor(Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2"))
        tvThemeToast.background = GradientDrawable().apply {
            cornerRadius = 18f * density
            setColor(Color.parseColor(if (isLight) "#F2FFFFFF" else "#E6111419"))
            setStroke((0.8f * density).toInt().coerceAtLeast(1), Color.parseColor(if (isLight) "#22000000" else "#33FFFFFF"))
        }
        tvThemeToast.visibility = View.VISIBLE
        tvThemeToast.animate().cancel()
        tvThemeToast.translationY = -8f
        tvThemeToast.alpha = 0f
        tvThemeToast.animate().alpha(1f).translationY(0f).setDuration(180L).start()
        floatHandler.removeCallbacks(toastHideRunnable)
        floatHandler.postDelayed(toastHideRunnable, 1200L)
    }

    private fun themeAccentColor(): Int = Color.parseColor(AppPrefs.accentHex(themeMode))

    private fun themeDisplayName(mode: String): String = AppPrefs.themeInfo(mode).label

    private fun showThemePicker() {
        val labels = AppPrefs.ALL_THEMES.map { it.label }.toTypedArray()
        val currentIdx = AppPrefs.ALL_THEMES.indexOfFirst { it.id == themeMode }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Theme")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                themeMode = AppPrefs.ALL_THEMES[which].id
                AppPrefs.setThemeMode(this, themeMode)
                applyThemeMode(animate = true)
                showThemeToast()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyThemeMode(animate: Boolean) {
        val density = resources.displayMetrics.density
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val isCosmic = info.isCosmic

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = isLight
        adapter.themeMode = themeMode
        chipTheme.text = "Theme: ${info.shortLabel}"

        rootLayout.setBackgroundColor(
            when (themeMode) {
                AppPrefs.THEME_SILVER -> Color.parseColor("#F4F5F7")
                AppPrefs.THEME_GRAPHITE -> Color.parseColor("#111418")
                else -> Color.BLACK
            }
        )

        val pillBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GRAPHITE -> Color.parseColor("#181C22")
            isCosmic -> Color.parseColor("#D90C0F14")
            else -> Color.parseColor("#0F1217")
        }
        val pillStroke = Color.parseColor(if (isLight) "#1A000000" else "#26FFFFFF")
        headerSearch.background = GradientDrawable().apply {
            cornerRadius = 26f * density
            setColor(pillBg)
            setStroke((0.8f * density).toInt().coerceAtLeast(1), pillStroke)
        }

        val primaryText = Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2")
        val secondaryText = Color.parseColor(if (isLight) "#647080" else "#8D94A1")
        tvTitleMain.setTextColor(primaryText)
        if (FeatureFlags.WALLPAPERS_AND_FONTS) {
            AppPrefs.applyGlobalFont(tvTitleMain, this, android.graphics.Typeface.BOLD)
        }
        tvSubtitleMeta.setTextColor(secondaryText)
        etSearch.setTextColor(primaryText)
        etSearch.setHintTextColor(secondaryText)
        btnRefresh.imageTintList = ColorStateList.valueOf(secondaryText)
        btnSwitchDefault.imageTintList = ColorStateList.valueOf(secondaryText)
        btnHelp.imageTintList = ColorStateList.valueOf(secondaryText)
        btnClearSearch.imageTintList = ColorStateList.valueOf(secondaryText)
        tvEmpty.setTextColor(secondaryText)
        tvLoading.setTextColor(secondaryText)

        panelFilters.setCardBackgroundColor(pillBg)
        panelFilters.strokeColor = pillStroke
        pinnedAdapter.themeMode = themeMode
        pinnedAdapter.notifyDataSetChanged()
        btnAi.imageTintList = ColorStateList.valueOf(themeAccentColor())
        btnAi.visibility = if (AppPrefs.isSmartInsightsEnabled(this)) View.VISIBLE else View.GONE

        fabPair.background = GradientDrawable().apply {
            cornerRadius = 26f * density
            setColor(pillBg)
            setStroke((0.8f * density).toInt().coerceAtLeast(1), pillStroke)
        }
        btnFabSearch.setTextColor(primaryText)
        btnFabSearch.iconTint = ColorStateList.valueOf(primaryText)
        fabPairDivider.setBackgroundColor(Color.parseColor(if (isLight) "#18000000" else "#22FFFFFF"))

        if (isCosmic) {
            galaxyView.visibility = View.VISIBLE
            galaxyView.setTheme(themeMode, animate = animate)
            galaxyView.resumeAnimation()
            floatHandler.removeCallbacks(floatRunnable)
            if (AppPrefs.isFloatingCardsEnabled(this)) {
                floatHandler.post(floatRunnable)
            } else {
                resetCardTransforms()
            }
            accelerometer?.let {
                sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        } else {
            galaxyView.pauseAnimation()
            galaxyView.visibility = View.GONE
            sensorManager?.unregisterListener(this)
            floatHandler.removeCallbacks(floatRunnable)
            resetCardTransforms()
        }
        adapter.notifyDataSetChanged()
    }

    private fun resetCardTransforms() {
        for (i in 0 until recyclerSms.childCount) {
            val child = recyclerSms.getChildAt(i) ?: continue
            child.animate().cancel()
            child.translationX = 0f
            child.translationY = 0f
            child.rotation = 0f
        }
    }

    private fun copyOtp(otp: String) {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cb.setPrimaryClip(ClipData.newPlainText("OTP", otp))
        Toast.makeText(this, "Copied OTP: $otp", Toast.LENGTH_SHORT).show()
    }

    /** #7 On-device local Smart Context Assistant (codes, flights, bills, dates/plans). */
    private fun showSmartAssistantDialog() {
        if (!hasSmsPermissions()) {
            requestSmsPermissions()
            return
        }
        val insights = SmartContextExtractor.index(allSms)
        if (insights.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Smart Assistant (Local)")
                .setMessage("No codes, trips, bills, or plans detected yet.\nAll scanning happens strictly on your phone.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val labels = insights.map { ins ->
            "[${ins.kind.badge}] ${ins.title}\n${ins.detail}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Smart Insights · ${insights.size} found")
            .setItems(labels) { _, which ->
                val ins = insights[which]
                when (ins.kind) {
                    InsightKind.OTP, InsightKind.FLIGHT, InsightKind.BILL, InsightKind.DELIVERY, InsightKind.SPEND -> {
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText(ins.kind.badge, ins.actionValue))
                        Toast.makeText(this, "Copied: ${ins.actionValue}", Toast.LENGTH_SHORT).show()
                    }
                    InsightKind.PLAN -> {
                        val cal = Intent(Intent.ACTION_INSERT).apply {
                            data = CalendarContract.Events.CONTENT_URI
                            putExtra(CalendarContract.Events.TITLE, ins.title)
                            putExtra(CalendarContract.Events.DESCRIPTION, ins.actionValue)
                        }
                        try {
                            startActivity(cal)
                        } catch (_: ActivityNotFoundException) {
                            startActivity(Intent(this, ChatActivity::class.java).apply {
                                putExtra(ChatActivity.EXTRA_ADDRESS, ins.senderAddress)
                            })
                        }
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showQuickCleanDialog() {
        if (!hasSmsPermissions()) {
            requestSmsPermissions()
            return
        }
        val pinnedKeys = AppPrefs.getPinnedKeys(this)
        val now = System.currentTimeMillis()
        val unpinned = allSms.filter { !pinnedKeys.contains(SmsClassifier.normalizeSenderKey(it.address)) }
        val oldOtps = unpinned.filter { it.category == SmsClassifier.CAT_OTP && now - it.dateMillis > 86_400_000L }
        val oldPromos = unpinned.filter { it.category == SmsClassifier.CAT_PROMO && now - it.dateMillis > 30L * 86_400_000L }
        val oldAny = unpinned.filter { now - it.dateMillis > 90L * 86_400_000L }

        val options = arrayOf(
            "OTPs older than 24h (${oldOtps.size})",
            "Promos older than 30 days (${oldPromos.size})",
            "All unpinned older than 90 days (${oldAny.size})"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Quick Clean (skips pinned)")
            .setItems(options) { _, which ->
                val target = when (which) {
                    0 -> oldOtps
                    1 -> oldPromos
                    else -> oldAny
                }
                if (target.isEmpty()) {
                    Toast.makeText(this, "Nothing to clean!", Toast.LENGTH_SHORT).show()
                } else {
                    val label = when (which) {
                        0 -> "old OTPs"
                        1 -> "old promos"
                        else -> "messages > 90d"
                    }
                    confirmDeleteIds(target.map { it.id }, label)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptEncryptedBackup() {
        if (!hasSmsPermissions()) {
            requestSmsPermissions()
            return
        }
        if (allSms.isEmpty()) {
            Toast.makeText(this, "No messages to back up", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            hint = "Passphrase (min 4 chars)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Encrypted SMS Backup")
            .setMessage("Encrypts ${allSms.size} messages locally with AES-256-GCM. Remember this passphrase.")
            .setView(container)
            .setPositiveButton("Choose File") { _, _ ->
                val pass = input.text?.toString()?.trim().orEmpty()
                if (pass.length < 4) {
                    Toast.makeText(this, "Use at least 4 characters", Toast.LENGTH_SHORT).show()
                } else {
                    pendingBackupPassphrase = pass
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    backupExportLauncher.launch("sms-backup-$stamp.smsenc")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun writeEncryptedBackup(uri: Uri, passphrase: String) {
        val snapshot = allSms.toList()
        Toast.makeText(this, "Encrypting backup…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            val error = try {
                val key = AppSecurity.deriveChannelKey(passphrase)
                    ?: throw IllegalArgumentException("Invalid passphrase")
                val jsonBytes = SmsRepository.buildBackupJson(snapshot).toByteArray(Charsets.UTF_8)
                val encrypted = AppSecurity.encryptPacket(jsonBytes, key)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(encrypted)
                    out.flush()
                } ?: throw IllegalStateException("Could not open file")
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (error == null) {
                    Toast.makeText(this, "Saved encrypted backup (${snapshot.size} msgs)", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Backup failed: $error", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun checkForUpdates() {
        Toast.makeText(this, "Checking GitHub…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            var latestApkName: String? = null
            var latestUrl = LATEST_APK_FALLBACK_URL
            var err: String? = null
            try {
                val conn = (URL("https://api.github.com/repos/sandeep2410/SMS/contents?ref=apk-download")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name")
                        if (name.endsWith(".apk")) {
                            latestApkName = name
                            latestUrl = obj.optString("download_url").ifBlank {
                                "https://github.com/sandeep2410/SMS/raw/apk-download/$name"
                            }
                            break
                        }
                    }
                } else {
                    err = "HTTP $code"
                }
                conn.disconnect()
            } catch (e: Exception) {
                err = e.message ?: e.javaClass.simpleName
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val currentName = "SMS-v3.5-release.apk"
                when {
                    err != null -> {
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Update Check")
                            .setMessage("Could not check automatically ($err). Open download page?")
                            .setPositiveButton("Open") { _, _ ->
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl)))
                            }
                            .setNegativeButton("Close", null)
                            .show()
                    }
                    latestApkName != null && latestApkName != currentName -> {
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Update Available")
                            .setMessage("Found $latestApkName (you have v3.5). Download now?")
                            .setPositiveButton("Download") { _, _ ->
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl)))
                            }
                            .setNegativeButton("Later", null)
                            .show()
                    }
                    else -> {
                        Toast.makeText(this, "You are on the latest version (v3.5)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun handleIncomingSendIntent(intent: Intent?) {
        val shortcut = intent?.getStringExtra("open_shortcut")
        if (!shortcut.isNullOrEmpty()) {
            intent.removeExtra("open_shortcut")
            when (shortcut) {
                "new_chat" -> startActivity(Intent(this, ChatActivity::class.java))
                "walkie" -> startActivity(Intent(this, WalkieTalkieActivity::class.java))
                "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            return
        }
        val action = intent?.action ?: return
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SENDTO) {
            val addr = intent.data?.schemeSpecificPart?.substringBefore("?").orEmpty().trim()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getStringExtra("sms_body")
                ?: ""
            if (addr.isNotEmpty() || body.isNotEmpty()) {
                startActivity(Intent(this, ChatActivity::class.java).apply {
                    putExtra(ChatActivity.EXTRA_ADDRESS, addr)
                    putExtra(ChatActivity.EXTRA_BODY, body)
                })
            }
        }
    }

    private fun setBusy(busy: Boolean, label: String = "Loading messages…") {
        isBusy = busy
        layoutLoading.visibility = if (busy) View.VISIBLE else View.GONE
        tvLoading.text = label
        if (busy) {
            tvEmpty.visibility = View.GONE
            recyclerSms.visibility = View.INVISIBLE
            fabAction.hide()
        } else {
            recyclerSms.visibility = View.VISIBLE
            updateSelectionUi()
        }
    }

    private fun loadSmsMessages(silent: Boolean = false) {
        if (!hasSmsPermissions()) {
            renderEmptyState()
            return
        }
        if (!silent) setBusy(true, "Loading messages…")
        ioExecutor.execute {
            var error: String? = null
            val loaded = try {
                SmsRepository.loadMessages(contentResolver, this)
            } catch (_: SecurityException) {
                error = "Allow SMS access in App Settings."
                emptyList()
            } catch (e: Exception) {
                error = "Load error: ${e.message ?: e.javaClass.simpleName}"
                emptyList()
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                hadLoadedOnce = true
                allSms = loaded
                val validIds = loaded.mapTo(HashSet()) { it.id }
                selectedIds.retainAll(validIds)
                setupCategoryChips()
                if (!silent) setBusy(false)
                applyFilters()
                updateSetupCard()
                SmsWidgetProvider.refreshAll(this)
                if (error != null && !silent) Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                if (error == null) autoCleanOldOtpsIfEnabled(loaded)
            }
        }
    }

    private fun autoCleanOldOtpsIfEnabled(messages: List<SmsItem>) {
        if (autoCleanOtpDone || isBusy || !isDefaultSmsApp() || !AppPrefs.isAutoCleanOtpEnabled(this)) return
        autoCleanOtpDone = true
        val pinned = AppPrefs.getPinnedKeys(this)
        val cutoff = System.currentTimeMillis() - 24L * 3_600_000L
        val idsToClean = messages
            .filter {
                it.category == SmsClassifier.CAT_OTP &&
                    it.dateMillis in 1..cutoff &&
                    SmsClassifier.normalizeSenderKey(it.address) !in pinned
            }
            .map { it.id }
            .distinct()
        if (idsToClean.isEmpty()) return
        ioExecutor.execute {
            val res = SmsRepository.deleteMessages(contentResolver, idsToClean) { _, _ -> }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (res.deletedCount > 0) {
                    Toast.makeText(this, "Auto-cleaned ${res.deletedCount} old OTP${if (res.deletedCount == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                    loadSmsMessages(silent = true)
                }
            }
        }
    }

    private fun showFoldersManagerDialog() {
        val db = FoldersDb.get(this)
        val folders = db.getAllFolders()
        val lockedCount = AppPrefs.getLockedKeys(this).size
        val archivedCount = AppPrefs.getArchivedKeys(this).size
        val items = mutableListOf(
            "New folder",
            "Locked Chats ($lockedCount)",
            "Archived ($archivedCount)",
            "Spam & Blocked"
        )
        items.addAll(folders.map { it.name + if (it.ruleKeywords.isNotBlank()) "  ·  rule" else "" })

        MaterialAlertDialogBuilder(this)
            .setTitle("Folders")
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showCreateFolderDialog()
                    1 -> openLockedChatsWithAuth()
                    2 -> { activeGranularFilter = "ARCHIVE"; activeCategory = SmsClassifier.CAT_ALL; activeFolderId = null; setupCategoryChips(); applyFilters() }
                    3 -> { activeGranularFilter = "SPAM"; activeCategory = SmsClassifier.CAT_ALL; activeFolderId = null; setupCategoryChips(); applyFilters() }
                    else -> {
                        val f = folders[which - 4]
                        MaterialAlertDialogBuilder(this)
                            .setTitle(f.name)
                            .setItems(arrayOf("Open folder", "Rename / color / rule", "Move up", "Move down", "Delete folder")) { _, act ->
                                when (act) {
                                    0 -> {
                                        activeFolderId = f.id
                                        activeCategory = SmsClassifier.CAT_ALL
                                        activeGranularFilter = null
                                        setupCategoryChips()
                                        applyFilters()
                                    }
                                    1 -> showEditFolderDialog(f)
                                    2 -> { db.moveFolder(f.id, -1); setupCategoryChips() }
                                    3 -> { db.moveFolder(f.id, 1); setupCategoryChips() }
                                    4 -> {
                                        if (activeFolderId == f.id) activeFolderId = null
                                        db.deleteFolder(f.id)
                                        setupCategoryChips()
                                        applyFilters()
                                    }
                                }
                            }
                            .setNegativeButton("Close", null)
                            .show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showCreateFolderDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val etName = EditText(this).apply { hint = "Folder name (e.g. Bills, Travel)" }
        val etRule = EditText(this).apply { hint = "Auto-match keywords (comma-separated)" }
        wrap.addView(etName); wrap.addView(etRule)
        MaterialAlertDialogBuilder(this)
            .setTitle("New Folder")
            .setView(wrap)
            .setPositiveButton("Next: Color") { _, _ ->
                val name = etName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) return@setPositiveButton
                val rule = etRule.text?.toString().orEmpty()
                val colors = AppPrefs.FOLDER_COLORS
                MaterialAlertDialogBuilder(this)
                    .setTitle("Folder Color")
                    .setItems(colors.map { it.second }.toTypedArray()) { _, cIdx ->
                        FoldersDb.get(this).createFolder(name, colors[cIdx].first, rule)
                        setupCategoryChips()
                        Toast.makeText(this, "Created \"$name\"", Toast.LENGTH_SHORT).show()
                    }.show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditFolderDialog(folder: SmsFolder) {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val etName = EditText(this).apply { setText(folder.name); hint = "Folder name" }
        val etRule = EditText(this).apply { setText(folder.ruleKeywords); hint = "Auto-match keywords (comma-separated)" }
        wrap.addView(etName); wrap.addView(etRule)
        MaterialAlertDialogBuilder(this)
            .setTitle("Edit Folder")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                FoldersDb.get(this).renameFolder(folder.id, etName.text?.toString().orEmpty(), folder.colorHex, etRule.text?.toString().orEmpty())
                setupCategoryChips()
                applyFilters()
            }
            .setNeutralButton("Color") { _, _ ->
                val colors = AppPrefs.FOLDER_COLORS
                MaterialAlertDialogBuilder(this)
                    .setTitle("Folder Color")
                    .setItems(colors.map { it.second }.toTypedArray()) { _, cIdx ->
                        FoldersDb.get(this).renameFolder(folder.id, etName.text?.toString().orEmpty().ifBlank { folder.name }, colors[cIdx].first, etRule.text?.toString().orEmpty())
                        setupCategoryChips()
                    }.show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openLockedChatsWithAuth() {
        val intent = AppSecurity.createUnlockIntent(this, "Locked Chats", "Verify fingerprint, face, or PIN")
        if (intent != null) lockedChatsLauncher.launch(intent) else showLockedChatsDialog()
    }

    private fun showLockedChatsDialog() {
        val lockedKeys = AppPrefs.getLockedKeys(this)
        if (lockedKeys.isEmpty()) {
            Toast.makeText(this, "No locked chats. Open any chat → Options → Move to Locked Chats.", Toast.LENGTH_LONG).show()
            return
        }
        val arr = lockedKeys.sorted().toTypedArray()
        val labels = arr.map { key ->
            allSms.firstOrNull { SmsClassifier.normalizeSenderKey(it.address) == key }?.displayName ?: key
        }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Locked Chats (${arr.size})")
            .setItems(labels) { _, which ->
                val addr = allSms.firstOrNull { SmsClassifier.normalizeSenderKey(it.address) == arr[which] }?.address ?: arr[which]
                startActivity(Intent(this, ChatActivity::class.java).apply { putExtra(ChatActivity.EXTRA_ADDRESS, addr) })
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun applyFilters() {
        val query = etSearch.text?.toString().orEmpty()
        val now = System.currentTimeMillis()
        val pinnedKeys = AppPrefs.getPinnedKeys(this)
        val archivedKeys = AppPrefs.getArchivedKeys(this)
        val lockedKeys = if (FeatureFlags.LOCKED_CHATS_AND_PRIVACY) AppPrefs.getLockedKeys(this) else emptySet()
        val starredIds = if (activeGranularFilter == "STARRED") AppPrefs.getStarredIds(this) else emptySet()

        val visibleSms = when (activeGranularFilter) {
            "ARCHIVE" -> allSms.filter { archivedKeys.contains(SmsClassifier.normalizeSenderKey(it.address)) }
            "SPAM" -> allSms.filter {
                AppPrefs.isBlocked(this, it.address) || AppPrefs.matchesSpamKeyword(this, it.address, it.body)
            }
            else -> allSms.filter { item ->
                val sk = SmsClassifier.normalizeSenderKey(item.address)
                !lockedKeys.contains(sk) && !archivedKeys.contains(sk) &&
                    !AppPrefs.isBlocked(this, item.address) && !AppPrefs.matchesSpamKeyword(this, item.address, item.body)
            }
        }

        // Update horizontal pinned avatars row
        val pinnedRows = if (activeGranularFilter == null && activeFolderId == null && pinnedKeys.isNotEmpty() && visibleSms.isNotEmpty()) {
            SmsClassifier.groupRowsBySender(visibleSms, pinnedKeys).filter { it.isPinned }
        } else {
            emptyList()
        }
        pinnedAdapter.submit(pinnedRows)
        recyclerPinned.visibility = if (pinnedRows.isNotEmpty() && selectedIds.isEmpty()) View.VISIBLE else View.GONE

        val activeFolder = activeFolderId?.let { fid -> FoldersDb.get(this).getAllFolders().firstOrNull { it.id == fid } }
        val folderKeys = activeFolder?.let { FoldersDb.get(this).getSenderKeysInFolder(it.id) } ?: emptySet()

        val filtered = visibleSms.filter { item ->
            val baseOk = SmsClassifier.matchesFilters(item, activeCategory, query, activeMinAgeDays, now)
            if (!baseOk) return@filter false
            val granularOk = when (activeGranularFilter) {
                "LINKS" -> LinkSafety.URL_REGEX.containsMatchIn(item.body)
                "FILES" -> (item.isMms && !item.mediaUri.isNullOrEmpty()) ||
                    Regex("(?i)\\.(pdf|docx?|xlsx?|pptx?|zip)|\\b(invoice|statement|receipt|attachment|document|e-bill)\\b").containsMatchIn(item.body)
                "STARRED" -> starredIds.contains(item.id)
                else -> true
            }
            if (!granularOk) return@filter false
            if (activeFolder != null) FoldersDb.get(this).itemMatchesFolder(item, activeFolder, folderKeys) else true
        }
        displayedRows = if (groupBySender) {
            SmsClassifier.groupRowsBySender(filtered, pinnedKeys)
        } else {
            SmsClassifier.toFlatRows(filtered, pinnedKeys)
        }
        adapter.submitList(displayedRows)
        updateFilterBadge()
        renderEmptyState()
        updateSelectionUi()
    }

    private fun renderEmptyState() {
        if (isBusy) return
        when {
            !hasSmsPermissions() -> {
                tvEmpty.text = getString(R.string.empty_no_perm)
                tvEmpty.visibility = View.VISIBLE
                recyclerSms.visibility = View.GONE
            }
            allSms.isEmpty() -> {
                tvEmpty.text = getString(R.string.empty_inbox)
                tvEmpty.visibility = View.VISIBLE
                recyclerSms.visibility = View.GONE
            }
            displayedRows.isEmpty() -> {
                tvEmpty.text = getString(R.string.empty_no_matches)
                tvEmpty.visibility = View.VISIBLE
                recyclerSms.visibility = View.GONE
            }
            else -> {
                tvEmpty.visibility = View.GONE
                recyclerSms.visibility = View.VISIBLE
            }
        }
    }

    private fun toggleRow(row: SmsRow) {
        if (isBusy) return
        val allSelected = row.ids.all { selectedIds.contains(it) }
        if (allSelected) {
            row.ids.forEach { selectedIds.remove(it) }
        } else {
            row.ids.forEach { selectedIds.add(it) }
        }
        val pos = displayedRows.indexOfFirst { it.key == row.key }
        if (pos >= 0) adapter.notifyItemChanged(pos)
        updateSelectionUi()
    }

    private fun toggleSelectAll() {
        if (isBusy || displayedRows.isEmpty()) return
        val unpinnedRows = displayedRows.filter { !it.isPinned }
        val targetRows = if (unpinnedRows.isNotEmpty()) unpinnedRows else displayedRows
        val targetIds = targetRows.flatMap { it.ids }.distinct()
        val allSelected = targetIds.all { selectedIds.contains(it) }
        if (allSelected) {
            targetIds.forEach { selectedIds.remove(it) }
        } else {
            targetIds.forEach { selectedIds.add(it) }
            if (unpinnedRows.size < displayedRows.size) {
                Toast.makeText(this, "Pinned threads skipped", Toast.LENGTH_SHORT).show()
            }
        }
        adapter.notifyDataSetChanged()
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val selCount = selectedIds.size
        val rowCount = displayedRows.size

        if (hasSmsPermissions() && isDefaultSmsApp() && !isBusy) {
            tvSubtitleMeta.text = if (groupBySender) "$rowCount threads · v3.5" else "$rowCount msgs · v3.5"
        }

        if (selCount > 0) {
            headerSearch.visibility = View.GONE
            headerSelection.visibility = View.VISIBLE
            tvSelCount.text = "$selCount selected"
            recyclerPinned.visibility = View.GONE
            btnFabSearch.visibility = View.GONE
            fabPairDivider.visibility = View.GONE
            if (!isBusy) {
                fabPair.visibility = View.VISIBLE
                fabAction.show()
                fabAction.text = "Delete ($selCount)"
                fabAction.setIconResource(R.drawable.ic_delete)
                fabAction.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.gm_danger_container))
                fabAction.setTextColor(ContextCompat.getColor(this, R.color.gm_danger))
                fabAction.iconTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.gm_danger))
            }
        } else {
            headerSelection.visibility = View.GONE
            headerSearch.visibility = View.VISIBLE
            btnFabSearch.visibility = View.VISIBLE
            fabPairDivider.visibility = View.VISIBLE
            if (pinnedAdapter.itemCount > 0) recyclerPinned.visibility = View.VISIBLE
            if (!isBusy) {
                fabPair.visibility = View.VISIBLE
                fabAction.show()
                fabAction.text = "Start chat"
                fabAction.setIconResource(R.drawable.ic_add)
                fabAction.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.gm_primary_container))
                fabAction.setTextColor(ContextCompat.getColor(this, R.color.gm_on_primary_container))
                fabAction.iconTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.gm_on_primary_container))
            }
        }
    }

    private fun confirmDeleteSelected() {
        confirmDeleteIds(selectedIds.toList(), null)
    }

    private fun confirmDeleteIds(ids: List<String>, contextLabel: String?) {
        if (!hasSmsPermissions()) {
            requestSmsPermissions()
            return
        }
        if (!isDefaultSmsApp()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Set as Default SMS App")
                .setMessage("Android requires SMS to be temporarily set as default to delete messages.")
                .setPositiveButton("Set Default") { _, _ -> requestDefaultSmsRole() }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        val uniqueIds = ids.distinct()
        if (uniqueIds.isEmpty()) return
        val extra = if (contextLabel != null) " $contextLabel" else ""

        MaterialAlertDialogBuilder(this)
            .setTitle("Delete ${uniqueIds.size} message${if (uniqueIds.size == 1) "" else "s"}$extra?")
            .setMessage("This permanently removes the selected messages.")
            .setPositiveButton("Delete") { _, _ -> performDelete(uniqueIds) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performDelete(idsToDelete: List<String>) {
        setBusy(true, "Deleting 0 / ${idsToDelete.size}…")
        ioExecutor.execute {
            val result = SmsRepository.deleteMessages(contentResolver, idsToDelete) { done, total ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) tvLoading.text = "Deleting $done / $total…"
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val msg = when {
                    result.failedCount == 0 -> "Deleted ${result.deletedCount}"
                    result.lastError != null -> "Deleted ${result.deletedCount}, failed ${result.failedCount}"
                    else -> "Deleted ${result.deletedCount} (${result.failedCount} skipped)"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                selectedIds.removeAll(idsToDelete.toSet())
                loadSmsMessages()
            }
        }
    }

    companion object {
        private const val KEY_AUTO_PROMPTED = "key_auto_prompted"
        private const val KEY_GROUP_SENDERS = "key_group_senders"
        private const val SHAKE_DELTA_THRESHOLD = 9.5f
        private const val SHAKE_COOLDOWN_MS = 650L
        private const val LATEST_APK_FALLBACK_URL =
            "https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v3.5-release.apk"
    }
}
