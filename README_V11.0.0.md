# Priority Mode V11.0.0

**Localized On-Device Expense AI — Upload CRED / GPay PDFs & Excel Sheets**

- **Version:** `11.0.0` (`versionCode = 1100`)
- **Package:** `com.photoai.prioritymode`
- **Min / Target / Compile SDK:** `23` / `36` / `36`

## What's New in V11.0.0
- **Upload Statements (`Money → AI Coach` or Overview banner):** Import **PDF** (including **password-protected** bank/CRED PDFs via `pdfbox-android`), **Excel (`.xlsx`)**, **CSV/TSV**, or **pasted statement text** using Android's Storage Access Framework (no storage permission needed).
- **Smart Parsing for Indian Apps:** Auto-detects **Google Pay**, **CRED**, **PhonePe/Paytm**, and bank/card statements. Skips credits, refunds, cashbacks, and CRED repayments so totals are never double-counted, and skips duplicates automatically.
- **Review Before Importing:** Preview sheet shows found/skipped/excluded counts, checkboxes per row, and tap-to-recategorize pills that train your on-device AI for future statements.
- **100% Offline Expense AI:**
  - **Spend Health Score (`0–100`)**, **Needs vs Wants (`50/30/20`)**, **Weekend vs Weekday** ratio & **Monthly MoM Trend**.
  - **Recurring Spends & Micro-Leaks:** Detects monthly fixed bills, subscriptions, weekly habits & high-frequency small orders with annual cost (`× 12`) and **1-tap `Track Bill`**.
  - **How to Control Your Spends:** Concrete Rupee-quantified coaching cards + **AI Suggested Budgets** with **1-tap `Apply All`**.
  - **Ask Your Spending AI (Offline Q&A):** Instant natural-language answers (`"How to save 5000?"`, `"Subscriptions"`, `"Compare months"`, `"Top merchants"`, `"Swiggy"`, etc.).

## Privacy & Security
- Zero cloud uploads, zero API keys, zero SMS/Accessibility/DeviceAdmin/Storage permissions.
- PDF passwords are used only in memory to unlock the file locally and are never saved.
