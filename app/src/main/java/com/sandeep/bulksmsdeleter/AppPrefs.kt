package com.sandeep.bulksmsdeleter

import android.content.Context

/**
 * Private on-device preferences (excluded from cloud backup & device transfer).
 * Stores pinned thread keys, blocked sender keys, app lock flag, UI theme mode,
 * and local emoji reactions on chat bubbles.
 */
object AppPrefs {
    private const val PREFS_NAME = "sms_security_prefs"
    private const val KEY_APP_LOCK = "key_app_lock"
    private const val KEY_THEME_MODE = "key_theme_mode"
    private const val KEY_PINNED = "key_pinned_senders"
    private const val KEY_BLOCKED = "key_blocked_senders"
    private const val KEY_REACTION_PREFIX = "rxn_"

    const val THEME_GALAXY = "galaxy"       // Deep OLED Death Black sky + crisp twinkling stars (default)
    const val THEME_NEBULA = "nebula"       // Cosmic indigo/violet/cyan nebula clouds
    const val THEME_AURORA = "aurora"       // Emerald/teal northern lights ribbons
    const val THEME_CRIMSON = "crimson"     // Deep ruby/amber dusk sky
    const val THEME_OCEAN = "ocean"         // Midnight abyssal bioluminescent aqua
    const val THEME_GOLD = "gold"           // Black sky with warm starlight gold dust
    const val THEME_DARK = "dark"           // Calm matte dark
    const val THEME_LIGHT = "light"         // Crisp daylight light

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

    fun themeInfo(mode: String): ThemeInfo =
        ALL_THEMES.firstOrNull { it.id == mode } ?: ALL_THEMES.first()

    fun isCosmicTheme(mode: String): Boolean = themeInfo(mode).isCosmic

    fun isLightTheme(mode: String): Boolean = themeInfo(mode).isLight

    fun nextTheme(current: String, step: Int = 1): String {
        val idx = ALL_THEMES.indexOfFirst { it.id == current }.let { if (it < 0) 0 else it }
        val size = ALL_THEMES.size
        val next = ((idx + step) % size + size) % size
        return ALL_THEMES[next].id
    }

    fun themeIndexDisplay(mode: String): String {
        val idx = ALL_THEMES.indexOfFirst { it.id == mode }.let { if (it < 0) 0 else it }
        return "${idx + 1}/${ALL_THEMES.size}"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAppLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APP_LOCK, false)

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_LOCK, enabled).apply()
    }

    fun getThemeMode(context: Context): String {
        val stored = prefs(context).getString(KEY_THEME_MODE, THEME_GALAXY) ?: THEME_GALAXY
        return if (ALL_THEMES.any { it.id == stored }) stored else THEME_GALAXY
    }

    fun setThemeMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()
    }

    fun getPinnedKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()

    fun togglePinned(context: Context, senderKey: String): Boolean {
        val current = getPinnedKeys(context).toMutableSet()
        val nowPinned = if (current.contains(senderKey)) {
            current.remove(senderKey)
            false
        } else {
            current.add(senderKey)
            true
        }
        prefs(context).edit().putStringSet(KEY_PINNED, current).apply()
        return nowPinned
    }

    fun getBlockedKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()

    fun isBlocked(context: Context, senderAddress: String): Boolean {
        val key = SmsClassifier.normalizeSenderKey(senderAddress)
        return getBlockedKeys(context).contains(key)
    }

    fun toggleBlocked(context: Context, senderAddress: String): Boolean {
        val key = SmsClassifier.normalizeSenderKey(senderAddress)
        val current = getBlockedKeys(context).toMutableSet()
        val nowBlocked = if (current.contains(key)) {
            current.remove(key)
            false
        } else {
            current.add(key)
            true
        }
        prefs(context).edit().putStringSet(KEY_BLOCKED, current).apply()
        return nowBlocked
    }

    fun getReaction(context: Context, msgId: String): String? =
        prefs(context).getString(KEY_REACTION_PREFIX + msgId, null)?.takeIf { it.isNotEmpty() }

    fun setReaction(context: Context, msgId: String, emoji: String?) {
        val ed = prefs(context).edit()
        if (emoji.isNullOrEmpty()) {
            ed.remove(KEY_REACTION_PREFIX + msgId)
        } else {
            ed.putString(KEY_REACTION_PREFIX + msgId, emoji)
        }
        ed.apply()
    }
}
