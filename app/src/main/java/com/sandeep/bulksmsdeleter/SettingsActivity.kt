package com.sandeep.bulksmsdeleter

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Grouped Settings screen refactored into 6 visual categories with icons & short previews:
 * 1. Connectivity
 * 2. Safety & privacy
 * 3. Notifications & sound
 * 4. Display & gestures
 * 5. Smart features & suggestions
 * 6. About this app
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var outerFrame: FrameLayout
    private lateinit var galaxyView: SpaceGalaxyView
    private lateinit var topBar: LinearLayout
    private lateinit var btnBack: ImageButton
    private lateinit var tvTitle: TextView
    private lateinit var scroll: ScrollView
    private lateinit var container: LinearLayout

    private val executor = Executors.newSingleThreadExecutor()
    private var themeMode: String = AppPrefs.THEME_GALAXY
    private var pendingBackupPassphrase: String? = null

    private val backupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pass = pendingBackupPassphrase
            pendingBackupPassphrase = null
            if (uri == null || pass.isNullOrEmpty()) return@registerForActivityResult
            writeEncryptedBackup(uri, pass)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_settings)

        themeMode = AppPrefs.getThemeMode(this)
        outerFrame = findViewById(R.id.settings_outer)
        galaxyView = findViewById(R.id.settings_galaxy)
        topBar = findViewById(R.id.settings_topbar)
        btnBack = findViewById(R.id.settings_btn_back)
        tvTitle = findViewById(R.id.settings_title)
        scroll = findViewById(R.id.settings_scroll)
        container = findViewById(R.id.settings_container)

        val root = findViewById<LinearLayout>(R.id.settings_root)
        val topBase = (8 * resources.displayMetrics.density).toInt()
        val botBase = (28 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topBar.updatePadding(top = topBase + bars.top)
            scroll.updatePadding(bottom = botBase + bars.bottom)
            insets
        }

        btnBack.setOnClickListener { finish() }
        applyThemeAndBuild()
    }

    override fun onResume() {
        super.onResume()
        themeMode = AppPrefs.getThemeMode(this)
        applyThemeAndBuild()
    }

    override fun onPause() {
        super.onPause()
        galaxyView.pauseAnimation()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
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

    private fun applyThemeAndBuild() {
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val isCosmic = info.isCosmic
        val accent = accentColor()

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = isLight
        outerFrame.setBackgroundColor(
            when (themeMode) {
                AppPrefs.THEME_LIGHT -> Color.parseColor("#F2F5F7")
                AppPrefs.THEME_DARK -> Color.parseColor("#0A0D10")
                else -> Color.BLACK
            }
        )
        if (isCosmic) {
            galaxyView.visibility = View.VISIBLE
            galaxyView.setTheme(themeMode, animate = false)
            galaxyView.resumeAnimation()
        } else {
            galaxyView.pauseAnimation()
            galaxyView.visibility = View.GONE
        }

        val titleCol = Color.parseColor(if (isLight) "#142026" else "#F5F8FF")
        tvTitle.setTextColor(titleCol)
        btnBack.imageTintList = ColorStateList.valueOf(titleCol)
        topBar.setBackgroundColor(
            when {
                isLight -> Color.WHITE
                themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#B8000000")
                isCosmic -> Color.parseColor("#B0090D18")
                else -> Color.parseColor("#E6101519")
            }
        )

        buildSections(isLight, isCosmic, accent)
    }

    private fun buildSections(isLight: Boolean, isCosmic: Boolean, accent: Int) {
        container.removeAllViews()
        val d = resources.displayMetrics.density
        val cardBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GALAXY -> Color.parseColor("#B80C0C12")
            isCosmic -> Color.parseColor("#B810162B")
            else -> Color.parseColor("#161C21")
        }
        val cardStroke = Color.parseColor(
            when {
                isLight -> "#DDE6E9"
                themeMode == AppPrefs.THEME_GALAXY -> "#2EFFFFFF"
                else -> "#30FFFFFF"
            }
        )
        val primaryText = Color.parseColor(if (isLight) "#142026" else "#F5F8FF")
        val secondaryText = Color.parseColor(if (isLight) "#5C6F76" else "#9DAAC0")
        val dividerColor = Color.parseColor(if (isLight) "#E7EDF0" else "#1FFFFFFF")

        fun categoryHeader(iconRes: Int, title: String, preview: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((6 * d).toInt(), (18 * d).toInt(), (6 * d).toInt(), (8 * d).toInt())
            }
            row.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(accent)
            })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply {
                text = title
                setTextColor(accent)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
            })
            col.addView(TextView(this).apply {
                text = preview
                setTextColor(secondaryText)
                textSize = 11f
            })
            row.addView(col)
            container.addView(row)
        }

        fun makeCard(): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = 20f * d
                    setColor(cardBg)
                    setStroke((1f * d).toInt().coerceAtLeast(1), cardStroke)
                }
            }
            container.addView(card)
            return card
        }

        fun addDivider(card: LinearLayout) {
            card.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (1 * d).toInt().coerceAtLeast(1)
                ).apply {
                    marginStart = (16 * d).toInt()
                    marginEnd = (16 * d).toInt()
                }
                setBackgroundColor(dividerColor)
            })
        }

        fun addNavRow(card: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                setPadding((16 * d).toInt(), (13 * d).toInt(), (16 * d).toInt(), (13 * d).toInt())
                addView(TextView(context).apply {
                    text = title
                    setTextColor(primaryText)
                    textSize = 15f
                })
                addView(TextView(context).apply {
                    text = subtitle
                    setTextColor(secondaryText)
                    textSize = 12f
                    setPadding(0, (2 * d).toInt(), 0, 0)
                })
                setOnClickListener { onClick() }
            })
        }

        fun addSwitchRow(card: LinearLayout, title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding((16 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (12 * d).toInt()
                    }
                    addView(TextView(context).apply {
                        text = title
                        setTextColor(primaryText)
                        textSize = 15f
                    })
                    addView(TextView(context).apply {
                        text = subtitle
                        setTextColor(secondaryText)
                        textSize = 12f
                        setPadding(0, (2 * d).toInt(), 0, 0)
                    })
                }
                val sw = SwitchCompat(context).apply {
                    isChecked = checked
                    thumbTintList = ColorStateList.valueOf(if (checked) accent else Color.parseColor("#CBD5E1"))
                    setOnCheckedChangeListener { _, isNow ->
                        thumbTintList = ColorStateList.valueOf(if (isNow) accent else Color.parseColor("#CBD5E1"))
                        onToggle(isNow)
                    }
                }
                addView(textCol)
                addView(sw)
                setOnClickListener { sw.isChecked = !sw.isChecked }
            })
        }

        // 1. CONNECTIVITY
        categoryHeader(R.drawable.ic_swap, "Connectivity", "Default SMS role, Dual-SIM & Walkie-Talkie")
        makeCard().also { card ->
            val isDefault = isDefaultSmsApp()
            addNavRow(
                card,
                "Default SMS app",
                if (isDefault) "Active · full send, delete & read access" else "Not set · tap to enable"
            ) { openDefaultAppsSettings() }
            addDivider(card)
            val simCount = SmsRepository.getActiveSims(this).size
            addNavRow(
                card,
                "SIM & carrier",
                if (simCount > 1) "$simCount active SIMs · pick SIM inside any chat" else "Single / default SIM mode"
            ) { openAppSettings() }
            addDivider(card)
            addNavRow(
                card,
                "Nearby Walkie-Talkie",
                "Offline AES-256-GCM voice chat on same Wi-Fi/hotspot"
            ) { startActivity(Intent(this, WalkieTalkieActivity::class.java)) }
        }

        // 2. SAFETY & PRIVACY
        categoryHeader(R.drawable.ic_lock, "Safety & privacy", "Scam links, App Lock, Locked Chats & backup")
        makeCard().also { card ->
            addSwitchRow(
                card,
                "Scam & link protection",
                "Pause & warn before opening links from unknown senders",
                AppPrefs.isLinkProtectionEnabled(this)
            ) { AppPrefs.setLinkProtectionEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "App Lock (biometric / PIN)",
                "Require phone fingerprint, face, or PIN",
                AppPrefs.isAppLockEnabled(this)
            ) { enabled ->
                if (enabled && !AppSecurity.isDeviceLockAvailable(this)) {
                    Toast.makeText(this, "Set a phone PIN/fingerprint first", Toast.LENGTH_LONG).show()
                    applyThemeAndBuild()
                } else {
                    AppPrefs.setAppLockEnabled(this, enabled)
                }
            }
            addDivider(card)
            val locked = AppPrefs.getLockedKeys(this)
            addNavRow(
                card,
                "Locked Chats",
                if (locked.isEmpty()) "Hidden folder empty · lock any chat from Options" else "${locked.size} hidden · open from Inbox → Folders"
            ) { Toast.makeText(this, "Open Inbox → Filters → Folders → Locked Chats", Toast.LENGTH_LONG).show() }
            addDivider(card)
            addNavRow(
                card,
                "Auto-dismiss unknown banner",
                if (AppPrefs.getUnknownPromptLimit(this) == 0) "Always hidden" else "Hide after ${AppPrefs.getUnknownPromptLimit(this)} messages"
            ) {
                val choices = arrayOf("Always hide", "After 1 message", "After 3 messages", "After 5 messages", "After 10 messages")
                val vals = intArrayOf(0, 1, 3, 5, 10)
                MaterialAlertDialogBuilder(this)
                    .setTitle("Unknown-Number Prompt")
                    .setItems(choices) { _, w ->
                        AppPrefs.setUnknownPromptLimit(this, vals[w])
                        applyThemeAndBuild()
                    }.show()
            }
            addDivider(card)
            val blocked = AppPrefs.getBlockedKeys(this)
            addNavRow(
                card,
                "Blocked senders",
                if (blocked.isEmpty()) "None muted" else "${blocked.size} muted · tap to manage"
            ) { showManageSetDialog("Blocked senders", blocked) { key -> AppPrefs.toggleBlocked(this, key) } }
            addDivider(card)
            addNavRow(
                card,
                "Export encrypted backup",
                "Local AES-256-GCM .smsenc file (no cloud upload)"
            ) { promptEncryptedBackup() }
            addDivider(card)
            val certShort = AppSecurity.getSigningCertSha256(this).take(22) + "…"
            addNavRow(
                card,
                "Security & signing info",
                "FLAG_SECURE on · $certShort"
            ) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Security Summary")
                    .setMessage(
                        "✓ FLAG_SECURE blocks screenshots & recents\n" +
                            "✓ Cloud backups & transfer disabled\n" +
                            "✓ Tapjacking protection enabled\n" +
                            "✓ Pre-click scam link interstitial\n" +
                            "✓ AES-256-GCM Walkie-Talkie & Backup\n\n" +
                            "SHA-256:\n${AppSecurity.getSigningCertSha256(this)}"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
        }

        // 3. NOTIFICATIONS & SOUND
        categoryHeader(R.drawable.ic_sms_notif, "Notifications & sound", "Mark as read, Work Hours, previews & OTP")
        makeCard().also { card ->
            addSwitchRow(
                card,
                "Incoming notifications",
                "Show alerts when SMS messages arrive",
                AppPrefs.isNotificationsEnabled(this)
            ) { AppPrefs.setNotificationsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Mute Work outside hours",
                "Only notify Work folder ${AppPrefs.getWorkStartHour(this)}:00–${AppPrefs.getWorkEndHour(this)}:00",
                AppPrefs.isWorkScheduleEnabled(this)
            ) { AppPrefs.setWorkScheduleEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Show message preview",
                "Hide message body text on lock screen when off",
                AppPrefs.isNotifPreviewEnabled(this)
            ) { AppPrefs.setNotifPreviewEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Mark as read button",
                "One-tap Mark as read action in notifications",
                AppPrefs.isNotifMarkReadEnabled(this)
            ) { AppPrefs.setNotifMarkReadEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Copy OTP button",
                "One-tap Copy code action on OTP alerts",
                AppPrefs.isNotifOtpCopyEnabled(this)
            ) { AppPrefs.setNotifOtpCopyEnabled(this, it) }
            addDivider(card)
            addNavRow(
                card,
                "System sound & vibration",
                "Android notification channel settings"
            ) { openSystemNotificationSettings() }
        }

        // 4. DISPLAY & GESTURES
        categoryHeader(R.drawable.ic_filter, "Display & gestures", "Themes, fonts, compose bar & sky motion")
        makeCard().also { card ->
            addNavRow(
                card,
                "Theme",
                "${AppPrefs.themeInfo(themeMode).label} · 8 themes (swipe sky anytime)"
            ) { showThemePicker() }
            addDivider(card)
            addNavRow(
                card,
                "Global app font",
                AppPrefs.fontLabel(AppPrefs.getGlobalFont(this))
            ) {
                val labels = AppPrefs.ALL_FONTS.map { it.second }.toTypedArray()
                val idx = AppPrefs.ALL_FONTS.indexOfFirst { it.first == AppPrefs.getGlobalFont(this) }.coerceAtLeast(0)
                MaterialAlertDialogBuilder(this)
                    .setTitle("Global App Font")
                    .setSingleChoiceItems(labels, idx) { dlg, w ->
                        AppPrefs.setGlobalFont(this, AppPrefs.ALL_FONTS[w].first)
                        applyThemeAndBuild()
                        dlg.dismiss()
                    }.setNegativeButton("Cancel", null).show()
            }
            addDivider(card)
            addSwitchRow(
                card,
                "Hide voice memo button",
                "Remove mic icon from compose bar for more typing room",
                AppPrefs.isHideVoiceButton(this)
            ) { AppPrefs.setHideVoiceButton(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Floating message cards",
                "Gently float cards on cosmic sky themes",
                AppPrefs.isFloatingCardsEnabled(this)
            ) { AppPrefs.setFloatingCardsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Shake to scramble",
                "Shake phone to scatter cards across space",
                AppPrefs.isShakeScrambleEnabled(this)
            ) { AppPrefs.setShakeScrambleEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Popping chat animations",
                "Speech-bubble pop-in & float inside threads",
                AppPrefs.isChatAnimationsEnabled(this)
            ) { AppPrefs.setChatAnimationsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Swipe to delete",
                "Swipe inbox rows left or right to delete",
                AppPrefs.isSwipeDeleteEnabled(this)
            ) { AppPrefs.setSwipeDeleteEnabled(this, it) }
        }

        // 5. SMART FEATURES & SUGGESTIONS
        categoryHeader(R.drawable.ic_sparkles, "Smart features & suggestions", "On-device codes, flights, plans & contacts")
        makeCard().also { card ->
            addSwitchRow(
                card,
                "Local Smart Assistant",
                "Index OTPs, dates, flights & bills strictly on-device",
                AppPrefs.isSmartInsightsEnabled(this)
            ) { AppPrefs.setSmartInsightsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(
                card,
                "Show contact names",
                "Display saved contact names instead of raw numbers",
                AppPrefs.isShowContactsEnabled(this)
            ) {
                AppPrefs.setShowContactsEnabled(this, it)
                SmsRepository.clearContactCache()
            }
            addDivider(card)
            val pinned = AppPrefs.getPinnedKeys(this)
            addNavRow(
                card,
                "Pinned threads",
                if (pinned.isEmpty()) "None pinned" else "${pinned.size} shown in top avatars row"
            ) { showManageSetDialog("Pinned threads", pinned) { key -> AppPrefs.togglePinned(this, key) } }
        }

        // 6. ABOUT THIS APP
        categoryHeader(R.drawable.ic_help, "About this app", "Updates, permissions & license")
        makeCard().also { card ->
            addNavRow(
                card,
                "Check for updates",
                "Latest signed APK on GitHub"
            ) { checkForUpdates() }
            addDivider(card)
            addNavRow(
                card,
                "App permissions & info",
                "Open Android App Settings"
            ) { openAppSettings() }
            addDivider(card)
            addNavRow(
                card,
                "SMS v3.2",
                "Build 12 · API 26–35 · 100% local · MIT License"
            ) {
                Toast.makeText(this, "SMS v3.2 — privacy-first & on-device", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showManageSetDialog(title: String, items: Set<String>, onRemove: (String) -> Unit) {
        if (items.isEmpty()) {
            Toast.makeText(this, "List is empty", Toast.LENGTH_SHORT).show()
            return
        }
        val arr = items.sorted().toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("$title (tap to remove)")
            .setItems(arr) { _, which ->
                onRemove(arr[which])
                applyThemeAndBuild()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showThemePicker() {
        val labels = AppPrefs.ALL_THEMES.map { t ->
            if (t.isCosmic) "${t.label} (floating + shake)" else t.label
        }.toTypedArray()
        val currentIdx = AppPrefs.ALL_THEMES.indexOfFirst { it.id == themeMode }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Choose Theme")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                themeMode = AppPrefs.ALL_THEMES[which].id
                AppPrefs.setThemeMode(this, themeMode)
                applyThemeAndBuild()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptEncryptedBackup() {
        val input = EditText(this).apply {
            hint = "Passphrase (min 4 chars)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val wrap = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Encrypted SMS Backup")
            .setMessage("Encrypts all SMS locally with AES-256-GCM. Remember this passphrase.")
            .setView(wrap)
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
        Toast.makeText(this, "Encrypting backup…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val result = try {
                val items = SmsRepository.loadMessages(contentResolver, this)
                val key = AppSecurity.deriveChannelKey(passphrase)
                    ?: throw IllegalArgumentException("Invalid passphrase")
                val json = SmsRepository.buildBackupJson(items).toByteArray(Charsets.UTF_8)
                val enc = AppSecurity.encryptPacket(json, key)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(enc)
                    out.flush()
                } ?: throw IllegalStateException("Could not open file")
                "Saved encrypted backup (${items.size} msgs)"
            } catch (e: Exception) {
                "Backup failed: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) Toast.makeText(this, result, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun checkForUpdates() {
        Toast.makeText(this, "Checking GitHub…", Toast.LENGTH_SHORT).show()
        executor.execute {
            var latestApkName: String? = null
            var latestUrl = "https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v3.2-release.apk"
            var err: String? = null
            try {
                val conn = (URL("https://api.github.com/repos/sandeep2410/SMS/contents?ref=apk-download")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                if (conn.responseCode in 200..299) {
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
                    err = "HTTP ${conn.responseCode}"
                }
                conn.disconnect()
            } catch (e: Exception) {
                err = e.message ?: e.javaClass.simpleName
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when {
                    err != null -> MaterialAlertDialogBuilder(this)
                        .setTitle("Update Check")
                        .setMessage("Could not check ($err). Open download link?")
                        .setPositiveButton("Open") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl))) }
                        .setNegativeButton("Close", null)
                        .show()
                    latestApkName != null && latestApkName != "SMS-v3.2-release.apk" -> MaterialAlertDialogBuilder(this)
                        .setTitle("Update Available")
                        .setMessage("Found $latestApkName (you have v3.2). Download now?")
                        .setPositiveButton("Download") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl))) }
                        .setNegativeButton("Later", null)
                        .show()
                    else -> Toast.makeText(this, "You are on the latest version (v3.2)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun isDefaultSmsApp(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(this) == packageName
        }

    private fun openDefaultAppsSettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun openSystemNotificationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            }
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppSettings()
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
}
