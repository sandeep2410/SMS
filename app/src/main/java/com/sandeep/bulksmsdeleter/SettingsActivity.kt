package com.sandeep.bulksmsdeleter

import android.app.TimePickerDialog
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
 * Refined 6-category Settings screen in the Obsidian Steel design language:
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
    private val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private var themeMode: String = AppPrefs.THEME_OBSIDIAN
    private var pendingBackupPassphrase: String? = null
    private var pendingRestorePassphrase: String? = null

    private val backupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pass = pendingBackupPassphrase; pendingBackupPassphrase = null
            if (uri != null && !pass.isNullOrEmpty()) writeEncryptedBackup(uri, pass)
        }

    private val backupRestoreLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val pass = pendingRestorePassphrase; pendingRestorePassphrase = null
            if (uri != null && !pass.isNullOrEmpty()) readEncryptedBackup(uri, pass)
        }

    private val csvExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) writePlainExport(uri, asCsv = true)
        }

    private val txtExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) writePlainExport(uri, asCsv = false)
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

    override fun onPause() { super.onPause(); galaxyView.pauseAnimation() }
    override fun onDestroy() { super.onDestroy(); executor.shutdownNow() }

    private fun applyThemeAndBuild() {
        val info = AppPrefs.themeInfo(themeMode)
        val isLight = info.isLight
        val isCosmic = info.isCosmic
        val accent = Color.parseColor(info.accentHex)

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = isLight
        outerFrame.setBackgroundColor(
            when (themeMode) {
                AppPrefs.THEME_SILVER -> Color.parseColor("#F4F5F7")
                AppPrefs.THEME_GRAPHITE -> Color.parseColor("#111418")
                else -> Color.BLACK
            }
        )
        if (isCosmic) {
            galaxyView.visibility = View.VISIBLE; galaxyView.setTheme(themeMode, animate = false); galaxyView.resumeAnimation()
        } else {
            galaxyView.pauseAnimation(); galaxyView.visibility = View.GONE
        }

        val titleCol = Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2")
        tvTitle.setTextColor(titleCol)
        AppPrefs.applyGlobalFont(tvTitle, this, Typeface.BOLD)
        btnBack.imageTintList = ColorStateList.valueOf(titleCol)
        topBar.setBackgroundColor(
            when {
                isLight -> Color.parseColor("#F5F4F5F7")
                themeMode == AppPrefs.THEME_GRAPHITE -> Color.parseColor("#EE14181D")
                else -> Color.parseColor("#E60B0D11")
            }
        )
        buildSections(isLight, isCosmic, accent)
    }

    private fun buildSections(isLight: Boolean, isCosmic: Boolean, accent: Int) {
        container.removeAllViews()
        val d = resources.displayMetrics.density
        val cardBg = when {
            isLight -> Color.WHITE
            themeMode == AppPrefs.THEME_GRAPHITE -> Color.parseColor("#161A20")
            isCosmic -> Color.parseColor("#B80C0F14")
            else -> Color.parseColor("#0E1015")
        }
        val cardStroke = Color.parseColor(if (isLight) "#14000000" else "#1FFFFFFF")
        val primaryText = Color.parseColor(if (isLight) "#151E2B" else "#ECEEF2")
        val secondaryText = Color.parseColor(if (isLight) "#647080" else "#8D94A1")
        val dividerColor = Color.parseColor(if (isLight) "#12000000" else "#16FFFFFF")

        fun categoryHeader(iconRes: Int, title: String, preview: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding((6 * d).toInt(), (20 * d).toInt(), (6 * d).toInt(), (8 * d).toInt())
            }
            row.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt()).apply { marginEnd = (8 * d).toInt() }
                setImageResource(iconRes); imageTintList = ColorStateList.valueOf(accent)
            })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply {
                text = title.uppercase(Locale.ROOT)
                setTextColor(accent); textSize = 11f; letterSpacing = 0.08f
                typeface = AppPrefs.resolveTypeface(this@SettingsActivity, Typeface.BOLD)
            })
            col.addView(TextView(this).apply {
                text = preview; setTextColor(secondaryText); textSize = 11f
                typeface = AppPrefs.resolveTypeface(this@SettingsActivity)
            })
            row.addView(col); container.addView(row)
        }

        fun makeCard(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 14f * d; setColor(cardBg); setStroke((0.8f * d).toInt().coerceAtLeast(1), cardStroke)
            }
        }.also { container.addView(it) }

        fun addDivider(card: LinearLayout) {
            card.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (0.75f * d).toInt().coerceAtLeast(1)).apply {
                    marginStart = (16 * d).toInt(); marginEnd = (16 * d).toInt()
                }
                setBackgroundColor(dividerColor)
            })
        }

        fun addNavRow(card: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; isClickable = true; isFocusable = true
                setPadding((16 * d).toInt(), (13 * d).toInt(), (16 * d).toInt(), (13 * d).toInt())
                addView(TextView(context).apply { text = title; setTextColor(primaryText); textSize = 14.5f; typeface = AppPrefs.resolveTypeface(context) })
                addView(TextView(context).apply { text = subtitle; setTextColor(secondaryText); textSize = 12f; setPadding(0, (2 * d).toInt(), 0, 0); typeface = AppPrefs.resolveTypeface(context) })
                setOnClickListener { onClick() }
            })
        }

        fun addSwitchRow(card: LinearLayout, title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; isClickable = true; isFocusable = true
                setPadding((16 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (12 * d).toInt() }
                    addView(TextView(context).apply { text = title; setTextColor(primaryText); textSize = 14.5f; typeface = AppPrefs.resolveTypeface(context) })
                    addView(TextView(context).apply { text = subtitle; setTextColor(secondaryText); textSize = 12f; setPadding(0, (2 * d).toInt(), 0, 0); typeface = AppPrefs.resolveTypeface(context) })
                }
                val sw = SwitchCompat(context).apply {
                    isChecked = checked
                    thumbTintList = ColorStateList.valueOf(if (checked) accent else Color.parseColor("#8D94A1"))
                    setOnCheckedChangeListener { _, isNow ->
                        thumbTintList = ColorStateList.valueOf(if (isNow) accent else Color.parseColor("#8D94A1"))
                        onToggle(isNow)
                    }
                }
                addView(col); addView(sw)
                setOnClickListener { sw.isChecked = !sw.isChecked }
            })
        }

        // 1. CONNECTIVITY
        categoryHeader(R.drawable.ic_swap, "Connectivity", "Default role, Dual-SIM, Scheduled & Walkie-Talkie")
        makeCard().also { card ->
            addNavRow(card, "Default SMS app", if (isDefaultSmsApp()) "Active · full send, delete & read access" else "Not set · tap to enable") { openDefaultAppsSettings() }
            addDivider(card)
            val sims = SmsRepository.getActiveSims(this)
            val savedSub = AppPrefs.getDefaultSimSubId(this)
            val simLabel = sims.firstOrNull { it.subscriptionId == savedSub }?.label
                ?: if (sims.size > 1) "${sims.size} active SIMs · tap to choose default" else "Single / default SIM"
            addNavRow(card, "Default SIM & carrier", simLabel) {
                if (sims.size > 1) {
                    val labels = sims.map { it.label }.toTypedArray()
                    MaterialAlertDialogBuilder(this).setTitle("Default Sending SIM").setItems(labels) { _, w ->
                        AppPrefs.setDefaultSimSubId(this, sims[w].subscriptionId)
                        applyThemeAndBuild()
                    }.show()
                } else openAppSettings()
            }
            addDivider(card)
            addSwitchRow(card, "Delivery reports", "Request carrier confirmation for sent SMS", AppPrefs.isDeliveryReportsEnabled(this)) { AppPrefs.setDeliveryReportsEnabled(this, it) }
            addDivider(card)
            val delay = AppPrefs.getSendDelaySeconds(this)
            addNavRow(card, "Undo Send delay", if (delay == 0) "Off · send immediately" else "${delay}s countdown with Undo") {
                val labels = arrayOf("Off (instant)", "3 seconds", "5 seconds", "10 seconds")
                val vals = intArrayOf(0, 3, 5, 10)
                MaterialAlertDialogBuilder(this).setTitle("Send Delay / Undo").setItems(labels) { _, w ->
                    AppPrefs.setSendDelaySeconds(this, vals[w]); applyThemeAndBuild()
                }.show()
            }
            addDivider(card)
            val sig = AppPrefs.getSmsSignature(this)
            addNavRow(card, "SMS signature", if (sig.isEmpty()) "None · tap to add" else sig) { showSignatureDialog() }
            addDivider(card)
            val scheduled = AppPrefs.getScheduled(this)
            addNavRow(card, "Scheduled messages", if (scheduled.isEmpty()) "None queued · long-press Send to schedule" else "${scheduled.size} scheduled · tap to manage") { showScheduledDialog(scheduled) }
            addDivider(card)
            addNavRow(card, "Nearby Walkie-Talkie", "Offline AES-256-GCM voice on local Wi-Fi/hotspot") { startActivity(Intent(this, WalkieTalkieActivity::class.java)) }
        }

        // 2. SAFETY & PRIVACY
        categoryHeader(R.drawable.ic_lock, "Safety & privacy", "Link shield, App Lock, Spam rules & encrypted backup")
        makeCard().also { card ->
            addSwitchRow(card, "Scam & link protection", "Warn before opening suspicious links", AppPrefs.isLinkProtectionEnabled(this)) { AppPrefs.setLinkProtectionEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Auto-clean old OTPs", "Automatically remove unpinned OTPs older than 24h", AppPrefs.isAutoCleanOtpEnabled(this)) { AppPrefs.setAutoCleanOtpEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "App Lock (biometric / PIN)", "Require device fingerprint, face, or PIN", AppPrefs.isAppLockEnabled(this)) { enabled ->
                if (enabled && !AppSecurity.isDeviceLockAvailable(this)) {
                    Toast.makeText(this, "Set a phone PIN/fingerprint first", Toast.LENGTH_LONG).show(); applyThemeAndBuild()
                } else AppPrefs.setAppLockEnabled(this, enabled)
            }
            addDivider(card)
            val locked = AppPrefs.getLockedKeys(this).size
            addNavRow(card, "Locked Chats", if (locked == 0) "Empty · lock any chat from Options" else "$locked hidden · open from Inbox → Folders") {
                Toast.makeText(this, "Open Inbox → Filters → Folders → Locked Chats", Toast.LENGTH_LONG).show()
            }
            addDivider(card)
            val spamKw = AppPrefs.getSpamKeywords(this)
            addNavRow(card, "Spam keywords", if (spamKw.isEmpty()) "None set · tap to add blocked words" else spamKw.joinToString(", ")) { showSpamKeywordsDialog() }
            addDivider(card)
            val blocked = AppPrefs.getBlockedKeys(this)
            addNavRow(card, "Blocked senders", if (blocked.isEmpty()) "None muted" else "${blocked.size} blocked · tap to manage") {
                showManageSetDialog("Blocked senders", blocked) { AppPrefs.toggleBlocked(this, it) }
            }
            addDivider(card)
            addNavRow(card, "Auto-dismiss unknown banner", if (AppPrefs.getUnknownPromptLimit(this) == 0) "Always hidden" else "Hide after ${AppPrefs.getUnknownPromptLimit(this)} messages") {
                val choices = arrayOf("Always hide", "After 1 message", "After 3 messages", "After 5 messages", "After 10 messages")
                val vals = intArrayOf(0, 1, 3, 5, 10)
                MaterialAlertDialogBuilder(this).setTitle("Unknown-Number Prompt").setItems(choices) { _, w ->
                    AppPrefs.setUnknownPromptLimit(this, vals[w]); applyThemeAndBuild()
                }.show()
            }
            addDivider(card)
            addNavRow(card, "Export encrypted backup", "Save local AES-256-GCM .smsenc archive") { promptBackupPassphrase(isRestore = false) }
            addDivider(card)
            addNavRow(card, "Restore encrypted backup", "Decrypt & import messages from .smsenc file") { promptBackupPassphrase(isRestore = true) }
            addDivider(card)
            addNavRow(card, "Export readable CSV / TXT", "Save local spreadsheet or text log") {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                MaterialAlertDialogBuilder(this)
                    .setTitle("Export Messages")
                    .setItems(arrayOf("CSV spreadsheet (.csv)", "Plain text log (.txt)")) { _, w ->
                        if (w == 0) csvExportLauncher.launch("sms-export-$stamp.csv")
                        else txtExportLauncher.launch("sms-export-$stamp.txt")
                    }.setNegativeButton("Cancel", null).show()
            }
            addDivider(card)
            val certShort = AppSecurity.getSigningCertSha256(this).take(22) + "…"
            addNavRow(card, "Security & signing fingerprint", "FLAG_SECURE active · $certShort") {
                MaterialAlertDialogBuilder(this).setTitle("Security Summary").setMessage(
                    "• FLAG_SECURE blocks screenshots & recents\n• Cloud backups disabled\n• Tapjacking guard active\n• Pre-click link scam warning\n• AES-256-GCM Walkie-Talkie & Backup\n\nSHA-256:\n${AppSecurity.getSigningCertSha256(this)}"
                ).setPositiveButton("OK", null).show()
            }
        }

        // 3. NOTIFICATIONS & SOUND
        categoryHeader(R.drawable.ic_sms_notif, "Notifications & sound", "Inline reply, Mark as read & Work Hours")
        makeCard().also { card ->
            addSwitchRow(card, "Incoming notifications", "Alert when SMS messages arrive", AppPrefs.isNotificationsEnabled(this)) { AppPrefs.setNotificationsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Mute Work outside hours", "Active ${formatHour(AppPrefs.getWorkStartHour(this))}–${formatHour(AppPrefs.getWorkEndHour(this))}", AppPrefs.isWorkScheduleEnabled(this)) { AppPrefs.setWorkScheduleEnabled(this, it) }
            addDivider(card)
            addNavRow(card, "Set Work Hours", "${formatHour(AppPrefs.getWorkStartHour(this))} to ${formatHour(AppPrefs.getWorkEndHour(this))}") { pickWorkHours() }
            addDivider(card)
            addSwitchRow(card, "Show message preview", "Hide body text on lock screen when off", AppPrefs.isNotifPreviewEnabled(this)) { AppPrefs.setNotifPreviewEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Mark as read action", "One-tap Mark as read in notification shade", AppPrefs.isNotifMarkReadEnabled(this)) { AppPrefs.setNotifMarkReadEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Copy OTP action", "One-tap Copy code on OTP alerts", AppPrefs.isNotifOtpCopyEnabled(this)) { AppPrefs.setNotifOtpCopyEnabled(this, it) }
            addDivider(card)
            addNavRow(card, "System sound & vibration", "Open Android notification channel controls") { openSystemNotificationSettings() }
        }

        // 4. DISPLAY & GESTURES
        categoryHeader(R.drawable.ic_filter, "Display & gestures", "Obsidian / Graphite / Silver themes, fonts & motion")
        makeCard().also { card ->
            addNavRow(card, "Theme", "${AppPrefs.themeInfo(themeMode).label} · swipe sky to switch") { showThemePicker() }
            addDivider(card)
            addNavRow(card, "Global typeface", AppPrefs.fontLabel(AppPrefs.getGlobalFont(this))) { showFontPicker() }
            addDivider(card)
            addSwitchRow(card, "Hide voice button", "Remove mic icon from compose bar", AppPrefs.isHideVoiceButton(this)) { AppPrefs.setHideVoiceButton(this, it) }
            addDivider(card)
            addSwitchRow(card, "Floating cosmic motion", "Subtle drift on Starlight / Sapphire / Pine themes", AppPrefs.isFloatingCardsEnabled(this)) { AppPrefs.setFloatingCardsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Shake to scramble", "Optional shake physics on cosmic themes", AppPrefs.isShakeScrambleEnabled(this)) { AppPrefs.setShakeScrambleEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Smooth chat transitions", "Subtle fade & glide inside threads", AppPrefs.isChatAnimationsEnabled(this)) { AppPrefs.setChatAnimationsEnabled(this, it) }
            addDivider(card)
            addSwitchRow(card, "Swipe to delete", "Swipe inbox rows left or right to remove", AppPrefs.isSwipeDeleteEnabled(this)) { AppPrefs.setSwipeDeleteEnabled(this, it) }
        }

        // 5. SMART FEATURES & SUGGESTIONS
        categoryHeader(R.drawable.ic_sparkles, "Smart features & suggestions", "On-device insights, templates & contacts")
        makeCard().also { card ->
            addSwitchRow(card, "Local Smart Assistant", "Extract OTPs, trips, bills & plans on-device", AppPrefs.isSmartInsightsEnabled(this)) { AppPrefs.setSmartInsightsEnabled(this, it) }
            addDivider(card)
            addNavRow(card, "Quick Reply templates", "${AppPrefs.getTemplates(this).size} saved replies · tap to edit") { showTemplatesEditor() }
            addDivider(card)
            addSwitchRow(card, "Show contact names & photos", "Resolve saved contacts on device", AppPrefs.isShowContactsEnabled(this)) {
                AppPrefs.setShowContactsEnabled(this, it); SmsRepository.clearContactCache()
            }
            addDivider(card)
            val pinned = AppPrefs.getPinnedKeys(this)
            addNavRow(card, "Pinned conversations", if (pinned.isEmpty()) "None pinned" else "${pinned.size} shown above inbox") {
                showManageSetDialog("Pinned conversations", pinned) { AppPrefs.togglePinned(this, it) }
            }
            addDivider(card)
            val archived = AppPrefs.getArchivedKeys(this)
            addNavRow(card, "Archived conversations", if (archived.isEmpty()) "None archived" else "${archived.size} archived · tap to restore") {
                showManageSetDialog("Archived conversations", archived) { AppPrefs.toggleArchived(this, it) }
            }
        }

        // 6. ABOUT THIS APP
        categoryHeader(R.drawable.ic_help, "About this app", "Updates, permissions & license")
        makeCard().also { card ->
            addNavRow(card, "Check for updates", "Latest signed release on GitHub") { checkForUpdates() }
            addDivider(card)
            addNavRow(card, "App permissions & info", "Open Android App Settings") { openAppSettings() }
            addDivider(card)
            addNavRow(card, "SMS v3.5", "Build 15 · Created by Sai Sandeep Dinakari · MIT License") {
                MaterialAlertDialogBuilder(this)
                    .setTitle("SMS v3.5")
                    .setMessage("Created by Sai Sandeep Dinakari\nBuild 15 · Android 8.0–15 (API 26–35)\nOn-device · Zero cloud upload · MIT License")
                    .setPositiveButton("OK", null).show()
            }
        }
    }

    private fun formatHour(h: Int): String = String.format(Locale.US, "%02d:00", h)

    private fun showSignatureDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = "Optional (e.g. — Sent from SMS)"
            setText(AppPrefs.getSmsSignature(this@SettingsActivity))
        }
        val wrap = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle("SMS Signature")
            .setMessage("Appended automatically to outgoing messages (leave blank to turn off).")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                AppPrefs.setSmsSignature(this, input.text?.toString().orEmpty())
                applyThemeAndBuild()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun writePlainExport(uri: Uri, asCsv: Boolean) {
        executor.execute {
            try {
                val items = SmsRepository.loadMessages(contentResolver, this)
                val out = if (asCsv) CsvExporter.toCsv(items) else CsvExporter.toReadableText(items)
                contentResolver.openOutputStream(uri)?.use { it.write(out.toByteArray(Charsets.UTF_8)) }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Exported ${items.size} messages (${if (asCsv) "CSV" else "TXT"})", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Export failed: ${e.message ?: "error"}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun pickWorkHours() {
        TimePickerDialog(this, { _, startH, _ ->
            TimePickerDialog(this, { _, endH, _ ->
                AppPrefs.setWorkHours(this, startH, endH)
                Toast.makeText(this, "Work Hours: ${formatHour(startH)}–${formatHour(endH)}", Toast.LENGTH_SHORT).show()
                applyThemeAndBuild()
            }, AppPrefs.getWorkEndHour(this), 0, true).apply { setTitle("Work Hours End") }.show()
        }, AppPrefs.getWorkStartHour(this), 0, true).apply { setTitle("Work Hours Start") }.show()
    }

    private fun showSpamKeywordsDialog() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = "Comma-separated (e.g. lottery, loan, casino)"
            setText(AppPrefs.getSpamKeywords(this@SettingsActivity).joinToString(", "))
        }
        val wrap = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Spam Keywords")
            .setMessage("Messages matching these words are moved to Spam and silenced.")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                AppPrefs.setSpamKeywords(this, input.text?.toString().orEmpty())
                applyThemeAndBuild()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showTemplatesEditor() {
        val pad = (18 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = "One reply per line"
            minLines = 4
            setText(AppPrefs.getTemplates(this@SettingsActivity).joinToString("\n"))
        }
        val wrap = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Quick Reply Templates")
            .setMessage("Enter one template per line.")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                val list = input.text?.toString().orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
                AppPrefs.setTemplates(this, list)
                applyThemeAndBuild()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showScheduledDialog(items: List<ScheduledSms>) {
        if (items.isEmpty()) { Toast.makeText(this, "No scheduled messages", Toast.LENGTH_SHORT).show(); return }
        val labels = items.map { "${it.recipient} · ${fmt.format(Date(it.sendAtMillis))}\n${it.body.take(48)}" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Scheduled Messages (tap to cancel)")
            .setItems(labels) { _, w ->
                ScheduledSmsReceiver.cancel(this, items[w])
                Toast.makeText(this, "Canceled scheduled SMS", Toast.LENGTH_SHORT).show()
                applyThemeAndBuild()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showManageSetDialog(title: String, items: Set<String>, onRemove: (String) -> Unit) {
        if (items.isEmpty()) { Toast.makeText(this, "List is empty", Toast.LENGTH_SHORT).show(); return }
        val arr = items.sorted().toTypedArray()
        MaterialAlertDialogBuilder(this).setTitle("$title (tap to remove)").setItems(arr) { _, w ->
            onRemove(arr[w]); applyThemeAndBuild()
        }.setNegativeButton("Close", null).show()
    }

    private fun showThemePicker() {
        val labels = AppPrefs.ALL_THEMES.map { it.label }.toTypedArray()
        val idx = AppPrefs.ALL_THEMES.indexOfFirst { it.id == themeMode }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this).setTitle("Theme").setSingleChoiceItems(labels, idx) { dlg, w ->
            themeMode = AppPrefs.ALL_THEMES[w].id
            AppPrefs.setThemeMode(this, themeMode)
            applyThemeAndBuild()
            dlg.dismiss()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun showFontPicker() {
        val labels = AppPrefs.ALL_FONTS.map { it.second }.toTypedArray()
        val idx = AppPrefs.ALL_FONTS.indexOfFirst { it.first == AppPrefs.getGlobalFont(this) }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this).setTitle("Global Typeface").setSingleChoiceItems(labels, idx) { dlg, w ->
            AppPrefs.setGlobalFont(this, AppPrefs.ALL_FONTS[w].first)
            applyThemeAndBuild()
            dlg.dismiss()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun promptBackupPassphrase(isRestore: Boolean) {
        val input = EditText(this).apply {
            hint = "Passphrase (min 4 characters)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val wrap = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle(if (isRestore) "Restore Encrypted Backup" else "Export Encrypted Backup")
            .setMessage(if (isRestore) "Enter the passphrase used when creating your .smsenc file." else "Encrypts SMS, spam rules, and templates locally with AES-256-GCM.")
            .setView(wrap)
            .setPositiveButton("Select File") { _, _ ->
                val pass = input.text?.toString()?.trim().orEmpty()
                if (pass.length < 4) { Toast.makeText(this, "Use at least 4 characters", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                if (isRestore) {
                    pendingRestorePassphrase = pass
                    backupRestoreLauncher.launch(arrayOf("*/*"))
                } else {
                    pendingBackupPassphrase = pass
                    backupExportLauncher.launch("sms-backup-${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.smsenc")
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun writeEncryptedBackup(uri: Uri, passphrase: String) {
        Toast.makeText(this, "Encrypting backup…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val result = try {
                val items = SmsRepository.loadMessages(contentResolver, this)
                val key = AppSecurity.deriveChannelKey(passphrase) ?: throw IllegalArgumentException("Invalid passphrase")
                val enc = AppSecurity.encryptPacket(SmsRepository.buildBackupJson(items, this).toByteArray(Charsets.UTF_8), key)
                contentResolver.openOutputStream(uri)?.use { it.write(enc); it.flush() } ?: throw IllegalStateException("Could not open file")
                "Saved encrypted backup (${items.size} messages)"
            } catch (e: Exception) {
                "Backup failed: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread { if (!isFinishing && !isDestroyed) Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
        }
    }

    private fun readEncryptedBackup(uri: Uri, passphrase: String) {
        Toast.makeText(this, "Decrypting backup…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val result = try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("Could not read file")
                val key = AppSecurity.deriveChannelKey(passphrase) ?: throw IllegalArgumentException("Invalid passphrase")
                val plain = AppSecurity.decryptPacket(bytes, bytes.size, key) ?: throw IllegalArgumentException("Wrong passphrase or corrupted file")
                val res = SmsRepository.restoreBackupJson(this, String(plain, Charsets.UTF_8))
                "Restored ${res.importedCount} of ${res.totalInFile} (${res.skippedCount} skipped)"
            } catch (e: Exception) {
                "Restore failed: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this, result, Toast.LENGTH_LONG).show()
                    applyThemeAndBuild()
                }
            }
        }
    }

    private fun checkForUpdates() {
        Toast.makeText(this, "Checking GitHub…", Toast.LENGTH_SHORT).show()
        executor.execute {
            var latestApkName: String? = null
            var latestUrl = "https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v3.5-release.apk"
            var err: String? = null
            try {
                val conn = (URL("https://api.github.com/repos/sandeep2410/SMS/contents?ref=apk-download").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 8000; readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                if (conn.responseCode in 200..299) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name")
                        if (name.endsWith(".apk")) {
                            latestApkName = name
                            latestUrl = obj.optString("download_url").ifBlank { "https://github.com/sandeep2410/SMS/raw/apk-download/$name" }
                            break
                        }
                    }
                } else err = "HTTP ${conn.responseCode}"
                conn.disconnect()
            } catch (e: Exception) { err = e.message ?: e.javaClass.simpleName }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when {
                    err != null -> MaterialAlertDialogBuilder(this).setTitle("Update Check")
                        .setMessage("Could not check ($err). Open download link?")
                        .setPositiveButton("Open") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl))) }
                        .setNegativeButton("Close", null).show()
                    latestApkName != null && latestApkName != "SMS-v3.5-release.apk" -> MaterialAlertDialogBuilder(this).setTitle("Update Available")
                        .setMessage("Found $latestApkName (you have v3.5). Download now?")
                        .setPositiveButton("Download") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestUrl))) }
                        .setNegativeButton("Later", null).show()
                    else -> Toast.makeText(this, "You are on the latest version (v3.5)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun isDefaultSmsApp(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        else Telephony.Sms.getDefaultSmsPackage(this) == packageName

    private fun openDefaultAppsSettings() {
        try { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } catch (_: ActivityNotFoundException) { openAppSettings() }
    }

    private fun openSystemNotificationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply { putExtra(Settings.EXTRA_APP_PACKAGE, packageName) }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.fromParts("package", packageName, null) }
            }
            startActivity(intent)
        } catch (_: ActivityNotFoundException) { openAppSettings() }
    }

    private fun openAppSettings() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.fromParts("package", packageName, null) }) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "Open Android Settings → Apps → SMS", Toast.LENGTH_LONG).show() }
    }
}
