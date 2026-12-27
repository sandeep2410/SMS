package com.sandeep.bulksmsdeleter

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.text.Editable
import android.text.TextWatcher
import android.view.View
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
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var cardSetup: MaterialCardView
    private lateinit var tvSetupTitle: TextView
    private lateinit var tvSetupDesc: TextView
    private lateinit var btnSetupPrimary: MaterialButton
    private lateinit var btnSetupSettings: MaterialButton
    private lateinit var etSearch: TextInputEditText
    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var chipGroupAge: ChipGroup
    private lateinit var recyclerSms: RecyclerView
    private lateinit var layoutLoading: LinearLayout
    private lateinit var tvLoading: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var tvSelectedCount: TextView
    private lateinit var tvShownCount: TextView
    private lateinit var btnSelectAll: MaterialButton
    private lateinit var btnDelete: MaterialButton

    private lateinit var adapter: SmsAdapter
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var allSms: List<SmsItem> = emptyList()
    private var displayedSms: List<SmsItem> = emptyList()
    private val selectedIds = linkedSetOf<String>()

    private var activeCategory = SmsClassifier.CAT_ALL
    private var activeMinAgeDays = 0
    private var isBusy = false
    private var autoPrompted = false

    private val fullFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

    private val ageOptions = listOf(
        0 to "Any time",
        7 to "> 7 days",
        30 to "> 30 days",
        90 to "> 90 days",
        365 to "> 1 year"
    )

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            updateSetupCard()
            if (hasSmsPermissions()) {
                loadSmsMessages()
                if (!isDefaultSmsApp()) {
                    requestDefaultSmsRole()
                }
            } else {
                showPermissionHelpHint()
                renderEmptyState()
            }
        }

    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateSetupCard()
            if (isDefaultSmsApp()) {
                Toast.makeText(this, "Default SMS enabled — you can now delete messages", Toast.LENGTH_SHORT).show()
                if (hasSmsPermissions() && allSms.isEmpty()) {
                    loadSmsMessages()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        autoPrompted = savedInstanceState?.getBoolean(KEY_AUTO_PROMPTED, false) ?: false

        bindViews()
        applyWindowInsets()
        setupToolbar()
        setupList()
        setupSearch()
        setupAgeChips()
        setupCategoryChips()
        setupButtons()

        handleIncomingSendIntent(intent)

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
    }

    override fun onResume() {
        super.onResume()
        updateSetupCard()
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdownNow()
    }

    private fun bindViews() {
        toolbar = findViewById(R.id.toolbar)
        cardSetup = findViewById(R.id.card_setup)
        tvSetupTitle = findViewById(R.id.tv_setup_title)
        tvSetupDesc = findViewById(R.id.tv_setup_desc)
        btnSetupPrimary = findViewById(R.id.btn_setup_primary)
        btnSetupSettings = findViewById(R.id.btn_setup_settings)
        etSearch = findViewById(R.id.et_search)
        chipGroupCategory = findViewById(R.id.chip_group_category)
        chipGroupAge = findViewById(R.id.chip_group_age)
        recyclerSms = findViewById(R.id.recycler_sms)
        layoutLoading = findViewById(R.id.layout_loading)
        tvLoading = findViewById(R.id.tv_loading)
        tvEmpty = findViewById(R.id.tv_empty)
        tvSelectedCount = findViewById(R.id.tv_selected_count)
        tvShownCount = findViewById(R.id.tv_shown_count)
        btnSelectAll = findViewById(R.id.btn_select_all)
        btnDelete = findViewById(R.id.btn_delete)
    }

    private fun applyWindowInsets() {
        val bottomBar = findViewById<LinearLayout>(R.id.bottom_bar)
        val root = findViewById<LinearLayout>(R.id.root_layout)
        val typedValue = android.util.TypedValue()
        val actionBarHeight = if (theme.resolveAttribute(android.R.attr.actionBarSize, typedValue, true)) {
            android.util.TypedValue.complexToDimensionPixelSize(typedValue.data, resources.displayMetrics)
        } else {
            (56 * resources.displayMetrics.density).toInt()
        }
        val baseBottom = (10 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.layoutParams = toolbar.layoutParams.apply {
                height = actionBarHeight + sysBars.top
            }
            toolbar.updatePadding(top = sysBars.top)
            bottomBar.updatePadding(bottom = baseBottom + sysBars.bottom)
            insets
        }
    }

    private fun setupToolbar() {
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_refresh -> {
                    if (hasSmsPermissions()) loadSmsMessages() else requestSmsPermissions()
                    true
                }
                R.id.action_switch_default -> {
                    openDefaultAppsSettings()
                    true
                }
                R.id.action_help -> {
                    showHelpDialog()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupList() {
        adapter = SmsAdapter(
            isSelectedProvider = { id -> selectedIds.contains(id) },
            onToggleSelection = { item -> toggleItem(item) },
            onOpenDetail = { item -> showMessageDetail(item) }
        )
        recyclerSms.layoutManager = LinearLayoutManager(this)
        recyclerSms.adapter = adapter
    }

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupCategoryChips() {
        chipGroupCategory.setOnCheckedStateChangeListener(null)
        chipGroupCategory.removeAllViews()
        SmsClassifier.ALL_CATEGORIES.forEach { cat ->
            val count = if (cat == SmsClassifier.CAT_ALL) allSms.size else allSms.count { it.category == cat }
            val labelText = cat.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = if (allSms.isEmpty()) labelText else "$labelText ($count)"
                isCheckable = true
                isChecked = cat == activeCategory
                tag = cat
                setEnsureMinTouchTargetSize(false)
                setOnClickListener {
                    activeCategory = cat
                    applyFilters()
                }
            }
            chipGroupCategory.addView(chip)
        }
    }

    private fun setupAgeChips() {
        chipGroupAge.removeAllViews()
        ageOptions.forEach { (days, label) ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = label
                isCheckable = true
                isChecked = days == activeMinAgeDays
                setEnsureMinTouchTargetSize(false)
                setOnClickListener {
                    activeMinAgeDays = days
                    applyFilters()
                }
            }
            chipGroupAge.addView(chip)
        }
    }

    private fun setupButtons() {
        btnSetupPrimary.setOnClickListener {
            if (!hasSmsPermissions()) {
                requestSmsPermissions()
            } else {
                requestDefaultSmsRole()
            }
        }
        btnSetupSettings.setOnClickListener { openAppSettings() }
        btnSelectAll.setOnClickListener { toggleSelectAll() }
        btnDelete.setOnClickListener { confirmDelete() }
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

    private fun hasSmsPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun isDefaultSmsApp(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(this) == packageName
        }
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
                    } catch (_: ActivityNotFoundException) {
                        // Fall through to settings
                    }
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
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Open Android Settings → Apps → Bulk SMS", Toast.LENGTH_LONG).show()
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
                if (allSms.isEmpty()) {
                    toolbar.subtitle = "v2.1 · Ready"
                }
            }
            !permOk -> {
                cardSetup.visibility = View.VISIBLE
                toolbar.subtitle = "v2.1 · Setup step 1 of 2"
                tvSetupTitle.text = getString(R.string.setup_title)
                tvSetupDesc.text =
                    "$permLine\n$roleLine\n\n" +
                        "Tap Allow SMS Access. On Android 13+, if greyed out, tap App Settings → menu (⋮) → Allow restricted settings."
                btnSetupPrimary.text = getString(R.string.btn_grant_perm)
            }
            else -> {
                cardSetup.visibility = View.VISIBLE
                toolbar.subtitle = "v2.1 · Setup step 2 of 2"
                tvSetupTitle.text = "One step left to enable deletion"
                tvSetupDesc.text =
                    "$permLine\n$roleLine\n\n" +
                        "Android only allows the default SMS app to permanently delete messages. Set Bulk SMS as default while cleaning, then switch back anytime using the swap icon (⇄) above."
                btnSetupPrimary.text = getString(R.string.btn_set_default)
            }
        }
    }

    private fun showPermissionHelpHint() {
        MaterialAlertDialogBuilder(this)
            .setTitle("SMS Permission Needed")
            .setMessage(
                "To read and delete messages, Android needs SMS permission.\n\n" +
                    "If Android blocks it as a \"Restricted setting\" (common for sideloaded APKs on Android 13+):\n" +
                    "1. Tap App Settings below\n" +
                    "2. Tap the 3 dots (⋮) in the top-right\n" +
                    "3. Choose \"Allow restricted settings\"\n" +
                    "4. Return and grant SMS access"
            )
            .setPositiveButton("App Settings") { _, _ -> openAppSettings() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help_title)
            .setMessage(
                "1. Grant SMS Access so Bulk SMS can read your inbox.\n" +
                    "2. Set as Default SMS App so Android lets this app delete messages.\n" +
                    "   • Incoming texts received while default are still saved and notified.\n" +
                    "3. Filter by category (Promo, OTP, Bank, Personal, Other), age (>30 days, >1 year), or search keyword.\n" +
                    "4. Long-press any message to read the full text or select all from that sender.\n" +
                    "5. Tap the Swap icon (⇄) in the top bar anytime to switch back to Google Messages or Samsung Messages.\n\n" +
                    "Note: On sideloaded APKs, Android Play Protect warns whenever an app requests SMS access. Use App Settings → ⋮ → Allow restricted settings if toggles are locked."
            )
            .setPositiveButton("App Settings") { _, _ -> openAppSettings() }
            .setNeutralButton("Switch Default") { _, _ -> openDefaultAppsSettings() }
            .setNegativeButton("OK", null)
            .show()
    }

    private fun handleIncomingSendIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SENDTO) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Bulk SMS Manager")
                .setMessage(
                    "Bulk SMS is built for cleaning and deleting messages. To compose a new SMS, switch back to your main messaging app."
                )
                .setPositiveButton("Switch Default App") { _, _ -> openDefaultAppsSettings() }
                .setNegativeButton("Stay Here", null)
                .show()
        }
    }

    private fun setBusy(busy: Boolean, label: String = "Loading messages…") {
        isBusy = busy
        layoutLoading.visibility = if (busy) View.VISIBLE else View.GONE
        tvLoading.text = label
        if (busy) {
            tvEmpty.visibility = View.GONE
            recyclerSms.visibility = View.INVISIBLE
        } else {
            recyclerSms.visibility = View.VISIBLE
        }
        btnDelete.isEnabled = !busy && selectedIds.isNotEmpty()
        btnSelectAll.isEnabled = !busy && displayedSms.isNotEmpty()
    }

    private fun loadSmsMessages() {
        if (!hasSmsPermissions()) {
            renderEmptyState()
            return
        }
        setBusy(true, "Loading messages…")
        ioExecutor.execute {
            val loaded: List<SmsItem>
            var error: String? = null
            loaded = try {
                SmsRepository.loadMessages(contentResolver)
            } catch (e: SecurityException) {
                error = "Allow SMS access in App Settings to load messages."
                emptyList()
            } catch (e: Exception) {
                error = "Could not load SMS: ${e.message ?: e.javaClass.simpleName}"
                emptyList()
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                allSms = loaded
                val validIds = loaded.mapTo(HashSet()) { it.id }
                selectedIds.retainAll(validIds)
                toolbar.subtitle = "${loaded.size} message${if (loaded.size == 1) "" else "s"}"
                setupCategoryChips()
                setBusy(false)
                applyFilters()
                if (error != null) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun applyFilters() {
        val query = etSearch.text?.toString().orEmpty()
        val now = System.currentTimeMillis()
        displayedSms = allSms.filter { item ->
            SmsClassifier.matchesFilters(item, activeCategory, query, activeMinAgeDays, now)
        }
        adapter.submitList(displayedSms)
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
            displayedSms.isEmpty() -> {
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

    private fun toggleItem(item: SmsItem) {
        if (isBusy) return
        if (!selectedIds.remove(item.id)) {
            selectedIds.add(item.id)
        }
        val pos = displayedSms.indexOfFirst { it.id == item.id }
        if (pos >= 0) adapter.notifyItemChanged(pos)
        updateSelectionUi()
    }

    private fun toggleSelectAll() {
        if (isBusy || displayedSms.isEmpty()) return
        val allShownSelected = displayedSms.all { selectedIds.contains(it.id) }
        if (allShownSelected) {
            displayedSms.forEach { selectedIds.remove(it.id) }
        } else {
            displayedSms.forEach { selectedIds.add(it.id) }
        }
        adapter.notifyDataSetChanged()
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val selCount = selectedIds.size
        val shownCount = displayedSms.size
        tvSelectedCount.text = "$selCount selected"
        tvShownCount.text = "$shownCount message${if (shownCount == 1) "" else "s"} shown"
        val allShownSelected = shownCount > 0 && displayedSms.all { selectedIds.contains(it.id) }
        btnSelectAll.text = getString(if (allShownSelected) R.string.btn_clear_sel else R.string.btn_select_all)
        btnSelectAll.isEnabled = !isBusy && shownCount > 0
        btnDelete.isEnabled = !isBusy && selCount > 0
        btnDelete.text = if (selCount > 0) "Delete ($selCount)" else getString(R.string.btn_delete)
    }

    private fun showMessageDetail(item: SmsItem) {
        val senderCount = allSms.count { it.address.equals(item.address, ignoreCase = true) }
        MaterialAlertDialogBuilder(this)
            .setTitle(item.address)
            .setMessage(
                "${fullFmt.format(Date(item.dateMillis))}  •  ${item.category}\n\n${item.body}"
            )
            .setPositiveButton("Select sender ($senderCount)") { _, _ ->
                allSms.filter { it.address.equals(item.address, ignoreCase = true) }
                    .forEach { selectedIds.add(it.id) }
                adapter.notifyDataSetChanged()
                updateSelectionUi()
            }
            .setNeutralButton("Close", null)
            .show()
    }

    private fun confirmDelete() {
        if (!hasSmsPermissions()) {
            requestSmsPermissions()
            return
        }
        if (!isDefaultSmsApp()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Set as Default SMS App First")
                .setMessage(
                    "Android blocks deleting messages unless this app is temporarily set as your default SMS app. You can switch back right after."
                )
                .setPositiveButton("Set Default") { _, _ -> requestDefaultSmsRole() }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        val count = selectedIds.size
        if (count == 0) return

        MaterialAlertDialogBuilder(this)
            .setTitle("Delete $count message${if (count == 1) "" else "s"}?")
            .setMessage("This permanently removes the selected SMS messages from your device and cannot be undone.")
            .setPositiveButton("Delete") { _, _ -> performDelete(selectedIds.toList()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performDelete(idsToDelete: List<String>) {
        setBusy(true, "Deleting 0 / ${idsToDelete.size}…")
        ioExecutor.execute {
            val result = SmsRepository.deleteMessages(contentResolver, idsToDelete) { done, total ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        tvLoading.text = "Deleting $done / $total…"
                    }
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val msg = when {
                    result.failedCount == 0 -> "Deleted ${result.deletedCount} message${if (result.deletedCount == 1) "" else "s"}"
                    result.lastError != null -> "Deleted ${result.deletedCount}, failed ${result.failedCount}: ${result.lastError}"
                    else -> "Deleted ${result.deletedCount} (${result.failedCount} already removed or blocked)"
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                selectedIds.clear()
                loadSmsMessages()
            }
        }
    }

    companion object {
        private const val KEY_AUTO_PROMPTED = "key_auto_prompted"
    }
}
