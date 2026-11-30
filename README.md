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

## ⚠️ Google Drive

- Enable **Google Drive API**.
- OAuth consent screen + Android OAuth client (`com.smartsavings.app`) + SHA-1.
- Client ID: `320308293729-1ko4emmi0gvs7vl8856tvbsfdcpb2nd3.apps.googleusercontent.com`
- API Key: `AIzaSyBySbPcRyVkAHMdqr4p6ljHHXt_r9ryiII`

## 📦 Releases

- v1.0.0 — MVP (Drive sync, OCR, SMS, Dettes, Insights, Widget).
- v1.0.1 — Financial Health Score.
- v1.0.2 — Cash-Flow Forecast.
- v1.0.3 — MAD Anomaly Alerts.
- v1.0.4 — Adaptive Budgets (50/30/20).
