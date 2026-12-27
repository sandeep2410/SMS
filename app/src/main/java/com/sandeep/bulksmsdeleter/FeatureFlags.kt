package com.sandeep.bulksmsdeleter

/**
 * Local feature flag configuration for gating all 12 differentiator modules independently.
 * Note: Multi-device cloud sync requires a hosted server & user account (off in local-only builds).
 */
object FeatureFlags {
    const val MULTI_DEVICE_SYNC = false          // #1 Requires external cloud backend (kept off)
    const val RICH_TEXT_MARKDOWN = true          // #2 Inline **bold**, *italic*, ~~strike~~, `code`, lists
    const val MESSAGE_EFFECTS = true             // #3 Confetti, Slam, Invisible Ink (respects Reduce Motion)
    const val CUSTOM_FOLDERS = true              // #4 SQLite folders & thread_folder_map + rules
    const val DATE_AND_GRANULAR_SEARCH = true    // #5 In-chat calendar jump + Links/Files/Starred filters
    const val WORK_PROFILE_SCHEDULE = true       // #6 Work folder tab + outside-hours mute schedule
    const val WALLPAPERS_AND_FONTS = true        // #7 Per-chat image wallpaper + global font selector
    const val HIDE_VOICE_BUTTON_OPTION = true    // #8 Compose setting to hide mic button
    const val AUTO_DISMISS_UNKNOWN_PROMPT = true // #9 Unknown sender banner auto-dismiss
    const val IN_CHAT_POLLS = true               // #10 Local interactive [POLL] cards
    const val LOCKED_CHATS_AND_PRIVACY = true    // #11 Hidden Locked Chats folder + per-contact notif hide
    const val PER_CONTACT_SMS_ONLY = true        // #12 Plain-text SMS-only override per sender
}
