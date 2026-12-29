package com.photoai.prioritymode.v9

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport
import com.photoai.prioritymode.Store
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeLedgerSheet(
    monthKey: String,
    entries: List<IncomeEntry>,
    fallbackFlatIncome: Double,
    currencySymbol: String,
    onSaveEntry: (id: Long?, title: String, amount: Double, source: String, dateIso: String, note: String) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onEditFlatIncome: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val monthEntries = remember(entries, monthKey) { V14MoneyEngines.incomeEntriesForMonth(entries, monthKey) }
    val effectiveTotal = remember(entries, monthKey, fallbackFlatIncome) {
        V14MoneyEngines.effectiveIncomeForMonth(entries, monthKey, fallbackFlatIncome)
    }

    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("Salary") }
    var dateIso by remember {
        mutableStateOf(
            if (monthKey == MoneyPlanner.currentMonthKey()) Store.today() else "$monthKey-01"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Income & Credits", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(
                        "${MoneyPlanner.formatMonthTitle(monthKey)} · Total $currencySymbol${String.format(Locale.US, "%,.0f", effectiveTotal)}",
                        fontSize = 12.sp, color = c.muted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.muted)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceSoft)
                    .border(1.dp, c.border, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (monthEntries.isNotEmpty()) "Using logged entries for this month"
                        else "Using flat baseline ($currencySymbol${String.format(Locale.US, "%,.0f", fallbackFlatIncome)})",
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text
                    )
                    Text(
                        "Add salary, freelance, refunds, or reimbursements below.",
                        fontSize = 11.sp, color = c.muted
                    )
                }
                Text(
                    "Baseline ›",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent,
                    modifier = Modifier.clickable { onDismiss(); onEditFlatIncome() }.padding(start = 8.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("ADD INCOME ENTRY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.muted)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Label (e.g. Salary)") },
                    singleLine = true,
                    modifier = Modifier.weight(1.35f)
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Amount ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V14MoneyEngines.INCOME_SOURCES.forEach { src ->
                    val sel = src == source
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) c.accent.copy(alpha = 0.16f) else c.surfaceSoft)
                            .border(1.dp, if (sel) c.accent else c.border, RoundedCornerShape(999.dp))
                            .clickable { source = src }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(src, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) c.accent else c.muted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val amt = amount.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onSaveEntry(null, title.ifBlank { source }, amt, source, dateIso, "")
                            title = ""
                            amount = ""
                        }
                    },
                    enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontWeight = FontWeight.SemiBold)
                }
            }

            if (monthEntries.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("THIS MONTH (${monthEntries.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.muted)
                Spacer(Modifier.height(6.dp))
                monthEntries.forEach { e ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceSoft)
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${e.source} · ${e.dateIso}", fontSize = 11.sp, color = c.muted)
                        }
                        Text(
                            "+$currencySymbol${String.format(Locale.US, "%,.0f", e.amount)}",
                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.low
                        )
                        IconButton(onClick = { onDeleteEntry(e.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalsSheet(
    goals: List<SavingsGoal>,
    currentMonthKey: String,
    currencySymbol: String,
    onSaveGoal: (id: Long?, title: String, targetAmount: Double, savedAmount: Double, targetMonth: String) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onAddContribution: (goalId: Long, amount: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalMonthlyNeeded = remember(goals, currentMonthKey) {
        V14MoneyEngines.totalMonthlyGoalTarget(goals, currentMonthKey)
    }

    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf("0") }
    var targetMonth by remember { mutableStateOf(MoneyPlanner.shiftMonth(currentMonthKey, 6)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Savings Goals", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(
                        "Monthly set-aside: $currencySymbol${String.format(Locale.US, "%,.0f", totalMonthlyNeeded)}/mo",
                        fontSize = 12.sp, color = c.muted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.muted)
                }
            }

            Spacer(Modifier.height(10.dp))
            goals.forEach { g ->
                val perMo = V14MoneyEngines.monthlyContributionNeeded(g, currentMonthKey)
                val pct = (g.progress * 100f).toInt()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceSoft)
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(
                                "$currencySymbol${String.format(Locale.US, "%,.0f", g.savedAmount)} of $currencySymbol${String.format(Locale.US, "%,.0f", g.targetAmount)} · Target ${MoneyPlanner.formatMonthShort(g.targetMonth)}",
                                fontSize = 11.sp, color = c.muted
                            )
                        }
                        Text("$pct%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (pct >= 100) c.low else c.accent)
                        IconButton(onClick = { onDeleteGoal(g.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.muted, modifier = Modifier.size(17.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { g.progress },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                        color = if (pct >= 100) c.low else c.accent,
                        trackColor = c.surface,
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (perMo > 0.0) "Need $currencySymbol${String.format(Locale.US, "%,.0f", perMo)}/mo"
                            else "Goal reached!",
                            fontSize = 11.sp,
                            color = if (perMo > 0.0) c.muted else c.low,
                            modifier = Modifier.weight(1f)
                        )
                        listOf(500.0 to "+500", 1000.0 to "+1K", 5000.0 to "+5K").forEach { (amt, lbl) ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.accent.copy(alpha = 0.12f))
                                    .clickable { onAddContribution(g.id, amt) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("NEW GOAL / SINKING FUND", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.muted)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Goal name (e.g. Emergency Fund, Trip)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Target ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = saved,
                    onValueChange = { saved = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Saved so far") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = targetMonth,
                    onValueChange = { targetMonth = it.take(7) },
                    label = { Text("Target (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val t = target.toDoubleOrNull() ?: 0.0
                        val s = saved.toDoubleOrNull() ?: 0.0
                        if (title.isNotBlank() && t > 0.0) {
                            onSaveGoal(null, title.trim(), t, s, targetMonth.trim())
                            title = ""
                            target = ""
                            saved = "0"
                        }
                    },
                    enabled = title.isNotBlank() && (target.toDoubleOrNull() ?: 0.0) > 0.0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Create", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantRulesSheet(
    rules: Map<String, String>,
    onSaveRule: (merchantKey: String, category: String) -> Unit,
    onDeleteRule: (merchantKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var merchant by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI Merchant Rules", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text("Teach local AI how to categorize merchants automatically", fontSize = 12.sp, color = c.muted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.muted)
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant keyword (e.g. zomato, netflix)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MoneySupport.CATEGORIES.forEach { cat ->
                    val sel = cat == category
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sel) c.accent.copy(alpha = 0.16f) else c.surfaceSoft)
                            .border(1.dp, if (sel) c.accent else c.border, RoundedCornerShape(999.dp))
                            .clickable { category = cat }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(cat, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) c.accent else c.muted)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val key = merchant.trim()
                    if (key.length >= 2) {
                        onSaveRule(key, category)
                        merchant = ""
                    }
                },
                enabled = merchant.trim().length >= 2,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Rule", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(16.dp))
            Text("LEARNED RULES (${rules.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.muted)
            Spacer(Modifier.height(6.dp))
            if (rules.isEmpty()) {
                Text("No custom rules yet. Editing an expense also teaches the AI automatically.", fontSize = 12.sp, color = c.muted)
            } else {
                rules.entries.sortedBy { it.key }.forEach { (k, cat) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceSoft)
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(k, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(cat, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                        }
                        IconButton(onClick = { onDeleteRule(k) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Done")
            }
        }
    }
}
