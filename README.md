# Smart Savings (Android)

**Smart Savings** — تطبيق مالي Android أصلي (Kotlin + Jetpack Compose) مع
مزامنة Google Drive، وتتبع للقروض/الائتمان (lending/borrowing)،
و insights مالي ذكية.

## ✨ Features

- 📊 Dashboard (solde الشهر، moyenne اليوم، projection، streak).
- 💯 Financial Health Score (0–100): الادخار، الديون، الميزانية، هدف، التنظيم.
- 📈 Cash-Flow Forecast — توقع إنفاق 30 يوم (فعلاً + قيود متكررة).
- 🚨 Anomaly Alerts — كشف إنفاق غريب بالـ Median / MAD.
- 🎯 Adaptive Budgets — قاعدة 50/30/20.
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
- Direct: <https://github.com/zougar99/smart-savings-android/releases/download/latest/SmartSavings.apk>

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
