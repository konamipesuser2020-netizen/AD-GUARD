# ShieldGuard — Zero-Data-Sharing Ad Blocker + Shorts & Reels Blocker (Android Kotlin)

A complete, zero-dependency, non-root Android application built strictly on the official Android SDK (`VpnService` + scoped `AccessibilityService`).

## Privacy & Safety Guarantees (Zero Data Sharing)
- **No Cloud Backup:** `android:allowBackup="false"`, `fullBackupContent="false"`, and `data_extraction_rules.xml` prevent Android from uploading any app state to Google Drive or external servers.
- **No HTTPS MITM Certificate:** Only DNS lookups (UDP port 53) are filtered locally. Passwords, chats, and banking sessions are never decrypted.
- **Per-App VPN Selection:** Unselected apps (such as banking, UPI/payments, and work email) bypass the VPN completely.
- **Strictly Scoped Accessibility Service:** `accessibility_service_config.xml` locks detection solely to `com.google.android.youtube`, `com.instagram.android`, `com.facebook.katana`, `com.snapchat.android`, and `com.zhiliaoapp.musically`. Screen content is checked in RAM by view ID only—never stored, logged, or transmitted.
- **Zero Third-Party SDKs:** `app/build.gradle.kts` has zero analytics, advertising, or crash-reporting libraries.
- **No Cleartext HTTP:** `network_security_config.xml` blocks unencrypted HTTP inside the app.

## Professional Shorts & Reels Blocker Features
- **YouTube Shorts** — exits the Shorts player while keeping normal YouTube videos working.
- **Instagram Reels** — exits the Reels viewer while keeping DMs and regular posts working.
- **Facebook Reels**, **Snapchat Spotlight**, and **TikTok** — optional per-platform switches.
- **Action Mode:** choose between **Auto-Back (stay inside app)** or **Redirect to Home**.
- **Schedule Support:** Always On, Work Hours (08:00–18:59), or Sleep Mode (22:00–06:59).
- **Cooldown Guard (950 ms):** prevents rapid looping or flickering when exiting feeds.

## How to Build & Install on Your Phone
1. Open this folder (`shieldguard_android_kotlin`) in **Android Studio**.
2. Wait for Gradle Sync to finish.
3. Enable **Developer Options → USB Debugging** on your Android phone.
4. Click **Run ▶** to build and install directly from your own computer.
5. Open **ShieldGuard**:
   - In **Apps**, check the apps you want ad-filtered (leave banking/payment apps unchecked).
   - In **Shield**, tap **Start Local VPN**.
   - In **Reels**, tap **Enable Reels Blocker** and turn on **ShieldGuard Shorts & Reels Blocker** in Android Accessibility Settings.
