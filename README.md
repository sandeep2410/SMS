# SMS

An independent, privacy-first Android app for categorizing, grouping, swiping to delete, and bulk-deleting SMS messages—plus an offline **AES-256-GCM encrypted Walkie-Talkie** for nearby phones running the same app on Wi-Fi or mobile hotspot.

## Direct APK Download (v3.5 — Latest, Signed Release, API 35)

- **Download APK directly:** [SMS-v3.5-release.apk](https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v3.5-release.apk)
- **Store Assets:** [icon_512x512.png](./store-assets/icon_512x512.png) · [feature_graphic_1024x500.png](./store-assets/feature_graphic_1024x500.png)
- **Screenshots (1080×1920):** [Inbox](./store-assets/screenshot_1_inbox.png) · [Chat](./store-assets/screenshot_2_chat.png) · [Settings](./store-assets/screenshot_3_settings.png) · [Insights & Walkie-Talkie](./store-assets/screenshot_4_walkie_insights.png)
- **Promo Video (18s, 1080×1920 MP4):** [sms_promo_v3.5.mp4](./store-assets/sms_promo_v3.5.mp4)
- **GitHub Actions Build (APK + AAB):** [Actions → Build, Lint & Test APK](https://github.com/sandeep2410/SMS/actions)
- **Privacy Policy:** [PRIVACY_POLICY.md](./PRIVACY_POLICY.md) · **License:** [MIT](./LICENSE) · **Notices:** [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md)
- **Creator:** **Sai Sandeep Dinakari** · **App Name:** `SMS` · **Package ID:** `com.sandeep.bulksmsdeleter` · **Version:** `3.5` (`versionCode 15`) · **Android:** `8.0+` (API 26–35)

---

## Install Guide & Free Store Publishing

1. **Upgrading from v2.6 or earlier?** Uninstall the older debug-signed app once, then install `SMS-v3.5-release.apk` (v2.7+ uses a real 2048-bit RSA release signing key).
2. **If Google Play Protect warns:** Tap **More details → Install anyway**.
3. **If SMS permissions are greyed out (Android 13+):** **App Settings → ⋮ → Allow restricted settings**, then allow SMS access & set default SMS app.
4. **Free app stores ready for this signed APK:**
   - **Indus Appstore** (India / PhonePe), **Samsung Galaxy Store**, **Amazon Appstore**, and **F-Droid**.
   - Upload `SMS-v3.5-release.apk`, `store-assets/icon_512x512.png`, `store-assets/feature_graphic_1024x500.png`, and [PRIVACY_POLICY.md](./PRIVACY_POLICY.md).
   - **Important:** Back up your private release keystore (`sms-release.jks`) off GitHub—you need the same key for future store updates.

---

## All Updates & Fixes

### v3.5 (Creator Attribution)
- Updated creator & copyright attribution to **Sai Sandeep Dinakari** inside **Settings → About this app**, [LICENSE](./LICENSE), [PRIVACY_POLICY.md](./PRIVACY_POLICY.md), [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md), and [README.md](./README.md).

### v3.4 (Modern Android Ecosystem, MMS Reader, Power-User Controls & 52+ Tests)
- **MMS Reading & Inline Photos (`MmsReader.kt`):** Reads existing MMS threads, text parts, and attachment metadata from `content://mms/`, displays sampled photo thumbnails inline (tap to open), supports safe MMS deletion, and includes MMS files in the **Files** filter.
- **Obsidian Steel Home-Screen Widget (`SmsWidgetProvider.kt`):** Shows unread count, latest message preview (respecting privacy/lock settings), one-tap **Copy OTP**, and quick **New message**.
- **Native App Shortcuts & `MessagingStyle` Notifications:** Long-press icon shortcuts (*New chat*, *Walkie-Talkie*, *Settings*) routed securely through `MainActivity` + `NotificationCompat.MessagingStyle` with `Person` objects and conversation grouping (smartwatch & Android Auto friendly).
- **Undo Send Delay, Segment Counter, Signature & Default SIM:** Optional **3s / 5s / 10s** countdown with **UNDO** Snackbar before sending, live **GSM-7 / Unicode SMS segment counter** (`142/160 · 2 SMS`), optional auto-appended **SMS signature**, **Delivery reports** toggle, and persistent **Default SIM** picker.
- **Reply Reminders & CSV/TXT Export:** **Remind me in 1 hour** local alarm in the message menu + local RFC-4180 **CSV / TXT** export alongside encrypted `.smsenc` backup/restore.
- **Upgraded Smart Insights (`SmartContextExtractor.kt`):** Adds **30-day spend summary** (debited vs credited totals across bank SMS) and **courier/parcel delivery** tracking detection.
- **Testing & CI QA:** Expanded JVM unit tests (`SmsClassifierTest` + `CoreEcosystemTest`) to **52 tests**, upgraded GitHub Actions with **Android Lint** + report artifact uploads, and added `AppSmokeTest` template for real-device / Test Lab runs.

### v3.3 (Obsidian Steel Redesign & Core Messaging Upgrades)
- **Original Obsidian Steel UI & Vector Icon:** Mature, calm **Obsidian Steel** default palette (plus *Brushed Graphite*, *Frosted Silver*, *Black Starlight*, *Midnight Sapphire*, and *Slate Pine*), flat edge-to-edge rows with `0.75dp` hairline dividers, muted mineral tags, matte charcoal / steel-navy chat bubbles, zero emoji clutter, plus a **100% original geometric vector app icon & monochrome themed icon** (replacing the previous AI-generated icon).
- **Restore Encrypted Backup (`.smsenc`):** Import & decrypt local AES-256-GCM backups with automatic duplicate skipping, plus spam keywords and quick-reply templates included.
- **Inline Notification Reply:** Reply directly from the notification shade (`RemoteInput`, hidden for locked/hidden-preview senders).
- **Real Sent / Delivered / Failed Callbacks & Retry:** Live `SmsManager` `sentIntent` / `deliveryIntent` status updates with **Retry sending** for failed SMS.
- **Auto-Saved Drafts:** Compose drafts save automatically on pause, show `Draft:` in the inbox, and clear on send.
- **Scheduled SMS:** Long-press **Send** to schedule messages locally via `AlarmManager` (manage or cancel in Settings).
- **Quick Reply Templates & Forward:** Reusable templates in the Attach sheet + **Forward message** in the floating long-press menu.
- **Archive, Spam Keywords, Auto-Clean OTPs & Work Hours:** Archive/unarchive threads, mute/filter custom spam keywords, optional auto-clean for unpinned OTPs > 24h, and custom **Work Hours** start/end time picker.
- **Contact Photos & Folder Colors:** Real contact avatar thumbnails + 6 muted color options for custom folders.

### v3.2 (Settings, Mark as Read, Folders, Markdown, Effects, Date Jump, Wallpapers, Fonts, Polls, Locked Chats, Link Shield & Smart Assistant)
- **Feature Flags (`FeatureFlags.kt`):** Clean local flag config gating each differentiator independently (`MULTI_DEVICE_SYNC = false` — requires an external server).
- **Rich Text Formatting (`RichTextFormatter.kt`):** Inline `**bold**`, `*italic*`, `~~strikethrough~~`, `` `monospace` ``, and bulleted lists with automatic plain-text SMS fallback.
- **Expressive Send Effects (`ChatActivity`):** Long-press **Send** for **Confetti burst**, **Slam/Bounce**, or tap-to-reveal **Invisible Ink** (respects OS Reduce Motion setting).
- **Custom Folders & Work Schedule (`FoldersDb.kt`):** Additive SQLite `folders` + `thread_folder_map` schema with create/rename/reorder/delete, sender/keyword auto-match rules, pre-seeded **Work** folder, and configurable **Work Hours mute schedule** in Settings.
- **Date Search & Granular Filters:** In-chat **Calendar `Date` picker** jumping straight to the first message on/after a chosen date + global chips for **Links**, **Files/PDFs**, and **★ Starred**.
- **Per-Chat Wallpapers & Global Fonts:** Pick any local image as a conversation wallpaper (with opacity slider & Android 12+ blur) + **Global App Font** (`System`, `Serif`, `Mono`, `Condensed`).
- **Compose Controls & Unknown Banner:** Toggle to **hide the mic button**, plus auto-dismissing **Unknown sender (`Save / Block / ✕`)** banner.
- **Interactive Local Polls (`[POLL]`):** Send & vote on compact in-chat poll cards.
- **Locked Chats & Per-Contact Privacy:** Hidden **Locked Chats** folder behind device fingerprint/face/PIN, **per-contact hide notification preview**, and **manual SMS-only plain-text override**.
- **Homepage, Receipts, Blurred Menu, 6-Category Settings, Mark as Read & Link Shield:** Pinned contact avatars strip, centered **`Search | Start chat`** bar, corner read-receipt rings, swipe-left timestamps/lock, swipe-right reply, blurred long-press menu with **partial text selection**, **Notification `Mark as read`**, **pre-click scam link warning**, and **on-device `✨` Smart Assistant**.

### v2.9 (Deep Black Starry Sky, 8 Swipeable Themes & Popping Interactive Chat Bubbles)
- **Pure OLED Deep Black Starry Sky (default):** Pitch-black `#000000` background filled with **160 crisp twinkling stars**, 4-point sparkles on bright stars, shooting stars, and phone-tilt parallax.
- **8 Themes — Swipe Background to Switch:** Swipe left/right on the empty sky background or header bar (both inbox & chat thread) to smoothly cycle **Black Stars**, **Cosmic Nebula**, **Aurora Night**, **Crimson Dusk**, **Abyssal Glow**, **Starlight Gold**, **Matte Dark**, and **Daylight Light** with haptic feedback and a floating theme pill (keeping swipe-to-delete on cards intact!).
- **Interactive Popping Speech Bubbles (`ChatActivity`):** Directional speech-bubble tails, staggered spring-pop entrance animations when messages load/arrive, subtle cosmic floating drift, glowing accent ring on the latest incoming bubble, Send button bounce + star burst, and **tap-to-pop emoji reactions** (`❤️ 😂 👍 😮 🙏 🔥`, persisted locally on device).

### v2.8 (OTP Copy, Contacts, Dual-SIM, Pin/Block, Quick Clean, Themes, Encrypted Backup & Update Checker)
- **One-tap OTP Copy:** Automatic OTP code detection adds a **`Copy <code>`** pill on OTP cards, a **`Copy <code>`** notification action (`OtpCopyReceiver`), and a long-press copy option inside chat threads.
- **Contact names & picker:** Optional `READ_CONTACTS` resolves saved contact names (with caching and search matching) plus a **Contacts** picker button on the new-message `To:` row.
- **Dual-SIM support:** Optional `READ_PHONE_STATE` displays active **SIM 1 / SIM 2** selector chips when replying or composing.
- **Unread indicators & Pin/Block:** Bold unread previews with **`N new`** badges (auto-marked read when opening a thread), **Pin/Unpin** threads to top (automatically skipped by Select All and Quick Clean), and **Block/Unblock** senders to silence incoming notifications.
- **Quick Clean:** One-tap cleanup dialog inside **`Filters`** for **OTPs > 24h**, **Promos > 30d**, and **All unpinned > 90d** (always skips pinned threads).
- **Theme Switcher:** Choose **Space Galaxy** (floating cards + shake-to-scramble), **Light**, or **Dark** inside **`Filters → Theme`** or **Security & Tools**.
- **Local Encrypted Backup:** Export all messages locally as an **AES-256-GCM** encrypted `.smsenc` file via **Security & Tools → Export Encrypted SMS Backup** (zero cloud upload).
- **In-app Update Checker:** Check GitHub `apk-download` for newer releases from **Security & Tools → Check for App Updates**.

### v2.7 (Release Signing, Android 15 / API 35 & Store Assets)
- **Upgraded `compileSdk` / `targetSdk` to API `35` (Android 15)** for modern app store compatibility.
- **Real 2048-bit RSA release signing:** Configured via local gitignored `keystore.properties` or CI env vars (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) with clean debug fallback for CI.
- **Added `.aab` bundle CI build** (`bundleRelease`) alongside R8-shrunk `assembleRelease`.
- **Store listing assets:** Added `store-assets/icon_512x512.png` and `store-assets/feature_graphic_1024x500.png`.

### v2.6 (Conversation Threads, Send SMS, Compact Filters & Live Floating Cards)
- **One thread per number (`ChatActivity`):** All incoming & outgoing messages from/to the same number (including `+91`, `0`, or bare 10-digit formats) stay inside one single conversation thread.
- **Send SMS & Reply:** Tap any conversation to read all chat bubbles and send replies (multipart supported), or tap the **`New` (`+`)** FAB to send an SMS to any number. Long-press any bubble to copy or delete it.
- **Collapsed `Filters` side button:** Category pills (`All`, `Promo`, `OTP`, `Bank`, `Personal`, `Other`), age pills (`Any time`, `> 7d`, `> 30d`, `> 90d`, `> 1y`), and view toggle (`Threads view`) are hidden neatly inside a compact **`Filters`** chip on the side—tap to expand/collapse.
- **Continuous zero-gravity floating cards:** Visible message cards gently float and sway continuously over the live Space Galaxy backdrop (`±5dp` bobbing, subtle tilt, wider spacing so stars shine between cards), and **shaking your phone** scrambles them across space before they spring back.
- **Multi-select:** Tap a card's circular avatar (or long-press) to select & bulk delete.

### v2.5 (Custom Icon, Space Galaxy UI & Shake-to-Scramble)
- **Custom app icon:** Applied the new blue-to-violet smiling bubble with golden halo & pink heart across all launcher densities (`mdpi`–`xxxhdpi`) plus adaptive foreground/gradient background XMLs.
- **Animated Space Galaxy background (`SpaceGalaxyView`):** Deep cosmic gradient, drifting cyan/violet/pink nebula clouds, 92 twinkling stars with phone-tilt parallax, and shooting stars behind both the inbox and Walkie-Talkie screens.
- **Floating glass message cards:** Translucent frosted cards with icy-blue borders (golden halo border when selected) and gentle zero-gravity tilt so messages visibly float over space.
- **Shake-to-scramble physics:** Shake your phone (accelerometer) to trigger a star-warp burst, haptic feedback, and scramble all visible message cards across space before they smoothly spring back into place.

### v2.4 (Smaller Size, Sender Grouping, Swipe-to-Delete, Encrypted Walkie-Talkie & Hardening)
- **Much smaller APK (R8 shrinking):** Enabled `isMinifyEnabled = true`, `isShrinkResources = true`, English-only `resourceConfigurations`, and packaging excludes (`META-INF`, `DebugProbesKt.bin`)—built with zero extra SDK bloat.
- **Sender grouping (`By sender` pill):** Group inbox rows by sender with live message-count pills (`N msgs`), one-tap select-all-from-sender, and delete-entire-sender support.
- **Swipe-to-delete:** Swipe any message or sender group left/right to reveal a red delete indicator and confirm removal safely.
- **Offline Nearby Walkie-Talkie (Mic icon):** Zero-internet voice chat between nearby phones running **SMS** on the same Wi-Fi or mobile hotspot using Android's built-in `NsdManager` (mDNS) + UDP 16 kHz PCM audio streaming, with optional **Add IP** fallback and **AES-256-GCM Channel PIN** encryption (tampered or wrong-PIN packets are rejected automatically).
- **Security & privacy hardening:**
  - **`FLAG_SECURE`** blocks screenshots, screen recordings, and Recent Apps previews of sensitive SMS/OTPs.
  - **Backup & extraction disabled** (`allowBackup="false"`, `fullBackupContent="false"`, `data_extraction_rules.xml`).
  - **Cleartext network traffic blocked** (`usesCleartextTraffic="false"`).
  - **Tapjacking protection** (`filterTouchesWhenObscured="true"`) on sensitive Delete, FAB, and PTT controls.
  - **Optional App Lock** (phone PIN/pattern/biometric) and signing-certificate fingerprint viewer inside **Help → Security & Lock**.
  - **Log stripping & R8 obfuscation** (`-repackageclasses`, `-assumenosideeffects` on `Log.d/v/i`).
- **Original brand identity & legal hygiene:** Updated to an original Ocean Teal + Slate palette, removed third-party app comparisons, and added [PRIVACY_POLICY.md](./PRIVACY_POLICY.md) and MIT [LICENSE](./LICENSE).
- **Unit tests:** 9/9 JUnit tests covering classification, delete chunking, filters, sender grouping, and AES-256-GCM encryption/tamper rejection.

### v2.3 (App Renamed to `SMS`)
- Renamed app back to `SMS` across launcher label, Settings app list, notification channel, dialogs, and in-app help.
- Replaced deprecated `chipCornerRadius` setter with `shapeAppearanceModel`.

### v2.2 (Refreshed Material 3 Inbox)
- Floating pill search bar with inline Refresh, Switch Default (`⇄`), and Help actions.
- Contextual selection top bar, pastel circular avatars flipping to checkmarks when selected, relative timestamps, borderless filter chips, and dynamic extended pill FAB.

### v2.1
- Added raster PNG launcher icons (`mdpi`–`xxxhdpi`), Android 13+ `<monochrome>` adaptive icon layer, explicit launcher metadata on `MainActivity`, toolbar inset height fix, and clear setup checklist feedback.

### v2.0
- Fixed broken build (`b36f199`), removed deprecated `WRITE_SMS`, implemented real `SmsReceiver` (saves incoming SMS/OTPs to Inbox + notification), safe background chunked deletion (100 IDs/batch with parameterized SQL), `OTHER` category, age filters, and `ActivityResultContracts`.

---

## Build & Test Locally

```bash
gradle testDebugUnitTest assembleRelease
```

Output APK: `app/build/outputs/apk/release/app-release.apk`

> **Release key note:** Releases from v2.7 onward are signed with a private 2048-bit RSA release keystore stored outside this repo (`keystore.properties` and `*.jks` are gitignored). Back up your keystore privately—losing it prevents updating existing store listings.
