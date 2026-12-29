package com.photoai.prioritymode.v9

import com.photoai.prioritymode.Task
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

data class IncomeEntry(
    val id: Long,
    val title: String,
    val amount: Double,
    val source: String,
    val dateIso: String,
    val note: String = ""
)

data class SavingsGoal(
    val id: Long,
    val title: String,
    val targetAmount: Double,
    val savedAmount: Double,
    val targetMonth: String // yyyy-MM
) {
    val progress: Float
        get() = if (targetAmount <= 0.0) 0f else (savedAmount / targetAmount).toFloat().coerceIn(0f, 1f)

    val remainingAmount: Double
        get() = max(0.0, targetAmount - savedAmount)
}

data class QuickExpenseParse(
    val title: String,
    val amount: Double?,
    val category: String,
    val dateIso: String,
    val recognized: Boolean
)

data class MonthlyCashflowPoint(
    val monthKey: String,
    val shortLabel: String,
    val income: Double,
    val spent: Double,
    val saved: Double,
    val savingsRatePct: Double
)

data class CategoryDrift(
    val category: String,
    val currentSpent: Double,
    val previousSpent: Double,
    val deltaAmount: Double,
    val deltaPct: Double? // null when previous was 0
)

data class ImportBatchRecord(
    val id: Long,
    val timestampMs: Long,
    val sourceLabel: String,
    val addedCount: Int,
    val batchTag: String
)

/**
 * Pure JVM engines introduced in Priority Mode V14.0.0:
 * - True multi-source Income & Credit Ledger
 * - Savings Goals / Sinking Funds monthly allocation
 * - Natural-language quick expense parser
 * - 6-month Cashflow Trend & MoM Category Drift
 * - Cross-format fuzzy deduplication for PDF/XLSX imports
 * - RFC-5545 .ics calendar export for recurring EMIs/bills & tasks
 */
object V14MoneyEngines {

    val INCOME_SOURCES = listOf("Salary", "Freelance", "Refund", "Reimbursement", "Interest", "Gift", "Other")

    // ------------------------------------------------------------------
    // Income & Credit Ledger
    // ------------------------------------------------------------------

    fun incomeEntriesForMonth(entries: List<IncomeEntry>, monthKey: String): List<IncomeEntry> =
        entries.filter { it.dateIso.startsWith(monthKey) }.sortedByDescending { it.dateIso }

    /**
     * Returns logged income for [monthKey] when entries exist for that month,
     * otherwise falls back smoothly to the legacy flat [fallbackMonthlyIncome].
     */
    fun effectiveIncomeForMonth(
        entries: List<IncomeEntry>,
        monthKey: String,
        fallbackMonthlyIncome: Double
    ): Double {
        val monthEntries = incomeEntriesForMonth(entries, monthKey)
        return if (monthEntries.isNotEmpty()) {
            monthEntries.sumOf { it.amount.coerceAtLeast(0.0) }
        } else {
            fallbackMonthlyIncome.coerceAtLeast(0.0)
        }
    }

    // ------------------------------------------------------------------
    // Savings Goals / Sinking Funds
    // ------------------------------------------------------------------

    fun monthsBetweenInclusive(fromMonthKey: String, toMonthKey: String): Int {
        val fy = fromMonthKey.take(4).toIntOrNull() ?: return 1
        val fm = fromMonthKey.drop(5).take(2).toIntOrNull() ?: return 1
        val ty = toMonthKey.take(4).toIntOrNull() ?: return 1
        val tm = toMonthKey.drop(5).take(2).toIntOrNull() ?: return 1
        val diff = (ty - fy) * 12 + (tm - fm) + 1
        return diff.coerceAtLeast(1)
    }

    fun monthlyContributionNeeded(goal: SavingsGoal, currentMonthKey: String): Double {
        val rem = goal.remainingAmount
        if (rem <= 0.0) return 0.0
        val months = monthsBetweenInclusive(currentMonthKey, goal.targetMonth)
        return rem / months.toDouble()
    }

    fun totalMonthlyGoalTarget(goals: List<SavingsGoal>, currentMonthKey: String): Double =
        goals.filter { it.remainingAmount > 0.0 }
            .sumOf { monthlyContributionNeeded(it, currentMonthKey) }

    // ------------------------------------------------------------------
    // Natural-Language Quick Expense Parser
    // ------------------------------------------------------------------

    private val AMOUNT_REGEX = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val FILLER_WORDS = setOf("spent", "paid", "for", "on", "at", "via", "upi", "rs", "inr", "rupees", "yesterday", "today", "tom")

    fun parseQuickExpense(
        raw: String,
        learnedCategories: Map<String, String> = emptyMap(),
        todayIso: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
    ): QuickExpenseParse {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) {
            return QuickExpenseParse("", null, "Other", todayIso, recognized = false)
        }

        val lower = cleaned.lowercase(Locale.US)
        val dateIso = if (lower.contains("yesterday")) {
            shiftDayIso(todayIso, -1)
        } else {
            todayIso
        }

        val amountMatch = AMOUNT_REGEX.findAll(cleaned)
            .mapNotNull { m ->
                val num = m.groupValues[1].replace(",", "").toDoubleOrNull()
                if (num != null && num > 0.0 && num < 10_000_000.0) m to num else null
            }
            .firstOrNull()

        val amount = amountMatch?.second
        var titleCandidate = if (amountMatch != null) {
            cleaned.removeRange(amountMatch.first.range)
        } else {
            cleaned
        }

        titleCandidate = titleCandidate
            .replace("₹", " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', ',', '.')

        val tokens = titleCandidate.split(" ")
            .filter { it.isNotBlank() && it.lowercase(Locale.US) !in FILLER_WORDS }
        val finalTitle = tokens.joinToString(" ").replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }.ifBlank { titleCandidate.ifBlank { "Expense" } }

        val normMerchant = LocalExpenseAI.normalizeMerchant(finalTitle)
        val category = LocalExpenseAI.classifyCategory(normMerchant, finalTitle, learnedCategories)

        return QuickExpenseParse(
            title = finalTitle,
            amount = amount,
            category = category,
            dateIso = dateIso,
            recognized = amount != null && finalTitle.isNotBlank()
        )
    }

    private fun shiftDayIso(dayIso: String, deltaDays: Int): String {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = fmt.parse(dayIso) ?: return dayIso
            val cal = Calendar.getInstance().apply {
                time = d
                add(Calendar.DAY_OF_MONTH, deltaDays)
            }
            fmt.format(cal.time)
        } catch (_: Exception) {
            dayIso
        }
    }

    // ------------------------------------------------------------------
    // Multi-Month Cashflow Trend & Category Drift
    // ------------------------------------------------------------------

    fun buildCashflowTrend(
        expenses: List<ExpenseItem>,
        incomeEntries: List<IncomeEntry>,
        fallbackMonthlyIncome: Double,
        endMonthKey: String,
        monthCount: Int = 6
    ): List<MonthlyCashflowPoint> {
        val count = monthCount.coerceIn(1, 12)
        val spentByMonth = expenses
            .filter { it.date.length >= 7 }
            .groupBy { it.date.take(7) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val out = mutableListOf<MonthlyCashflowPoint>()
        for (i in (count - 1) downTo 0) {
            val mk = MoneyPlanner.shiftMonth(endMonthKey, -i)
            val income = effectiveIncomeForMonth(incomeEntries, mk, fallbackMonthlyIncome)
            val spent = spentByMonth[mk] ?: 0.0
            val saved = income - spent
            val rate = if (income > 0.0) ((saved / income) * 100.0).coerceIn(-200.0, 100.0) else 0.0
            out.add(
                MonthlyCashflowPoint(
                    monthKey = mk,
                    shortLabel = MoneyPlanner.formatMonthShort(mk).take(3),
                    income = income,
                    spent = spent,
                    saved = saved,
                    savingsRatePct = rate
                )
            )
        }
        return out
    }

    fun buildCategoryDrift(
        expenses: List<ExpenseItem>,
        selectedMonthKey: String
    ): List<CategoryDrift> {
        val prevMonthKey = MoneyPlanner.shiftMonth(selectedMonthKey, -1)
        val cur = expenses.filter { it.date.startsWith(selectedMonthKey) }
            .groupBy { it.category.ifBlank { "Other" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val prev = expenses.filter { it.date.startsWith(prevMonthKey) }
            .groupBy { it.category.ifBlank { "Other" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val allCats = (cur.keys + prev.keys).toSet()
        return allCats.map { cat ->
            val c = cur[cat] ?: 0.0
            val p = prev[cat] ?: 0.0
            val delta = c - p
            val pct = if (p > 0.0) (delta / p) * 100.0 else null
            CategoryDrift(cat, c, p, delta, pct)
        }.filter { it.currentSpent > 0.0 || it.previousSpent > 0.0 }
            .sortedByDescending { abs(it.deltaAmount) }
    }

    // ------------------------------------------------------------------
    // Cross-Format Fuzzy Deduplication for Statement Imports
    // ------------------------------------------------------------------

    fun fuzzyKey(dateIso: String, amount: Double, merchant: String): String {
        val norm = LocalExpenseAI.normalizeMerchant(merchant).lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .take(8)
        val rounded = amount.roundToLong()
        return "$dateIso|$rounded|$norm"
    }

    fun isFuzzyDuplicate(
        existing: List<ExpenseItem>,
        dateIso: String,
        amount: Double,
        merchant: String
    ): Boolean {
        val normTarget = LocalExpenseAI.normalizeMerchant(merchant).lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
        val targetPrefix = normTarget.take(5)
        val targetDay = parseEpochDay(dateIso)

        return existing.any { e ->
            if (abs(e.amount - amount) > 1.0) return@any false
            val dayDiff = abs(parseEpochDay(e.date) - targetDay)
            if (dayDiff > 1L) return@any false
            val normExisting = LocalExpenseAI.normalizeMerchant(e.title).lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]"), "")
            if (normExisting.isEmpty() || targetPrefix.isEmpty()) return@any true
            normExisting.startsWith(targetPrefix) || targetPrefix.startsWith(normExisting.take(5)) ||
                normExisting.contains(targetPrefix) || normTarget.contains(normExisting.take(5))
        }
    }

    private fun parseEpochDay(dateIso: String): Long {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso) ?: return 0L
            d.time / 86_400_000L
        } catch (_: Exception) {
            0L
        }
    }

    // ------------------------------------------------------------------
    // RFC-5545 .ics Calendar Export (Bills, EMIs & Pending Tasks)
    // ------------------------------------------------------------------

    fun buildBillsAndTasksIcs(
        bills: List<RecurringBillItem>,
        tasks: List<Task>,
        referenceMonthKey: String = MoneyPlanner.currentMonthKey(),
        leadDays: Int = 1
    ): String {
        val sb = StringBuilder()
        val year = referenceMonthKey.take(4).toIntOrNull() ?: 2026
        val month = referenceMonthKey.drop(5).take(2).toIntOrNull() ?: 1
        val stamp = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).format(Calendar.getInstance().time)

        sb.append("BEGIN:VCALENDAR\r\n")
        sb.append("VERSION:2.0\r\n")
        sb.append("PRODID:-//Priority Mode//V14.0.0//EN\r\n")
        sb.append("CALSCALE:GREGORIAN\r\n")
        sb.append("X-WR-CALNAME:Priority Mode Schedule & Bills\r\n")

        bills.forEach { b ->
            val day = b.dayOfMonth.coerceIn(1, 28)
            val dtStart = String.format(Locale.US, "%04d%02d%02d", year, month, day)
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:pm-bill-${b.id}@prioritymode.local\r\n")
            sb.append("DTSTAMP:$stamp\r\n")
            sb.append("DTSTART;VALUE=DATE:$dtStart\r\n")
            sb.append("RRULE:FREQ=MONTHLY;BYMONTHDAY=$day\r\n")
            sb.append("SUMMARY:${icsEscape("EMI/Bill: ${b.title} (${b.amount.roundToLong()})")}\r\n")
            sb.append("DESCRIPTION:${icsEscape("Category: ${b.category} | Monthly Amount: ₹${b.amount.roundToLong()}")}\r\n")
            if (leadDays > 0) {
                sb.append("BEGIN:VALARM\r\n")
                sb.append("TRIGGER:-P${leadDays}D\r\n")
                sb.append("ACTION:DISPLAY\r\n")
                sb.append("DESCRIPTION:${icsEscape("Upcoming bill: ${b.title}")}\r\n")
                sb.append("END:VALARM\r\n")
            }
            sb.append("END:VEVENT\r\n")
        }

        tasks.filter { !it.done && it.planDay.length == 10 }.forEach { t ->
            val dtStart = t.planDay.replace("-", "")
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:pm-task-${t.id}@prioritymode.local\r\n")
            sb.append("DTSTAMP:$stamp\r\n")
            sb.append("DTSTART;VALUE=DATE:$dtStart\r\n")
            sb.append("SUMMARY:${icsEscape(t.title)}\r\n")
            val desc = buildString {
                append("Category: ${t.category}")
                if (t.estimate > 0) append(" | Est: ${t.estimate}m")
                if (t.notes.isNotBlank()) append(" | ${t.notes}")
            }
            sb.append("DESCRIPTION:${icsEscape(desc)}\r\n")
            sb.append("END:VEVENT\r\n")
        }

        sb.append("END:VCALENDAR\r\n")
        return sb.toString()
    }

    private fun icsEscape(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
}
