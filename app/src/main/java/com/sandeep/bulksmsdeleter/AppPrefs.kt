package com.sandeep.bulksmsdeleter

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class ScheduledSms(
    val id: Int,
    val recipient: String,
    val body: String,
    val sendAtMillis: Long,
    val subscriptionId: Int? = null
)

/**
 * Private on-device preferences (excluded from cloud backup & device transfer).
 * Houses the refined Obsidian/Graphite/Silver theme engine, calm motion defaults,
 * Drafts, Archive, Custom Spam Keywords, Quick Reply Templates, Scheduled SMS,
 * Work Hours schedule, Wallpapers, Fonts, Locked Chats, Stars, and Polls.
 */
object AppPrefs {
    private const val PREFS_NAME = "sms_security_prefs"
    private const val KEY_APP_LOCK = "key_app_lock"
    private const val KEY_THEME_MODE = "key_theme_mode"
    private const val KEY_PINNED = "key_pinned_senders"
    private const val KEY_BLOCKED = "key_blocked_senders"
    private const val KEY_ARCHIVED = "key_archived_senders"
    private const val KEY_SPAM_KEYWORDS = "key_spam_keywords"
    private const val KEY_TEMPLATES = "key_reply_templates"
    private const val KEY_AUTO_CLEAN_OTP = "key_auto_clean_otp"
    private const val KEY_SCHEDULED = "key_scheduled_sms"
    private const val KEY_DRAFT_PREFIX = "draft_"
    private const val KEY_REACTION_PREFIX = "rxn_"

    // Notification toggles
    private const val KEY_NOTIF_ENABLED = "key_notif_enabled"
    private const val KEY_NOTIF_PREVIEW = "key_notif_preview"
    private const val KEY_NOTIF_MARK_READ = "key_notif_mark_read"
    private const val KEY_NOTIF_OTP_COPY = "key_notif_otp_copy"

    // Display & gesture toggles (calm defaults for mature Obsidian Steel feel)
    private const val KEY_FLOATING_CARDS = "key_floating_cards"
    private const val KEY_SHAKE_SCRAMBLE = "key_shake_scramble"
    private const val KEY_CHAT_ANIMATIONS = "key_chat_animations"
    private const val KEY_SWIPE_DELETE = "key_swipe_delete"
    private const val KEY_SHOW_CONTACTS = "key_show_contacts"
    private const val KEY_LINK_PROTECTION = "key_link_protection"
    private const val KEY_SMART_INSIGHTS = "key_smart_insights"

    // Customization & privacy
    private const val KEY_GLOBAL_FONT = "key_global_font"
    private const val KEY_HIDE_VOICE_BTN = "key_hide_voice_btn"
    private const val KEY_WORK_SCHEDULE = "key_work_schedule"
    private const val KEY_WORK_START_HR = "key_work_start_hr"
    private const val KEY_WORK_END_HR = "key_work_end_hr"
    private const val KEY_UNKNOWN_LIMIT = "key_unknown_limit"
    private const val KEY_DISMISSED_UNKNOWN = "key_dismissed_unknown"
    private const val KEY_STARRED = "key_starred_ids"
    private const val KEY_LOCKED_CHATS = "key_locked_chats"
    private const val KEY_HIDE_PREVIEW_SENDERS = "key_hide_preview_senders"
    private const val KEY_SMS_ONLY_SENDERS = "key_sms_only_senders"
    private const val KEY_WP_PREFIX = "wp_uri_"
    private const val KEY_WP_ALPHA_PREFIX = "wp_alpha_"
    private const val KEY_WP_BLUR_PREFIX = "wp_blur_"
    private const val KEY_POLL_PREFIX = "poll_vote_"

    // Refined classy themes
    const val THEME_OBSIDIAN = "obsidian"   // New default: pure OLED black + brushed steel-blue
    const val THEME_GRAPHITE = "graphite"   // Matte slate + warm champagne platinum
    const val THEME_SILVER = "silver"       // Crisp frosted light alabaster + navy slate ink
    const val THEME_GALAXY = "galaxy"       // Optional calm Black Starlight OLED sky
    const val THEME_MIDNIGHT = "midnight"   // Deep sapphire ink + ice-steel
    const val THEME_PINE = "pine"           // Mineral charcoal pine + sage silver

    // Kept as aliases for backwards compatibility with older saved preferences
    const val THEME_DARK = THEME_OBSIDIAN
    const val THEME_LIGHT = THEME_SILVER

    const val FONT_SYSTEM = "system"
    const val FONT_SERIF = "serif"
    const val FONT_MONO = "mono"
    const val FONT_CONDENSED = "condensed"

    data class ThemeInfo(
        val id: String,
        val label: String,
        val shortLabel: String,
        val accentHex: String,
        val isCosmic: Boolean,
        val isLight: Boolean
    )

    val ALL_THEMES: List<ThemeInfo> = listOf(
        ThemeInfo(THEME_OBSIDIAN, "Obsidian Steel", "Obsidian", "#8AA9D6", isCosmic = false, isLight = false),
        ThemeInfo(THEME_GRAPHITE, "Brushed Graphite", "Graphite", "#C8B698", isCosmic = false, isLight = false),
        ThemeInfo(THEME_SILVER, "Frosted Silver", "Silver", "#24344D", isCosmic = false, isLight = true),
        ThemeInfo(THEME_GALAXY, "Black Starlight", "Starlight", "#9BB5DA", isCosmic = true, isLight = false),
        ThemeInfo(THEME_MIDNIGHT, "Midnight Sapphire", "Sapphire", "#93B4E8", isCosmic = true, isLight = false),
        ThemeInfo(THEME_PINE, "Slate Pine", "Pine", "#8FB8AD", isCosmic = true, isLight = false)
    )

    val FOLDER_COLORS = listOf(
        "#8AA9D6" to "Steel Blue",
        "#C8B698" to "Champagne",
        "#8FB8AD" to "Mineral Sage",
        "#9DA4B2" to "Platinum Slate",
        "#C29AA4" to "Muted Rose",
        "#B0A4C8" to "Soft Lavender"
    )

    val ALL_FONTS = listOf(
        FONT_SYSTEM to "System Sans",
        FONT_SERIF to "Editorial Serif",
        FONT_MONO to "Precision Mono",
        FONT_CONDENSED to "Compact Condensed"
    )

    private val DEFAULT_TEMPLATES = listOf(
        "On my way.",
        "I will call you shortly.",
        "In a meeting right now — please text.",
        "Received, thank you."
    )

    fun themeInfo(mode: String): ThemeInfo =
        when (mode) {
            "dark" -> ALL_THEMES.first { it.id == THEME_OBSIDIAN }
            "light" -> ALL_THEMES.first { it.id == THEME_SILVER }
            else -> ALL_THEMES.firstOrNull { it.id == mode } ?: ALL_THEMES.first()
        }

    fun isCosmicTheme(mode: String): Boolean = themeInfo(mode).isCosmic
    fun isLightTheme(mode: String): Boolean = themeInfo(mode).isLight
    fun accentHex(mode: String): String = themeInfo(mode).accentHex

    fun nextTheme(current: String, step: Int = 1): String {
        val normalized = themeInfo(current).id
        val idx = ALL_THEMES.indexOfFirst { it.id == normalized }.let { if (it < 0) 0 else it }
        val size = ALL_THEMES.size
        return ALL_THEMES[((idx + step) % size + size) % size].id
    }

    fun themeIndexDisplay(mode: String): String {
        val normalized = themeInfo(mode).id
        val idx = ALL_THEMES.indexOfFirst { it.id == normalized }.let { if (it < 0) 0 else it }
        return "${idx + 1}/${ALL_THEMES.size}"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun toggleInSet(context: Context, prefKey: String, value: String): Boolean {
        val cur = prefs(context).getStringSet(prefKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        val added = if (cur.contains(value)) { cur.remove(value); false } else { cur.add(value); true }
        prefs(context).edit().putStringSet(prefKey, cur).apply()
        return added
    }

    // Core security / theme
    fun isAppLockEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_APP_LOCK, false)
    fun setAppLockEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_APP_LOCK, enabled).apply()

    fun getThemeMode(context: Context): String {
        val stored = prefs(context).getString(KEY_THEME_MODE, THEME_OBSIDIAN) ?: THEME_OBSIDIAN
        return themeInfo(stored).id
    }
    fun setThemeMode(context: Context, mode: String) = prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()

    // Notification toggles
    fun isNotificationsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_ENABLED, true)
    fun setNotificationsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_NOTIF_ENABLED, v).apply()
    fun isNotifPreviewEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_PREVIEW, true)
    fun setNotifPreviewEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_NOTIF_PREVIEW, v).apply()
    fun isNotifMarkReadEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_MARK_READ, true)
    fun setNotifMarkReadEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_NOTIF_MARK_READ, v).apply()
    fun isNotifOtpCopyEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_OTP_COPY, true)
    fun setNotifOtpCopyEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_NOTIF_OTP_COPY, v).apply()

    // Display & gesture toggles (calm defaults: floating/shake OFF unless user enables)
    fun isFloatingCardsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FLOATING_CARDS, false)
    fun setFloatingCardsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_FLOATING_CARDS, v).apply()
    fun isShakeScrambleEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SHAKE_SCRAMBLE, false)
    fun setShakeScrambleEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_SHAKE_SCRAMBLE, v).apply()
    fun isChatAnimationsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_CHAT_ANIMATIONS, true)
    fun setChatAnimationsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_CHAT_ANIMATIONS, v).apply()
    fun isSwipeDeleteEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SWIPE_DELETE, true)
    fun setSwipeDeleteEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_SWIPE_DELETE, v).apply()
    fun isShowContactsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_CONTACTS, true)
    fun setShowContactsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_CONTACTS, v).apply()
    fun isLinkProtectionEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_LINK_PROTECTION, true)
    fun setLinkProtectionEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_LINK_PROTECTION, v).apply()
    fun isSmartInsightsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SMART_INSIGHTS, true)
    fun setSmartInsightsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_SMART_INSIGHTS, v).apply()
    fun isAutoCleanOtpEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_CLEAN_OTP, false)
    fun setAutoCleanOtpEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_AUTO_CLEAN_OTP, v).apply()

    // Global font
    fun getGlobalFont(context: Context): String = prefs(context).getString(KEY_GLOBAL_FONT, FONT_SYSTEM) ?: FONT_SYSTEM
    fun setGlobalFont(context: Context, font: String) = prefs(context).edit().putString(KEY_GLOBAL_FONT, font).apply()
    fun fontLabel(font: String): String = ALL_FONTS.firstOrNull { it.first == font }?.second ?: "System Sans"
    fun resolveTypeface(context: Context, style: Int = Typeface.NORMAL): Typeface {
        val base = when (getGlobalFont(context)) {
            FONT_SERIF -> Typeface.SERIF
            FONT_MONO -> Typeface.MONOSPACE
            FONT_CONDENSED -> Typeface.create("sans-serif-condensed", style)
            else -> Typeface.create("sans-serif", style)
        }
        return Typeface.create(base, style)
    }
    fun applyGlobalFont(tv: TextView, context: Context, style: Int = Typeface.NORMAL) {
        tv.typeface = resolveTypeface(context, style)
    }

    // Per-chat wallpaper
    fun getChatWallpaperUri(context: Context, senderKey: String): String? =
        prefs(context).getString(KEY_WP_PREFIX + senderKey, null)?.takeIf { it.isNotEmpty() }
    fun setChatWallpaperUri(context: Context, senderKey: String, uri: String?) {
        val ed = prefs(context).edit()
        if (uri.isNullOrEmpty()) ed.remove(KEY_WP_PREFIX + senderKey) else ed.putString(KEY_WP_PREFIX + senderKey, uri)
        ed.apply()
    }
    fun getChatWallpaperOpacity(context: Context, senderKey: String): Float =
        prefs(context).getFloat(KEY_WP_ALPHA_PREFIX + senderKey, 0.28f)
    fun setChatWallpaperOpacity(context: Context, senderKey: String, alpha: Float) =
        prefs(context).edit().putFloat(KEY_WP_ALPHA_PREFIX + senderKey, alpha.coerceIn(0.05f, 1f)).apply()
    fun isChatWallpaperBlur(context: Context, senderKey: String): Boolean =
        prefs(context).getBoolean(KEY_WP_BLUR_PREFIX + senderKey, true)
    fun setChatWallpaperBlur(context: Context, senderKey: String, blur: Boolean) =
        prefs(context).edit().putBoolean(KEY_WP_BLUR_PREFIX + senderKey, blur).apply()

    // Hide voice button
    fun isHideVoiceButton(context: Context): Boolean = prefs(context).getBoolean(KEY_HIDE_VOICE_BTN, false)
    fun setHideVoiceButton(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_HIDE_VOICE_BTN, v).apply()

    // Work Hours mute schedule
    fun isWorkScheduleEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_WORK_SCHEDULE, false)
    fun setWorkScheduleEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_WORK_SCHEDULE, v).apply()
    fun getWorkStartHour(context: Context): Int = prefs(context).getInt(KEY_WORK_START_HR, 9)
    fun getWorkEndHour(context: Context): Int = prefs(context).getInt(KEY_WORK_END_HR, 18)
    fun setWorkHours(context: Context, start: Int, end: Int) =
        prefs(context).edit().putInt(KEY_WORK_START_HR, start.coerceIn(0, 23)).putInt(KEY_WORK_END_HR, end.coerceIn(0, 23)).apply()
    fun isWithinWorkHours(context: Context, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        val start = getWorkStartHour(context)
        val end = getWorkEndHour(context)
        return if (start <= end) hourOfDay in start until end else (hourOfDay >= start || hourOfDay < end)
    }

    // Unknown-sender prompt auto-dismiss
    fun getUnknownPromptLimit(context: Context): Int = prefs(context).getInt(KEY_UNKNOWN_LIMIT, 3)
    fun setUnknownPromptLimit(context: Context, limit: Int) = prefs(context).edit().putInt(KEY_UNKNOWN_LIMIT, limit.coerceIn(0, 20)).apply()
    fun isUnknownDismissed(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_DISMISSED_UNKNOWN, emptySet())?.contains(senderKey) == true
    fun dismissUnknown(context: Context, senderKey: String) {
        val cur = prefs(context).getStringSet(KEY_DISMISSED_UNKNOWN, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(senderKey)
        prefs(context).edit().putStringSet(KEY_DISMISSED_UNKNOWN, cur).apply()
    }

    // Auto-saved Drafts
    fun getDraft(context: Context, senderKey: String): String =
        if (senderKey.isEmpty()) "" else prefs(context).getString(KEY_DRAFT_PREFIX + senderKey, "").orEmpty()
    fun saveDraft(context: Context, senderKey: String, text: String) {
        if (senderKey.isEmpty()) return
        val ed = prefs(context).edit()
        val clean = text.trim()
        if (clean.isEmpty()) ed.remove(KEY_DRAFT_PREFIX + senderKey) else ed.putString(KEY_DRAFT_PREFIX + senderKey, clean)
        ed.apply()
    }
    fun clearDraft(context: Context, senderKey: String) {
        if (senderKey.isEmpty()) return
        prefs(context).edit().remove(KEY_DRAFT_PREFIX + senderKey).apply()
    }

    // Quick Reply Templates
    fun getTemplates(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_TEMPLATES, null) ?: return DEFAULT_TEMPLATES
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }.ifEmpty { DEFAULT_TEMPLATES }
        } catch (_: Exception) {
            DEFAULT_TEMPLATES
        }
    }
    fun setTemplates(context: Context, templates: List<String>) {
        val arr = JSONArray()
        templates.map { it.trim() }.filter { it.isNotEmpty() }.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_TEMPLATES, arr.toString()).apply()
    }

    // Custom Spam Keywords
    fun getSpamKeywords(context: Context): List<String> =
        prefs(context).getString(KEY_SPAM_KEYWORDS, "")
            .orEmpty()
            .split(',')
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
    fun setSpamKeywords(context: Context, rawCommaSeparated: String) =
        prefs(context).edit().putString(KEY_SPAM_KEYWORDS, rawCommaSeparated.trim()).apply()
    fun matchesSpamKeyword(context: Context, address: String, body: String): Boolean {
        val words = getSpamKeywords(context)
        if (words.isEmpty()) return false
        val hay = "$address $body".lowercase(Locale.ROOT)
        return words.any { hay.contains(it) }
    }

    // Scheduled SMS persistence
    fun getScheduled(context: Context): List<ScheduledSms> {
        val raw = prefs(context).getString(KEY_SCHEDULED, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ScheduledSms(
                    id = o.getInt("id"),
                    recipient = o.getString("recipient"),
                    body = o.getString("body"),
                    sendAtMillis = o.getLong("sendAt"),
                    subscriptionId = if (o.has("subId") && !o.isNull("subId")) o.getInt("subId") else null
                )
            }.sortedBy { it.sendAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }
    fun addScheduled(context: Context, item: ScheduledSms) {
        val list = getScheduled(context).filter { it.id != item.id } + item
        saveScheduledList(context, list)
    }
    fun removeScheduled(context: Context, id: Int) {
        saveScheduledList(context, getScheduled(context).filter { it.id != id })
    }
    private fun saveScheduledList(context: Context, list: List<ScheduledSms>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("recipient", s.recipient)
                put("body", s.body)
                put("sendAt", s.sendAtMillis)
                if (s.subscriptionId != null) put("subId", s.subscriptionId)
            })
        }
        prefs(context).edit().putString(KEY_SCHEDULED, arr.toString()).apply()
    }

    // Starred / Pinned / Blocked / Archived / Locked
    fun getStarredIds(context: Context): Set<String> = prefs(context).getStringSet(KEY_STARRED, emptySet())?.toSet() ?: emptySet()
    fun isStarred(context: Context, msgId: String): Boolean = getStarredIds(context).contains(msgId)
    fun toggleStarred(context: Context, msgId: String): Boolean = toggleInSet(context, KEY_STARRED, msgId)

    fun getPinnedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()
    fun togglePinned(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_PINNED, senderKey)

    fun getArchivedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_ARCHIVED, emptySet())?.toSet() ?: emptySet()
    fun isArchived(context: Context, senderKey: String): Boolean = getArchivedKeys(context).contains(senderKey)
    fun toggleArchived(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_ARCHIVED, senderKey)

    fun getBlockedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()
    fun isBlocked(context: Context, senderAddress: String): Boolean = getBlockedKeys(context).contains(SmsClassifier.normalizeSenderKey(senderAddress))
    fun toggleBlocked(context: Context, senderAddress: String): Boolean = toggleInSet(context, KEY_BLOCKED, SmsClassifier.normalizeSenderKey(senderAddress))

    fun getLockedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_LOCKED_CHATS, emptySet())?.toSet() ?: emptySet()
    fun isLocked(context: Context, senderKey: String): Boolean = getLockedKeys(context).contains(senderKey)
    fun toggleLocked(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_LOCKED_CHATS, senderKey)

    fun isHidePreviewForSender(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_HIDE_PREVIEW_SENDERS, emptySet())?.contains(senderKey) == true
    fun toggleHidePreviewForSender(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_HIDE_PREVIEW_SENDERS, senderKey)

    fun isSmsOnlyForSender(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_SMS_ONLY_SENDERS, emptySet())?.contains(senderKey) == true
    fun toggleSmsOnlyForSender(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_SMS_ONLY_SENDERS, senderKey)

    // Reactions & local Poll votes
    fun getReaction(context: Context, msgId: String): String? = prefs(context).getString(KEY_REACTION_PREFIX + msgId, null)?.takeIf { it.isNotEmpty() }
    fun setReaction(context: Context, msgId: String, emoji: String?) {
        val ed = prefs(context).edit()
        if (emoji.isNullOrEmpty()) ed.remove(KEY_REACTION_PREFIX + msgId) else ed.putString(KEY_REACTION_PREFIX + msgId, emoji)
        ed.apply()
    }
    fun getPollVote(context: Context, msgId: String): Int = prefs(context).getInt(KEY_POLL_PREFIX + msgId, -1)
    fun setPollVote(context: Context, msgId: String, optionIdx: Int) = prefs(context).edit().putInt(KEY_POLL_PREFIX + msgId, optionIdx).apply()

    // v3.4 Power-user ecosystem prefs: Undo Send delay, SMS signature, Delivery reports, Default SIM
    private const val KEY_SEND_DELAY_SEC = "key_send_delay_sec"
    private const val KEY_SMS_SIGNATURE = "key_sms_signature"
    private const val KEY_DELIVERY_REPORTS = "key_delivery_reports"
    private const val KEY_DEFAULT_SUB_ID = "key_default_sub_id"

    fun getSendDelaySeconds(context: Context): Int = prefs(context).getInt(KEY_SEND_DELAY_SEC, 0).coerceIn(0, 10)
    fun setSendDelaySeconds(context: Context, seconds: Int) = prefs(context).edit().putInt(KEY_SEND_DELAY_SEC, seconds.coerceIn(0, 10)).apply()

    fun getSmsSignature(context: Context): String = prefs(context).getString(KEY_SMS_SIGNATURE, "")?.trim().orEmpty()
    fun setSmsSignature(context: Context, sig: String) = prefs(context).edit().putString(KEY_SMS_SIGNATURE, sig.trim().take(60)).apply()

    fun isDeliveryReportsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_DELIVERY_REPORTS, true)
    fun setDeliveryReportsEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_DELIVERY_REPORTS, enabled).apply()

    fun getDefaultSimSubId(context: Context): Int = prefs(context).getInt(KEY_DEFAULT_SUB_ID, -1)
    fun setDefaultSimSubId(context: Context, subId: Int) = prefs(context).edit().putInt(KEY_DEFAULT_SUB_ID, subId).apply()
}
