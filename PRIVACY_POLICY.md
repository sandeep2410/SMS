# Privacy Policy — SMS

**Last updated:** December 27, 2026

SMS (`com.sandeep.bulksmsdeleter`) is an independent, on-device Android utility created by **Sai Sandeep Dinakari** (`sandeep2410`).

## 1. No Data Collection or Cloud Servers
- **100% Local Processing:** All SMS reading, categorization, filtering, grouping, and deletion happen strictly on your phone.
- **No Internet Transmission of SMS:** Your messages, contacts, phone numbers, and OTPs are never uploaded, logged, shared, sold, or sent to any external server.
- **No Ads or Analytics:** The app contains no advertising SDKs, trackers, crash telemetry, or third-party analytics libraries.
- **Backups Disabled:** `allowBackup="false"` and Android 12+ `dataExtractionRules` exclude app data from cloud backups and device transfers.

## 2. Permissions Used
- **`READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`:** Required by Android's `ROLE_SMS` contract so the app can read messages, save any incoming SMS/OTPs while temporarily set as the default SMS app, and permanently delete selected messages.
- **`POST_NOTIFICATIONS` (optional):** Used only to alert you if a new SMS arrives while this app is temporarily your default SMS app.
- **`RECORD_AUDIO`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `INTERNET` (local LAN only):** Used exclusively inside the optional offline **Walkie-Talkie** screen to discover nearby phones running this same app on your local Wi-Fi or mobile hotspot and stream **AES-256-GCM encrypted** voice audio directly between devices. No audio is recorded to storage or sent to the internet.

## 3. Security Protections
- **Screenshot & Recents Protection:** `FLAG_SECURE` blocks screenshots, screen recordings, and message previews in the Recent Apps switcher.
- **Tapjacking Protection:** Sensitive controls ignore obscured touches (`filterTouchesWhenObscured`).
- **Optional App Lock:** Enable device PIN/pattern/biometric lock directly from the in-app Help/Security menu.
- **Encrypted Walkie-Talkie:** Set a shared Channel PIN (4+ characters) to encrypt and authenticate local voice packets with AES-256-GCM.

## 4. User Responsibility
- Message deletion is permanent and irreversible. Always review selected messages before confirming deletion.
- This app is an independent project and is **not affiliated with, endorsed by, or sponsored by any third-party messaging provider or device manufacturer**.

## 5. Contact
For questions or issues, open an issue in the repository: https://github.com/sandeep2410/SMS/issues
