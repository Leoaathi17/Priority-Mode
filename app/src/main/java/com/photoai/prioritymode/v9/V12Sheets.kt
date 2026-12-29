package com.photoai.prioritymode.v9

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.WaterState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DrinkWaterSheet(
    water: WaterState,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onLogGlass: (Int) -> Unit,
    onResetToday: () -> Unit,
    onConfigure: (intervalMin: Int, dailyGoal: Int, startHour: Int, endHour: Int) -> Unit,
    onPickWaterTone: () -> Unit,
    onResetWaterTone: () -> Unit,
    onTestPopup: () -> Unit
) {
    val c = LocalPmColors.current
    val waterBlue = if (c.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val pct = (water.glassesToday.toFloat() / water.dailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val nextLabel = if (water.enabled && water.nextReminderMillis > 0L) {
        "Next popup: ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(water.nextReminderMillis))}"
    } else "Popup reminders paused"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.WaterDrop, null, tint = waterBlue, modifier = Modifier.size(24.dp))
                    Column {
                        Text("Drink Water Reminder", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text(nextLabel, fontSize = 11.sp, color = c.muted)
                    }
                }
                Switch(
                    checked = water.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = waterBlue)
                )
            }

            // Daily progress card
            PmCard(softTint = true, padding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${water.glassesToday} / ${water.dailyGoal} glasses", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            onClick = { onLogGlass(-1) }
                        ) {
                            Box(Modifier.padding(8.dp)) { Icon(Icons.Rounded.Remove, "Remove", tint = c.text, modifier = Modifier.size(16.dp)) }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = waterBlue,
                            onClick = { onLogGlass(1) }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("1 Glass", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                    color = waterBlue,
                    trackColor = c.border
                )
            }

            SectionLabel("POPUP INTERVAL")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90, 120).forEach { mins ->
                    val active = water.intervalMinutes == mins
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) waterBlue else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) waterBlue else c.border),
                        onClick = { onConfigure(mins, water.dailyGoal, water.startHour, water.endHour) }
                    ) {
                        Text(
                            if (mins >= 60 && mins % 60 == 0) "${mins / 60} hr" else "${mins} min",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color.White else c.text,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            SectionLabel("DAILY GOAL")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(6, 8, 10, 12).forEach { g ->
                    val active = water.dailyGoal == g
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) waterBlue else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) waterBlue else c.border),
                        onClick = { onConfigure(water.intervalMinutes, g, water.startHour, water.endHour) }
                    ) {
                        Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("$g gl", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) Color.White else c.text)
                        }
                    }
                }
            }

            SectionLabel("ACTIVE HOURS (NO NIGHT POPUPS)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    (6 to 22) to "6 AM – 10 PM",
                    (7 to 22) to "7 AM – 10 PM",
                    (8 to 22) to "8 AM – 10 PM",
                    (8 to 23) to "8 AM – 11 PM",
                    (9 to 21) to "9 AM – 9 PM"
                ).forEach { (range, label) ->
                    val active = water.startHour == range.first && water.endHour == range.second
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { onConfigure(water.intervalMinutes, water.dailyGoal, range.first, range.second) }
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }

            SectionLabel("WATER POPUP TONE")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onPickWaterTone,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = waterBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(water.toneTitle, fontSize = 12.sp, color = c.text, maxLines = 1)
                }
                if (water.toneUri.isNotBlank()) {
                    OutlinedButton(onClick = onResetWaterTone, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, c.border)) {
                        Text("Default", fontSize = 11.sp, color = c.muted)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onTestPopup,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = waterBlue, contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Popup Now", fontWeight = FontWeight.Bold)
                }
                if (water.glassesToday > 0) {
                    OutlinedButton(onClick = onResetToday, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, c.border)) {
                        Text("Reset", color = c.muted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersAndToneSheet(
    soundEnabled: Boolean,
    toneMode: String,
    toneTitle: String,
    quietStartLabel: String,
    quietEndLabel: String,
    quietHighOverride: Boolean,
    onDismiss: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onSelectToneMode: (String) -> Unit,
    onPickCustomTone: () -> Unit,
    onToggleQuietHigh: (Boolean) -> Unit,
    onOpenQuietHoursPicker: () -> Unit,
    onTestAlert: () -> Unit,
    billLeadDays: Int = 1,
    onSetBillLeadDays: (Int) -> Unit = {},
    onExportIcsCalendar: () -> Unit = {}
) {
    val c = LocalPmColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Reminders & Notification Tone", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)

            PmCard(softTint = true, padding = PaddingValues(12.dp)) {
                Text("COMBINED ALERTS · ON", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.accent)
                Spacer(Modifier.height(3.dp))
                Text(
                    "When multiple tasks are due at the same time, Priority Mode combines them into ONE notification and plays the sound only once — with Mark All Done & Snooze All actions.",
                    fontSize = 12.sp,
                    color = c.muted
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Notification sound", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("Active tone: $toneTitle", fontSize = 11.sp, color = c.muted)
                }
                Switch(
                    checked = soundEnabled,
                    onCheckedChange = onToggleSound,
                    colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent)
                )
            }

            SectionLabel("CHOOSE TONE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("default" to "System Chime", "soft_beep" to "Soft Beep", "silent" to "Vibrate").forEach { (mode, label) ->
                    val active = toneMode == mode
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { onSelectToneMode(mode) }
                    ) {
                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) c.onAccent else c.text)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onPickCustomTone,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (toneMode == "custom") "Custom: $toneTitle (Change…)" else "Pick Custom Tone from Phone…",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("High-priority during quiet hours", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = c.text)
                    Text("Quiet: $quietStartLabel – $quietEndLabel", fontSize = 11.sp, color = c.muted)
                }
                Switch(
                    checked = quietHighOverride,
                    onCheckedChange = onToggleQuietHigh,
                    colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent)
                )
            }

            SectionLabel("BILL & EMI PRE-ALERTS")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Due day", 1 to "1d before", 3 to "3d before").forEach { (days, label) ->
                    val active = billLeadDays == days
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { onSetBillLeadDays(days) }
                    ) {
                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) c.onAccent else c.text)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onExportIcsCalendar,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Export Bills & Tasks (.ics Calendar)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onTestAlert,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test Sound & Alert", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenQuietHoursPicker,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Text("Quiet Hours", color = c.text)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyIncomeSheet(
    currentIncome: Double,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val c = LocalPmColors.current
    var text by remember {
        mutableStateOf(
            if (currentIncome > 0.0) {
                if (currentIncome == currentIncome.toLong().toDouble()) currentIncome.toLong().toString()
                else currentIncome.toString()
            } else ""
        )
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Monthly Income", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            Text(
                "Stored only on your device so Local Expense AI can compute your Savings Rate %, Net Cashflow, and Safe Daily Spend.",
                fontSize = 12.sp,
                color = c.muted
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Take-home income ($currencySymbol/month)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val v = text.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                        onSave(v.coerceAtLeast(0.0))
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Income", fontWeight = FontWeight.Bold)
                }
                if (currentIncome > 0.0) {
                    OutlinedButton(
                        onClick = { onSave(0.0); onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Text("Clear", color = c.muted)
                    }
                }
            }
        }
    }
}
