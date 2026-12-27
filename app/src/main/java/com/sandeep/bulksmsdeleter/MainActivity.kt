package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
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
import android.provider.Settings
import android.provider.Telephony
import android.text.Editable
import android.text.TextWatcher
import android.view.HapticFeedbackConstants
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var galaxyView: SpaceGalaxyView
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var lastShakeMs = 0L
    private var lastAccelMag = SensorManager.GRAVITY_EARTH
    private var isScrambling = false
    private var isSwiping = false

    private val floatHandler = Handler(Looper.getMainLooper())
    private val floatRunnable = object : Runnable {
        override fun run() {
            if (!isScrambling && !isSwiping && !isBusy) {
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

    private lateinit var topContainer: FrameLayout
    private lateinit var headerSearch: LinearLayout
    private lateinit var headerSelection: LinearLayout
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var btnWalkie: ImageButton
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnSwitchDefault: ImageButton
    private lateinit var btnHelp: ImageButton
    private lateinit var btnSelClose: ImageButton
    private lateinit var tvSelCount: TextView
    private lateinit var btnSelAll: ImageButton
    private lateinit var btnSelDelete: ImageButton
    private lateinit var tvSubtitleMeta: TextView
    private lateinit var chipToggleFilters: Chip
    private lateinit var panelFilters: MaterialCardView
    private lateinit var chipGroupSenders: Chip
    private lateinit var btnResetFilters: TextView

    private lateinit var cardSetup: MaterialCardView
    private lateinit var tvSetupTitle: TextView
    private lateinit var tvSetupDesc: TextView
    private lateinit var btnSetupPrimary: MaterialButton
    private lateinit var btnSetupSettings: MaterialButton

    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var chipGroupAge: ChipGroup
    private lateinit var recyclerSms: RecyclerView
    private lateinit var layoutLoading: LinearLayout
    private lateinit var tvLoading: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var fabAction: ExtendedFloatingActionButton

    private lateinit var adapter: SmsAdapter
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var allSms: List<SmsItem> = emptyList()
    private var displayedRows: List<SmsRow> = emptyList()
    private val selectedIds = linkedSetOf<String>()

    private var activeCategory = SmsClassifier.CAT_ALL
    private var activeMinAgeDays = 0
    private var groupBySender = true // Default to conversation threads (one card per number)
    private var isBusy = false
    private var autoPrompted = false
    private var appUnlockedThisSession = false
    private var hadLoadedOnce = false

    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }
    private val fullFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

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

    private fun isAppLockEnabled(): Boolean = prefs.getBoolean(KEY_APP_LOCK, false)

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
        updateSetupCard()
        if (hadLoadedOnce && hasSmsPermissions() && !isBusy) {
            loadSmsMessages(silent = true)
        }
        galaxyView.resumeAnimation()
        floatHandler.removeCallbacks(floatRunnable)
        floatHandler.post(floatRunnable)
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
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
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        galaxyView.setTilt(ax, ay)

        val mag = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat()
        val delta = mag - lastAccelMag
        lastAccelMag = mag

        val now = System.currentTimeMillis()
        if (delta > SHAKE_DELTA_THRESHOLD && now - lastShakeMs > SHAKE_COOLDOWN_MS) {
            lastShakeMs = now
            scrambleFloatingCards()
        }
    }

    private fun scrambleFloatingCards() {
        if (isBusy || recyclerSms.childCount == 0) return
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
        floatHandler.removeCallbacks(floatRunnable)
        ioExecutor.shutdownNow()
    }

    private fun bindViews() {
        galaxyView = findViewById(R.id.galaxy_view)
        sensorManager = getSystemService(SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        topContainer = findViewById(R.id.top_container)
        headerSearch = findViewById(R.id.header_search)
        headerSelection = findViewById(R.id.header_selection)
        etSearch = findViewById(R.id.et_search)
        btnClearSearch = findViewById(R.id.btn_clear_search)
        btnWalkie = findViewById(R.id.btn_walkie)
        btnRefresh = findViewById(R.id.btn_refresh)
        btnSwitchDefault = findViewById(R.id.btn_switch_default)
        btnHelp = findViewById(R.id.btn_help)
        btnSelClose = findViewById(R.id.btn_sel_close)
        tvSelCount = findViewById(R.id.tv_sel_count)
        btnSelAll = findViewById(R.id.btn_sel_all)
        btnSelDelete = findViewById(R.id.btn_sel_delete)
        tvSubtitleMeta = findViewById(R.id.tv_subtitle_meta)
        chipToggleFilters = findViewById(R.id.chip_toggle_filters)
        panelFilters = findViewById(R.id.panel_filters)
        chipGroupSenders = findViewById(R.id.chip_group_senders)
        btnResetFilters = findViewById(R.id.btn_reset_filters)

        cardSetup = findViewById(R.id.card_setup)
        tvSetupTitle = findViewById(R.id.tv_setup_title)
        tvSetupDesc = findViewById(R.id.tv_setup_desc)
        btnSetupPrimary = findViewById(R.id.btn_setup_primary)
        btnSetupSettings = findViewById(R.id.btn_setup_settings)

        chipGroupCategory = findViewById(R.id.chip_group_category)
        chipGroupAge = findViewById(R.id.chip_group_age)
        recyclerSms = findViewById(R.id.recycler_sms)
        layoutLoading = findViewById(R.id.layout_loading)
        tvLoading = findViewById(R.id.tv_loading)
        tvEmpty = findViewById(R.id.tv_empty)
        fabAction = findViewById(R.id.fab_action)
    }

    private fun applyWindowInsets() {
        val root = findViewById<FrameLayout>(R.id.root_layout)
        val baseFabMargin = (20 * resources.displayMetrics.density).toInt()
        val baseListBottom = (104 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topContainer.updatePadding(top = sysBars.top)
            recyclerSms.updatePadding(bottom = baseListBottom + sysBars.bottom)
            fabAction.updateLayoutParams<FrameLayout.LayoutParams> {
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
        btnHelp.setOnClickListener { showHelpDialog() }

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
        btnResetFilters.setOnClickListener {
            activeCategory = SmsClassifier.CAT_ALL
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
            onOpenDetail = { row -> toggleRow(row) }
        )
        recyclerSms.layoutManager = LinearLayoutManager(this)
        recyclerSms.adapter = adapter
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
            val chip = makePillChip(text, cat == activeCategory) {
                activeCategory = cat
                applyFilters()
            }
            chipGroupCategory.addView(chip)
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
            Manifest.permission.RECEIVE_MMS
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
                tvSubtitleMeta.text = if (allSms.isEmpty()) "v2.6 · Ready" else "${displayedRows.size} ${if (groupBySender) "threads" else "msgs"} · v2.6"
            }
            !permOk -> {
                cardSetup.visibility = View.VISIBLE
                tvSubtitleMeta.text = "v2.6 · Step 1/2"
                tvSetupTitle.text = getString(R.string.setup_title)
                tvSetupDesc.text = "$permLine\n$roleLine\n\nOn Android 13+, if greyed out: App Settings → ⋮ → Allow restricted settings."
                btnSetupPrimary.text = getString(R.string.btn_grant_perm)
            }
            else -> {
                cardSetup.visibility = View.VISIBLE
                tvSubtitleMeta.text = "v2.6 · Step 2/2"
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
                "• Tap a conversation to read all messages & send replies.\n" +
                    "• Tap an avatar (or long-press) to multi-select & bulk delete.\n" +
                    "• Tap Filters to open categories, age filters & view mode.\n" +
                    "• Swipe any row to delete; shake phone to scramble in space!\n" +
                    "• Tap Mic for offline AES-256-GCM Walkie-Talkie."
            )
            .setPositiveButton("Security & Lock") { _, _ -> showSecurityDialog() }
            .setNeutralButton("App Settings") { _, _ -> openAppSettings() }
            .setNegativeButton("OK", null)
            .show()
    }

    private fun showSecurityDialog() {
        val lockOn = isAppLockEnabled()
        val certShort = AppSecurity.getSigningCertSha256(this).take(23) + "…"
        MaterialAlertDialogBuilder(this)
            .setTitle("Security & Privacy")
            .setMessage(
                "✓ FLAG_SECURE (no screenshots/recents)\n" +
                    "✓ Backups & cloud transfer disabled\n" +
                    "✓ Tapjacking protection active\n" +
                    "✓ 100% offline SMS · zero tracking\n" +
                    "✓ AES-256-GCM Walkie-Talkie PIN\n" +
                    "App Lock: ${if (lockOn) "ON" else "OFF"}\n" +
                    "Sig: $certShort"
            )
            .setPositiveButton(if (lockOn) "Disable App Lock" else "Enable App Lock") { _, _ ->
                if (!lockOn && !AppSecurity.isDeviceLockAvailable(this)) {
                    Toast.makeText(this, "Set a phone PIN/fingerprint first", Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit().putBoolean(KEY_APP_LOCK, !lockOn).apply()
                    Toast.makeText(this, "App Lock ${if (!lockOn) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Switch Default") { _, _ -> openDefaultAppsSettings() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun handleIncomingSendIntent(intent: Intent?) {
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
                SmsRepository.loadMessages(contentResolver)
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
                if (error != null && !silent) Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun applyFilters() {
        val query = etSearch.text?.toString().orEmpty()
        val now = System.currentTimeMillis()
        val filtered = allSms.filter { item ->
            SmsClassifier.matchesFilters(item, activeCategory, query, activeMinAgeDays, now)
        }
        displayedRows = if (groupBySender) {
            SmsClassifier.groupRowsBySender(filtered)
        } else {
            SmsClassifier.toFlatRows(filtered)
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
        val allIds = displayedRows.flatMap { it.ids }.distinct()
        val allSelected = allIds.all { selectedIds.contains(it) }
        if (allSelected) allIds.forEach { selectedIds.remove(it) } else allIds.forEach { selectedIds.add(it) }
        adapter.notifyDataSetChanged()
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val selCount = selectedIds.size
        val rowCount = displayedRows.size

        if (hasSmsPermissions() && isDefaultSmsApp() && !isBusy) {
            tvSubtitleMeta.text = if (groupBySender) "$rowCount threads" else "$rowCount msgs"
        }

        if (selCount > 0) {
            headerSearch.visibility = View.GONE
            headerSelection.visibility = View.VISIBLE
            tvSelCount.text = "$selCount selected"
            if (!isBusy) {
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
            if (!isBusy) {
                fabAction.show()
                fabAction.text = "New"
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
        private const val PREFS_NAME = "sms_security_prefs"
        private const val KEY_APP_LOCK = "key_app_lock"
        private const val KEY_AUTO_PROMPTED = "key_auto_prompted"
        private const val KEY_GROUP_SENDERS = "key_group_senders"
        private const val SHAKE_DELTA_THRESHOLD = 9.5f
        private const val SHAKE_COOLDOWN_MS = 650L
    }
}
