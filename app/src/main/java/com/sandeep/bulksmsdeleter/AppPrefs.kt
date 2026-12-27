package com.sandeep.bulksmsdeleter

import android.content.Context

/**
 * Private on-device preferences (excluded from cloud backup & device transfer).
 * Stores pinned thread keys, blocked sender keys, app lock flag, and UI theme mode.
 */
object AppPrefs {
    private const val PREFS_NAME = "sms_security_prefs"
    private const val KEY_APP_LOCK = "key_app_lock"
    private const val KEY_THEME_MODE = "key_theme_mode"
    private const val KEY_PINNED = "key_pinned_senders"
    private const val KEY_BLOCKED = "key_blocked_senders"

    const val THEME_GALAXY = "galaxy"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAppLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APP_LOCK, false)

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_LOCK, enabled).apply()
    }

    fun getThemeMode(context: Context): String =
        prefs(context).getString(KEY_THEME_MODE, THEME_GALAXY) ?: THEME_GALAXY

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
}
