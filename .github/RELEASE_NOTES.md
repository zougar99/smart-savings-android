## Smart Savings v1.1.3

### Improvements
- Drive authorization requests only the Drive app-data permission, independently of Google Sheets.
- Backup restore validates the backup and applies the database replacement atomically.
- Recreating a Drive backup uploads and verifies the new copy before removing the previous copy.
- App PIN uses salted PBKDF2, upgrades legacy PIN hashes on successful unlock, and applies progressive lockout after repeated failures.
- Recurring expenses and forecasts now follow calendar months instead of fixed 30-day intervals.
- Insights compare category spending against the same elapsed period in the previous month.
- Premium emerald/navy visual palette and initial finance-logic unit tests.

### Notes
- Install this APK as an update only if it is signed with the same signing key as your existing installation. This automated artifact is a debug build; it is not a Play Store production-signed package.
- Keep a separate backup before updating any finance app.
