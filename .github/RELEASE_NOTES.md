## Smart Savings v1.3.0

### Trust & correctness
- Fixed-precision money arithmetic (HALF_UP, 2 decimals) across balances, forecasts and imports.
- Reversible round-up savings ledger: editing or deleting an expense reverses or recalculates its round-up; disabling round-up returns active contributions to the savings pool.
- Real Room migration (v2 → v3) with schema export; destructive fallback removed.
- Backup import validates the whole envelope (amounts, dates, versions, row limits) before replacing data inside one transaction.
- Android auto-backup and device-to-device transfer disabled for financial data; SMS import requires an explicit informed opt-in.
- Calendar-correct recurring occurrences with source deduplication and anchor-time preservation.

### New features
- Cash-flow calendar: expected income, recurring bills, recorded expenses and debt due dates on one monthly view.
- Multiple named savings goals (envelopes funded from the savings pool, with deadline and monthly contribution estimate).
- Transactions screen with date/category/source filters, inline editing, safe delete with undo, and balance reconciliation.
- CSV import with delimiter detection, column mapping, preview, duplicate skipping and one-tap undo.
- Full English / Français / العربية (Darija) UI localization with RTL support.

### Notes
- Install this APK as an update only if it is signed with the same signing key as your existing installation. This automated artifact is a debug build; it is not a Play Store production-signed package.
- Keep a separate backup before updating any finance app.
