package com.photoai.prioritymode.v9

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class MonthCategoryRow(
    val category: String,
    val spent: Double,
    val budget: Double,
    val count: Int,
    val sharePct: Double
)

data class BillStatusRow(
    val bill: RecurringBillItem,
    val paid: Boolean,
    val paidAmount: Double = 0.0
)

data class MonthMoneySnapshot(
    val monthKey: String,          // yyyy-MM
    val monthLabel: String,        // December 2026
    val shortLabel: String,        // Dec 2026
    val isCurrentMonth: Boolean,
    val entries: List<ExpenseItem>,
    val totalSpent: Double,
    val fixedBillsTotal: Double,
    val paidFixedCount: Int,
    val totalFixedCount: Int,
    val unpaidFixedTotal: Double,
    val flexibleSpent: Double,
    val monthlyBudget: Double,
    val monthlyIncome: Double,
    val remainingBudget: Double?,  // null if neither budget nor income set
    val safeDailySpend: Double?,   // reserves unpaid EMIs first!
    val daysLeft: Int,
    val billStatuses: List<BillStatusRow>,
    val categoryRows: List<MonthCategoryRow>,
    val dailyTotals: List<Pair<Int, Double>> // dayOfMonth -> total
)

data class PlannedEnvelope(
    val category: String,
    val suggestedLimit: Double,
    val avgSpend: Double,
    val fixedReserved: Double,
    val isEssential: Boolean,
    val reason: String
)

data class MonthlyAutoPlan(
    val monthKey: String,
    val anchorIncomeOrBudget: Double,
    val targetSavingsPct: Int,
    val targetSavingsAmount: Double,
    val fixedReservedTotal: Double,
    val essentialsTotal: Double,
    val flexibleTotal: Double,
    val recommendedBudgetTotal: Double,
    val safeDailyFlexible: Double,
    val headline: String,
    val envelopes: List<PlannedEnvelope>
)

/**
 * Pure JVM financial truth & AI Auto-Planner for the V13 Money tab:
 * - Single month-exact snapshot so every KPI, bar, bill status, and ledger subtotal matches to the rupee
 * - Smart EMI/bill payment matching (paid vs due in the selected month)
 * - 1-tap AI Auto-Plan that reserves fixed EMIs first, aligns Essentials/Flexible/Savings, and produces editable category caps
 */
object MoneyPlanner {

    private val ESSENTIAL_CATS = setOf("Rent", "Fuel", "Health", "Family", "Bills")

    private fun parseMonthCal(monthKey: String): Calendar {
        val parts = monthKey.split('-').mapNotNull { it.toIntOrNull() }
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (parts.size == 2) {
                set(Calendar.YEAR, parts[0])
                set(Calendar.MONTH, (parts[1] - 1).coerceIn(0, 11))
            }
        }
    }

    fun shiftMonth(monthKey: String, deltaMonths: Int): String {
        val cal = parseMonthCal(monthKey)
        cal.add(Calendar.MONTH, deltaMonths)
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun currentMonthKey(todayIso: String = ""): String {
        if (todayIso.length >= 7) return todayIso.substring(0, 7)
        val cal = Calendar.getInstance()
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatMonthTitle(monthKey: String): String =
        SimpleDateFormat("MMMM yyyy", Locale.US).format(parseMonthCal(monthKey).time)

    fun formatMonthShort(monthKey: String): String =
        SimpleDateFormat("MMM yyyy", Locale.US).format(parseMonthCal(monthKey).time)

    private fun roundClean(amount: Double): Double {
        if (!amount.isFinite() || amount <= 0.0) return 0.0
        return if (amount < 1000.0) (amount / 50.0).roundToLong() * 50.0
        else (amount / 100.0).roundToLong() * 100.0
    }

    fun isBillPaidInMonth(bill: RecurringBillItem, monthEntries: List<ExpenseItem>): ExpenseItem? {
        val billNorm = LocalExpenseAI.normalizeMerchant(bill.title).lowercase(Locale.US)
        if (billNorm.isBlank()) return null
        return monthEntries.firstOrNull { e ->
            val eNorm = LocalExpenseAI.normalizeMerchant(e.title).lowercase(Locale.US)
            val titleMatch = eNorm == billNorm || eNorm.contains(billNorm) || billNorm.contains(eNorm)
            val closeAmount = if (bill.amount > 0.0) {
                abs(e.amount - bill.amount) <= (bill.amount * 0.20).coerceAtLeast(10.0)
            } else true
            titleMatch && (closeAmount || e.category.equals(bill.category, ignoreCase = true))
        }
    }

    fun buildMonthSnapshot(
        allExpenses: List<ExpenseItem>,
        recurringBills: List<RecurringBillItem>,
        monthlyBudget: Double,
        categoryBudgets: Map<String, Double>,
        monthlyIncome: Double,
        monthKey: String,
        todayIso: String = ""
    ): MonthMoneySnapshot {
        val safeToday = if (todayIso.length >= 10) todayIso else {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
        }
        val curMonth = safeToday.substring(0, 7)
        val isCurrent = monthKey == curMonth

        val monthEntries = allExpenses
            .filter { it.date.startsWith(monthKey) && it.amount.isFinite() && it.amount > 0.0 }
            .sortedWith(compareByDescending<ExpenseItem> { it.date }.thenByDescending { it.index })

        val totalSpent = monthEntries.sumOf { it.amount }

        val billStatuses = recurringBills
            .sortedBy { it.dayOfMonth }
            .map { b ->
                val match = isBillPaidInMonth(b, monthEntries)
                BillStatusRow(bill = b, paid = match != null, paidAmount = match?.amount ?: 0.0)
            }
            .sortedWith(compareBy<BillStatusRow> { it.paid }.thenBy { it.bill.dayOfMonth })

        val fixedBillsTotal = recurringBills.sumOf { it.amount.coerceAtLeast(0.0) }
        val paidBillsAmount = billStatuses.filter { it.paid }.sumOf { it.paidAmount }
        val unpaidFixedTotal = billStatuses.filter { !it.paid }.sumOf { it.bill.amount.coerceAtLeast(0.0) }
        val paidFixedCount = billStatuses.count { it.paid }
        val flexibleSpent = (totalSpent - paidBillsAmount).coerceAtLeast(0.0)

        val cal = parseMonthCal(monthKey)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val todayDay = if (isCurrent) safeToday.substring(8, 10).toIntOrNull()?.coerceIn(1, maxDay) ?: maxDay else maxDay
        val daysLeft = if (isCurrent) (maxDay - todayDay).coerceAtLeast(0) else 0

        val capAnchor = when {
            monthlyBudget > 0.0 -> monthlyBudget
            monthlyIncome > 0.0 -> monthlyIncome
            else -> 0.0
        }
        val remainingBudget = if (capAnchor > 0.0) capAnchor - totalSpent else null
        val safeDailySpend = if (isCurrent && daysLeft > 0 && capAnchor > 0.0) {
            ((capAnchor - totalSpent - unpaidFixedTotal) / daysLeft).coerceAtLeast(0.0)
        } else null

        val catKeys = (monthEntries.map { it.category } + categoryBudgets.keys).distinct()
        val categoryRows = catKeys.map { cat ->
            val rows = monthEntries.filter { it.category.equals(cat, ignoreCase = true) }
            val sum = rows.sumOf { it.amount }
            val budget = categoryBudgets[cat] ?: 0.0
            val share = if (totalSpent > 0.0) (sum / totalSpent) * 100.0 else 0.0
            MonthCategoryRow(cat, sum, budget, rows.size, share)
        }.filter { it.spent > 0.0 || it.budget > 0.0 }
            .sortedWith(compareByDescending<MonthCategoryRow> { it.spent }.thenByDescending { it.budget })

        val byDay = monthEntries.groupBy { it.date.substring(8, 10).toIntOrNull() ?: 1 }
        val dailyTotals = (1..maxDay).map { d ->
            d to (byDay[d]?.sumOf { it.amount } ?: 0.0)
        }

        return MonthMoneySnapshot(
            monthKey = monthKey,
            monthLabel = formatMonthTitle(monthKey),
            shortLabel = formatMonthShort(monthKey),
            isCurrentMonth = isCurrent,
            entries = monthEntries,
            totalSpent = totalSpent,
            fixedBillsTotal = fixedBillsTotal,
            paidFixedCount = paidFixedCount,
            totalFixedCount = billStatuses.size,
            unpaidFixedTotal = unpaidFixedTotal,
            flexibleSpent = flexibleSpent,
            monthlyBudget = monthlyBudget,
            monthlyIncome = monthlyIncome,
            remainingBudget = remainingBudget,
            safeDailySpend = safeDailySpend,
            daysLeft = daysLeft,
            billStatuses = billStatuses,
            categoryRows = categoryRows,
            dailyTotals = dailyTotals
        )
    }

    /**
     * Generates a complete, editable, rupee-accurate Monthly Envelope Auto-Plan:
     * 1. Reserves 100% of tracked recurring EMIs/bills first
     * 2. Reserves Target Savings % (if income is known)
     * 3. Allocates Essentials vs Flexible Wants based on actual multi-month averages
     */
    fun autoPlanMonth(
        allExpenses: List<ExpenseItem>,
        recurringBills: List<RecurringBillItem>,
        monthlyIncome: Double,
        targetSavingsPct: Int,
        monthKey: String
    ): MonthlyAutoPlan {
        val valid = allExpenses.filter { it.amount.isFinite() && it.amount > 0.0 && it.date.length >= 7 }
        val months = valid.map { it.date.substring(0, 7) }.distinct().size.coerceAtLeast(1)
        val avgByCat = valid.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } / months }
        val fixedByCat = recurringBills.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount.coerceAtLeast(0.0) } }
        val fixedTotal = recurringBills.sumOf { it.amount.coerceAtLeast(0.0) }

        val historicalAvgTotal = avgByCat.values.sum()
        val safeSavingsPct = targetSavingsPct.coerceIn(0, 60)

        val anchor = when {
            monthlyIncome > 0.0 -> monthlyIncome
            historicalAvgTotal > 0.0 -> maxOf(historicalAvgTotal, fixedTotal)
            fixedTotal > 0.0 -> fixedTotal * 1.4
            else -> 0.0
        }

        val targetSavingsAmt = if (monthlyIncome > 0.0) {
            roundClean(monthlyIncome * (safeSavingsPct / 100.0))
        } else {
            roundClean((anchor - fixedTotal).coerceAtLeast(0.0) * 0.12)
        }

        val spendableBudget = (anchor - targetSavingsAmt).coerceAtLeast(fixedTotal)
        val flexiblePool = (spendableBudget - fixedTotal).coerceAtLeast(0.0)

        val activeCats = (avgByCat.keys + fixedByCat.keys).distinct()
            .ifEmpty { listOf("Food", "Bills", "Fuel", "Shopping") }

        val variableWeights = activeCats.associateWith { cat ->
            val avg = avgByCat[cat] ?: 0.0
            val fixed = fixedByCat[cat] ?: 0.0
            (avg - fixed).coerceAtLeast(0.0)
        }
        val weightSum = variableWeights.values.sum()

        val envelopes = activeCats.map { cat ->
            val fixed = fixedByCat[cat] ?: 0.0
            val avg = avgByCat[cat] ?: 0.0
            val essential = cat in ESSENTIAL_CATS
            val varShare = if (weightSum > 0.0) {
                flexiblePool * ((variableWeights[cat] ?: 0.0) / weightSum)
            } else {
                flexiblePool / activeCats.size.coerceAtLeast(1)
            }
            val suggested = roundClean(fixed + varShare).coerceAtLeast(roundClean(fixed))
            val reason = when {
                fixed > 0.0 && suggested > fixed -> "Includes ${fixed.toInt()} fixed EMI/bills + variable buffer"
                fixed > 0.0 -> "Exact tracked EMI/bill reserve"
                !essential && avg > suggested * 1.05 -> "Trimmed ${(((avg - suggested) / avg) * 100.0).roundToInt()}% to hit ${safeSavingsPct}% savings"
                essential -> "Essential living spend"
                else -> "Based on your ${months}-mo history"
            }
            PlannedEnvelope(
                category = cat,
                suggestedLimit = suggested,
                avgSpend = avg,
                fixedReserved = fixed,
                isEssential = essential,
                reason = reason
            )
        }.sortedWith(compareByDescending<PlannedEnvelope> { it.fixedReserved > 0.0 }.thenByDescending { it.suggestedLimit })

        val recTotal = roundClean(envelopes.sumOf { it.suggestedLimit })
        val essTotal = envelopes.filter { it.isEssential }.sumOf { it.suggestedLimit }
        val flexTotal = envelopes.filter { !it.isEssential }.sumOf { it.suggestedLimit }
        val daysInMonth = parseMonthCal(monthKey).getActualMaximum(Calendar.DAY_OF_MONTH)
        val safeDailyFlex = if (daysInMonth > 0) ((recTotal - fixedTotal).coerceAtLeast(0.0) / daysInMonth) else 0.0

        val headline = when {
            anchor <= 0.0 -> "Add income, bills, or import a statement to generate your auto-plan."
            monthlyIncome > 0.0 -> "Reserves ${fixedTotal.roundToInt()} fixed & ${targetSavingsAmt.roundToInt()} savings (${safeSavingsPct}%)."
            else -> "Smart cap built from $months mo of spends & ${fixedTotal.roundToInt()} fixed EMIs."
        }

        return MonthlyAutoPlan(
            monthKey = monthKey,
            anchorIncomeOrBudget = anchor,
            targetSavingsPct = safeSavingsPct,
            targetSavingsAmount = targetSavingsAmt,
            fixedReservedTotal = fixedTotal,
            essentialsTotal = essTotal,
            flexibleTotal = flexTotal,
            recommendedBudgetTotal = recTotal,
            safeDailyFlexible = safeDailyFlex,
            headline = headline,
            envelopes = envelopes
        )
    }
}
