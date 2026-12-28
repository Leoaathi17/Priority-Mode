# Priority Mode V8.0.0

Privacy-first, local-first minimalist Android launcher and personal daily operating system — rebuilt for fast startup, crisp vector navigation, and effortless one-tap operability.

- **Application ID:** `com.photoai.prioritymode` (preserved for in-place updates)
- **Version:** `8.0.0` (`versionCode = 800`)
- **Min / Target SDK:** `23` / `36`
- **Data compatibility:** Fully preserves existing V1–V7 `SharedPreferences` stores and portable backup formats (`v1`, `v2`, `v3`, and `priority-mode-encrypted-v1`).
- **Tests:** Run `gradle :app:testDebugUnitTest` (13 smoke & unit tests in `PriorityModeSmokeTest.kt`).
- **Build:** Run `gradle :app:assembleDebug` (or configure `ANDROID_KEYSTORE_*` secrets in GitHub Actions for a signed release APK).

## Key Highlights
- **Fast Cold Start:** Offloaded app scanning, icon caching (`LruCache`), WorkManager registration, and once-daily alarm rescheduling off the main thread.
- **5-Tab Vector Navigation:** `Home`, `Plan` (`My Day | Calendar | Dates`), `Apps`, `Focus` (`Timer | Stats | Modes`), and `More` hub with live metric cards.
- **Global Search & Quick Capture:** Persistent top bar with unified search across tasks, expenses, apps, notes, habits, and shortcuts, plus a 1-tap `+` bottom sheet.
- **Live Focus Ring:** Circular countdown ring rendered directly in the Focus tab with 1-tap `5m / 15m / 25m / 45m` presets and inline `+5 min` / `Stop` controls.
- **Refined Visuals:** Crisp hairline card borders, vector iconography, WCAG-verified high-contrast accent pills, and live `ON / OFF / CHECK` status badges in Settings.

See `CHANGELOG_V8.0.0.txt` for the complete list of changes.
