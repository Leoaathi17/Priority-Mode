package com.photoai.prioritymode.v9

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport

/**
 * Proactive Expense AI check-in sheet asking the user to confirm detected or common
 * monthly EMIs, rent, utilities, and subscriptions so AI budgets & forecasts stay accurate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringCheckInSheet(
    detectedInsights: List<RecurringInsight>,
    existingBills: List<RecurringBillItem>,
    currencySymbol: String,
    monthlyPopupEnabled: Boolean,
    onToggleMonthlyPopup: (Boolean) -> Unit,
    onSaveSelected: (List<PendingRecurringDraft>) -> Unit,
    onSnooze3Days: () -> Unit,
    onSkipThisMonth: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPmColors.current
    val existingTitles = remember(existingBills) { existingBills.map { it.title }.toSet() }
    val drafts = remember(detectedInsights, existingTitles) {
        mutableStateListOf<PendingRecurringDraft>().apply {
            addAll(RecurringCheckInLogic.buildInitialDrafts(detectedInsights, existingTitles))
        }
    }
    val amountInputs = remember(detectedInsights, existingTitles) {
        mutableStateMapOf<String, String>().apply {
            drafts.forEach { d ->
                put(
                    d.key,
                    if (d.amount > 0.0) {
                        if (d.amount == d.amount.toLong().toDouble()) d.amount.toLong().toString()
                        else d.amount.toString()
                    } else ""
                )
            }
        }
    }
    val dayInputs = remember(detectedInsights, existingTitles) {
        mutableStateMapOf<String, String>().apply {
            drafts.forEach { d -> put(d.key, d.dayOfMonth.toString()) }
        }
    }

    var customTitle by remember { mutableStateOf("") }
    var customAmt by remember { mutableStateOf("") }
    var customDay by remember { mutableStateOf("5") }
    var customCat by remember { mutableStateOf("Bills") }

    val selectedCount = drafts.count { it.selected }
    val detectedCount = drafts.count { it.sourceLabel == "Detected" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recurring EMIs & Bills", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(
                        if (detectedCount > 0) "I spotted $detectedCount recurring item(s) — confirm them & add any EMIs below."
                        else "Tell me your fixed monthly EMIs, rent & bills so I can forecast accurately.",
                        fontSize = 11.5.sp,
                        color = c.muted
                    )
                }
            }

            // Monthly auto-ask notification toggle
            PmCard(softTint = true, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-ask every month", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("Popup check-in on the 1st at 10:00 AM", fontSize = 10.5.sp, color = c.muted)
                    }
                    Switch(
                        checked = monthlyPopupEnabled,
                        onCheckedChange = onToggleMonthlyPopup,
                        colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(290.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(drafts, key = { _, d -> d.key }) { idx, draft ->
                    val isDetected = draft.sourceLabel == "Detected"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (draft.selected) c.surfaceSoft else c.surface,
                        border = BorderStroke(
                            1.dp,
                            when {
                                draft.selected -> c.accent.copy(alpha = 0.65f)
                                isDetected -> c.accent.copy(alpha = 0.35f)
                                else -> c.border
                            }
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = draft.selected,
                                    onCheckedChange = { on -> drafts[idx] = draft.copy(selected = on) },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(draft.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (isDetected) {
                                            StatusPill("DETECTED", true)
                                        }
                                    }
                                    Text("${draft.category} · ${draft.sourceLabel}", fontSize = 10.5.sp, color = c.muted)
                                }
                            }
                            AnimatedVisibility(visible = draft.selected) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = amountInputs[draft.key].orEmpty(),
                                        onValueChange = { amountInputs[draft.key] = it },
                                        label = { Text("Amount ($currencySymbol)", fontSize = 10.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1.4f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = c.accent,
                                            unfocusedBorderColor = c.border,
                                            focusedTextColor = c.text,
                                            unfocusedTextColor = c.text
                                        )
                                    )
                                    OutlinedTextField(
                                        value = dayInputs[draft.key].orEmpty(),
                                        onValueChange = { dayInputs[draft.key] = it },
                                        label = { Text("Day (1–28)", fontSize = 10.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = c.accent,
                                            unfocusedBorderColor = c.border,
                                            focusedTextColor = c.text,
                                            unfocusedTextColor = c.text
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Custom EMI / Expense quick-adder
                item(key = "add_custom_emi") {
                    PmCard(padding = PaddingValues(12.dp)) {
                        Text("ADD CUSTOM EMI OR EXPENSE", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            placeholder = { Text("e.g. Car Loan EMI, Society Fee", fontSize = 12.sp, color = c.muted) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.accent,
                                unfocusedBorderColor = c.border,
                                focusedTextColor = c.text,
                                unfocusedTextColor = c.text
                            )
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customAmt,
                                onValueChange = { customAmt = it },
                                placeholder = { Text("$currencySymbol amt", fontSize = 11.sp, color = c.muted) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = c.accent,
                                    unfocusedBorderColor = c.border,
                                    focusedTextColor = c.text,
                                    unfocusedTextColor = c.text
                                )
                            )
                            OutlinedTextField(
                                value = customDay,
                                onValueChange = { customDay = it },
                                placeholder = { Text("Day", fontSize = 11.sp, color = c.muted) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = c.accent,
                                    unfocusedBorderColor = c.border,
                                    focusedTextColor = c.text,
                                    unfocusedTextColor = c.text
                                )
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.accent,
                                onClick = {
                                    val t = customTitle.trim()
                                    val a = customAmt.replace(",", "").toDoubleOrNull() ?: 0.0
                                    val d = (customDay.toIntOrNull() ?: 5).coerceIn(1, 28)
                                    if (t.isNotBlank()) {
                                        val k = "cus:${System.currentTimeMillis()}"
                                        drafts.add(0, PendingRecurringDraft(k, t, customCat, a, d, true, "Custom"))
                                        amountInputs[k] = if (a > 0) a.toLong().toString() else ""
                                        dayInputs[k] = d.toString()
                                        customTitle = ""
                                        customAmt = ""
                                    }
                                }
                            ) {
                                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Add, "Add custom", tint = c.onAccent)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MoneySupport.CATEGORIES.forEach { cat ->
                                val active = customCat == cat
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (active) c.accent else c.surfaceSoft,
                                    border = BorderStroke(1.dp, if (active) c.accent else c.border),
                                    onClick = { customCat = cat }
                                ) {
                                    Text(cat, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val chosen = drafts.filter { it.selected }.map { d ->
                        val amt = amountInputs[d.key]?.replace(",", "")?.trim()?.toDoubleOrNull() ?: d.amount
                        val day = (dayInputs[d.key]?.trim()?.toIntOrNull() ?: d.dayOfMonth).coerceIn(1, 28)
                        d.copy(amount = amt.coerceAtLeast(0.0), dayOfMonth = day)
                    }
                    onSaveSelected(chosen)
                },
                enabled = selectedCount > 0,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (selectedCount > 0) "Track $selectedCount Recurring Spend${if (selectedCount == 1) "" else "s"}"
                    else "Select EMIs / Bills Above",
                    fontWeight = FontWeight.Bold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSnooze3Days,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Ask in 3 Days", fontSize = 12.sp, color = c.text)
                }
                OutlinedButton(
                    onClick = onSkipThisMonth,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Skip This Month", fontSize = 12.sp, color = c.muted)
                }
            }
        }
    }
}
