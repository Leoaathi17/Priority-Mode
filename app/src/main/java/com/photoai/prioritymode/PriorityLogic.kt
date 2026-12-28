package com.photoai.prioritymode

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.pow

/**
 * Pure JVM-testable business logic for Priority Mode V7.0.
 * Zero Android framework imports so smoke and unit tests run directly with JUnit.
 */
object PriorityLogic {

    data class QuickAddResult(
        val title: String,
        val priority: Int,
        val category: String,
        val estimateMinutes: Int,
        val dueMillis: Long,
        val planDay: String,
        val hasDate: Boolean
    )

    data class ParsedExpense(
        val title: String,
        val amount: Double?,
        val category: String,
        val dateIso: String,
        val reference: String
    )

    enum class BudgetState { NONE, OK, WARNING, OVER }

    data class BudgetStatus(
        val category: String,
        val spent: Double,
        val limit: Double,
        val percent: Int,
        val state: BudgetState
    )

    data class ExpenseSummary(
        val todayTotal: Double,
        val weekTotal: Double,
        val monthTotal: Double,
        val monthCount: Int,
        val dailyTotals: Map<String, Double>,
        val weeklyTotals: Map<String, Double>,
        val monthlyTotals: Map<String, Double>,
        val categoryTotals: Map<String, Double>
    )

    /** Parse natural-language task entry: supports today, tomorrow, in N hours, 5pm, 17:30, !high/!med/!low, #category, 30m/2h. */
    fun parseQuickAdd(rawInput: String, nowMillis: Long = System.currentTimeMillis()): QuickAddResult {
        var title = rawInput.trim()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        var hasDate = false
        var priority = 1
        var category = ""
        var estimate = 0

        // Priority tokens: !high / !p1 / !critical, !med / !p2, !low / !p3
        val prioRegex = Regex("(?i)(?:^|\\s)!(high|critical|p1|first|med|medium|p2|second|low|p3|third)(?=\\s|$)")
        prioRegex.find(title)?.let { m ->
            priority = when (m.groupValues[1].lowercase(Locale.US)) {
                "high", "critical", "p1", "first" -> 2
                "low", "p3", "third" -> 0
                else -> 1
            }
            title = title.replace(m.value, " ")
        }

        // Category hashtag: #work, #bills, #health
        val catRegex = Regex("(?i)(?:^|\\s)#([A-Za-z][A-Za-z0-9_-]{0,24})(?=\\s|$)")
        catRegex.find(title)?.let { m ->
            category = m.groupValues[1].replace('_', ' ')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            title = title.replace(m.value, " ")
        }

        // Estimate duration: 30m, 45min, 2h, 1.5h (avoid stealing "in 2 hours")
        val inHours = Regex("(?i)\\bin\\s+(\\d+)\\s+hours?\\b").find(title)
        if (inHours != null) {
            cal.add(Calendar.HOUR_OF_DAY, inHours.groupValues[1].toInt().coerceIn(1, 240))
            hasDate = true
            title = title.replace(inHours.value, " ")
        }

        val inMinutes = Regex("(?i)\\bin\\s+(\\d+)\\s+(?:min|mins|minutes?)\\b").find(title)
        if (inMinutes != null) {
            cal.add(Calendar.MINUTE, inMinutes.groupValues[1].toInt().coerceIn(1, 1440))
            hasDate = true
            title = title.replace(inMinutes.value, " ")
        }

        val estRegex = Regex("(?i)(?:^|\\s)(\\d+(?:\\.5)?)\\s*(hrs?|h|mins?|m)(?=\\s|$)")
        estRegex.find(title)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: 0.0
            val unit = m.groupValues[2].lowercase(Locale.US)
            val mins = if (unit.startsWith("h")) (value * 60).toInt() else value.toInt()
            if (mins in 1..1440) {
                estimate = mins
                title = title.replace(m.value, " ")
            }
        }

        when {
            Regex("(?i)\\btomorrow\\b").containsMatchIn(title) -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                hasDate = true
                title = title.replace(Regex("(?i)\\btomorrow\\b"), " ")
            }
            Regex("(?i)\\btoday\\b").containsMatchIn(title) -> {
                hasDate = true
                title = title.replace(Regex("(?i)\\btoday\\b"), " ")
            }
        }

        val time12 = Regex("(?i)\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b").find(title)
        if (time12 != null) {
            var h = time12.groupValues[1].toInt().coerceIn(1, 12)
            val m = time12.groupValues[2].ifBlank { "0" }.toInt().coerceIn(0, 59)
            val isPm = time12.groupValues[3].equals("pm", true)
            if (isPm && h < 12) h += 12
            if (!isPm && h == 12) h = 0
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            hasDate = true
            title = title.replace(time12.value, " ")
        } else {
            val time24 = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b").find(title)
            if (time24 != null) {
                cal.set(Calendar.HOUR_OF_DAY, time24.groupValues[1].toInt())
                cal.set(Calendar.MINUTE, time24.groupValues[2].toInt())
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                hasDate = true
                title = title.replace(time24.value, " ")
            }
        }

        title = title.replace(Regex("\\s+"), " ").trim().trim(',', '-', ' ', ';')
        if (title.isBlank()) title = rawInput.trim()

        val dayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        return QuickAddResult(
            title = title,
            priority = priority,
            category = category,
            estimateMinutes = estimate,
            dueMillis = if (hasDate) cal.timeInMillis else 0L,
            planDay = if (hasDate) dayStr else "",
            hasDate = hasDate
        )
    }

    /** Fix priority color mapping: 2 = High (coral), 1 = Medium (amber), 0 = Low (lime). */
    fun priorityColorHex(priority: Int): String = when {
        priority >= 2 -> "#F08B83"
        priority == 1 -> "#E8B65C"
        else -> "#C9F29B"
    }

    fun priorityLabel(priority: Int): String = when {
        priority >= 2 -> "First priority"
        priority == 1 -> "Second priority"
        else -> "Third priority"
    }

    /** Next future due time for repeating tasks (1=daily, 2=weekly, 3=monthly). */
    fun nextDueMillis(currentDue: Long, repeat: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val k = Calendar.getInstance()
        if (currentDue > 0L) k.timeInMillis = currentDue
        else {
            k.timeInMillis = nowMillis
            k.set(Calendar.HOUR_OF_DAY, 9)
            k.set(Calendar.MINUTE, 0)
            k.set(Calendar.SECOND, 0)
            k.set(Calendar.MILLISECOND, 0)
        }
        var guard = 0
        do {
            when (repeat) {
                1 -> k.add(Calendar.DAY_OF_YEAR, 1)
                2 -> k.add(Calendar.DAY_OF_YEAR, 7)
                else -> k.add(Calendar.MONTH, 1)
            }
            guard++
        } while (k.timeInMillis <= nowMillis && guard < 1200)
        return k.timeInMillis
    }

    /** Hour-window matcher supporting overnight windows such as 22 -> 7. */
    fun isHourInWindow(hour: Int, startHour: Int, endHour: Int): Boolean =
        if (startHour <= endHour) hour >= startHour && hour < endHour
        else hour >= startHour || hour < endHour

    /** Sharper parser for bank / UPI / SMS transaction text shared by the user. */
    fun parseSharedExpense(
        shared: String,
        learnedCategories: Map<String, String> = emptyMap(),
        todayIso: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ): ParsedExpense {
        val text = shared.trim().take(8000)
        val amountRegex = Regex("(?i)(?:₹|INR\\s*|Rs\\.?\\s*)([0-9][0-9,]*(?:\\.[0-9]{1,2})?)")
        val amount = amountRegex.find(text)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }

        val refRegex = Regex("(?i)(?:UTR|UPI\\s*Ref(?:\\.?\\s*No\\.?)?|Ref(?:\\.?\\s*No\\.?)?)[:\\s#-]*([A-Za-z0-9]{6,22})")
        val reference = refRegex.find(text)?.groupValues?.getOrNull(1).orEmpty()

        val merchantRegex = Regex("(?i)(?:paid\\s+to|sent\\s+to|to\\s+VPA|to|at|towards)\\s+([A-Za-z0-9&._' -]{2,45}?)(?=\\s+(?:on|via|using|ref|upi|utr|for|from|avl|bal)|[.,;\\n]|$)")
        val merchant = merchantRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.takeIf { it.length in 2..45 }

        val firstLine = text.lineSequence().map { it.trim() }
            .firstOrNull { it.isNotBlank() && it.length in 3..90 }?.take(70)
        val title = merchant ?: firstLine ?: "Shared transaction"

        val dateIso = extractIsoDate(text) ?: todayIso
        val category = guessExpenseCategory("$title $text", learnedCategories)

        return ParsedExpense(title, amount, category, dateIso, reference)
    }

    private fun extractIsoDate(text: String): String? {
        Regex("\\b(20\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])\\b").find(text)?.let {
            return it.value
        }
        Regex("\\b(0?[1-9]|[12]\\d|3[01])[/-](0?[1-9]|1[0-2])[/-](20\\d{2})\\b").find(text)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            return "${m.groupValues[3]}-$mo-$d"
        }
        return null
    }

    fun guessExpenseCategory(text: String, learnedCategories: Map<String, String> = emptyMap()): String {
        val lower = text.lowercase(Locale.US)
        learnedCategories.entries.firstOrNull { (k, _) -> k.length >= 3 && lower.contains(k.lowercase(Locale.US)) }
            ?.let { return it.value }
        return when {
            listOf("swiggy", "zomato", "restaurant", "cafe", "coffee", "hotel", "bakery", "grocery", "groceries", "bigbasket", "blinkit", "zepto", "dmart", "milk", "food").any { lower.contains(it) } -> "Food"
            listOf("uber", "ola", "rapido", "metro", "irctc", "train", "bus", "flight", "indigo", "cab", "auto", "toll", "fastag", "travel").any { lower.contains(it) } -> "Travel"
            listOf("petrol", "diesel", "hpcl", "bpcl", "iocl", "indianoil", "shell", "fuel", "cng").any { lower.contains(it) } -> "Fuel"
            listOf("electricity", "tneb", "bescom", "airtel", "jio", "vodafone", "vi ", "broadband", "act ", "wifi", "recharge", "bill", "water", "gas", "dth", "emi", "insurance").any { lower.contains(it) } -> "Bills"
            listOf("rent", "landlord", "lease", "maintenance").any { lower.contains(it) } -> "Rent"
            listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "shopping", "mall", "store").any { lower.contains(it) } -> "Shopping"
            listOf("pharmacy", "apollo", "medplus", "hospital", "clinic", "doctor", "lab", "medicine", "health", "1mg").any { lower.contains(it) } -> "Health"
            listOf("school", "tuition", "gift", "family", "kids", "parents").any { lower.contains(it) } -> "Family"
            listOf("aws", "domain", "hosting", "office", "software", "client", "business", "google workspace", "openai").any { lower.contains(it) } -> "Business"
            else -> "Other"
        }
    }

    /** RFC-4180 CSV exporter for expenses. */
    fun exportExpensesCsv(rows: JSONArray): String {
        fun esc(s: String): String {
            val needsQuote = s.contains(',') || s.contains('"') || s.contains('\n') || s.contains('\r')
            return if (needsQuote) "\"" + s.replace("\"", "\"\"") + "\"" else s
        }
        val sb = StringBuilder()
        sb.append("Date,Title,Category,Amount,Source,Reference,Note\n")
        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            val amount = o.optDouble("amount", 0.0)
            val amtStr = String.format(Locale.US, "%.2f", if (amount.isFinite()) amount else 0.0)
            sb.append(
                listOf(
                    esc(o.optString("date", "")),
                    esc(o.optString("title", "")),
                    esc(o.optString("category", "Other")),
                    amtStr,
                    esc(o.optString("source", "manual")),
                    esc(o.optString("reference", "")),
                    esc(o.optString("note", ""))
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    /** Pure aggregation engine for daily, weekly, monthly, and category expense totals. */
    fun summarizeExpenses(rows: JSONArray, nowMillis: Long = System.currentTimeMillis()): ExpenseSummary {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val todayDate = dayFmt.format(todayCal.time)
        val monthKey = todayDate.substring(0, 7)
        val weekStartCal = (todayCal.clone() as Calendar).apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            if (timeInMillis > todayCal.timeInMillis) add(Calendar.DAY_OF_YEAR, -7)
        }
        val weekStartDate = dayFmt.format(weekStartCal.time)

        val daily = linkedMapOf<String, Double>()
        val weekly = linkedMapOf<String, Double>()
        val monthly = linkedMapOf<String, Double>()
        val categories = linkedMapOf<String, Double>()
        var todayTotal = 0.0
        var weekTotal = 0.0
        var monthTotal = 0.0
        var monthCount = 0

        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            val date = o.optString("date", "")
            val amount = o.optDouble("amount", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: continue
            if (date.length < 10) continue
            val datePart = date.substring(0, 10)
            daily[datePart] = (daily[datePart] ?: 0.0) + amount
            if (datePart == todayDate) todayTotal += amount
            if (datePart in weekStartDate..todayDate) weekTotal += amount
            if (datePart.startsWith(monthKey)) {
                monthTotal += amount
                monthCount++
                val cat = o.optString("category", "Other").ifBlank { "Other" }
                categories[cat] = (categories[cat] ?: 0.0) + amount
            }
            try {
                val parsed = dayFmt.parse(datePart) ?: continue
                val c = Calendar.getInstance().apply {
                    time = parsed
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val startOfWeek = (c.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                    if (timeInMillis > c.timeInMillis) add(Calendar.DAY_OF_YEAR, -7)
                }
                val wk = dayFmt.format(startOfWeek.time)
                weekly[wk] = (weekly[wk] ?: 0.0) + amount
                val mk = monthFmt.format(parsed)
                monthly[mk] = (monthly[mk] ?: 0.0) + amount
            } catch (_: Exception) { }
        }
        return ExpenseSummary(todayTotal, weekTotal, monthTotal, monthCount, daily, weekly, monthly, categories)
    }

    fun evaluateBudget(category: String, spent: Double, limit: Double): BudgetStatus {
        if (!limit.isFinite() || limit <= 0.0) return BudgetStatus(category, spent, 0.0, 0, BudgetState.NONE)
        val pct = ((spent / limit) * 100.0).toInt().coerceAtLeast(0)
        val state = when {
            spent >= limit -> BudgetState.OVER
            spent >= limit * 0.8 -> BudgetState.WARNING
            else -> BudgetState.OK
        }
        return BudgetStatus(category, spent, limit, pct, state)
    }

    /** Offline Panchangam cache key builder. */
    fun panchangMonthCacheKey(place: String, year: Int, month1Based: Int): String =
        "cache_m_${year}_${month1Based}_${place.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}"

    fun panchangDayCacheKey(place: String, dateIso: String): String =
        "cache_d_${dateIso}_${place.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}"

    fun isCacheFresh(savedAtMillis: Long, nowMillis: Long, ttlMillis: Long): Boolean =
        savedAtMillis > 0L && nowMillis >= savedAtMillis && (nowMillis - savedAtMillis) <= ttlMillis

    /** Validates HTTPS URLs cleanly before saving or calling them. */
    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) return false
        return try {
            val u = java.net.URL(trimmed)
            u.protocol == "https" && !u.host.isNullOrBlank() && u.host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    /** Safe JSON array parser that never crashes on corrupted preference data. */
    fun safeJsonArray(raw: String?): JSONArray = try {
        if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
    } catch (_: Exception) {
        JSONArray()
    }

    /** Safe JSON object parser that never crashes on corrupted preference data. */
    fun safeJsonObject(raw: String?): JSONObject = try {
        if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
    } catch (_: Exception) {
        JSONObject()
    }

    /** WCAG relative luminance and contrast ratio check (0xRRGGBB ints). */
    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        fun lum(color: Int): Double {
            fun ch(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
            }
            val r = ch((color shr 16) and 0xFF)
            val g = ch((color shr 8) and 0xFF)
            val b = ch(color and 0xFF)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        val l1 = lum(fgArgb)
        val l2 = lum(bgArgb)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    /** Picks dark or light ink automatically for maximum readability on any surface color. */
    fun readableOn(bgArgb: Int, darkInk: Int = 0xFF101827.toInt(), lightInk: Int = 0xFFF4F7FC.toInt()): Int =
        if (contrastRatio(darkInk, bgArgb) >= contrastRatio(lightInk, bgArgb)) darkInk else lightInk

    /** Maps internal screen routes to one of the 5 clean bottom-navigation tabs. */
    fun resolveBottomTab(internalTab: String): String = when (internalTab) {
        "home" -> "home"
        "planner", "calendar", "dates" -> "plan"
        "apps" -> "apps"
        "focus", "automation", "insights" -> "focus"
        else -> "more"
    }

    /** Returns true only when alarms have not yet been synced for [todayIso]. */
    fun shouldRescheduleDaily(lastRescheduleDay: String?, todayIso: String): Boolean =
        lastRescheduleDay.isNullOrBlank() || lastRescheduleDay != todayIso

    data class SearchEntry(
        val id: String,
        val kind: String,
        val title: String,
        val subtitle: String = ""
    )

    /** Fast deterministic ranking for unified global search across tasks, expenses, apps, and settings. */
    fun rankSearchResults(query: String, items: List<SearchEntry>, limit: Int = 25): List<SearchEntry> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return emptyList()
        return items.mapNotNull { item ->
            val t = item.title.lowercase(Locale.US)
            val s = item.subtitle.lowercase(Locale.US)
            val k = item.kind.lowercase(Locale.US)
            val score = when {
                t == q -> 100
                t.startsWith(q) -> 80
                t.contains(q) -> 60
                s.contains(q) -> 35
                k.contains(q) -> 20
                else -> 0
            }
            if (score > 0) score to item else null
        }.sortedWith(compareByDescending<Pair<Int, SearchEntry>> { it.first }.thenBy { it.second.title.lowercase(Locale.US) })
            .take(limit)
            .map { it.second }
    }
}

/**
 * Salted PBKDF2-HMAC-SHA256 PIN hashing with transparent verification of legacy V6 unsalted SHA-256 hashes.
 */
object PinSecurity {
    private const val PREFIX = "pbkdf2v1"
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = pbkdf2(pin, salt, ITERATIONS, KEY_BITS)
        return "$PREFIX$$ITERATIONS$${salt.toHex()}$${derived.toHex()}"
    }

    fun isLegacyHash(stored: String?): Boolean = stored != null && !stored.startsWith("$PREFIX$")

    fun verifyPin(pin: String, stored: String?): Boolean {
        if (stored.isNullOrBlank()) return false
        return if (stored.startsWith("$PREFIX$")) {
            val parts = stored.split('$')
            if (parts.size != 4) return false
            val iter = parts[1].toIntOrNull() ?: return false
            val salt = parts[2].fromHex() ?: return false
            val expected = parts[3].fromHex() ?: return false
            val actual = pbkdf2(pin, salt, iter, expected.size * 8)
            constantTimeEquals(actual, expected)
        } else {
            val legacy = legacySha256(pin).toByteArray(Charsets.UTF_8)
            constantTimeEquals(legacy, stored.toByteArray(Charsets.UTF_8))
        }
    }

    fun legacySha256(pin: String): String = MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
        .toHex()

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int, bits: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, bits)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        } catch (_: Exception) {
            null
        }
    }
}
