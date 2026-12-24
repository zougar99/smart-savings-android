# Smart Savings Android — Ideas & Roadmap

Current version: **v1.3.0** (reliability pass, planning features, full EN/FR/AR localization).

## ✅ Already implemented

- MVP (Dashboard, Wallet, Crédits, Insights, Settings).
- Google Drive sync (appData, JSON snapshot, revision/conflict handling).
- Google Sheets sync (SheetsService, spreadsheets scope, syncToSheets).
- OCR (ML Kit on-device).
- SMS bank auto-import (manual + receiver + dedup).
- Two-way debt/loan tracking (owed_to_me / i_owe, partial payments, due dates, reminders, interest).
- Financial Health Score (0–100).
- Cash-Flow Forecast (30 days, actual + recurring).
- Anomaly alerts (MAD median outlier detection).
- Adaptive budgets (50/30/20 insight).
- Recurring expense auto-generation.
- Gamification (streaks, points, badges).
- Android widget.
- Dark / Light theme.
- Biometric lock (partial).
- JSON export/import fallback.
- README + GitHub releases.

## 💡 Proposed — Algorithmic / Smart

1. **AI Budget Advisor** — smart suggestions ("cut X from Y").
2. **Safe-to-spend** — how much can be spent today without breaking the plan?
3. **Emergency Fund tracker** — target 6 months, ETA.
4. **Net Worth** — assets − debts + investments.
5. **Goal Savings Planner** — required monthly contribution toward a goal.
6. **Scenario Simulator** — "what if I save X?" / "what if X costs me?".
7. **Spending Persona** — spending type profile.
8. **Category predictor** — suggest category before typing.
9. **Subscription detection** — unused subscriptions.
10. **Cashflow timeline** — detailed monthly timeline.

## 🛠️ Proposed — UX / Product

11. **AI Chat "ask your finances"**.
12. **Monthly PDF report** — ready statement.
13. **Voice commands** (quick add).
14. **Quick-add tile + shortcut**.
15. **Bill reminders + calendar**.
16. **Split bills** (with existing debts).
17. **Receipt manager** (images on Drive).
18. **Reconciliation** (vs bank balance).
19. **Budget rollovers** — unspent carries forward.
20. **Onboarding + import from iOS app**.

## 🔗 Proposed — Integration / Sync

21. **CSV / OFX / QIF import** (bank statements).
22. **Multi-currency conversion** (rates).
23. **Shared / family budgets**.
24. **Auto-backup + version history** (already partly; improve).
25. **Encrypted export** (already partly; improve).

## 🎮 Proposed — Gamification / Security

26. **Challenges + rewards**.
27. **Biometric + PIN enforcement**.
28. **Dark/Light + custom themes**.

## 🚀 Recommended next — prioritized after code review

Many items below already exist in some form (safe-to-spend, emergency fund estimate, net worth, goal plan, subscriptions, rollovers, reports, CSV export). Improve those existing flows before creating duplicates.

### Reliability / trust (do these before new features)
- [x] Atomic, validated backup import/restore (failures must leave the current database untouched).
- [x] Reversible round-up savings tied to the original expense; editing/deleting an expense reverses or recalculates the round-up.
- [x] Calendar-correct monthly recurring dates, with idempotency and tests for month-end/leap years.
- [x] Add unit tests for financial formulas, dates, SMS parsing, backup validation and CSV import.
- [x] Remove the API key from current README guidance; restrict/rotate any key previously committed. (Cloud-side rotation still requires the project owner.)
- [x] Review Android backup policy and sensitive SMS permission disclosure.
- [ ] Make money calculations use a fixed-precision representation and document rounding rules before changing the schema.
- [x] Upgrade PIN storage to salted PBKDF2 with progressive lockout; migrate legacy SHA-256 PIN on successful unlock.
- [x] Recreate Drive backup only after a replacement has been uploaded and verified; keep the older file if verification fails.

### Product ideas that add user value
- [x] Multiple named savings goals (emergency fund, travel, purchase), each with target, deadline and progress.
- [x] Cash-flow calendar combining expected income, recurring bills, debt due dates and upcoming known expenses.
- [x] CSV import with column mapping, preview, duplicate detection and undo; later consider OFX/QIF if user demand warrants it.
- [x] Transaction editing, safe undo, date/category/source filters (receipt attachment still pending).
- [x] Reconciliation: compare the user's manually entered wallet/bank balance against recorded transactions and explain the difference.
- [ ] Multi-currency display and conversion with dated rate/source; never rewrite historical transaction amounts silently.
- [x] Fully localized English / Français / العربية RTL UI chrome (Moroccan categories & irregular income schedules still pending).
- [ ] Shared household budgets as explicit opt-in, with per-person access controls and no automatic sharing of debt/private notes.
- [ ] Explainable anomaly/subscription alerts with “correct / not correct” feedback and adjustable thresholds.

### Product guardrails
- Keep SMS import opt-in, minimize permissions and retain no message text longer than needed to parse it.
- Treat forecasts and recommendations as estimates; show assumptions and let the user edit them.
- Avoid AI chat or financial advice claims until calculations, privacy, citations to the user's own records and error handling are proven.

## v1.3.0 implementation notes

- Room schema export is configured (`app/schemas`, emitted at build time) and v2 → v3 uses an additive migration (no destructive fallback).
- Money calculations are rounded through `Money` (BigDecimal HALF_UP, 2 decimals); storage remains `Double` for backwards compatibility with existing backups. Migrating columns to integer minor units (centimes) is still a future schema change.
- Named goals are envelopes funded from the global savings pool so net worth and health score never double-count.
- Automated GitHub Actions CI runs `:app:testDebugUnitTest` and `:app:assembleDebug`; local builds require JDK 17 + Android SDK 36.
