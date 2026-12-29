# Priority Mode V10.1.0

**Unified Calendar, Holidays, Moon Days & Visual Day Timeline**

- **Version:** `10.1.0` (`versionCode = 1010`)
- **Package:** `com.photoai.prioritymode`
- **Min / Target / Compile SDK:** `23` / `36` / `36`

## What's New in V10.1.0
- **Unified Calendar tab (`Plan → Calendar`):** Monthly Calendar grid, Tamil Panchangam details, and the Structured-style vertical day timeline now live together in one theme-synced Compose screen. `More → Calendar` and legacy `TamilCalendarActivity` intents open this unified tab directly.
- **Clear Special-Day Markers:** Both the full month grid and the collapsible 7-day strip mark:
  - **Holidays** (coral/red tint & dot; offline fixed-holiday fallback + live `fatcalendar.com` data)
  - **Full Moon Day (`பௌர்ணமி` / Purnima)** (golden filled moon marker)
  - **No Moon Day (`அமாவாசை` / Amavasya)** (outlined slate moon marker)
  - **Festivals & Observances** (teal dot)
  - **Saved Important Dates** (violet dot, yearly recurrence supported)
  - **Recurring Bills** (amber dot)
  - **Open Tasks** (theme accent dot)
- **Day Highlights & Panchangam Card:** Selected-day Tamil date, Vara, Tithi, Nakshatra, holiday/moon/festival/important-date/bill chips, expandable `Nalla Neram` / `Rahu Kalam` / `Yama Gandam` / `Gulikai` timings, and a Material 3 city/town location switcher.
- **Offline Caching:** Reuses `pm_tamil_calendar` SharedPreferences cache keys with a 12-hour TTL and retry banner when offline.

## Attribution & Privacy
- Tamil calendar & Panchangam data: `fatcalendar.com` (CC BY 4.0).
- Zero SMS, Accessibility, or DeviceAdmin permissions. `android:allowBackup="false"`.
