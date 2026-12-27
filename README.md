# Bulk SMS (BulkSmsDeleter)

A clean, Material 3 Android app to filter, preview, and bulk-delete SMS messages safely—without dropping incoming messages or OTPs while temporarily set as your default SMS app.

## Direct APK Download (v2.1)

- **Download APK directly:** [BulkSmsDeleter-v2.1-debug.apk](https://github.com/sandeep2410/BulkSmsDeleter/raw/apk-download/BulkSmsDeleter-v2.1-debug.apk)
- **GitHub Actions Build (latest CI artifact):** [Actions → Build & Test APK](https://github.com/sandeep2410/BulkSmsDeleter/actions)
- **Package ID:** `com.sandeep.bulksmsdeleter` · **Version:** `2.1` (`versionCode 3`) · **Android:** `8.0+` (API 26–34)

---

## Install Guide & Troubleshooting ("Not Visible / App Not Installed")

1. **Uninstall any older version first!**
   - Earlier builds were named **`SMS`** and signed with a different debug keystore. Installing v2.1 over v1.0 can fail silently or show *"App not installed"* due to a signature mismatch.
   - Go to **Settings → Apps → SMS** (or **Bulk SMS**) → **Uninstall**, then install `BulkSmsDeleter-v2.1-debug.apk`.
2. **If Google Play Protect warns:**
   - Tap **More details → Install anyway**.
   - *(Note: No sideloaded or debug-signed APK requesting SMS permissions can programmatically bypass Play Protect warnings—only publishing via Google Play removes that warning.)*
3. **Where to find the app after installing:**
   - Look under **`B`** for **`Bulk SMS`** in your app drawer (it was renamed from `SMS` in v2.0).
   - You can also confirm it is installed in **Settings → Apps → See all apps → Bulk SMS** and tap **Open**.
4. **If SMS permissions are greyed out (Android 13+ "Restricted setting"):**
   - Inside **Bulk SMS**, tap **App Settings** → tap **⋮** (top right) → **Allow restricted settings**.
   - Return to **Bulk SMS** and tap **Allow SMS Access**, then **Set as Default SMS App**.
5. **Switch back to your regular SMS app anytime:**
   - Tap the **Swap (`⇄`)** icon in the top toolbar to return to Google Messages, Samsung Messages, etc.

---

## All Updates & Fixes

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
