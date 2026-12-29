# Priority Mode V14.0.0 — Core Foundation & Smart Money Upgrade

**Version:** `14.0.0` (`versionCode = 1400`)  
**Package:** `com.photoai.prioritymode`  
**SDK:** `minSdk = 23` · `targetSdk = 36` · `compileSdk = 36`  
**Privacy:** 100% local on-device · Zero SMS, Accessibility, DeviceAdmin, or storage permissions.

## What's New in V14.0.0

- **6-Month Cashflow Trend & MoM Drift** — Interactive Income vs Spent mini-bars inside `Money → Overview` plus top category month-over-month drift badge.
- **Income & Credit Ledger** — Track Salary, Freelance, Refunds, Reimbursements, Interest, and Gifts per month (automatically falls back to flat baseline income if a month has no entries).
- **Savings Goals / Sinking Funds** — Target buckets with progress bars, target dates, monthly set-aside math, and one-tap `+500 / +1K / +5K` boosts.
- **Natural-Language Quick Entry** — Type `"240 Swiggy lunch yesterday"` inside Log Expense to auto-fill amount, merchant, category, and date.
- **AI Merchant Rules Sheet** — Inspect, add, and remove persistent merchant → category mappings used across quick entry, imports, and Auto-Plan.
- **Statement Parser V2 & Undo Last Import** — Expanded HDFC/ICICI/SBI/Axis/Kotak header matching, cross-format fuzzy deduplication, and 1-tap rollback for your latest statement import batch.
- **Bill Pre-Alerts & `.ics` Calendar Export** — Pick `Due day / 1d before / 3d before` alerts and export bills & pending tasks to any calendar app via `.ics`.
- **Combined Morning Digest** — Single morning briefing combining today's top tasks, upcoming bills/EMIs (0–3 days), and daily water goal.
- **Zero-Warning Android Modernization** — Replaced all 5 deprecated `startActivityForResult` calls and `onActivityResult` in `MainActivity.kt` with `ActivityResultContracts`.

## Permanent Release Signing (Optional Setup)

GitHub Actions automatically builds a signed release APK instead of a debug APK when these 4 repository secrets are configured:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`
