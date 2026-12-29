package com.photoai.prioritymode.v9

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatCurrency(amount: Double, symbol: String, hidden: Boolean): String {
    if (hidden) return "$symbol••••"
    val body = if (amount == amount.toLong().toDouble()) String.format(Locale.getDefault(), "%,d", amount.toLong())
    else String.format(Locale.getDefault(), "%,.2f", amount)
    return "$symbol$body"
}

private fun friendlyDateHeader(dateIso: String): String {
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso) ?: return dateIso
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(parsed)
    } catch (_: Exception) {
        dateIso
    }
}

/**
 * V13 Simplified, Sophisticated & Accurate Money Studio:
 * - Single Month Switcher (`‹ December 2026 ›`) driving EVERY number identically across all 3 views
 * - 3 crisp segments: Overview | Auto-Plan | History
 * - Overview: ONLY 4 calm modules (Hero Balance w/ daily sparkbar, tappable Categories, editable Fixed EMIs w/ Paid status, AI Pulse)
 * - Auto-Plan: 1-tap AI Envelope Auto-Planner with inline editable caps (-/+ ₹500), anomaly/control checklist, & offline Q&A
 * - History: Date-grouped, searchable, sortable, dynamically subtotaled, fully editable transaction ledger
 */
@Composable
fun MoneyTabScreen(
    snap: V9Snapshot,
    actions: V9Actions,
    onToggleHideBalances: () -> Unit,
    onAddExpense: () -> Unit,
    onEditExpense: (ExpenseItem) -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRecurring: () -> Unit,
    onEditRecurringBill: (RecurringBillItem?) -> Unit,
    onOpenPasteStatement: () -> Unit,
    onOpenIncomeSheet: () -> Unit,
    onOpenRecurringCheckIn: () -> Unit,
    autoPromptAllowed: Boolean,
    onMarkAutoPrompted: () -> Unit,
    onOpenIncomeLedger: () -> Unit = onOpenIncomeSheet,
    onOpenSavingsGoals: () -> Unit = {},
    onOpenMerchantRules: () -> Unit = {}
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    val sym = cfg.safeCurrency
    val hide = cfg.hideBalances

    val curMonthKey = remember { MoneyPlanner.currentMonthKey() }
    var selectedMonth by remember { mutableStateOf(curMonthKey) }
    var subTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Auto-Plan, 2 = History
    var catFilter by remember { mutableStateOf("All") }
    var sortMode by remember { mutableIntStateOf(0) } // 0 = Newest, 1 = Highest, 2 = Lowest
    var query by remember { mutableStateOf("") }
    var targetSavingsPct by remember { mutableIntStateOf(20) }
    var aiQuestion by remember { mutableStateOf("") }
    var aiAnswer by remember { mutableStateOf("") }

    val effectiveIncome = remember(snap.incomeEntries, snap.monthlyIncome, selectedMonth, snap.dataVersion) {
        V14MoneyEngines.effectiveIncomeForMonth(snap.incomeEntries, selectedMonth, snap.monthlyIncome)
    }

    val monthlyGoalTarget = remember(snap.savingsGoals, selectedMonth, snap.dataVersion) {
        V14MoneyEngines.totalMonthlyGoalTarget(snap.savingsGoals, selectedMonth)
    }

    val cashflowTrend = remember(snap.expenses, snap.incomeEntries, snap.monthlyIncome, selectedMonth, snap.dataVersion) {
        V14MoneyEngines.buildCashflowTrend(snap.expenses, snap.incomeEntries, snap.monthlyIncome, selectedMonth, 6)
    }

    val topDrift = remember(snap.expenses, selectedMonth, snap.dataVersion) {
        V14MoneyEngines.buildCategoryDrift(snap.expenses, selectedMonth).firstOrNull { it.previousSpent > 0.0 }
    }

    val monthSnap = remember(
        snap.expenses, snap.recurringBills, snap.monthlyBudgetLimit,
        snap.categoryBudgets, effectiveIncome, selectedMonth, snap.dataVersion
    ) {
        MoneyPlanner.buildMonthSnapshot(
            allExpenses = snap.expenses,
            recurringBills = snap.recurringBills,
            monthlyBudget = snap.monthlyBudgetLimit,
            categoryBudgets = snap.categoryBudgets,
            monthlyIncome = effectiveIncome,
            monthKey = selectedMonth
        )
    }

    val currentBudgetsMap = remember(snap.monthlyBudgetLimit, snap.categoryBudgets) {
        buildMap {
            if (snap.monthlyBudgetLimit > 0.0) put("MONTHLY_TOTAL", snap.monthlyBudgetLimit)
            putAll(snap.categoryBudgets)
        }
    }

    val aiReport = remember(snap.expenses, snap.learnedMerchantCats, currentBudgetsMap, sym, effectiveIncome, snap.dataVersion) {
        LocalExpenseAI.analyze(snap.expenses, snap.learnedMerchantCats, currentBudgetsMap, sym, monthlyIncome = effectiveIncome)
    }

    val autoPlan = remember(snap.expenses, snap.recurringBills, effectiveIncome, targetSavingsPct, selectedMonth, snap.dataVersion) {
        MoneyPlanner.autoPlanMonth(snap.expenses, snap.recurringBills, effectiveIncome, targetSavingsPct, selectedMonth)
    }

    // Editable envelope overrides for 1-tap Auto-Plan customization
    val envelopeOverrides = remember(autoPlan) {
        mutableStateMapOf<String, Double>().apply {
            autoPlan.envelopes.forEach { put(it.category, it.suggestedLimit) }
        }
    }

    val existingBillTitles = remember(snap.recurringBills) { snap.recurringBills.map { it.title }.toSet() }
    val untrackedDetectedCount = remember(aiReport.recurringSpends, existingBillTitles) {
        RecurringCheckInLogic.filterUntrackedDetected(aiReport.recurringSpends, existingBillTitles).size
    }

    LaunchedEffect(autoPromptAllowed, untrackedDetectedCount, snap.recurringCheckInLastMonth, snap.recurringCheckInSnoozeUntil) {
        if (!autoPromptAllowed) return@LaunchedEffect
        val shouldAsk = RecurringCheckInLogic.shouldAutoPrompt(
            lastCompletedMonth = snap.recurringCheckInLastMonth,
            snoozeUntilMillis = snap.recurringCheckInSnoozeUntil,
            currentMonth = SimpleDateFormat("yyyy-MM", Locale.US).format(Date()),
            nowMillis = System.currentTimeMillis(),
            hasUntrackedDetected = untrackedDetectedCount > 0
        )
        if (shouldAsk) {
            onMarkAutoPrompted()
            onOpenRecurringCheckIn()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimal Sticky-Feel Header + Month Switcher + Segmented Control
        item(key = "money_hdr") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("MONEY", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
                    Text("Finances", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = c.surface, border = BorderStroke(1.dp, c.border), onClick = onToggleHideBalances) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Icon(if (hide) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Privacy", tint = c.text, modifier = Modifier.size(17.dp))
                        }
                    }
                    Surface(shape = CircleShape, color = c.surface, border = BorderStroke(1.dp, c.border), onClick = { actions.onPickStatementFile() }) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            if (snap.statementBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                            else Icon(Icons.Rounded.UploadFile, "Upload PDF/Excel", tint = c.accent, modifier = Modifier.size(17.dp))
                        }
                    }
                    Surface(shape = RoundedCornerShape(999.dp), color = c.accent, onClick = onAddExpense) {
                        Row(Modifier.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Add, null, tint = c.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Log", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.onAccent)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Unified Month Switcher driving ALL views identically
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { selectedMonth = MoneyPlanner.shiftMonth(selectedMonth, -1) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, "Previous month", tint = c.text)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(monthSnap.monthLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                        if (selectedMonth != curMonthKey) {
                            Surface(shape = RoundedCornerShape(999.dp), color = c.accent.copy(alpha = 0.15f), onClick = { selectedMonth = curMonthKey }) {
                                Text("Now", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                    }
                    IconButton(onClick = { selectedMonth = MoneyPlanner.shiftMonth(selectedMonth, 1) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronRight, "Next month", tint = c.text)
                    }
                }
            }

            if (!snap.statementError.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.high.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.high.copy(alpha = 0.4f)),
                    onClick = actions.onClearStatementError
                ) {
                    Text(
                        "${snap.statementError} (tap to dismiss)",
                        fontSize = 11.sp,
                        color = if (c.isDark) Color.White else c.high,
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SegmentedTabs(listOf("Overview", "Auto-Plan", "History"), subTab) { subTab = it }
        }

        when (subTab) {
            // =========================================================================
            // 1. OVERVIEW — Calm, Crisp, Accurate (4 clean modules)
            // =========================================================================
            0 -> {
                item(key = "ov_hero") {
                    PmCard(softTint = true, padding = PaddingValues(18.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column {
                                Text("SPENT · ${monthSnap.shortLabel.uppercase(Locale.US)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.muted)
                                Text(formatCurrency(monthSnap.totalSpent, sym, hide), fontSize = 36.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            if (monthSnap.safeDailySpend != null) {
                                Surface(shape = RoundedCornerShape(12.dp), color = c.accent.copy(alpha = 0.15f)) {
                                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.End) {
                                        Text("SAFE / DAY", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                        Text(formatCurrency(monthSnap.safeDailySpend, sym, hide), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                    }
                                }
                            }
                        }

                        if (monthSnap.remainingBudget != null) {
                            val anchor = if (monthSnap.monthlyBudget > 0.0) monthSnap.monthlyBudget else monthSnap.monthlyIncome
                            val pct = (monthSnap.totalSpent / anchor.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                            val rem = monthSnap.remainingBudget
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    if (rem >= 0.0) "${formatCurrency(rem, sym, hide)} left of ${formatCurrency(anchor, sym, hide)}"
                                    else "${formatCurrency(-rem, sym, hide)} over ${formatCurrency(anchor, sym, hide)}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (rem < 0.0) c.high else c.text
                                )
                                Text("${(pct * 100).roundToInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.muted)
                            }
                            Spacer(Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                color = if (rem < 0.0) c.high else if (pct >= 0.85f) c.medium else c.accent,
                                trackColor = c.border
                            )
                        }

                        // Subtle daily rhythm sparkbar inside hero card
                        val maxDaily = (monthSnap.dailyTotals.maxOfOrNull { it.second } ?: 0.0)
                        if (maxDaily > 0.0) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().height(26.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                monthSnap.dailyTotals.forEach { (_, amt) ->
                                    val frac = if (amt > 0.0) (amt / maxDaily).toFloat().coerceIn(0.14f, 1f) else 0.08f
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height((24 * frac).dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (amt > 0.0) c.accent.copy(alpha = 0.85f) else c.border.copy(alpha = 0.55f))
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.55f)))
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Fixed EMIs", fontSize = 10.sp, color = c.muted)
                                Text(formatCurrency(monthSnap.fixedBillsTotal, sym, hide), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Flexible", fontSize = 10.sp, color = c.muted)
                                Text(formatCurrency(monthSnap.flexibleSpent, sym, hide), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Entries", fontSize = 10.sp, color = c.muted)
                                Text("${monthSnap.entries.size}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                        }
                    }
                }

                // 2. Categories (tappable -> jumps to History filtered to that category!)
                item(key = "ov_cats") {
                    PmCard(padding = PaddingValues(15.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("CATEGORIES", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                            Text(
                                "Edit caps ›",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenBudgets() }.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (monthSnap.categoryRows.isEmpty()) {
                            Text("No spends recorded in ${monthSnap.shortLabel}. Tap + Log or Upload PDF/Excel.", fontSize = 12.5.sp, color = c.muted)
                        } else {
                            val maxSpent = (monthSnap.categoryRows.maxOfOrNull { it.spent } ?: 1.0).coerceAtLeast(1.0)
                            monthSnap.categoryRows.take(7).forEachIndexed { idx, row ->
                                if (idx > 0) Spacer(Modifier.height(9.dp))
                                val denom = if (row.budget > 0.0) row.budget else maxSpent
                                val pct = (row.spent / denom).toFloat().coerceIn(0f, 1f)
                                val barColor = when {
                                    row.budget > 0.0 && row.spent > row.budget -> c.high
                                    row.budget > 0.0 && row.spent >= row.budget * 0.85 -> c.medium
                                    else -> c.accent
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            catFilter = row.category
                                            subTab = 2
                                        }
                                        .padding(vertical = 2.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(row.category, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                            Text("${row.count} · ${row.sharePct.roundToInt()}%", fontSize = 10.sp, color = c.muted)
                                        }
                                        Text(
                                            if (row.budget > 0.0) "${formatCurrency(row.spent, sym, hide)} / ${formatCurrency(row.budget, sym, hide)}"
                                            else formatCurrency(row.spent, sym, hide),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (row.budget > 0.0 && row.spent > row.budget) c.high else c.text
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                        color = barColor,
                                        trackColor = c.border
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Fixed EMIs & Bills (unpaid first, tap row to edit, 1-tap Paid)
                item(key = "ov_bills") {
                    PmCard(padding = PaddingValues(15.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("FIXED EMIS & BILLS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                                if (monthSnap.totalFixedCount > 0) {
                                    Text(
                                        "${monthSnap.paidFixedCount} of ${monthSnap.totalFixedCount} paid · ${formatCurrency(monthSnap.unpaidFixedTotal, sym, hide)} left",
                                        fontSize = 11.sp,
                                        color = c.muted
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (untrackedDetectedCount > 0) c.accent.copy(alpha = 0.16f) else c.surfaceSoft,
                                    border = BorderStroke(1.dp, if (untrackedDetectedCount > 0) c.accent.copy(alpha = 0.5f) else c.border),
                                    onClick = onOpenRecurringCheckIn
                                ) {
                                    Text(
                                        if (untrackedDetectedCount > 0) "Confirm ($untrackedDetectedCount)" else "Check-In",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (untrackedDetectedCount > 0) c.accent else c.text,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = c.surfaceSoft,
                                    border = BorderStroke(1.dp, c.border),
                                    onClick = { onEditRecurringBill(null) }
                                ) {
                                    Text("+ Add", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (monthSnap.billStatuses.isEmpty()) {
                            Text(
                                "No EMIs or fixed bills added yet. Tap Check-In to pick your monthly bills in seconds.",
                                fontSize = 12.sp,
                                color = c.muted
                            )
                        } else {
                            monthSnap.billStatuses.take(6).forEachIndexed { idx, bs ->
                                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.55f)))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onEditRecurringBill(bs.bill) }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(bs.bill.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (bs.paid) c.muted else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Day ${bs.bill.dayOfMonth} · ${bs.bill.category} · ${formatCurrency(bs.bill.amount, sym, hide)}", fontSize = 11.sp, color = c.muted)
                                    }
                                    if (bs.paid) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF059669), modifier = Modifier.size(15.dp))
                                            Text("Paid", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = c.accent,
                                            onClick = { actions.onMarkBillPaid(bs.bill) }
                                        ) {
                                            Text("Mark Paid", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.onAccent, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                        }
                                    }
                                }
                            }
                            if (monthSnap.billStatuses.size > 6) {
                                Text(
                                    "Manage all ${monthSnap.billStatuses.size} bills ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.accent,
                                    modifier = Modifier.padding(top = 6.dp).clickable { onOpenRecurring() }
                                )
                            }
                        }
                    }
                }

                // 4. Compact AI Pulse Strip (one crisp card, zero clutter)
                item(key = "ov_ai_pulse") {
                    PmCard(padding = PaddingValues(14.dp), onClick = { subTab = 1 }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(48.dp)) {
                                    val s = 5.dp.toPx()
                                    drawArc(c.border, -90f, 360f, false, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round))
                                    drawArc(c.accent, -90f, 360f * (aiReport.healthScore / 100f).coerceIn(0.06f, 1f), false, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round))
                                }
                                Text("${aiReport.healthScore}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("LOCAL AI INSIGHT", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.accent)
                                Text(
                                    aiReport.anomalies.firstOrNull()?.title ?: aiReport.controlTips.firstOrNull()?.title ?: aiReport.verdict,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (aiReport.totalEntries > 0) "Tap Auto-Plan to optimize caps & save ~${formatCurrency(aiReport.potentialMonthlySaving, sym, hide)}/mo"
                                    else "Upload CRED / GPay PDF or Excel to start",
                                    fontSize = 11.sp,
                                    color = c.muted
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
                        }
                    }
                }

                // 5. Compact 6-Month Cashflow Trend (Income vs Spend + MoM Drift)
                if (cashflowTrend.any { it.spent > 0.0 || it.income > 0.0 }) {
                    item(key = "ov_trend") {
                        val maxVal = cashflowTrend.maxOf { maxOf(it.spent, it.income) }.coerceAtLeast(1.0)
                        PmCard(padding = PaddingValues(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("6-MONTH CASHFLOW", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                                if (topDrift != null && topDrift.deltaPct != null) {
                                    val sign = if (topDrift.deltaPct >= 0) "+" else ""
                                    val driftTone = if (topDrift.deltaPct > 10.0) c.high else if (topDrift.deltaPct < -5.0) c.low else c.muted
                                    Text(
                                        "${topDrift.category} $sign${topDrift.deltaPct.toInt()}% MoM",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = driftTone
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth().height(72.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                cashflowTrend.forEach { pt ->
                                    val incFrac = (pt.income / maxVal).toFloat().coerceIn(0f, 1f)
                                    val spFrac = (pt.spent / maxVal).toFloat().coerceIn(0f, 1f)
                                    val isSel = pt.monthKey == selectedMonth
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f).clickable { selectedMonth = pt.monthKey }
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.Bottom,
                                            modifier = Modifier.height(50.dp)
                                        ) {
                                            Box(
                                                Modifier.width(7.dp).height((incFrac * 46f).coerceAtLeast(if (pt.income > 0) 4f else 0f).dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(c.low.copy(alpha = if (isSel) 0.95f else 0.45f))
                                            )
                                            Box(
                                                Modifier.width(7.dp).height((spFrac * 46f).coerceAtLeast(if (pt.spent > 0) 4f else 0f).dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(if (isSel) c.accent else c.muted.copy(alpha = 0.45f))
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            pt.shortLabel,
                                            fontSize = 9.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSel) c.text else c.muted
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(c.low))
                                    Text("Income", fontSize = 10.sp, color = c.muted)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
                                    Text("Spent", fontSize = 10.sp, color = c.muted)
                                }
                            }
                        }
                    }
                }

                // 6. Compact Savings Goals Strip
                item(key = "ov_goals") {
                    val topGoal = snap.savingsGoals.firstOrNull { it.remainingAmount > 0.0 } ?: snap.savingsGoals.firstOrNull()
                    PmCard(padding = PaddingValues(14.dp), onClick = onOpenSavingsGoals) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("SAVINGS GOALS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                                if (topGoal != null) {
                                    Text(
                                        "${topGoal.title} · ${(topGoal.progress * 100).toInt()}%",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.text
                                    )
                                    Text(
                                        "Set aside ${formatCurrency(monthlyGoalTarget, sym, hide)}/mo across ${snap.savingsGoals.size} goal(s)",
                                        fontSize = 11.sp,
                                        color = c.muted
                                    )
                                } else {
                                    Text("Set a savings target", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                    Text("Emergency fund, trip, or big purchase", fontSize = 11.sp, color = c.muted)
                                }
                            }
                            Text(
                                if (topGoal != null) "Manage ›" else "+ Add ›",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                        }
                        if (topGoal != null) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { topGoal.progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                color = c.low,
                                trackColor = c.border,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // 2. AUTO-PLAN — Editable 1-Tap AI Monthly Planner + Clean Insights
            // =========================================================================
            1 -> {
                item(key = "ap_hero") {
                    PmCard(softTint = true, padding = PaddingValues(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(20.dp))
                                Text("AI Monthly Auto-Plan", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                onClick = onOpenIncomeLedger
                            ) {
                                Text(
                                    if (effectiveIncome > 0.0) "Inc ${formatCurrency(effectiveIncome, sym, hide)}" else "+ Income",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(autoPlan.headline, fontSize = 12.sp, color = c.muted)

                        Spacer(Modifier.height(10.dp))
                        Text("TARGET SAVINGS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                        Spacer(Modifier.height(5.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 20, 30, 40).forEach { pct ->
                                val active = targetSavingsPct == pct
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.accent else c.surface,
                                    border = BorderStroke(1.dp, if (active) c.accent else c.border),
                                    onClick = { targetSavingsPct = pct }
                                ) {
                                    Box(Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                        Text("$pct%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) c.onAccent else c.text)
                                    }
                                }
                            }
                        }

                        // 4-Envelope visual bar: Fixed | Essentials | Flexible | Savings
                        val barTotal = (autoPlan.fixedReservedTotal + autoPlan.essentialsTotal + autoPlan.flexibleTotal + autoPlan.targetSavingsAmount).coerceAtLeast(1.0)
                        val fFrac = (autoPlan.fixedReservedTotal / barTotal).toFloat().coerceIn(0f, 1f)
                        val eFrac = ((autoPlan.essentialsTotal - autoPlan.fixedReservedTotal).coerceAtLeast(0.0) / barTotal).toFloat().coerceIn(0f, 1f)
                        val wFrac = (autoPlan.flexibleTotal / barTotal).toFloat().coerceIn(0f, 1f)
                        val sFrac = (autoPlan.targetSavingsAmount / barTotal).toFloat().coerceIn(0f, 1f)

                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(999.dp)).background(c.border)) {
                            if (fFrac > 0.01f) Box(Modifier.weight(fFrac).height(9.dp).background(Color(0xFF0D9488)))
                            if (eFrac > 0.01f) Box(Modifier.weight(eFrac).height(9.dp).background(c.accent))
                            if (wFrac > 0.01f) Box(Modifier.weight(wFrac).height(9.dp).background(c.medium))
                            if (sFrac > 0.01f) Box(Modifier.weight(sFrac).height(9.dp).background(Color(0xFF059669)))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Fixed ${formatCurrency(autoPlan.fixedReservedTotal, sym, hide)}", fontSize = 10.sp, color = Color(0xFF0D9488), fontWeight = FontWeight.SemiBold)
                            Text("Flex ${formatCurrency(autoPlan.flexibleTotal, sym, hide)}", fontSize = 10.sp, color = c.medium, fontWeight = FontWeight.SemiBold)
                            Text("Save ${formatCurrency(autoPlan.targetSavingsAmount, sym, hide)}", fontSize = 10.sp, color = Color(0xFF059669), fontWeight = FontWeight.SemiBold)
                        }

                        if (autoPlan.envelopes.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.5f)))
                            Spacer(Modifier.height(8.dp))
                            autoPlan.envelopes.forEachIndexed { idx, env ->
                                if (idx > 0) Spacer(Modifier.height(7.dp))
                                val editedVal = envelopeOverrides[env.category] ?: env.suggestedLimit
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(env.category, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        Text(env.reason, fontSize = 10.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.border),
                                            onClick = {
                                                val minVal = env.fixedReserved.coerceAtLeast(0.0)
                                                envelopeOverrides[env.category] = (editedVal - 500.0).coerceAtLeast(minVal)
                                            }
                                        ) { Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, null, tint = c.text, modifier = Modifier.size(14.dp)) } }
                                        Text(formatCurrency(editedVal, sym, hide), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text)
                                        Surface(
                                            shape = CircleShape,
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.border),
                                            onClick = { envelopeOverrides[env.category] = editedVal + 500.0 }
                                        ) { Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null, tint = c.text, modifier = Modifier.size(14.dp)) } }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            val plannedTotal = autoPlan.envelopes.sumOf { envelopeOverrides[it.category] ?: it.suggestedLimit }
                            Button(
                                onClick = {
                                    val finalMap = autoPlan.envelopes.associate { it.category to (envelopeOverrides[it.category] ?: it.suggestedLimit) }
                                    actions.onApplyAiBudgets(plannedTotal, finalMap)
                                    subTab = 0
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Plan · ${formatCurrency(plannedTotal, sym, hide)}/mo", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Compact Tools Pill Row
                item(key = "ap_tools") {
                    val lastBatch = snap.importBatches.firstOrNull()
                    val toolPills = buildList {
                        add("Upload PDF/XLSX" to { actions.onPickStatementFile() })
                        add("Paste Text" to onOpenPasteStatement)
                        add("Income Ledger" to onOpenIncomeLedger)
                        add("Savings Goals" to onOpenSavingsGoals)
                        add("AI Rules (${snap.learnedMerchantCats.size})" to onOpenMerchantRules)
                        add("Auto-Tag Other" to { actions.onAutoRecategorizeOther() })
                        add("Check-In EMIs" to onOpenRecurringCheckIn)
                        add("Share Report" to { actions.onShareAiReport(LocalExpenseAI.formatShareSummary(aiReport, sym)) })
                        add("Export CSV" to { actions.onExportExpensesCsv() })
                        add("Export .ics" to { actions.onExportIcsCalendar() })
                        if (lastBatch != null) {
                            add("Undo Import (${lastBatch.addedCount})" to { actions.onUndoLastImport() })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        toolPills.forEach { (label, fn) ->
                            val isUndo = label.startsWith("Undo Import")
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isUndo) c.high.copy(alpha = 0.14f) else c.surface,
                                border = BorderStroke(1.dp, if (isUndo) c.high else c.border),
                                onClick = fn
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isUndo) c.high else c.text,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Anomalies & Double-Charges
                if (aiReport.anomalies.isNotEmpty()) {
                    item(key = "ap_anom_hdr") { SectionLabel("ALERTS & DOUBLE-CHARGES") }
                    itemsIndexed(aiReport.anomalies, key = { idx, a -> "an_${idx}_${a.title}" }) { _, an ->
                        val tone = if (an.isPossibleDuplicate) c.high else c.medium
                        PmCard(padding = PaddingValues(13.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(an.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.weight(1f))
                                Text(formatCurrency(an.amount, sym, hide), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = tone)
                            }
                            Text(an.detail, fontSize = 11.sp, color = c.muted)
                        }
                    }
                }

                // Checkable Control Tips
                if (aiReport.controlTips.isNotEmpty()) {
                    item(key = "ap_tips_hdr") { SectionLabel("HOW TO SAVE MORE") }
                    itemsIndexed(aiReport.controlTips.take(5), key = { idx, t -> "ct_${idx}_${t.title}" }) { _, tip ->
                        val checked = tip.title in snap.aiCheckedGoals
                        PmCard(padding = PaddingValues(12.dp), onClick = { actions.onToggleAiGoal(tip.title) }) {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { actions.onToggleAiGoal(tip.title) },
                                    modifier = Modifier.size(20.dp),
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent)
                                )
                                Column(Modifier.weight(1f)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(tip.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (checked) c.muted else c.text, modifier = Modifier.weight(1f))
                                        if (tip.estimatedMonthlySaving >= 100.0) {
                                            Text("+${formatCurrency(tip.estimatedMonthlySaving, sym, hide)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                        }
                                    }
                                    Text(tip.detail, fontSize = 11.sp, color = c.muted)
                                }
                            }
                        }
                    }
                }

                // Offline AI Q&A
                item(key = "ap_qa") {
                    PmCard(padding = PaddingValues(14.dp)) {
                        Text("ASK YOUR SPENDING AI (OFFLINE)", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = aiQuestion,
                                onValueChange = { aiQuestion = it },
                                placeholder = { Text("Forecast, anomalies, save 5000, Swiggy…", fontSize = 12.sp, color = c.muted) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { aiAnswer = LocalExpenseAI.answerQuestion(aiQuestion, aiReport, sym) }),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                            )
                            Surface(shape = RoundedCornerShape(14.dp), color = c.accent, onClick = { aiAnswer = LocalExpenseAI.answerQuestion(aiQuestion, aiReport, sym) }) {
                                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, "Ask", tint = c.onAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Forecast", "Anomalies", "How to save?", "Subscriptions", "Compare months", "Top merchants").forEach { p ->
                                Surface(shape = RoundedCornerShape(999.dp), color = c.surfaceSoft, border = BorderStroke(1.dp, c.border), onClick = { aiQuestion = p; aiAnswer = LocalExpenseAI.answerQuestion(p, aiReport, sym) }) {
                                    Text(p, fontSize = 11.sp, color = c.text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                        AnimatedVisibility(visible = aiAnswer.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceSoft,
                                border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f))
                            ) {
                                Text(if (hide) "Hidden — tap eye icon to view amounts." else aiAnswer, fontSize = 12.sp, lineHeight = 17.sp, color = c.text, modifier = Modifier.padding(11.dp))
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 3. HISTORY — Date-Grouped, Accurate, Sortable & Fully Editable Ledger
            // =========================================================================
            else -> {
                item(key = "hi_controls") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search ${monthSnap.shortLabel} spends…", fontSize = 13.sp, color = c.muted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.muted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf("All") + MoneySupport.CATEGORIES).forEach { cat ->
                            val active = catFilter == cat
                            Surface(shape = RoundedCornerShape(999.dp), color = if (active) c.accent else c.surface, border = BorderStroke(1.dp, if (active) c.accent else c.border), onClick = { catFilter = cat }) {
                                Text(cat, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                            }
                        }
                    }
                }

                val filtered = monthSnap.entries.filter { e ->
                    (catFilter == "All" || e.category.equals(catFilter, ignoreCase = true)) &&
                        (query.isBlank() || e.title.contains(query, ignoreCase = true) || e.category.contains(query, ignoreCase = true) || e.date.contains(query, ignoreCase = true))
                }
                val sorted = when (sortMode) {
                    1 -> filtered.sortedByDescending { it.amount }
                    2 -> filtered.sortedBy { it.amount }
                    else -> filtered.sortedWith(compareByDescending<ExpenseItem> { it.date }.thenByDescending { it.index })
                }
                val subtotal = filtered.sumOf { it.amount }

                item(key = "hi_summary") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${filtered.size} items · ${formatCurrency(subtotal, sym, hide)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Newest", "High", "Low").forEachIndexed { idx, lbl ->
                                val active = sortMode == idx
                                Surface(shape = RoundedCornerShape(999.dp), color = if (active) c.surfaceSoft else Color.Transparent, border = if (active) BorderStroke(1.dp, c.accent.copy(alpha = 0.5f)) else null, onClick = { sortMode = idx }) {
                                    Text(lbl, fontSize = 10.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = if (active) c.accent else c.muted, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }

                if (sorted.isEmpty()) {
                    item(key = "hi_empty") {
                        PmCard(padding = PaddingValues(18.dp)) {
                            Text("No transactions match in ${monthSnap.shortLabel}.", fontSize = 13.sp, color = c.muted)
                        }
                    }
                } else if (sortMode == 0) {
                    val grouped = sorted.groupBy { it.date }
                    grouped.forEach { (dateIso, dayItems) ->
                        item(key = "grp_$dateIso") {
                            val daySum = dayItems.sumOf { it.amount }
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(friendlyDateHeader(dateIso).uppercase(Locale.US), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                                Text(formatCurrency(daySum, sym, hide), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.muted)
                            }
                            Spacer(Modifier.height(4.dp))
                            PmCard(padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                                dayItems.forEachIndexed { idx, e ->
                                    if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.55f)))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onEditExpense(e) }.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(e.category, fontSize = 11.sp, color = c.muted)
                                        }
                                        Text(formatCurrency(e.amount, sym, hide), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(sorted.take(250), key = { "${it.index}_${it.date}_${it.amount}" }) { e ->
                        PmCard(padding = PaddingValues(13.dp), onClick = { onEditExpense(e) }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${e.category} · ${e.date}", fontSize = 11.sp, color = c.muted)
                                }
                                Text(formatCurrency(e.amount, sym, hide), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                        }
                    }
                }
            }
        }
    }
}
