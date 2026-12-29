package com.photoai.prioritymode.v9

import com.photoai.prioritymode.ImportantDate
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class MoonPhase {
    NONE,
    FULL_MOON,
    NEW_MOON
}

/**
 * Unified calendar metadata for a single Gregorian day (`yyyy-MM-dd`),
 * combining fatcalendar.com Tamil Panchangam data, fixed holiday fallback,
 * user-saved ImportantDate entries, and recurring bills.
 */
data class CalendarDayBadge(
    val dateIso: String,
    val tamilDate: String = "",
    val holiday: String = "",
    val isApiHoliday: Boolean = false,
    val festivals: List<String> = emptyList(),
    val observances: List<String> = emptyList(),
    val moonPhase: MoonPhase = MoonPhase.NONE,
    val moonLabel: String = "",
    val tithi: String = "",
    val nakshatra: String = "",
    val vara: String = "",
    val panchangWindows: List<Pair<String, String>> = emptyList(),
    val importantDates: List<String> = emptyList(),
    val recurringBills: List<String> = emptyList()
) {
    val isHoliday: Boolean get() = holiday.isNotBlank()
    val hasFestival: Boolean get() = festivals.isNotEmpty() || observances.isNotEmpty()
    val hasImportant: Boolean get() = importantDates.isNotEmpty()
    val hasBill: Boolean get() = recurringBills.isNotEmpty()
    val hasMoonPhase: Boolean get() = moonPhase != MoonPhase.NONE
    val hasSpecialMarker: Boolean
        get() = isHoliday || hasMoonPhase || hasFestival || hasImportant || hasBill
    val hasDetails: Boolean
        get() = tamilDate.isNotBlank() || hasSpecialMarker || tithi.isNotBlank() ||
            nakshatra.isNotBlank() || panchangWindows.isNotEmpty()
}

object CalendarDayMeta {

    val QUICK_PLACES = listOf(
        "Cuddalore, Tamil Nadu",
        "Chennai, Tamil Nadu",
        "Coimbatore, Tamil Nadu",
        "Madurai, Tamil Nadu",
        "Tiruchirappalli, Tamil Nadu",
        "Salem, Tamil Nadu",
        "Puducherry"
    )

    private val FIXED_HOLIDAYS = mapOf(
        "01-01" to "New Year's Day",
        "01-26" to "Republic Day",
        "04-14" to "Tamil New Year (Puthandu)",
        "05-01" to "May Day / Labour Day",
        "08-15" to "Independence Day",
        "10-02" to "Gandhi Jayanti",
        "12-25" to "Christmas Day"
    )

    private val FULL_MOON_TOKENS = listOf(
        "purnima", "pournami", "full moon", "full_moon", "பௌர்ணமி", "பவுர்ணமி"
    )
    private val NEW_MOON_TOKENS = listOf(
        "amavasya", "amavasai", "new moon", "new_moon", "அமாவாசை"
    )

    private val WINDOW_ORDER = listOf("nalla", "rahu", "yama", "gulikai")

    fun fixedHolidayFor(dateIso: String): String {
        if (dateIso.length < 10) return ""
        return FIXED_HOLIDAYS[dateIso.substring(5, 10)].orEmpty()
    }

    fun detectMoonPhase(raw: String): MoonPhase {
        if (raw.isBlank()) return MoonPhase.NONE
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            NEW_MOON_TOKENS.any { lower.contains(it) } -> MoonPhase.NEW_MOON
            FULL_MOON_TOKENS.any { lower.contains(it) } -> MoonPhase.FULL_MOON
            else -> MoonPhase.NONE
        }
    }

    private fun cleanString(value: Any?): String {
        if (value == null || value === JSONObject.NULL) return ""
        val s = value.toString().trim()
        return if (s.equals("null", ignoreCase = true)) "" else s
    }

    private fun panchangFieldValue(obj: JSONObject, key: String): String {
        val raw = obj.opt(key) ?: return ""
        return when (raw) {
            is JSONObject -> cleanString(raw.opt("value"))
                .ifBlank { cleanString(raw.opt("name")) }
                .ifBlank { cleanString(raw.opt("label")) }
            else -> cleanString(raw)
        }
    }

    private fun localTime(value: Any?): String = when (value) {
        is JSONObject -> cleanString(value.opt("local")).ifBlank { cleanString(value.opt("iso")) }
        else -> cleanString(value)
    }

    private fun parseLabelList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            val label = when (item) {
                is JSONObject -> cleanString(item.opt("name"))
                    .ifBlank { cleanString(item.opt("nameEn")) }
                    .ifBlank { cleanString(item.opt("label")) }
                    .ifBlank { cleanString(item.opt("title")) }
                else -> cleanString(item)
            }
            if (label.isNotBlank()) out.add(label)
        }
        return out.toList()
    }

    fun parseCell(cell: JSONObject, dayRoot: JSONObject? = null): CalendarDayBadge? {
        val dateIso = cleanString(cell.opt("date")).ifBlank {
            dayRoot?.let { cleanString(it.opt("date")) }.orEmpty()
        }
        if (dateIso.length < 10) return null

        val tamilDate = cell.optJSONObject("traditionalDate")?.let {
            cleanString(it.opt("primary")).ifBlank { cleanString(it.opt("label")) }
        }.orEmpty()

        val apiHoliday = cleanString(cell.opt("holiday"))
            .ifBlank { dayRoot?.let { cleanString(it.opt("holiday")) }.orEmpty() }
        val fallbackHoliday = fixedHolidayFor(dateIso)
        val holiday = apiHoliday.ifBlank { fallbackHoliday }

        val rawFestivals = buildList {
            dayRoot?.optJSONArray("festivals")?.let { addAll(parseLabelList(it)) }
            cell.optJSONArray("festivals")?.let { addAll(parseLabelList(it)) }
        }.distinct()

        val rawMarkers = parseLabelList(cell.optJSONArray("markers"))

        val panchang = dayRoot?.optJSONObject("panchang") ?: cell.optJSONObject("panchang") ?: JSONObject()
        val vara = panchangFieldValue(panchang, "vara")
        val tithi = panchangFieldValue(panchang, "tithi")
        val nakshatra = panchangFieldValue(panchang, "nakshatra")

        var moonPhase = MoonPhase.NONE
        var moonLabel = ""
        val candidates = rawMarkers + rawFestivals + listOf(tithi, apiHoliday)
        for (label in candidates) {
            val detected = detectMoonPhase(label)
            if (detected != MoonPhase.NONE) {
                moonPhase = detected
                moonLabel = if (label.length <= 42) label else when (detected) {
                    MoonPhase.FULL_MOON -> "பௌர்ணமி · Full Moon"
                    MoonPhase.NEW_MOON -> "அமாவாசை · No Moon"
                    MoonPhase.NONE -> ""
                }
                break
            }
        }
        if (moonPhase != MoonPhase.NONE && moonLabel.isBlank()) {
            moonLabel = when (moonPhase) {
                MoonPhase.FULL_MOON -> "பௌர்ணமி · Full Moon"
                MoonPhase.NEW_MOON -> "அமாவாசை · No Moon"
                MoonPhase.NONE -> ""
            }
        }

        // Non-moon markers (e.g., Ekadashi, Pradosham, Sashti, Krithigai, Chaturthi)
        val observances = rawMarkers.filter { marker ->
            detectMoonPhase(marker) == MoonPhase.NONE &&
                rawFestivals.none { it.equals(marker, ignoreCase = true) }
        }.distinct()

        // Panchangam timings (day endpoint only usually)
        val windows = mutableListOf<Pair<String, String>>()
        val winArr = dayRoot?.optJSONArray("windows") ?: cell.optJSONArray("windows") ?: JSONArray()
        val seen = mutableSetOf<String>()
        for (i in 0 until winArr.length()) {
            val w = winArr.optJSONObject(i) ?: continue
            val id = cleanString(w.opt("id")).lowercase(Locale.ROOT)
            val label = cleanString(w.opt("label")).ifBlank { id }
            val match = WINDOW_ORDER.firstOrNull { id.contains(it) || label.lowercase(Locale.ROOT).contains(it) } ?: continue
            if (!seen.add(match)) continue
            val start = localTime(w.opt("start")).ifBlank { "—" }
            val end = localTime(w.opt("end")).ifBlank { "—" }
            windows.add(label to "$start – $end")
        }

        return CalendarDayBadge(
            dateIso = dateIso,
            tamilDate = tamilDate,
            holiday = holiday,
            isApiHoliday = apiHoliday.isNotBlank(),
            festivals = rawFestivals,
            observances = observances,
            moonPhase = moonPhase,
            moonLabel = moonLabel,
            tithi = tithi,
            nakshatra = nakshatra,
            vara = vara,
            panchangWindows = windows
        )
    }

    fun parseMonthJson(monthJson: JSONObject): Map<String, CalendarDayBadge> {
        val out = LinkedHashMap<String, CalendarDayBadge>()
        val days = monthJson.optJSONArray("days") ?: return out
        for (i in 0 until days.length()) {
            val cell = days.optJSONObject(i) ?: continue
            val badge = parseCell(cell, null) ?: continue
            out[badge.dateIso] = badge
        }
        return out
    }

    fun parseDayJson(dayJson: JSONObject, fallbackDateIso: String = ""): CalendarDayBadge? {
        val cell = dayJson.optJSONObject("cell") ?: JSONObject()
        if (cleanString(cell.opt("date")).isBlank() && fallbackDateIso.isNotBlank()) {
            val patched = JSONObject(cell.toString()).put("date", fallbackDateIso)
            return parseCell(patched, dayJson)
        }
        return parseCell(cell, dayJson)
    }

    fun mergeBadges(existing: CalendarDayBadge?, incoming: CalendarDayBadge): CalendarDayBadge {
        if (existing == null) return incoming
        val mergedHoliday = when {
            incoming.isApiHoliday -> incoming.holiday
            existing.isApiHoliday -> existing.holiday
            incoming.holiday.isNotBlank() -> incoming.holiday
            else -> existing.holiday
        }
        val mergedMoonPhase = if (incoming.moonPhase != MoonPhase.NONE) incoming.moonPhase else existing.moonPhase
        val mergedMoonLabel = when {
            incoming.moonPhase != MoonPhase.NONE && incoming.moonLabel.isNotBlank() -> incoming.moonLabel
            else -> existing.moonLabel
        }
        return CalendarDayBadge(
            dateIso = incoming.dateIso,
            tamilDate = incoming.tamilDate.ifBlank { existing.tamilDate },
            holiday = mergedHoliday,
            isApiHoliday = incoming.isApiHoliday || existing.isApiHoliday,
            festivals = (incoming.festivals + existing.festivals).distinct(),
            observances = (incoming.observances + existing.observances).distinct(),
            moonPhase = mergedMoonPhase,
            moonLabel = mergedMoonLabel,
            tithi = incoming.tithi.ifBlank { existing.tithi },
            nakshatra = incoming.nakshatra.ifBlank { existing.nakshatra },
            vara = incoming.vara.ifBlank { existing.vara },
            panchangWindows = incoming.panchangWindows.ifEmpty { existing.panchangWindows },
            importantDates = (incoming.importantDates + existing.importantDates).distinct(),
            recurringBills = (incoming.recurringBills + existing.recurringBills).distinct()
        )
    }

    /**
     * Resolves a single day's final CalendarDayBadge including offline fixed holidays,
     * cached/API Tamil Panchangam data, saved ImportantDates (with yearly recurrence),
     * and recurring monthly bills.
     */
    fun badgeForDate(
        dateIso: String,
        apiMap: Map<String, CalendarDayBadge>,
        importantDates: List<ImportantDate>,
        recurringBills: List<RecurringBillItem>
    ): CalendarDayBadge {
        val parts = dateIso.split('-').mapNotNull { it.toIntOrNull() }
        val year = parts.getOrNull(0) ?: 0
        val month = parts.getOrNull(1) ?: 0
        val day = parts.getOrNull(2) ?: 0
        val maxDayInMonth = if (year > 0 && month in 1..12) {
            Calendar.getInstance().apply {
                set(year, month - 1, 1)
            }.getActualMaximum(Calendar.DAY_OF_MONTH)
        } else 31

        val matchedImportant = importantDates.filter { d ->
            val cal = Calendar.getInstance().apply { timeInMillis = d.date }
            val dy = cal.get(Calendar.YEAR)
            val dm = cal.get(Calendar.MONTH) + 1
            val dd = cal.get(Calendar.DAY_OF_MONTH)
            if (d.yearly) dm == month && dd == day else dy == year && dm == month && dd == day
        }.map { it.title }.filter { it.isNotBlank() }.distinct()

        val matchedBills = recurringBills.filter { b ->
            val targetDay = b.dayOfMonth.coerceIn(1, maxDayInMonth)
            targetDay == day
        }.map { it.title }.filter { it.isNotBlank() }.distinct()

        val base = apiMap[dateIso]
        val fixedHoliday = fixedHolidayFor(dateIso)
        return if (base != null) {
            base.copy(
                holiday = base.holiday.ifBlank { fixedHoliday },
                importantDates = (base.importantDates + matchedImportant).distinct(),
                recurringBills = (base.recurringBills + matchedBills).distinct()
            )
        } else {
            CalendarDayBadge(
                dateIso = dateIso,
                holiday = fixedHoliday,
                isApiHoliday = false,
                importantDates = matchedImportant,
                recurringBills = matchedBills
            )
        }
    }
}
