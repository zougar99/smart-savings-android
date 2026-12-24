# Smart Savings (Android)

**Smart Savings** — تطبيق مالي Android أصلي (Kotlin + Jetpack Compose) مع
مزامنة Google Drive، وتتبع للقروض/الائتمان (lending/borrowing)،
و insights مالي ذكية.

## ✨ Features

- 📊 Dashboard (solde الشهر، moyenne اليوم، projection، streak).
- 🗓️ Cash-flow calendar (expected income, recurring bills, debt due dates, recorded expenses).
- 🎯 Multiple named savings goals (envelopes funded from the savings pool, deadline & monthly plan).
- 🧾 Transactions screen (filters by period/category/source, edit, delete + undo, balance reconciliation).
- 📥 CSV import with delimiter detection, column mapping, preview, duplicate skipping and undo.
- 💯 Financial Health Score (0–100): الادخار، الديون، الميزانية، هدف، التنظيم.
- 📈 Cash-Flow Forecast — توقع إنفاق 30 يوم (فعلاً + قيود متكررة).
- 🚨 Anomaly Alerts — كشف إنفاق غريب بالـ Median / MAD.
- 🎯 Editable 50/30/20 Budget Planner — sliders keep shares at 100% and apply them to category budgets.
- 🚀 First-run onboarding with privacy disclosure and EN/FR/AR(Darija) language choice.
- 🌍 Full EN / FR / AR(Darija) localization (532 strings per locale, RTL-ready), including insights, health score, badges, notifications, sync status and widget.
- 👛 Wallet / Crédits / Insights / Settings.
- 📷 OCR (ML Kit on-device) — إيصال.
- 💬 SMS bank auto-import (manuel + receiver).
- 🔐 Google Drive sync (Room snapshot JSON).
- 🎮 Gamification (streaks, points, badges).
- 🌗 Dark / Light theme.

## 🛠 Tech

- Kotlin 2.0, Compose, Room, KSP, AGP 8.13, Gradle 8.13, minSdk 26.
- Google Play Services Identity + Drive REST.
- ML Kit Text Recognition (Latin).

## 🔗 Install / Update

- Releases: <https://github.com/zougar99/smart-savings-android/releases>
- Latest APK: <https://github.com/zougar99/smart-savings-android/releases/latest>
- Direct (latest APK): <https://github.com/zougar99/smart-savings-android/releases/latest/download/app-debug.apk>

## 🔒 Privacy & data handling

- All analysis, OCR and SMS parsing run **on-device**; no financial data is sent to a server.
- Android auto-backup and device-to-device transfer are disabled (`allowBackup="false"` with explicit extraction rules): financial records, PIN metadata and Drive tokens stay on the device and are only copied to Google Drive when you explicitly sync.
- Automatic SMS import is off by default. Enabling it asks for `RECEIVE_SMS` after an in-app explanation; only sender + body hashes are retained for deduplication (90 days), and message text is never stored or transmitted. Manual entry, paste-SMS, OCR receipts and CSV import are available without SMS permission.
- Encrypted JSON backup uses AES-256-GCM with a locally stored passphrase; keep that passphrase safe — backups cannot be recovered without it.

## ⚠️ Google Drive setup / troubleshooting

Drive backup uses Google Identity authorization and the Drive `appDataFolder` scope; it does not need an API key. For it to work:

1. In the Google Cloud project, enable **Google Drive API** and configure the OAuth consent screen.
2. Create an **Android OAuth client** for application ID `com.smartsavings.app`; add the SHA-1 certificate fingerprints for every build you install (debug and release fingerprints differ).
3. If the consent screen is in Testing mode, add the Google account used on the phone as a test user.
4. Install/update Google Play services, open Settings → Google Drive, tap **Re-auth**, accept access, then tap **Test** and **Synchroniser**.
5. Check that the phone has internet and that the chosen Google account is the same one configured as a test user.

The app requests Drive app-data access only for Drive backup. A 401 usually means authorization expired; a 403 usually means Drive API/OAuth configuration or account access is wrong. Never commit API keys or credentials. If an API key was previously committed, rotate/restrict it in Google Cloud; deleting it from this file does not erase Git history.

## 📦 Releases

- v1.0.0 — MVP (Drive sync, OCR, SMS, Dettes, Insights, Widget).
- v1.0.1 — Financial Health Score.
- v1.0.2 — Cash-Flow Forecast.
- v1.0.3 — MAD Anomaly Alerts.
- v1.0.4 — Adaptive Budgets (50/30/20).
- v1.2.2 — Backup and PIN hardening, calendar-correct recurring expenses, spending trends, and Premium palette.
- v1.3.0 — Fixed-precision money and reversible round-up ledger, Room migration, cash-flow calendar, savings goals, editable 50/30/20 planner, first-run onboarding, transaction editing/undo & reconciliation, CSV import preview, and full EN/FR/AR localization (dynamic engine/notification copy included).
