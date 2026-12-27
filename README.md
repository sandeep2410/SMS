# SMS

An independent, privacy-first Android app for categorizing, grouping, swiping to delete, and bulk-deleting SMS messages—plus an offline **AES-256-GCM encrypted Walkie-Talkie** for nearby phones running the same app on Wi-Fi or mobile hotspot.

## Direct APK Download (v2.6 — Latest, R8 Shrunk)

- **Download APK directly:** [SMS-v2.6-release.apk](https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v2.6-release.apk)
- **GitHub Actions Build (latest CI artifact):** [Actions → Build & Test APK](https://github.com/sandeep2410/SMS/actions)
- **Privacy Policy:** [PRIVACY_POLICY.md](./PRIVACY_POLICY.md) · **License:** [MIT](./LICENSE)
- **App Name:** `SMS` · **Package ID:** `com.sandeep.bulksmsdeleter` · **Version:** `2.6` (`versionCode 8`) · **Android:** `8.0+` (API 26–34)

---

## Install Guide & Troubleshooting

1. **Updating from v2.1–v2.5?** Install `SMS-v2.6-release.apk` right over it (same signing key).
2. **Updating from older v1.0 (`SMS`)?** Uninstall the old app first (different signing key).
3. **If Google Play Protect warns:** Tap **More details → Install anyway**.
4. **If SMS permissions are greyed out (Android 13+):** **App Settings → ⋮ → Allow restricted settings**, then allow SMS access & set default SMS app.
5. **Switch back anytime:** Tap **Swap (`⇄`)** inside the search bar.

---

## All Updates & Fixes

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

> **Release key note:** For public Play Store distribution, generate and privately back up your own release keystore (never commit it to GitHub). This repo's release build currently signs with the debug key strictly so existing sideloaded v2.1–v2.3 installs can upgrade cleanly without uninstalling.
