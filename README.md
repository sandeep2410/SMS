# Bulk SMS (BulkSmsDeleter)

A clean, Material 3 Android utility to filter, preview, and bulk-delete SMS messages safely—without dropping incoming messages while temporarily set as your default SMS app.

## What Was Fixed (v2.0)
- **Fixed broken build (`b36f199`)**: Restored missing launcher icon resources (`mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`).
- **Removed deprecated `WRITE_SMS` permission** and kept only permissions required by Android's `ROLE_SMS` contract (plus optional `POST_NOTIFICATIONS`).
- **Real incoming SMS receiver**: `SmsReceiver` now saves incoming messages (including multi-part SMS/OTPs) to the Inbox and posts notifications so nothing is lost while Bulk SMS is set as default.
- **No more UI freezes or SQL crashes**: Message loading and bulk deletion now run on a background thread using safe parameterized chunks of 100 IDs (with per-item fallback).
- **Normal Material 3 DayNight UI**: Replaced hardcoded pixel/retro layout with proper XML layouts, `RecyclerView` + `DiffUtil`, light/dark mode support, edge-to-edge system bar insets, category filters (`All`, `Promo`, `OTP`, `Bank`, `Personal`, `Other`), age filters (`> 7 days`, `> 30 days`, `> 90 days`, `> 1 year`), sender quick-select, and a full message preview dialog.
- **Better permission & role flow**: Switched to `ActivityResultContracts`, added clear onboarding card, **App Settings** shortcut (for Android 13+ *"Allow restricted settings"*), and a toolbar **Switch Default SMS App** shortcut so you can return to Google Messages / Samsung Messages in one tap.

## How to Install & Enable on Android
1. Install `app-debug.apk`.
2. **If Google Play Protect warns**: Tap **More details → Install anyway**. *(Note: No sideloaded/unsigned APK with SMS permissions can programmatically bypass Play Protect—only publishing on Google Play eliminates that warning.)*
3. **If Android 13+ greys out SMS permissions ("Restricted setting")**:
   - Open **App Settings** (button inside the app) → tap **⋮** (top right) → **Allow restricted settings**.
4. Tap **Allow SMS Access** and **Set as Default SMS App** to enable deletion.
5. When finished cleaning, tap the **Swap (⇄)** icon in the top toolbar to switch back to your regular messaging app.

## Build & Test Locally
```bash
gradle testDebugUnitTest assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`
