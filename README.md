# SMS

An Android app similar to Google Messages that helps categorize, select all, and bulk-delete SMS messages safely—without dropping incoming messages or OTPs while temporarily set as your default SMS app.

## Direct APK Download (v2.3 — Latest)

- **Download APK directly:** [SMS-v2.3-debug.apk](https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v2.3-debug.apk)
- **GitHub Actions Build (latest CI artifact):** [Actions → Build & Test APK](https://github.com/sandeep2410/SMS/actions)
- **App Name:** `SMS` · **Package ID:** `com.sandeep.bulksmsdeleter` · **Version:** `2.3` (`versionCode 5`) · **Android:** `8.0+` (API 26–34)

---

## Install Guide & Troubleshooting

1. **Updating from v2.1 or v2.2?** Just install `SMS-v2.3-debug.apk` right over it (same signing key).
2. **Updating from older v1.0 (`SMS`)?** Go to **Settings → Apps → SMS → Uninstall** first (earlier builds used a different debug keystore).
3. **If Google Play Protect warns:**
   - Tap **More details → Install anyway**.
   - *(Note: No sideloaded or debug-signed APK requesting SMS permissions can programmatically bypass Play Protect warnings—only publishing via Google Play removes that warning.)*
4. **Where to find the app after installing:**
   - Look under **`S`** for **`SMS`** in your app drawer (with the emerald green message bubble + red trash badge icon).
   - You can also confirm it is installed in **Settings → Apps → See all apps → SMS** and tap **Open**.
5. **If SMS permissions are greyed out (Android 13+ "Restricted setting"):**
   - Inside **SMS**, tap **App Settings** → tap **⋮** (top right) → **Allow restricted settings**.
   - Return to **SMS** and tap **Allow SMS Access**, then **Set as Default SMS App**.
6. **Switch back to your regular SMS app anytime:**
   - Tap the **Swap (`⇄`)** icon inside the search bar to return to Google Messages, Samsung Messages, etc.

---

## All Updates & Fixes

### Repo Renamed to `SMS`
- **Renamed GitHub repository** from `sandeep2410/BulkSmsDeleter` to [`sandeep2410/SMS`](https://github.com/sandeep2410/SMS).
- **Updated repository description** to describe the Google Messages-style experience for categorizing, selecting all, and bulk-deleting SMS messages safely.
- **Updated README links** (direct APK download and GitHub Actions CI) to the new repository URL.

### v2.3 (App Renamed to `SMS`)
- **Renamed app back to `SMS`** across launcher label, Settings app list, notification channel, dialogs, and in-app help.
- **Updated default subtitle & version tag to `v2.3`**, and replaced deprecated `chipCornerRadius` setter with `shapeAppearanceModel` for a warning-free Kotlin build.
- **Updated direct APK download link** to [`SMS-v2.3-debug.apk`](https://github.com/sandeep2410/SMS/raw/apk-download/SMS-v2.3-debug.apk).

### v2.2 (Google Messages UI Redesign)
- **Google Messages Material You palette**: Light (`#FFFFFF`, `#E9EEF6` pill, `#0B57D0` Google Blue) and Dark (`#131314`, `#282A2C` pill, `#A8C7FA` accent).
- **Floating pill search bar** with inline **Refresh**, **Switch Default (`⇄`)**, and **Setup Guide** actions.
- **Contextual selection top bar** that replaces the search bar when messages are selected (`✕` · `N selected` · **Select all** · **Delete**), plus **Back button clears selection** before closing the app.
- **Flat, airy conversation rows** with deterministic pastel circular sender avatars that flip to a **blue checkmark circle** when selected, relative timestamps (`10:42`, `Mon`, `14 Dec`, `12 Dec 25`), and clean borderless pill filter chips (`All`, `Promo`, `OTP`, `Bank`, `Personal`, `Other` + `Any time`, `> 7d`, `> 30d`, `> 90d`, `> 1y`).
- **Dynamic Extended Pill FAB**: Shows **Select all** normally and transforms into a tonal red **`Delete (N)`** button when messages are selected.

### v2.1
- **Added raster PNG launcher icons (`mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`)** for both square-rounded and circular icons, plus an Android 13+ `<monochrome>` adaptive icon layer so every launcher, Settings list, and APK installer displays the **Bulk SMS** icon properly.
- **Explicit launcher metadata on `MainActivity`** (`android:label`, `android:icon`, `android:roundIcon`) so launchers always index the icon and name cleanly.
- **Fixed Android 14/15 toolbar height inset**: Properly expands toolbar height to account for the status bar / camera cutout instead of clipping.
- **Clear setup & version status feedback**: Toolbar subtitle shows `v2.1 · Setup step 1 of 2` / `step 2 of 2` / `Ready`, and the setup card shows explicit `✓` / `✕` status lines for both SMS access and Default SMS role.

### v2.0
- **Fixed broken GitHub Actions build (`b36f199`)**: Restored missing `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`.
- **Cleaned up permissions**: Removed deprecated `WRITE_SMS`; kept only Android `ROLE_SMS` permissions (`READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`) plus optional `POST_NOTIFICATIONS`.
- **Real incoming SMS receiver (`SmsReceiver`)**: Saves incoming messages (including multi-part SMS/OTPs) to the system Inbox and posts a notification so nothing is dropped while Bulk SMS is temporarily set as default.
- **Safe background bulk delete (`SmsRepository`)**: Runs loading and deletion off the UI thread with progress updates (`Deleting X / Y…`), using parameterized SQLite chunks of 100 IDs plus per-URI fallback.
- **Accurate message classification (`SmsClassifier`)**: Added `OTHER` category so couriers, schools, and alerts are no longer misclassified as `PROMO`. Categories: `All`, `Promo`, `OTP`, `Bank`, `Personal`, `Other`.
- **Normal Material 3 DayNight UI**: Proper `dp`/`sp` XML layouts, `RecyclerView` + `DiffUtil`, light/dark mode support, search bar, age filters (`Any time`, `> 7 days`, `> 30 days`, `> 90 days`, `> 1 year`), sender avatars, long-press full message preview with **Select sender**, modern `ActivityResultContracts`, and **Switch Default (`⇄`)** shortcut.
- **Unit tests & CI**: Added 7 JUnit tests (`SmsClassifierTest`) and updated GitHub Actions to run `testDebugUnitTest assembleDebug`.

---

## Build & Test Locally

```bash
gradle testDebugUnitTest assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
