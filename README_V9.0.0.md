# Priority Mode V9.0.0

Privacy-first, local-first minimalist Android launcher and personal daily operating system — rebuilt with **Jetpack Compose + Material 3**, a **live multi-theme Appearance Studio**, and an **interactive First-Open Setup & Permission Wizard**.

- **Application ID:** `com.photoai.prioritymode` (preserved for in-place updates)
- **Version:** `9.0.0` (`versionCode = 900`)
- **UI Stack:** Jetpack Compose (`compose-bom:2024.12.01`) + Material 3 + Kotlin `2.0.21`
- **Min / Target SDK:** `23` / `36`
- **Data compatibility:** Fully preserves existing V1–V8 `SharedPreferences` data stores and portable backup formats (`v1`, `v2`, `v3`, and `priority-mode-encrypted-v1`).
- **Tests:** `gradle :app:testDebugUnitTest` (**16/16** JVM unit & smoke tests in `PriorityModeSmokeTest.kt`).
- **Build:** `gradle :app:assembleDebug` (or configure `ANDROID_KEYSTORE_*` secrets in GitHub Actions for a signed release APK).

## Highlights
- **8 Built-in Minimalist Themes:** *Warm Editorial*, *OLED Mono*, *Swiss Paper*, *Zen Mist*, *Warm Espresso*, *Dot Leica*, *Nord Slate*, and *Obsidian Mint* — plus 9 WCAG-verified accents, 4 Focus dial styles (`Ring`, `Braun Ticks`, `Dotted Arc`, `Slim Bar`), 4 card styles, 4 header layouts, corner roundness slider, and toggleable Home modules.
- **First-Open Permission Wizard:** Auto-refreshing 3-step onboarding guiding Notifications, Exact Alarms, Battery Unrestricted (POCO/HyperOS tip), Usage Access, Overlay, and optional Home Launcher role — re-openable anytime from **More → Permissions** or **Settings**.
- **Modern Compose Screens:** *Home*, *Plan* (`My Day | Calendar | Dates`), *Apps*, *Focus* (`Timer | Stats | Modes`), *Money*, *More*, *Settings*, plus Material 3 modal sheets for **Global Search** and **Quick Capture (`+`)**.

See `CHANGELOG_V9.0.0.txt` for the complete list of changes.
