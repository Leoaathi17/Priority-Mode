package com.photoai.prioritymode

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Comprehensive JVM smoke & unit test suite covering Priority Mode V7.0 core logic.
 */
class PriorityModeSmokeTest {

    @Test
    fun smoke_quickAddParser_allTokens() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val parsed = PriorityLogic.parseQuickAdd("Pay electricity bill tomorrow 5:30pm #bills 15m !high", base)
        assertEquals("Pay electricity bill", parsed.title)
        assertEquals(2, parsed.priority)
        assertEquals("Bills", parsed.category)
        assertEquals(15, parsed.estimateMinutes)
        assertTrue(parsed.hasDate)
        assertEquals("2026-12-29", parsed.planDay)

        val dueCal = Calendar.getInstance().apply { timeInMillis = parsed.dueMillis }
        assertEquals(17, dueCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, dueCal.get(Calendar.MINUTE))
    }

    @Test
    fun smoke_quickAddParser_24hAndInHours() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val r1 = PriorityLogic.parseQuickAdd("Client call today 14:45 !med #work 1h", base)
        assertEquals("Client call", r1.title)
        assertEquals(1, r1.priority)
        assertEquals("Work", r1.category)
        assertEquals(60, r1.estimateMinutes)
        val c1 = Calendar.getInstance().apply { timeInMillis = r1.dueMillis }
        assertEquals(14, c1.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, c1.get(Calendar.MINUTE))

        val r2 = PriorityLogic.parseQuickAdd("Check laundry in 2 hours !low", base)
        assertEquals("Check laundry", r2.title)
        assertEquals(0, r2.priority)
        assertTrue(r2.hasDate)
        assertEquals(base + 2 * 3_600_000L, r2.dueMillis)
    }

    @Test
    fun smoke_expenseParser_upiAndSms() {
        val sms = "Paid Rs. 1,249.50 to Swiggy Instamart on 28/12/2026 via UPI Ref 436298761234."
        val parsed = PriorityLogic.parseSharedExpense(sms, todayIso = "2026-12-28")
        assertNotNull(parsed.amount)
        assertEquals(1249.50, parsed.amount!!, 0.001)
        assertEquals("Food", parsed.category)
        assertEquals("2026-12-28", parsed.dateIso)
        assertEquals("436298761234", parsed.reference)
        assertTrue(parsed.title.contains("Swiggy", ignoreCase = true))

        val learned = mapOf("acme cafe" to "Business")
        val custom = PriorityLogic.parseSharedExpense("₹500.00 paid to Acme Cafe", learnedCategories = learned, todayIso = "2026-12-28")
        assertEquals(500.0, custom.amount!!, 0.001)
        assertEquals("Business", custom.category)
    }

    @Test
    fun smoke_expenseCsv_quotingAndStructure() {
        val arr = JSONArray()
            .put(JSONObject().put("date", "2026-12-28").put("title", "Books, \"Kotlin\"").put("category", "Learning").put("amount", 499.5).put("source", "manual").put("reference", "").put("note", "Line1\nLine2"))
        val csv = PriorityLogic.exportExpensesCsv(arr)
        assertTrue(csv.startsWith("Date,Title,Category,Amount,Source,Reference,Note\n"))
        assertTrue(csv.contains("\"Books, \"\"Kotlin\"\"\""))
        assertTrue(csv.contains("499.50"))
    }

    @Test
    fun smoke_expenseSummary_andBudgets() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val rows = JSONArray()
            .put(JSONObject().put("date", "2026-12-28").put("amount", 500.0).put("category", "Food"))
            .put(JSONObject().put("date", "2026-12-28").put("amount", 300.0).put("category", "Food"))
            .put(JSONObject().put("date", "2026-12-10").put("amount", 1200.0).put("category", "Bills"))
            .put(JSONObject().put("date", "2026-11-20").put("amount", 900.0).put("category", "Travel"))

        val sum = PriorityLogic.summarizeExpenses(rows, nowCal.timeInMillis)
        assertEquals(800.0, sum.todayTotal, 0.001)
        assertEquals(800.0, sum.weekTotal, 0.001)
        assertEquals(2000.0, sum.monthTotal, 0.001)
        assertEquals(3, sum.monthCount)
        assertEquals(800.0, sum.categoryTotals["Food"]!!, 0.001)

        assertEquals(PriorityLogic.BudgetState.NONE, PriorityLogic.evaluateBudget("Food", 800.0, 0.0).state)
        assertEquals(PriorityLogic.BudgetState.OK, PriorityLogic.evaluateBudget("Food", 500.0, 1000.0).state)
        assertEquals(PriorityLogic.BudgetState.WARNING, PriorityLogic.evaluateBudget("Food", 800.0, 1000.0).state)
        assertEquals(PriorityLogic.BudgetState.OVER, PriorityLogic.evaluateBudget("Food", 1200.0, 1000.0).state)
    }

    @Test
    fun smoke_taskPriorityAndRepeatScheduling() {
        assertEquals("#F08B83", PriorityLogic.priorityColorHex(2))
        assertEquals("#E8B65C", PriorityLogic.priorityColorHex(1))
        assertEquals("#C9F29B", PriorityLogic.priorityColorHex(0))
        assertEquals("First priority", PriorityLogic.priorityLabel(2))
        assertEquals("Second priority", PriorityLogic.priorityLabel(1))
        assertEquals("Third priority", PriorityLogic.priorityLabel(0))

        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val pastDue = now - 3 * 86_400_000L
        assertTrue(PriorityLogic.nextDueMillis(pastDue, 1, now) > now)
        assertTrue(PriorityLogic.nextDueMillis(pastDue, 2, now) > now)
        assertTrue(PriorityLogic.nextDueMillis(pastDue, 3, now) > now)
    }

    @Test
    fun smoke_automationOvernightWindow() {
        assertTrue(PriorityLogic.isHourInWindow(23, 22, 7))
        assertTrue(PriorityLogic.isHourInWindow(0, 22, 7))
        assertTrue(PriorityLogic.isHourInWindow(6, 22, 7))
        assertFalse(PriorityLogic.isHourInWindow(7, 22, 7))
        assertFalse(PriorityLogic.isHourInWindow(12, 22, 7))
        assertTrue(PriorityLogic.isHourInWindow(10, 9, 17))
        assertFalse(PriorityLogic.isHourInWindow(17, 9, 17))
    }

    @Test
    fun smoke_pinSecurity_pbkdf2AndLegacyMigration() {
        val h1 = PinSecurity.hashPin("4829")
        val h2 = PinSecurity.hashPin("4829")
        assertNotEquals("Each PIN hash must use a random salt", h1, h2)
        assertTrue(PinSecurity.verifyPin("4829", h1))
        assertFalse(PinSecurity.verifyPin("0000", h1))
        assertFalse(PinSecurity.isLegacyHash(h1))

        val legacy = PinSecurity.legacySha256("1234")
        assertTrue(PinSecurity.isLegacyHash(legacy))
        assertTrue(PinSecurity.verifyPin("1234", legacy))
        assertFalse(PinSecurity.verifyPin("9999", legacy))
    }

    @Test
    fun smoke_wcagContrastOnAccent() {
        val lime = 0xFFC9F29B.toInt()
        val navy = 0xFF101827.toInt()
        val white = 0xFFFFFFFF.toInt()
        val readable = PriorityLogic.readableOn(lime, navy, white)
        assertEquals(navy, readable)
        assertTrue(PriorityLogic.contrastRatio(readable, lime) >= 10.0)
        assertTrue(PriorityLogic.contrastRatio(white, lime) < 2.0)
    }

    @Test
    fun smoke_urlValidation_cache_andSafeJson() {
        assertTrue(PriorityLogic.isValidHttpsUrl("https://api.openai.com/v1/chat/completions"))
        assertFalse(PriorityLogic.isValidHttpsUrl("http://api.openai.com/v1/chat/completions"))
        assertFalse(PriorityLogic.isValidHttpsUrl("https://not a valid host"))
        assertFalse(PriorityLogic.isValidHttpsUrl("https://"))

        assertEquals("cache_m_2026_12_cuddalore_tamil_nadu", PriorityLogic.panchangMonthCacheKey("Cuddalore, Tamil Nadu", 2026, 12))
        assertEquals("cache_d_2026-12-28_cuddalore_tamil_nadu", PriorityLogic.panchangDayCacheKey("Cuddalore, Tamil Nadu", "2026-12-28"))
        assertTrue(PriorityLogic.isCacheFresh(1000L, 2000L, 5000L))
        assertFalse(PriorityLogic.isCacheFresh(1000L, 7000L, 5000L))

        assertEquals(0, PriorityLogic.safeJsonArray("{broken").length())
        assertEquals(0, PriorityLogic.safeJsonObject("[broken").length())
    }

    @Test
    fun smoke_resolveBottomTab_mapping() {
        assertEquals("home", PriorityLogic.resolveBottomTab("home"))
        assertEquals("plan", PriorityLogic.resolveBottomTab("planner"))
        assertEquals("plan", PriorityLogic.resolveBottomTab("calendar"))
        assertEquals("plan", PriorityLogic.resolveBottomTab("dates"))
        assertEquals("apps", PriorityLogic.resolveBottomTab("apps"))
        assertEquals("focus", PriorityLogic.resolveBottomTab("focus"))
        assertEquals("focus", PriorityLogic.resolveBottomTab("automation"))
        assertEquals("focus", PriorityLogic.resolveBottomTab("insights"))
        assertEquals("more", PriorityLogic.resolveBottomTab("expenses"))
        assertEquals("more", PriorityLogic.resolveBottomTab("discover"))
        assertEquals("more", PriorityLogic.resolveBottomTab("settings"))
        assertEquals("more", PriorityLogic.resolveBottomTab("more"))
    }

    @Test
    fun smoke_shouldRescheduleDaily() {
        assertTrue(PriorityLogic.shouldRescheduleDaily(null, "2026-12-28"))
        assertTrue(PriorityLogic.shouldRescheduleDaily("", "2026-12-28"))
        assertTrue(PriorityLogic.shouldRescheduleDaily("2026-12-27", "2026-12-28"))
        assertFalse(PriorityLogic.shouldRescheduleDaily("2026-12-28", "2026-12-28"))
    }

    @Test
    fun smoke_globalSearch_ranking() {
        val entries = listOf(
            PriorityLogic.SearchEntry("1", "Note", "Meeting notes with Raj", "Quick note"),
            PriorityLogic.SearchEntry("2", "Task", "Pay electricity bill", "Bills"),
            PriorityLogic.SearchEntry("3", "App", "Paytm", "net.one97.paytm"),
            PriorityLogic.SearchEntry("4", "Shortcut", "Pay", "Jump directly")
        )
        assertTrue(PriorityLogic.rankSearchResults("   ", entries).isEmpty())
        val hits = PriorityLogic.rankSearchResults("pay", entries)
        assertEquals(3, hits.size)
        assertEquals("4", hits[0].id) // exact match first
        assertEquals("2", hits[1].id) // startsWith ("Pay electricity bill") sorted ahead of "Paytm"
        assertEquals("3", hits[2].id)
    }

    @Test
    fun smoke_v9_themePresets_andContrast() {
        val presets = com.photoai.prioritymode.v9.AppearanceCatalog.presets
        assertEquals(8, presets.size)
        assertEquals(presets.size, presets.map { it.id }.toSet().size)
        assertTrue(presets.any { it.id == "editorial" && !it.isDark })
        assertTrue(presets.any { it.id == "oled" && it.isDark })
        assertTrue(presets.any { it.id == "swiss" && !it.isDark })
        assertTrue(presets.any { it.id == "zen" && !it.isDark })
        assertTrue(presets.any { it.id == "espresso" && it.isDark })
        assertTrue(presets.any { it.id == "leica" && it.isDark })

        // Verify WCAG readable contrast on every preset + accent swatch combination
        presets.forEach { preset ->
            val cfg = com.photoai.prioritymode.v9.AppearanceConfig().withPreset(preset)
            assertTrue(
                "Accent contrast on ${preset.id} must be >= 4.5",
                PriorityLogic.contrastRatio(cfg.onAccentArgb.toInt(), cfg.accentArgb.toInt()) >= 4.5
            )
        }
        com.photoai.prioritymode.v9.AppearanceCatalog.accents.forEach { sw ->
            val cfg = com.photoai.prioritymode.v9.AppearanceConfig(accentArgb = sw.argb)
            assertTrue(
                "Accent contrast on ${sw.name} must be >= 4.5",
                PriorityLogic.contrastRatio(cfg.onAccentArgb.toInt(), cfg.accentArgb.toInt()) >= 4.5
            )
        }
    }

    @Test
    fun smoke_v9_appearanceConfig_clampingAndFallback() {
        val low = com.photoai.prioritymode.v9.AppearanceConfig(cornerRadiusDp = 0)
        val high = com.photoai.prioritymode.v9.AppearanceConfig(cornerRadiusDp = 99)
        assertEquals(4, low.clampedRadiusDp)
        assertEquals(28, high.clampedRadiusDp)
        assertEquals("editorial", com.photoai.prioritymode.v9.AppearanceCatalog.presetById("unknown").id)
        assertEquals(com.photoai.prioritymode.v9.DialStyle.RING, com.photoai.prioritymode.v9.AppearanceCatalog.parseDial("BAD"))
        assertEquals(com.photoai.prioritymode.v9.CardStyle.HAIRLINE, com.photoai.prioritymode.v9.AppearanceCatalog.parseCard("BAD"))
        assertEquals(com.photoai.prioritymode.v9.HeaderStyle.SERIF, com.photoai.prioritymode.v9.AppearanceCatalog.parseHeader("BAD"))
    }

    @Test
    fun smoke_v9_onboardingLogic() {
        assertTrue(com.photoai.prioritymode.v9.OnboardingLogic.shouldShowOnboarding(false))
        assertFalse(com.photoai.prioritymode.v9.OnboardingLogic.shouldShowOnboarding(true))
        val items = listOf(
            com.photoai.prioritymode.v9.OnboardingLogic.PermissionStatus("notif", true, true),
            com.photoai.prioritymode.v9.OnboardingLogic.PermissionStatus("alarms", true, false),
            com.photoai.prioritymode.v9.OnboardingLogic.PermissionStatus("usage", false, false)
        )
        assertEquals(1 to 2, com.photoai.prioritymode.v9.OnboardingLogic.requiredCount(items))
        assertFalse(com.photoai.prioritymode.v9.OnboardingLogic.allRequiredGranted(items))
        val allReq = items.map { if (it.required) it.copy(granted = true) else it }
        assertTrue(com.photoai.prioritymode.v9.OnboardingLogic.allRequiredGranted(allReq))
    }

    @Test
    fun smoke_v10_timelineLogic() {
        val events = listOf(
            com.photoai.prioritymode.v9.TimelineEventInput(1L, "Deep Work", "Work", 9 * 60 + 45, 90, 2, false),
            com.photoai.prioritymode.v9.TimelineEventInput(2L, "Team Meeting", "Meeting", 12 * 60, 60, 1, false),
            com.photoai.prioritymode.v9.TimelineEventInput(3L, "Shower", "Personal", 7 * 60 + 45, 15, 0, true)
        )
        // Now = 12:23 -> Shower is PAST, Deep Work is PAST, 45m free gap between 11:15 and 12:00, Team Meeting is IN_PROGRESS!
        val rows = com.photoai.prioritymode.v9.TimelineLogic.buildRows(events, isToday = true, nowMinuteOfDay = 12 * 60 + 23, nowSecondOfMinute = 5)
        assertTrue(rows.any { it.kind == com.photoai.prioritymode.v9.TimelineRowKind.FREE_GAP && it.durationMinutes == 45 })
        val meeting = rows.first { it.kind == com.photoai.prioritymode.v9.TimelineRowKind.EVENT && it.title == "Team Meeting" }
        assertEquals(com.photoai.prioritymode.v9.TimelineStatus.IN_PROGRESS, meeting.status)
        assertEquals(36 * 60 + 55, meeting.remainingSeconds)
        assertEquals("1 h 30 min", com.photoai.prioritymode.v9.TimelineLogic.formatDuration(90))
        assertEquals("12:00", com.photoai.prioritymode.v9.TimelineLogic.formatClock(12 * 60))
        assertEquals("1:00", com.photoai.prioritymode.v9.TimelineLogic.formatClock(13 * 60))
    }

    @Test
    fun smoke_v10_customizationAndFreshness() {
        assertEquals(0xFFFF5A36L, com.photoai.prioritymode.v9.AppearanceCatalog.parseHexColor("#ff5a36"))
        assertEquals(null, com.photoai.prioritymode.v9.AppearanceCatalog.parseHexColor("xyz"))
        assertEquals("swiss", com.photoai.prioritymode.v9.AppearanceCatalog.presetIdForMode("Work"))
        assertEquals("oled", com.photoai.prioritymode.v9.AppearanceCatalog.presetIdForMode("Sleep"))

        val base = com.photoai.prioritymode.v9.AppearanceConfig()
        val moved = base.moveModule("tasks", -1)
        assertEquals("tasks", moved.normalizedModuleOrder[1])

        val now = 20L * 86_400_000L
        assertTrue(com.photoai.prioritymode.v9.AppearanceCatalog.isBackupStale(0L, now))
        assertTrue(com.photoai.prioritymode.v9.AppearanceCatalog.isBackupStale(1L * 86_400_000L, now))
        assertFalse(com.photoai.prioritymode.v9.AppearanceCatalog.isBackupStale(15L * 86_400_000L, now))
    }

    @Test
    fun smoke_v101_calendarBadgeParsing() {
        val monthJson = JSONObject(
            """
            {
              "days": [
                {
                  "date": "2026-12-23",
                  "gregorianDay": 23,
                  "inMonth": true,
                  "holiday": "null",
                  "traditionalDate": { "primary": "மார்கழி 8" },
                  "markers": [
                    { "label": "பௌர்ணமி (Full Moon)" },
                    { "label": "கிருத்திகை" }
                  ],
                  "festivals": [{ "name": "Arudra Darisanam" }]
                },
                {
                  "date": "2026-12-08",
                  "gregorianDay": 8,
                  "inMonth": true,
                  "markers": [{ "label": "Amavasya" }]
                }
              ]
            }
            """.trimIndent()
        )
        val parsedMonth = com.photoai.prioritymode.v9.CalendarDayMeta.parseMonthJson(monthJson)
        val full = parsedMonth["2026-12-23"]!!
        assertEquals("மார்கழி 8", full.tamilDate)
        assertEquals("", full.holiday)
        assertEquals(com.photoai.prioritymode.v9.MoonPhase.FULL_MOON, full.moonPhase)
        assertTrue(full.observances.contains("கிருத்திகை"))
        assertTrue(full.festivals.contains("Arudra Darisanam"))
        assertTrue(full.hasSpecialMarker)

        val newMoon = parsedMonth["2026-12-08"]!!
        assertEquals(com.photoai.prioritymode.v9.MoonPhase.NEW_MOON, newMoon.moonPhase)

        val dayJson = JSONObject(
            """
            {
              "cell": {
                "date": "2026-12-23",
                "holiday": "Sample Holiday"
              },
              "panchang": {
                "vara": { "value": "புதன்" },
                "tithi": { "value": "பௌர்ணமி" },
                "nakshatra": { "value": "திருவாதிரை" }
              },
              "windows": [
                { "id": "rahu", "label": "Rahu Kalam", "start": { "local": "12:00" }, "end": { "local": "13:30" } },
                { "id": "nalla", "label": "Nalla Neram", "start": { "local": "09:15" }, "end": { "local": "10:15" } }
              ]
            }
            """.trimIndent()
        )
        val parsedDay = com.photoai.prioritymode.v9.CalendarDayMeta.parseDayJson(dayJson, "2026-12-23")!!
        val merged = com.photoai.prioritymode.v9.CalendarDayMeta.mergeBadges(full, parsedDay)
        assertEquals("Sample Holiday", merged.holiday)
        assertTrue(merged.isApiHoliday)
        assertEquals("புதன்", merged.vara)
        assertEquals("திருவாதிரை", merged.nakshatra)
        assertEquals(2, merged.panchangWindows.size)

        // Yearly ImportantDate and recurring bill matching
        val bdayCal = java.util.Calendar.getInstance().apply { set(1995, java.util.Calendar.DECEMBER, 23, 9, 0, 0) }
        val imp = listOf(ImportantDate(1L, "Amma Birthday", 0, bdayCal.timeInMillis, true))
        val bills = listOf(com.photoai.prioritymode.v9.RecurringBillItem(10L, "Broadband", 799.0, "Bills", 23))
        val resolved = com.photoai.prioritymode.v9.CalendarDayMeta.badgeForDate("2026-12-23", mapOf("2026-12-23" to merged), imp, bills)
        assertTrue(resolved.importantDates.contains("Amma Birthday"))
        assertTrue(resolved.recurringBills.contains("Broadband"))
    }

    @Test
    fun smoke_v101_fixedHolidayFallback() {
        assertEquals("Republic Day", com.photoai.prioritymode.v9.CalendarDayMeta.fixedHolidayFor("2027-01-26"))
        assertEquals("Tamil New Year (Puthandu)", com.photoai.prioritymode.v9.CalendarDayMeta.fixedHolidayFor("2027-04-14"))
        assertEquals("Independence Day", com.photoai.prioritymode.v9.CalendarDayMeta.fixedHolidayFor("2027-08-15"))
        assertEquals("Christmas Day", com.photoai.prioritymode.v9.CalendarDayMeta.fixedHolidayFor("2026-12-25"))
        assertEquals("", com.photoai.prioritymode.v9.CalendarDayMeta.fixedHolidayFor("2026-12-29"))
        val badge = com.photoai.prioritymode.v9.CalendarDayMeta.badgeForDate("2026-12-25", emptyMap(), emptyList(), emptyList())
        assertTrue(badge.isHoliday)
        assertFalse(badge.isApiHoliday)
    }
}

