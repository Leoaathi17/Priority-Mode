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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.AppEntry
import com.photoai.prioritymode.MoneySupport
import com.photoai.prioritymode.Store
import com.photoai.prioritymode.Task
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseEditorSheet(
    existing: ExpenseItem?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (title: String, amount: Double, category: String, dateIso: String) -> Unit,
    onDelete: (() -> Unit)?,
    learnedMerchantCats: Map<String, String> = emptyMap()
) {
    val c = LocalPmColors.current
    var quickInput by remember { mutableStateOf("") }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var amountStr by remember { mutableStateOf(existing?.amount?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: "Food") }
    var dateIso by remember { mutableStateOf(existing?.date?.ifBlank { Store.today() } ?: Store.today()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (existing == null) "Log Expense" else "Edit Expense", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            if (existing == null) {
                val preview = remember(quickInput, learnedMerchantCats) {
                    V14MoneyEngines.parseQuickExpense(quickInput, learnedMerchantCats, Store.today())
                }
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { raw ->
                        quickInput = raw
                        val parsed = V14MoneyEngines.parseQuickExpense(raw, learnedMerchantCats, Store.today())
                        if (parsed.amount != null) {
                            amountStr = if (parsed.amount == parsed.amount.toLong().toDouble()) parsed.amount.toLong().toString() else parsed.amount.toString()
                        }
                        if (parsed.title.isNotBlank() && parsed.recognized) {
                            title = parsed.title
                            category = parsed.category
                            dateIso = parsed.dateIso
                        }
                    },
                    label = { Text("Quick entry (e.g. 240 Swiggy lunch)") },
                    supportingText = if (preview.recognized) {
                        { Text("Parsed: $currencySymbol${preview.amount?.toInt()} · ${preview.title} · ${preview.category} · ${preview.dateIso}", fontSize = 11.sp, color = c.accent) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                )
            }
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = { Text("Amount ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Merchant / description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MoneySupport.CATEGORIES.forEach { cat ->
                    val active = category.equals(cat, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { category = cat }
                    ) {
                        Text(cat, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                    }
                }
            }
            OutlinedTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = { Text("Date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(); onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, c.high)
                    ) {
                        Text("Delete", color = c.high)
                    }
                }
                Button(
                    onClick = {
                        val amt = amountStr.trim().toDoubleOrNull()
                        if (amt != null && amt > 0.0) {
                            onSave(title.trim().ifBlank { category }, amt, category, dateIso.trim().ifBlank { Store.today() })
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (existing == null) "Save Expense" else "Update", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    existing: Task?,
    prefillDayIso: String,
    prefillStartMinute: Int?,
    prefillDurationMinutes: Int?,
    onDismiss: () -> Unit,
    onSave: (title: String, priority: Int, category: String, estimate: Int, planDay: String, dueMillis: Long, notes: String) -> Unit
) {
    val c = LocalPmColors.current
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var priority by remember { mutableIntStateOf(existing?.priority ?: 1) }
    var category by remember { mutableStateOf(existing?.category.orEmpty()) }
    var estimate by remember { mutableStateOf((prefillDurationMinutes ?: existing?.estimate ?: 30).coerceAtLeast(5).toString()) }
    var planDay by remember { mutableStateOf(existing?.planDay?.ifBlank { prefillDayIso } ?: prefillDayIso) }
    var timeText by remember {
        mutableStateOf(
            if (prefillStartMinute != null) String.format(Locale.US, "%02d:%02d", prefillStartMinute / 60, prefillStartMinute % 60)
            else if (existing != null && existing.due > 0L) {
                val tc = Calendar.getInstance().apply { timeInMillis = existing.due }
                String.format(Locale.US, "%02d:%02d", tc.get(Calendar.HOUR_OF_DAY), tc.get(Calendar.MINUTE))
            } else ""
        )
    }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) "New Task / Block" else "Edit Task", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("What needs to get done?") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2 to "High", 1 to "Medium", 0 to "Low").forEach { (p, lbl) ->
                    val active = priority == p
                    Surface(
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { priority = p }
                    ) {
                        Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) c.onAccent else c.text)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = planDay, onValueChange = { planDay = it }, label = { Text("Day (YYYY-MM-DD)") },
                    singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                )
                OutlinedTextField(
                    value = timeText, onValueChange = { timeText = it }, label = { Text("Time HH:MM") },
                    singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = category, onValueChange = { category = it }, label = { Text("Category (Work, Gym…)") },
                    singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                )
                OutlinedTextField(
                    value = estimate, onValueChange = { estimate = it }, label = { Text("Minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.width(100.dp), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                )
            }
            OutlinedTextField(
                value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            Button(
                onClick = {
                    val clean = title.trim()
                    if (clean.isNotEmpty()) {
                        var dueMs = 0L
                        val dParts = planDay.trim().split('-').mapNotNull { it.toIntOrNull() }
                        val tParts = timeText.trim().split(':').mapNotNull { it.toIntOrNull() }
                        if (dParts.size == 3 && tParts.size == 2) {
                            dueMs = Calendar.getInstance().apply {
                                set(dParts[0], dParts[1] - 1, dParts[2], tParts[0].coerceIn(0, 23), tParts[1].coerceIn(0, 59), 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        }
                        onSave(clean, priority, category.trim(), estimate.toIntOrNull()?.coerceIn(5, 480) ?: 30, planDay.trim(), dueMs, notes.trim())
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (existing == null) "Save Task" else "Update Task", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsSheet(
    monthlyBudget: Double,
    categoryBudgets: Map<String, Double>,
    currencySymbol: String,
    onSaveBudget: (String, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    var selectedKey by remember { mutableStateOf("MONTHLY_TOTAL") }
    var limitInput by remember { mutableStateOf(if (monthlyBudget > 0) monthlyBudget.toInt().toString() else "") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Monthly Budgets", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("MONTHLY_TOTAL") + MoneySupport.CATEGORIES).forEach { key ->
                    val label = if (key == "MONTHLY_TOTAL") "Overall" else key
                    val active = selectedKey == key
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = {
                            selectedKey = key
                            val cur = if (key == "MONTHLY_TOTAL") monthlyBudget else (categoryBudgets[key] ?: 0.0)
                            limitInput = if (cur > 0) cur.toInt().toString() else ""
                        }
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp))
                    }
                }
            }
            OutlinedTextField(
                value = limitInput, onValueChange = { limitInput = it },
                label = { Text("Limit in $currencySymbol (0 to remove)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
            )
            Button(
                onClick = {
                    onSaveBudget(selectedKey, limitInput.toDoubleOrNull() ?: 0.0)
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Budget", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillsSheet(
    bills: List<RecurringBillItem>,
    currencySymbol: String,
    onAdd: (String, Double, String, Int) -> Unit,
    onDelete: (Long) -> Unit,
    onMarkPaid: (RecurringBillItem) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("1") }
    var cat by remember { mutableStateOf("Bills") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Recurring Bills & EMIs", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Bill name (Rent, Wi-Fi, EMI)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount ($currencySymbol)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text))
                OutlinedTextField(value = day, onValueChange = { day = it }, label = { Text("Day 1-28") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.width(100.dp), shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text))
            }
            Button(
                onClick = {
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && amt > 0.0) {
                        onAdd(title.trim(), amt, cat, (day.toIntOrNull() ?: 1).coerceIn(1, 28))
                        title = ""; amount = ""
                    }
                },
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Add Recurring Bill", fontWeight = FontWeight.Bold) }
            LazyColumn(modifier = Modifier.fillMaxWidth().height(200.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(bills, key = { it.id }) { b ->
                    Surface(shape = RoundedCornerShape(12.dp), color = c.surfaceSoft, border = BorderStroke(1.dp, c.border)) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text("Day ${b.dayOfMonth} · $currencySymbol${b.amount.toInt()}", fontSize = 11.sp, color = c.muted)
                            }
                            Surface(shape = RoundedCornerShape(999.dp), color = c.accent, onClick = { onMarkPaid(b) }) {
                                Text("Paid", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.onAccent, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                            }
                            IconButton(onClick = { onDelete(b.id) }) { Icon(Icons.Rounded.DeleteOutline, null, tint = c.muted, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleListSheet(
    title: String,
    placeholder: String,
    items: List<String>,
    checkedSet: Set<String> = emptySet(),
    onAdd: (String) -> Unit,
    onToggle: ((String) -> Unit)? = null,
    onDelete: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text(placeholder, fontSize = 13.sp, color = c.muted) }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text))
                Button(onClick = { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                    Icon(Icons.Rounded.Add, "Add")
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEachIndexed { idx, entry ->
                    item(key = "${idx}_$entry") {
                        Surface(shape = RoundedCornerShape(12.dp), color = c.surfaceSoft, border = BorderStroke(1.dp, c.border)) {
                            Row(Modifier.fillMaxWidth().clickable { onToggle?.invoke(entry) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (onToggle != null) {
                                    Checkbox(checked = entry in checkedSet, onCheckedChange = { onToggle(entry) }, colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent))
                                }
                                Text(entry, fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDelete(idx, entry) }) { Icon(Icons.Rounded.DeleteOutline, null, tint = c.muted, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsPickerSheet(
    title: String,
    apps: List<AppEntry>,
    initialSelected: Set<String>,
    maxSelect: Int = Int.MAX_VALUE,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    var q by remember { mutableStateOf("") }
    var selected by remember(initialSelected) { mutableStateOf(initialSelected.toMutableSet()) }
    val filtered = remember(apps, q) { apps.filter { q.isBlank() || it.label.contains(q, ignoreCase = true) } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                Text("${selected.size}${if (maxSelect < 100) "/$maxSelect" else ""}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.accent)
            }
            OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text("Search installed apps…", fontSize = 13.sp, color = c.muted) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text))
            LazyColumn(modifier = Modifier.fillMaxWidth().height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { it.pkg }) { app ->
                    val on = app.pkg in selected
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (on) c.surfaceSoft else c.surface,
                        border = BorderStroke(1.dp, if (on) c.accent else c.border),
                        onClick = {
                            val next = selected.toMutableSet()
                            if (on) next.remove(app.pkg) else if (next.size < maxSelect) next.add(app.pkg)
                            selected = next
                        }
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent))
                            Spacer(Modifier.width(8.dp))
                            Text(app.label, fontSize = 13.sp, color = c.text)
                        }
                    }
                }
            }
            Button(
                onClick = { onSave(selected); onDismiss() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save Selection", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsAssistantSheet(
    snap: V9Snapshot,
    actions: V9Actions,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    val pending = snap.tasks.filter { !it.done }
    val plannedMin = pending.filter { it.planDay == Store.today() }.sumOf { if (it.estimate > 0) it.estimate else 15 }
    val capPct = (plannedMin.toFloat() / snap.dailyCapacityMinutes.coerceAtLeast(15).toFloat()).coerceIn(0f, 1f)
    val intel = snap.intelligence

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Insights & Assistant", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            PmCard(softTint = true, padding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Today's capacity", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("$plannedMin / ${snap.dailyCapacityMinutes} min", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (plannedMin > snap.dailyCapacityMinutes) c.high else c.accent)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { capPct }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)), color = if (plannedMin > snap.dailyCapacityMinutes) c.high else c.accent, trackColor = c.border)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(120, 240, 360, 480).forEach { m ->
                        Surface(shape = RoundedCornerShape(999.dp), color = if (snap.dailyCapacityMinutes == m) c.accent else c.surface, border = BorderStroke(1.dp, c.border), onClick = { actions.onSetDailyCapacity(m) }) {
                            Text("${m / 60}h", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (snap.dailyCapacityMinutes == m) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
            }
            if (intel != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                        Text("Score", fontSize = 11.sp, color = c.muted)
                        Text("${intel.productivityScore}/100", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.accent)
                    }
                    PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                        Text("7d Done", fontSize = 11.sp, color = c.muted)
                        Text("${intel.completed7Days}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    }
                    PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                        Text("Spent Mo", fontSize = 11.sp, color = c.muted)
                        Text(formatCurrency(snap.expenseSummary.monthTotal, cfg.safeCurrency, cfg.hideBalances), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                    }
                }
            }
            PmCard(padding = PaddingValues(14.dp)) {
                Text("SUGGESTED NEXT 3", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                Spacer(Modifier.height(4.dp))
                pending.sortedWith(compareByDescending<Task> { it.priority }.thenBy { if (it.due == 0L) Long.MAX_VALUE else it.due }).take(3).forEachIndexed { idx, t ->
                    Text("${idx + 1}. ${t.title} (${t.estimate.coerceAtLeast(15)}m)", fontSize = 13.sp, color = c.text, modifier = Modifier.padding(vertical = 2.dp))
                }
                if (pending.isEmpty()) Text("All tasks complete!", fontSize = 13.sp, color = c.muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onDismiss(); actions.onOpenAssistantOnline() }, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                    Text("Online AI", color = c.text)
                }
                Button(
                    onClick = { actions.onCleanupBadTasks() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (snap.duplicateTaskCount + snap.blankTaskCount > 0) "Fix ${snap.duplicateTaskCount + snap.blankTaskCount} Issues" else "Data Healthy ✓")
                }
            }
        }
    }
}

@Composable
fun ThemedLockOverlay(onUnlockClick: () -> Unit) {
    val c = LocalPmColors.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        PmCard(softTint = true, padding = PaddingValues(28.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.size(64.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lock, null, tint = c.accent, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("Priority Mode Locked", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text("Verify with fingerprint or PIN to continue.", fontSize = 13.sp, color = c.muted)
                Spacer(Modifier.height(18.dp))
                Button(onClick = onUnlockClick, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) {
                    Icon(Icons.Rounded.Fingerprint, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
