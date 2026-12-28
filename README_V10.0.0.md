# Priority Mode V10.0.0

Privacy-first, local-first minimalist Android launcher and personal daily operating system — featuring a **6-tab main bar with Money**, a **Structured-style visual vertical day timeline calendar**, **themed Jetpack Compose bottom sheets everywhere**, and **deep customization**.

- **Application ID:** `com.photoai.prioritymode` (preserved for in-place updates)
- **Version:** `10.0.0` (`versionCode = 1000`)
- **UI Stack:** Jetpack Compose (`compose-bom:2024.12.01`) + Material 3 + Kotlin `2.0.21`
- **Min / Target SDK:** `23` / `36`
- **Tests:** `gradle :app:testDebugUnitTest` (**18/18** JVM unit & smoke tests)
- **Data compatibility:** 100% compatible with V1–V9 `SharedPreferences` stores and encrypted backups.

## Highlights
- **6-Tab Bar:** `Home | Plan | Apps | Money | Focus | More`
- **Visual Day Timeline Calendar:** Expandable date header, colored vertical capsule spine, dashed `"X min free"` gaps with `+ Add`, LIVE `"in progress"` card with circular countdown ring, and `"starts in X min"` upcoming indicators.
- **Flagship Money Tab:** All 10 categories, 7-day & 6-month trend bars, remaining budget, recurring bills with 1-tap `Paid`, inline search, hide-balances eye icon, and custom currency (`₹ / $ / € / £`).
- **Full Theme Sync & Studio:** Typography (`Sans / Serif / Mono`), custom `#RRGGBB` accent, monochrome dock icons, auto-theme by Focus mode, follow system dark, haptics, reorderable Home modules, and themed secondary screens.
- **Android Integrations:** Quick Settings Tile (`Focus 25m`), Launcher App Shortcuts, `Focus 25m` task notification button, `Mark Paid` bill alert button, `+ Expense` floating bubble button, and Tasks & Habits CSV export.

See `CHANGELOG_V10.0.0.txt` for the complete list of changes.
