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

    @Test
    fun smoke_v11_gpayAndCredStatementParsing() {
        val gpayPdfText = """
            Google Pay Transaction Statement
            29 Dec, 2026
            Paid to Swiggy
            UPI Transaction ID: 436412345678
            ₹420.00
            28 Dec, 2026
            Received from Rahul Kumar
            UPI Transaction ID: 436412345699
            ₹1,500.00
            25 Dec, 2026
            Paid to Netflix India
            UPI Transaction ID: 436412345700
            ₹649.00
        """.trimIndent()
        val existing = listOf(com.photoai.prioritymode.v9.ExpenseItem(0, "Netflix", "Bills", 649.0, "2026-12-25"))
        val fps = com.photoai.prioritymode.v9.StatementParser.buildExistingFingerprints(existing)
        val gpayRes = com.photoai.prioritymode.v9.StatementParser.parseStatementText(gpayPdfText, "gpay_dec.pdf", emptyMap(), fps)
        assertEquals(com.photoai.prioritymode.v9.StatementSource.GPAY, gpayRes.source)
        assertEquals(1, gpayRes.excludedCreditsCount)
        assertEquals(1, gpayRes.duplicateCount)
        assertEquals(1, gpayRes.importableCount)
        val swiggy = gpayRes.transactions.first { it.merchant == "Swiggy" }
        assertEquals("Food", swiggy.category)
        assertEquals(420.0, swiggy.amount, 0.01)

        val credText = """
            CRED Statement Summary
            15/12/2026  UPI-ZOMATO-99881@okaxis  ₹580.00
            20/12/2026  BILL PAYMENT RECEIVED  ₹12,000.00 CR
            22/12/2026  HPCL FUEL STATION CHENNAI  ₹2,100.00
        """.trimIndent()
        val credRes = com.photoai.prioritymode.v9.StatementParser.parseStatementText(credText, "cred_dec.pdf")
        assertEquals(com.photoai.prioritymode.v9.StatementSource.CRED, credRes.source)
        assertEquals(1, credRes.excludedCreditsCount)
        assertEquals(2, credRes.importableCount)
        assertTrue(credRes.transactions.any { it.merchant == "Zomato" && it.category == "Food" })
        assertTrue(credRes.transactions.any { it.merchant == "HPCL Fuel" && it.category == "Fuel" })
    }

    @Test
    fun smoke_v11_csvAndXlsxParsing() {
        val csv = """
            Date,Narration,Debit,Credit
            2026-12-01,"Swiggy, Bangalore",350.00,
            2026-12-05,"Cashback Refund",,100.00
            2026-12-10,"Airtel Broadband",799.00,
        """.trimIndent()
        val csvRes = com.photoai.prioritymode.v9.StatementParser.parseCsvText(csv, "bank.csv")
        assertEquals(2, csvRes.importableCount)
        assertEquals(1, csvRes.excludedCreditsCount)
        assertEquals(1149.0, csvRes.importableTotal, 0.01)
        assertTrue(csvRes.transactions.any { it.merchant == "Airtel" && it.category == "Bills" })

        // Build minimal real .xlsx ZIP in memory with sharedStrings + Excel serial date (46020 -> 2025-12-29)
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("xl/sharedStrings.xml"))
            z.write("""<sst><si><t>Date</t></si><si><t>Merchant</t></si><si><t>Amount</t></si><si><t>Uber India</t></si></sst>""".toByteArray())
            z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("xl/worksheets/sheet1.xml"))
            z.write(
                """
                <worksheet><sheetData>
                  <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c></row>
                  <row r="2"><c r="A2"><v>46020</v></c><c r="B2" t="s"><v>3</v></c><c r="C2"><v>285.5</v></c></row>
                </sheetData></worksheet>
                """.trimIndent().toByteArray()
            )
            z.closeEntry()
        }
        val xlsxRes = com.photoai.prioritymode.v9.StatementParser.parseXlsxStream(
            java.io.ByteArrayInputStream(baos.toByteArray()),
            "spends.xlsx"
        )
        assertEquals(1, xlsxRes.importableCount)
        val row = xlsxRes.transactions.first()
        assertEquals("Uber", row.merchant)
        assertEquals("Travel", row.category)
        assertEquals("2025-12-29", row.dateIso)
        assertEquals(285.5, row.amount, 0.01)
    }

    @Test
    fun smoke_v11_localExpenseAiAndQa() {
        val items = mutableListOf<com.photoai.prioritymode.v9.ExpenseItem>()
        var idx = 0
        // 3 months of Netflix subscription
        listOf("2026-10-15", "2026-11-15", "2026-12-15").forEach { d ->
            items.add(com.photoai.prioritymode.v9.ExpenseItem(idx++, "Netflix India", "Bills", 649.0, d))
        }
        // 3 months of House Rent
        listOf("2026-10-05", "2026-11-05", "2026-12-05").forEach { d ->
            items.add(com.photoai.prioritymode.v9.ExpenseItem(idx++, "House Rent", "Rent", 18000.0, d))
        }
        // Frequent small Swiggy micro-leaks in Dec (10 orders)
        (1..10).forEach { day ->
            items.add(
                com.photoai.prioritymode.v9.ExpenseItem(
                    idx++, "Swiggy", "Food", 280.0,
                    String.format(java.util.Locale.US, "2026-12-%02d", day)
                )
            )
        }
        // Prior month small Food baseline so Dec shows a spike
        items.add(com.photoai.prioritymode.v9.ExpenseItem(idx++, "Swiggy", "Food", 500.0, "2026-11-10"))

        val report = com.photoai.prioritymode.v9.LocalExpenseAI.analyze(items, emptyMap(), emptyMap(), "₹")
        assertEquals(3, report.monthsCovered)
        assertTrue(report.recurringSpends.any { it.merchant == "Netflix" && it.kind == com.photoai.prioritymode.v9.RecurrenceKind.SUBSCRIPTION })
        assertTrue(report.recurringSpends.any { it.merchant == "House Rent" && it.kind == com.photoai.prioritymode.v9.RecurrenceKind.MONTHLY_FIXED })
        assertTrue(report.recurringSpends.any { it.merchant == "Swiggy" && it.kind == com.photoai.prioritymode.v9.RecurrenceKind.MICRO_LEAK })
        assertTrue(report.potentialMonthlySaving > 0.0)
        assertTrue(report.controlTips.isNotEmpty())
        assertTrue(report.recommendedTotalBudget > 0.0)

        val saveAns = com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("How to save 2000?", report, "₹")
        assertTrue(saveAns.contains("Food"))
        val subAns = com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("Show subscriptions", report, "₹")
        assertTrue(subAns.contains("Netflix"))
        val merAns = com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("Swiggy", report, "₹")
        assertTrue(merAns.contains("Swiggy"))
    }

    @Test
    fun smoke_v12_reminderBatchLogic() {
        val baseMs = 1_798_531_200_000L // fixed timestamp
        val bucket = com.photoai.prioritymode.v9.ReminderBatchLogic.minuteBucket(baseMs)
        // First task should play sound
        assertTrue(com.photoai.prioritymode.v9.ReminderBatchLogic.shouldPlaySound("", 0L, baseMs, bucket))
        // Second task in same minute must NOT play sound
        assertFalse(com.photoai.prioritymode.v9.ReminderBatchLogic.shouldPlaySound(bucket, baseMs, baseMs + 500L, bucket))
        // Task 30s later inside 90s burst window must NOT play sound
        assertFalse(com.photoai.prioritymode.v9.ReminderBatchLogic.shouldPlaySound(bucket, baseMs, baseMs + 30_000L, "other"))
        // Task 5 minutes later MUST play sound again
        assertTrue(com.photoai.prioritymode.v9.ReminderBatchLogic.shouldPlaySound(bucket, baseMs, baseMs + 300_000L, "2099-01-01 00:05"))

        val t1 = com.photoai.prioritymode.v9.BatchAlertTask(1L, "Call Raj", 2, bucket)
        val t2 = com.photoai.prioritymode.v9.BatchAlertTask(2L, "Pay Bill", 1, bucket)
        val t3 = com.photoai.prioritymode.v9.BatchAlertTask(3L, "Standup", 1, bucket)
        val t4 = com.photoai.prioritymode.v9.BatchAlertTask(4L, "Review PDF", 0, bucket)
        var batch = com.photoai.prioritymode.v9.ReminderBatchLogic.mergeBatch(emptyList(), t1)
        assertEquals("Call Raj", com.photoai.prioritymode.v9.ReminderBatchLogic.formatCombinedTitle(batch))
        batch = com.photoai.prioritymode.v9.ReminderBatchLogic.mergeBatch(batch, t2)
        batch = com.photoai.prioritymode.v9.ReminderBatchLogic.mergeBatch(batch, t3)
        batch = com.photoai.prioritymode.v9.ReminderBatchLogic.mergeBatch(batch, t4)
        assertEquals(4, batch.size)
        assertEquals("4 tasks due now", com.photoai.prioritymode.v9.ReminderBatchLogic.formatCombinedTitle(batch))
        assertTrue(com.photoai.prioritymode.v9.ReminderBatchLogic.formatCombinedSummary(batch).contains("+1 more"))
    }

    @Test
    fun smoke_v12_expenseAiV12Features() {
        val items = listOf(
            // Possible accidental double-charge on same day!
            com.photoai.prioritymode.v9.ExpenseItem(0, "Zomato", "Food", 480.0, "2026-12-10"),
            com.photoai.prioritymode.v9.ExpenseItem(1, "Zomato", "Food", 480.0, "2026-12-10"),
            // Typical Food baseline + unusual spike
            com.photoai.prioritymode.v9.ExpenseItem(2, "Chai", "Food", 150.0, "2026-12-02"),
            com.photoai.prioritymode.v9.ExpenseItem(3, "Lunch", "Food", 220.0, "2026-12-04"),
            com.photoai.prioritymode.v9.ExpenseItem(4, "Team Dinner", "Food", 3200.0, "2026-12-12")
        )
        val report = com.photoai.prioritymode.v9.LocalExpenseAI.analyze(
            expenses = items,
            learnedCategories = emptyMap(),
            currentBudgets = mapOf("MONTHLY_TOTAL" to 4000.0),
            currencySymbol = "₹",
            monthlyIncome = 50000.0,
            todayIso = "2026-12-15"
        )
        assertTrue(report.anomalies.any { it.isPossibleDuplicate && it.title.contains("Zomato") })
        assertTrue(report.anomalies.any { !it.isPossibleDuplicate && it.title.contains("Food") })
        assertTrue(report.projectedMonthSpend > report.latestMonthSpend)
        assertEquals(16, report.daysLeftInMonth)
        assertEquals(11, report.zeroSpendDaysThisMonth) // 15 elapsed - 4 spend days
        assertTrue((report.savingsRatePct ?: 0.0) > 80.0)

        assertTrue(com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("forecast", report, "₹").contains("projected"))
        assertTrue(com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("anomalies", report, "₹").contains("double-charge"))
        assertTrue(com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("savings rate", report, "₹").contains("50,000"))
        assertTrue(com.photoai.prioritymode.v9.LocalExpenseAI.answerQuestion("zero spend", report, "₹").contains("11"))
        assertTrue(com.photoai.prioritymode.v9.LocalExpenseAI.formatShareSummary(report, "₹").contains("Spend Health Score"))
    }

    @Test
    fun smoke_v121_recurringCheckInLogic() {
        val existing = setOf("Home Rent", "Netflix India")
        val detected = listOf(
            com.photoai.prioritymode.v9.RecurringInsight(
                "Netflix", "Bills", com.photoai.prioritymode.v9.RecurrenceKind.SUBSCRIPTION,
                649.0, 649.0, 7788.0, 3, 15, "2027-01-15", true, "Monthly"
            ),
            com.photoai.prioritymode.v9.RecurringInsight(
                "Airtel", "Bills", com.photoai.prioritymode.v9.RecurrenceKind.SUBSCRIPTION,
                799.0, 799.0, 9588.0, 3, 5, "2027-01-05", true, "Monthly"
            ),
            com.photoai.prioritymode.v9.RecurringInsight(
                "Swiggy", "Food", com.photoai.prioritymode.v9.RecurrenceKind.MICRO_LEAK,
                280.0, 2800.0, 33600.0, 10, 1, "", true, "Frequent"
            )
        )
        // Netflix already tracked, Swiggy is micro-leak (not fixed EMI/bill) -> only Airtel!
        val untrackedDetected = com.photoai.prioritymode.v9.RecurringCheckInLogic.filterUntrackedDetected(detected, existing)
        assertEquals(1, untrackedDetected.size)
        assertEquals("Airtel", untrackedDetected.first().merchant)

        val drafts = com.photoai.prioritymode.v9.RecurringCheckInLogic.buildInitialDrafts(detected, existing)
        assertTrue(drafts.first().selected && drafts.first().title == "Airtel" && drafts.first().sourceLabel == "Detected")
        assertFalse(drafts.any { it.title == "Home Rent" })
        assertTrue(drafts.any { it.title == "Home Loan EMI" && !it.selected })

        val now = 1_000_000L
        assertTrue(com.photoai.prioritymode.v9.RecurringCheckInLogic.shouldAutoPrompt("", 0L, "2026-12", now, false))
        assertFalse(com.photoai.prioritymode.v9.RecurringCheckInLogic.shouldAutoPrompt("2026-12", 0L, "2026-12", now, false))
        // New detected recurring item re-prompts even inside same month if not snoozed!
        assertTrue(com.photoai.prioritymode.v9.RecurringCheckInLogic.shouldAutoPrompt("2026-12", 0L, "2026-12", now, true))
        // Snooze suppresses auto-prompt until expiry
        assertFalse(com.photoai.prioritymode.v9.RecurringCheckInLogic.shouldAutoPrompt("", now + 5000L, "2026-12", now, true))
    }

    @Test
    fun smoke_v13_moneyPlannerAndAutoPlan() {
        val bills = listOf(
            com.photoai.prioritymode.v9.RecurringBillItem(1L, "Home Rent", 18000.0, "Rent", 5),
            com.photoai.prioritymode.v9.RecurringBillItem(2L, "Car EMI", 12000.0, "Bills", 15),
            com.photoai.prioritymode.v9.RecurringBillItem(3L, "Broadband", 800.0, "Bills", 20)
        )
        val expenses = listOf(
            // Paid Rent in Dec
            com.photoai.prioritymode.v9.ExpenseItem(0, "Home Rent", "Rent", 18000.0, "2026-12-05"),
            // Flexible food spends in Dec
            com.photoai.prioritymode.v9.ExpenseItem(1, "Swiggy", "Food", 600.0, "2026-12-08"),
            com.photoai.prioritymode.v9.ExpenseItem(2, "DMart", "Food", 2400.0, "2026-12-10"),
            // Older month spend (must NOT leak into Dec total!)
            com.photoai.prioritymode.v9.ExpenseItem(3, "Flight", "Travel", 8500.0, "2026-11-22")
        )
        val decSnap = com.photoai.prioritymode.v9.MoneyPlanner.buildMonthSnapshot(
            allExpenses = expenses,
            recurringBills = bills,
            monthlyBudget = 50000.0,
            categoryBudgets = mapOf("Food" to 5000.0),
            monthlyIncome = 80000.0,
            monthKey = "2026-12",
            todayIso = "2026-12-11"
        )
        // Strictly Dec only: 18000 + 600 + 2400 = 21000
        assertEquals(21000.0, decSnap.totalSpent, 0.01)
        assertEquals(3, decSnap.entries.size)
        assertEquals(1, decSnap.paidFixedCount)
        assertEquals(3, decSnap.totalFixedCount)
        // Unpaid EMIs = Car EMI (12000) + Broadband (800) = 12800
        assertEquals(12800.0, decSnap.unpaidFixedTotal, 0.01)
        // Safe daily spend = (50000 - 21000 - 12800) / 20 days left = 810.0/day!
        assertEquals(810.0, decSnap.safeDailySpend ?: 0.0, 0.1)
        assertEquals("2026-11", com.photoai.prioritymode.v9.MoneyPlanner.shiftMonth("2026-12", -1))

        val plan = com.photoai.prioritymode.v9.MoneyPlanner.autoPlanMonth(
            allExpenses = expenses,
            recurringBills = bills,
            monthlyIncome = 80000.0,
            targetSavingsPct = 20,
            monthKey = "2026-12"
        )
        assertEquals(16000.0, plan.targetSavingsAmount, 0.01)
        assertEquals(30800.0, plan.fixedReservedTotal, 0.01)
        assertTrue(plan.envelopes.any { it.category == "Rent" && it.suggestedLimit >= 18000.0 })
        assertTrue(plan.envelopes.any { it.category == "Bills" && it.suggestedLimit >= 12800.0 })
        assertTrue(plan.recommendedBudgetTotal >= plan.fixedReservedTotal)
    }

    @Test
    fun smoke_v14_coreMoneyEnginesAndIcs() {
        val engines = com.photoai.prioritymode.v9.V14MoneyEngines

        // 1. Income Ledger with flat fallback
        val incomeEntries = listOf(
            com.photoai.prioritymode.v9.IncomeEntry(1L, "Salary", 75000.0, "Salary", "2026-12-01"),
            com.photoai.prioritymode.v9.IncomeEntry(2L, "Freelance", 15000.0, "Freelance", "2026-12-10")
        )
        assertEquals(90000.0, engines.effectiveIncomeForMonth(incomeEntries, "2026-12", 50000.0), 0.01)
        assertEquals(50000.0, engines.effectiveIncomeForMonth(incomeEntries, "2026-11", 50000.0), 0.01)

        // 2. Savings Goals monthly contribution math
        val goal = com.photoai.prioritymode.v9.SavingsGoal(1L, "Emergency Fund", 60000.0, 20000.0, "2027-03")
        // Dec 2026 -> Mar 2027 inclusive = 4 months -> 40000 / 4 = 10000/mo
        assertEquals(4, engines.monthsBetweenInclusive("2026-12", "2027-03"))
        assertEquals(10000.0, engines.monthlyContributionNeeded(goal, "2026-12"), 0.01)
        assertEquals(10000.0, engines.totalMonthlyGoalTarget(listOf(goal), "2026-12"), 0.01)

        // 3. Natural-language quick expense parser
        val parsed = engines.parseQuickExpense("240 Swiggy lunch yesterday", emptyMap(), "2026-12-29")
        assertTrue(parsed.recognized)
        assertEquals(240.0, parsed.amount ?: 0.0, 0.01)
        assertEquals("Food", parsed.category)
        assertEquals("2026-12-28", parsed.dateIso)

        val ruled = engines.parseQuickExpense("500 CustomShop", mapOf("customshop" to "Business"), "2026-12-29")
        assertEquals("Business", ruled.category)

        // 4. 6-month Cashflow Trend & MoM Category Drift
        val expenses = listOf(
            com.photoai.prioritymode.v9.ExpenseItem(0, "Swiggy", "Food", 3000.0, "2026-11-10"),
            com.photoai.prioritymode.v9.ExpenseItem(1, "Swiggy", "Food", 4500.0, "2026-12-10"),
            com.photoai.prioritymode.v9.ExpenseItem(2, "Shell Fuel", "Fuel", 2000.0, "2026-12-15")
        )
        val trend = engines.buildCashflowTrend(expenses, incomeEntries, 50000.0, "2026-12", 6)
        assertEquals(6, trend.size)
        assertEquals(90000.0, trend.last().income, 0.01)
        assertEquals(6500.0, trend.last().spent, 0.01)
        val drifts = engines.buildCategoryDrift(expenses, "2026-12")
        val foodDrift = drifts.first { it.category == "Food" }
        assertEquals(50.0, foodDrift.deltaPct ?: 0.0, 0.1)

        // 5. Cross-format fuzzy deduplication
        assertTrue(engines.isFuzzyDuplicate(expenses, "2026-12-11", 4500.5, "UPI/SWIGGY/1234"))
        assertFalse(engines.isFuzzyDuplicate(expenses, "2026-12-20", 4500.0, "Swiggy"))

        // 6. RFC-5545 .ics export
        val bills = listOf(com.photoai.prioritymode.v9.RecurringBillItem(10L, "Car EMI", 12000.0, "Bills", 5))
        val tasks = listOf(Task(id = 99L, title = "Pay tax", priority = 2, due = 0L, done = false, planDay = "2026-12-30", category = "Business", estimate = 30, notes = "Portal"))
        val ics = engines.buildBillsAndTasksIcs(bills, tasks, "2026-12", leadDays = 3)
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("RRULE:FREQ=MONTHLY;BYMONTHDAY=5"))
        assertTrue(ics.contains("TRIGGER:-P3D"))
        assertTrue(ics.contains("SUMMARY:Pay tax"))
        assertTrue(ics.contains("END:VCALENDAR"))
    }
}





