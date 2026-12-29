package com.photoai.prioritymode.v9

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport
import java.util.Locale

fun formatCurrency(amount: Double, symbol: String, hidden: Boolean): String {
    if (hidden) return "$symbol••••"
    val body = if (amount == amount.toLong().toDouble()) String.format(Locale.getDefault(), "%,d", amount.toLong())
    else String.format(Locale.getDefault(), "%,.2f", amount)
    return "$symbol$body"
}

/**
 * Top-level V11 Money tab:
 * - Segmented view: Overview | AI Coach | Ledger
 * - Localized on-device AI analysis for CRED, GPay, PhonePe, Excel (.xlsx), CSV & PDF statements
 * - Hide balances privacy toggle + custom currency symbol
 * - Monthly budget bar with "left this month" readout
 * - Upcoming recurring bills strip with 1-tap "Mark Paid" & clickable "Manage ›"
 * - 7-day & 6-month trend charts + per-category budget bars + searchable full ledger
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
    onOpenPasteStatement: () -> Unit,
    onOpenIncomeSheet: () -> Unit,
    onOpenRecurringCheckIn: () -> Unit,
    autoPromptAllowed: Boolean,
    onMarkAutoPrompted: () -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    val sym = cfg.safeCurrency
    val hide = cfg.hideBalances
    val s = snap.expenseSummary

    var moneySubTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = AI Coach, 2 = Ledger
    var catFilter by remember { mutableStateOf("All") }
    var chartTab by remember { mutableIntStateOf(0) } // 0 = 7 days, 1 = 6 months
    var query by remember { mutableStateOf("") }
    var aiQuestion by remember { mutableStateOf("") }
    var aiAnswer by remember { mutableStateOf("") }

    val currentBudgetsMap = remember(snap.monthlyBudgetLimit, snap.categoryBudgets) {
        buildMap {
            if (snap.monthlyBudgetLimit > 0.0) put("MONTHLY_TOTAL", snap.monthlyBudgetLimit)
            putAll(snap.categoryBudgets)
        }
    }

    val aiReport = remember(snap.expenses, snap.learnedMerchantCats, currentBudgetsMap, sym, snap.monthlyIncome, snap.dataVersion) {
        LocalExpenseAI.analyze(snap.expenses, snap.learnedMerchantCats, currentBudgetsMap, sym, monthlyIncome = snap.monthlyIncome)
    }

    val trackedBillKeys = remember(snap.recurringBills) {
        snap.recurringBills.map { LocalExpenseAI.normalizeMerchant(it.title).lowercase(Locale.US) }.toSet()
    }
    val existingBillTitles = remember(snap.recurringBills) {
        snap.recurringBills.map { it.title }.toSet()
    }
    val untrackedDetectedCount = remember(aiReport.recurringSpends, existingBillTitles) {
        RecurringCheckInLogic.filterUntrackedDetected(aiReport.recurringSpends, existingBillTitles).size
    }

    androidx.compose.runtime.LaunchedEffect(autoPromptAllowed, untrackedDetectedCount, snap.recurringCheckInLastMonth, snap.recurringCheckInSnoozeUntil) {
        if (!autoPromptAllowed) return@LaunchedEffect
        val curMonth = java.text.SimpleDateFormat("yyyy-MM", Locale.US).format(java.util.Date())
        val shouldAsk = RecurringCheckInLogic.shouldAutoPrompt(
            lastCompletedMonth = snap.recurringCheckInLastMonth,
            snoozeUntilMillis = snap.recurringCheckInSnoozeUntil,
            currentMonth = curMonth,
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
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("MONEY & LOCAL AI", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
                    Text("Money", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        onClick = onToggleHideBalances
                    ) {
                        Box(Modifier.padding(9.dp)) {
                            Icon(
                                if (hide) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Hide balances",
                                tint = c.text,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.accent,
                        onClick = onAddExpense
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = c.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Log", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.onAccent)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(listOf("Overview", "AI Coach", "Ledger"), moneySubTab) { moneySubTab = it }
        }

        when (moneySubTab) {
            1 -> {
                moneyAiCoachItems(
                    snap = snap,
                    actions = actions,
                    report = aiReport,
                    currencySymbol = sym,
                    hideBalances = hide,
                    onOpenPasteSheet = onOpenPasteStatement,
                    onOpenIncomeSheet = onOpenIncomeSheet,
                    aiQuestion = aiQuestion,
                    onAiQuestionChange = { aiQuestion = it },
                    aiAnswer = aiAnswer,
                    onAskQuestion = { q ->
                        aiAnswer = LocalExpenseAI.answerQuestion(q, aiReport, sym)
                    },
                    trackedBillKeys = trackedBillKeys,
                    onTrackRecurring = { rec ->
                        actions.onAddRecurringBill(
                            rec.merchant,
                            rec.averageAmount,
                            rec.category,
                            rec.suggestedDayOfMonth.coerceIn(1, 28)
                        )
                    },
                    onApplyAllBudgets = {
                        val map = aiReport.categoryInsights.associate { it.category to it.suggestedLimit }
                        actions.onApplyAiBudgets(aiReport.recommendedTotalBudget, map)
                    }
                )
            }
            2 -> {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search transactions…", fontSize = 13.sp, color = c.muted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.muted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.border,
                            focusedTextColor = c.text,
                            unfocusedTextColor = c.text
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf("All") + MoneySupport.CATEGORIES).forEach { cat ->
                            val active = catFilter == cat
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) c.accent else c.surface,
                                border = BorderStroke(1.dp, if (active) c.accent else c.border),
                                onClick = { catFilter = cat }
                            ) {
                                Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                            }
                        }
                    }
                }

                val shown = snap.expenses.filter { e ->
                    (catFilter == "All" || e.category.equals(catFilter, ignoreCase = true)) &&
                        (query.isBlank() || e.title.contains(query, ignoreCase = true) || e.category.contains(query, ignoreCase = true) || e.date.contains(query, ignoreCase = true))
                }.take(200)

                if (shown.isEmpty()) {
                    item { Text("No matching expenses yet. Tap + Log or upload a PDF/Excel statement.", fontSize = 13.sp, color = c.muted) }
                } else {
                    items(shown) { e ->
                        PmCard(padding = PaddingValues(14.dp), onClick = { onEditExpense(e) }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                    Text("${e.category} · ${e.date}", fontSize = 11.sp, color = c.muted)
                                }
                                Text(formatCurrency(e.amount, sym, hide), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                        }
                    }
                }
            }
            else -> {
                // Hero summary card
                item {
                    PmCard(softTint = true, padding = PaddingValues(18.dp)) {
                        Text("THIS MONTH", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                        Text(formatCurrency(s.monthTotal, sym, hide), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Column {
                                Text("Today", fontSize = 11.sp, color = c.muted)
                                Text(formatCurrency(s.todayTotal, sym, hide), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            Column {
                                Text("This Week", fontSize = 11.sp, color = c.muted)
                                Text(formatCurrency(s.weekTotal, sym, hide), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            Column {
                                Text("Entries", fontSize = 11.sp, color = c.muted)
                                Text("${s.monthCount}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                        }
                        if (snap.monthlyBudgetLimit > 0.0) {
                            val left = snap.monthlyBudgetLimit - s.monthTotal
                            val pct = (s.monthTotal / snap.monthlyBudgetLimit).toFloat().coerceIn(0f, 1f)
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    if (left >= 0) "${formatCurrency(left, sym, hide)} left this month"
                                    else "${formatCurrency(-left, sym, hide)} over budget",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (left < 0) c.high else c.accent
                                )
                                Text("${(pct * 100).toInt()}%", fontSize = 11.sp, color = c.muted)
                            }
                            Spacer(Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                color = if (left < 0) c.high else if (pct >= 0.8f) c.medium else c.accent,
                                trackColor = c.border
                            )
                        }
                    }
                }

                // Prominent On-Device Statement Upload Banner
                item {
                    PmCard(
                        padding = PaddingValues(14.dp),
                        onClick = { moneySubTab = 1 }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(shape = RoundedCornerShape(12.dp), color = c.accent.copy(alpha = 0.16f)) {
                                Box(Modifier.padding(10.dp)) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Analyze CRED / GPay Statements", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text(
                                    if (aiReport.totalEntries > 0) "Score ${aiReport.healthScore}/100 · Save ~${formatCurrency(aiReport.potentialMonthlySaving, sym, hide)}/mo"
                                    else "Upload PDF or Excel (.xlsx) · 100% offline AI",
                                    fontSize = 11.sp,
                                    color = c.muted
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = c.accent,
                                onClick = { moneySubTab = 1; actions.onPickStatementFile() }
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.UploadFile, null, tint = c.onAccent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Upload", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.onAccent)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceSoft,
                                border = BorderStroke(1.dp, if (untrackedDetectedCount > 0) c.accent.copy(alpha = 0.55f) else c.border),
                                onClick = onOpenRecurringCheckIn
                            ) {
                                Text(
                                    if (untrackedDetectedCount > 0) "Confirm $untrackedDetectedCount Detected EMI/Bill(s) ›"
                                    else "AI Check-In · Add Monthly EMIs & Bills ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (untrackedDetectedCount > 0) c.accent else c.text,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 2x3 quick action grid
                item {
                    val quick = listOf(
                        "+ Expense" to onAddExpense,
                        "Budgets" to onOpenBudgets,
                        "Recurring" to onOpenRecurring,
                        "Reminders" to actions.onExpenseReminders,
                        "PDF / XLSX" to { moneySubTab = 1; actions.onPickStatementFile() },
                        "Export CSV" to actions.onExportExpensesCsv
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        quick.chunked(3).forEachIndexed { rowIdx, chunk ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chunk.forEachIndexed { idx, (label, fn) ->
                                    val primary = rowIdx == 0 && idx == 0
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (primary) c.accent else c.surface,
                                        border = BorderStroke(1.dp, if (primary) c.accent else c.border),
                                        onClick = fn
                                    ) {
                                        Box(Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (primary) c.onAccent else c.text)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Upcoming Recurring Bills / EMIs with 1-tap Mark Paid
                if (snap.recurringBills.isNotEmpty()) {
                    item {
                        PmCard(padding = PaddingValues(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("RECURRING BILLS & EMIS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                                Text(
                                    "Manage ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.accent,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenRecurring() }.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            snap.recurringBills.take(4).forEachIndexed { idx, bill ->
                                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(bill.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        Text("Day ${bill.dayOfMonth} · ${bill.category} · ${formatCurrency(bill.amount, sym, hide)}", fontSize = 11.sp, color = c.muted)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = c.accent.copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, c.accent.copy(alpha = 0.45f)),
                                        onClick = { actions.onMarkBillPaid(bill) }
                                    ) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = c.accent, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Paid", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 7-day / 6-month trend bars
                item {
                    val series = if (chartTab == 0) snap.expenseLast7Days else snap.expenseLast6Months
                    val maxVal = (series.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
                    PmCard(padding = PaddingValues(16.dp)) {
                        SegmentedTabs(listOf("Last 7 Days", "Last 6 Months"), chartTab) { chartTab = it }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().height(112.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            series.forEach { (label, valAmt) ->
                                val frac = (valAmt / maxVal).toFloat().coerceIn(0.06f, 1f)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text(
                                        if (hide || valAmt == 0.0) "" else "${valAmt.toInt()}",
                                        fontSize = 9.sp,
                                        color = c.muted
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height((72 * frac).dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (valAmt > 0) c.accent else c.border)
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(label, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = c.muted)
                                }
                            }
                        }
                    }
                }

                // Per-category breakdown & budget bars
                if (s.categoryTotals.isNotEmpty() || snap.categoryBudgets.isNotEmpty()) {
                    item {
                        val keys = (s.categoryTotals.keys + snap.categoryBudgets.keys).distinct()
                        val maxCat = (s.categoryTotals.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                        PmCard(padding = PaddingValues(16.dp)) {
                            Text("CATEGORIES & BUDGETS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                            Spacer(Modifier.height(8.dp))
                            keys.sortedByDescending { s.categoryTotals[it] ?: 0.0 }.take(6).forEach { cat ->
                                val spent = s.categoryTotals[cat] ?: 0.0
                                val limit = snap.categoryBudgets[cat] ?: 0.0
                                val denom = if (limit > 0) limit else maxCat
                                val pct = (spent / denom).toFloat().coerceIn(0f, 1f)
                                val barColor = when {
                                    limit > 0 && spent > limit -> c.high
                                    limit > 0 && spent >= limit * 0.8 -> c.medium
                                    else -> c.accent
                                }
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cat, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.text)
                                    Text(
                                        if (limit > 0) "${formatCurrency(spent, sym, hide)} / ${formatCurrency(limit, sym, hide)}"
                                        else formatCurrency(spent, sym, hide),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (limit > 0 && spent > limit) c.high else c.text
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                    color = barColor,
                                    trackColor = c.border
                                )
                                Spacer(Modifier.height(5.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
