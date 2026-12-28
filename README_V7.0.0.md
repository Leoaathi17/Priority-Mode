# Priority Mode V7.0.0

Privacy-first, local-first minimalist Android launcher and personal daily operating system.

- **Application ID:** `com.photoai.prioritymode` (preserved for in-place updates)
- **Version:** `7.0.0` (`versionCode = 700`)
- **Min / Target SDK:** `23` / `36`
- **Data compatibility:** Fully preserves existing V1–V6 `SharedPreferences` stores and portable backup formats (`v1`, `v2`, `v3`, and `priority-mode-encrypted-v1`).
- **Tests:** Run `gradle :app:testDebugUnitTest` (10 smoke & unit tests in `PriorityModeSmokeTest.kt`).
- **Build:** Run `gradle :app:assembleDebug` (or configure `ANDROID_KEYSTORE_*` secrets in GitHub Actions for a signed release APK).

See `CHANGELOG_V7.0.0.txt` for the full list of fixes and upgrades.
