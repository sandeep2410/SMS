package com.sandeep.bulksmsdeleter

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import java.util.Calendar

/**
 * Private on-device preferences (excluded from cloud backup & device transfer).
 * Additive, non-destructive storage for themes, Settings, Work Hours schedule,
 * per-chat wallpapers, global fonts, Locked Chats, SMS-only overrides,
 * starred messages, unknown-sender dismissals, reactions, and local polls.
 */
object AppPrefs {
    private const val PREFS_NAME = "sms_security_prefs"
    private const val KEY_APP_LOCK = "key_app_lock"
    private const val KEY_THEME_MODE = "key_theme_mode"
    private const val KEY_PINNED = "key_pinned_senders"
    private const val KEY_BLOCKED = "key_blocked_senders"
    private const val KEY_REACTION_PREFIX = "rxn_"

    // v3.0 / v3.1 Settings toggles
    private const val KEY_NOTIF_ENABLED = "key_notif_enabled"
    private const val KEY_NOTIF_PREVIEW = "key_notif_preview"
    private const val KEY_NOTIF_MARK_READ = "key_notif_mark_read"
    private const val KEY_NOTIF_OTP_COPY = "key_notif_otp_copy"
    private const val KEY_FLOATING_CARDS = "key_floating_cards"
    private const val KEY_SHAKE_SCRAMBLE = "key_shake_scramble"
    private const val KEY_CHAT_ANIMATIONS = "key_chat_animations"
    private const val KEY_SWIPE_DELETE = "key_swipe_delete"
    private const val KEY_SHOW_CONTACTS = "key_show_contacts"
    private const val KEY_LINK_PROTECTION = "key_link_protection"
    private const val KEY_SMART_INSIGHTS = "key_smart_insights"

    // v3.2 Differentiator toggles & state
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

    const val THEME_GALAXY = "galaxy"       // Deep OLED Death Black sky + crisp twinkling stars (default)
    const val THEME_NEBULA = "nebula"
    const val THEME_AURORA = "aurora"
    const val THEME_CRIMSON = "crimson"
    const val THEME_OCEAN = "ocean"
    const val THEME_GOLD = "gold"
    const val THEME_DARK = "dark"
    const val THEME_LIGHT = "light"

    const val FONT_SYSTEM = "system"
    const val FONT_SERIF = "serif"
    const val FONT_MONO = "mono"
    const val FONT_CONDENSED = "condensed"

    data class ThemeInfo(
        val id: String,
        val label: String,
        val shortLabel: String,
        val isCosmic: Boolean,
        val isLight: Boolean
    )

    val ALL_THEMES: List<ThemeInfo> = listOf(
        ThemeInfo(THEME_GALAXY, "Black Stars", "Black", isCosmic = true, isLight = false),
        ThemeInfo(THEME_NEBULA, "Cosmic Nebula", "Nebula", isCosmic = true, isLight = false),
        ThemeInfo(THEME_AURORA, "Aurora Night", "Aurora", isCosmic = true, isLight = false),
        ThemeInfo(THEME_CRIMSON, "Crimson Dusk", "Crimson", isCosmic = true, isLight = false),
        ThemeInfo(THEME_OCEAN, "Abyssal Glow", "Abyssal", isCosmic = true, isLight = false),
        ThemeInfo(THEME_GOLD, "Starlight Gold", "Gold", isCosmic = true, isLight = false),
        ThemeInfo(THEME_DARK, "Matte Dark", "Dark", isCosmic = false, isLight = false),
        ThemeInfo(THEME_LIGHT, "Daylight Light", "Light", isCosmic = false, isLight = true)
    )

    val ALL_FONTS = listOf(
        FONT_SYSTEM to "System Sans",
        FONT_SERIF to "Classic Serif",
        FONT_MONO to "Clean Mono",
        FONT_CONDENSED to "Compact Condensed"
    )

    fun themeInfo(mode: String): ThemeInfo =
        ALL_THEMES.firstOrNull { it.id == mode } ?: ALL_THEMES.first()

    fun isCosmicTheme(mode: String): Boolean = themeInfo(mode).isCosmic
    fun isLightTheme(mode: String): Boolean = themeInfo(mode).isLight

    fun nextTheme(current: String, step: Int = 1): String {
        val idx = ALL_THEMES.indexOfFirst { it.id == current }.let { if (it < 0) 0 else it }
        val size = ALL_THEMES.size
        return ALL_THEMES[((idx + step) % size + size) % size].id
    }

    fun themeIndexDisplay(mode: String): String {
        val idx = ALL_THEMES.indexOfFirst { it.id == mode }.let { if (it < 0) 0 else it }
        return "${idx + 1}/${ALL_THEMES.size}"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun toggleInSet(context: Context, prefKey: String, value: String): Boolean {
        val cur = prefs(context).getStringSet(prefKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        val added = if (cur.contains(value)) {
            cur.remove(value); false
        } else {
            cur.add(value); true
        }
        prefs(context).edit().putStringSet(prefKey, cur).apply()
        return added
    }

    // Core security / theme
    fun isAppLockEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_APP_LOCK, false)
    fun setAppLockEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_APP_LOCK, enabled).apply()

    fun getThemeMode(context: Context): String {
        val stored = prefs(context).getString(KEY_THEME_MODE, THEME_GALAXY) ?: THEME_GALAXY
        return if (ALL_THEMES.any { it.id == stored }) stored else THEME_GALAXY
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

    // Display & gesture toggles
    fun isFloatingCardsEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FLOATING_CARDS, true)
    fun setFloatingCardsEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_FLOATING_CARDS, v).apply()
    fun isShakeScrambleEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SHAKE_SCRAMBLE, true)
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

    // #7 Global font
    fun getGlobalFont(context: Context): String = prefs(context).getString(KEY_GLOBAL_FONT, FONT_SYSTEM) ?: FONT_SYSTEM
    fun setGlobalFont(context: Context, font: String) = prefs(context).edit().putString(KEY_GLOBAL_FONT, font).apply()
    fun fontLabel(font: String): String = ALL_FONTS.firstOrNull { it.first == font }?.second ?: "System Sans"
    fun resolveTypeface(context: Context, style: Int = Typeface.NORMAL): Typeface {
        val base = when (getGlobalFont(context)) {
            FONT_SERIF -> Typeface.SERIF
            FONT_MONO -> Typeface.MONOSPACE
            FONT_CONDENSED -> Typeface.create("sans-serif-condensed", style)
            else -> Typeface.DEFAULT
        }
        return Typeface.create(base, style)
    }
    fun applyGlobalFont(tv: TextView, context: Context, style: Int = Typeface.NORMAL) {
        tv.typeface = resolveTypeface(context, style)
    }

    // #7 Per-chat wallpaper
    fun getChatWallpaperUri(context: Context, senderKey: String): String? =
        prefs(context).getString(KEY_WP_PREFIX + senderKey, null)?.takeIf { it.isNotEmpty() }
    fun setChatWallpaperUri(context: Context, senderKey: String, uri: String?) {
        val ed = prefs(context).edit()
        if (uri.isNullOrEmpty()) ed.remove(KEY_WP_PREFIX + senderKey) else ed.putString(KEY_WP_PREFIX + senderKey, uri)
        ed.apply()
    }
    fun getChatWallpaperOpacity(context: Context, senderKey: String): Float =
        prefs(context).getFloat(KEY_WP_ALPHA_PREFIX + senderKey, 0.35f)
    fun setChatWallpaperOpacity(context: Context, senderKey: String, alpha: Float) =
        prefs(context).edit().putFloat(KEY_WP_ALPHA_PREFIX + senderKey, alpha.coerceIn(0.05f, 1f)).apply()
    fun isChatWallpaperBlur(context: Context, senderKey: String): Boolean =
        prefs(context).getBoolean(KEY_WP_BLUR_PREFIX + senderKey, false)
    fun setChatWallpaperBlur(context: Context, senderKey: String, blur: Boolean) =
        prefs(context).edit().putBoolean(KEY_WP_BLUR_PREFIX + senderKey, blur).apply()

    // #8 Hide voice button in compose bar
    fun isHideVoiceButton(context: Context): Boolean = prefs(context).getBoolean(KEY_HIDE_VOICE_BTN, false)
    fun setHideVoiceButton(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_HIDE_VOICE_BTN, v).apply()

    // #6 Work Hours notification mute schedule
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

    // #9 Unknown-sender prompt auto-dismiss
    fun getUnknownPromptLimit(context: Context): Int = prefs(context).getInt(KEY_UNKNOWN_LIMIT, 3)
    fun setUnknownPromptLimit(context: Context, limit: Int) = prefs(context).edit().putInt(KEY_UNKNOWN_LIMIT, limit.coerceIn(0, 20)).apply()
    fun isUnknownDismissed(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_DISMISSED_UNKNOWN, emptySet())?.contains(senderKey) == true
    fun dismissUnknown(context: Context, senderKey: String) {
        val cur = prefs(context).getStringSet(KEY_DISMISSED_UNKNOWN, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(senderKey)
        prefs(context).edit().putStringSet(KEY_DISMISSED_UNKNOWN, cur).apply()
    }

    // #5 Starred messages
    fun getStarredIds(context: Context): Set<String> = prefs(context).getStringSet(KEY_STARRED, emptySet())?.toSet() ?: emptySet()
    fun isStarred(context: Context, msgId: String): Boolean = getStarredIds(context).contains(msgId)
    fun toggleStarred(context: Context, msgId: String): Boolean = toggleInSet(context, KEY_STARRED, msgId)

    // Pinned / Blocked
    fun getPinnedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()
    fun togglePinned(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_PINNED, senderKey)

    fun getBlockedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()
    fun isBlocked(context: Context, senderAddress: String): Boolean = getBlockedKeys(context).contains(SmsClassifier.normalizeSenderKey(senderAddress))
    fun toggleBlocked(context: Context, senderAddress: String): Boolean = toggleInSet(context, KEY_BLOCKED, SmsClassifier.normalizeSenderKey(senderAddress))

    // #11 Locked Chats & per-contact hidden preview
    fun getLockedKeys(context: Context): Set<String> = prefs(context).getStringSet(KEY_LOCKED_CHATS, emptySet())?.toSet() ?: emptySet()
    fun isLocked(context: Context, senderKey: String): Boolean = getLockedKeys(context).contains(senderKey)
    fun toggleLocked(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_LOCKED_CHATS, senderKey)

    fun isHidePreviewForSender(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_HIDE_PREVIEW_SENDERS, emptySet())?.contains(senderKey) == true
    fun toggleHidePreviewForSender(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_HIDE_PREVIEW_SENDERS, senderKey)

    // #12 Manual per-contact SMS-only override
    fun isSmsOnlyForSender(context: Context, senderKey: String): Boolean =
        prefs(context).getStringSet(KEY_SMS_ONLY_SENDERS, emptySet())?.contains(senderKey) == true
    fun toggleSmsOnlyForSender(context: Context, senderKey: String): Boolean = toggleInSet(context, KEY_SMS_ONLY_SENDERS, senderKey)

    // Reactions & local Poll votes (#10)
    fun getReaction(context: Context, msgId: String): String? = prefs(context).getString(KEY_REACTION_PREFIX + msgId, null)?.takeIf { it.isNotEmpty() }
    fun setReaction(context: Context, msgId: String, emoji: String?) {
        val ed = prefs(context).edit()
        if (emoji.isNullOrEmpty()) ed.remove(KEY_REACTION_PREFIX + msgId) else ed.putString(KEY_REACTION_PREFIX + msgId, emoji)
        ed.apply()
    }

    fun getPollVote(context: Context, msgId: String): Int = prefs(context).getInt(KEY_POLL_PREFIX + msgId, -1)
    fun setPollVote(context: Context, msgId: String, optionIdx: Int) = prefs(context).edit().putInt(KEY_POLL_PREFIX + msgId, optionIdx).apply()
}
