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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport
import kotlin.math.roundToInt

/**
 * Adds the full on-device Expense AI Coach sections directly into a LazyColumn.
 */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.moneyAiCoachItems(
    snap: V9Snapshot,
    actions: V9Actions,
    report: ExpenseAiReport,
    currencySymbol: String,
    hideBalances: Boolean,
    onOpenPasteSheet: () -> Unit,
    onOpenIncomeSheet: () -> Unit,
    onAskQuestion: (String) -> Unit,
    aiQuestion: String,
    onAiQuestionChange: (String) -> Unit,
    aiAnswer: String,
    trackedBillKeys: Set<String>,
    onTrackRecurring: (RecurringInsight) -> Unit,
    onApplyAllBudgets: () -> Unit
) {
    // 1. Upload Statement Hero Card
    item(key = "ai_upload") {
        val c = LocalPmColors.current
        PmCard(softTint = true, padding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("Local Spend AI", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text("Upload CRED, GPay, PhonePe or Bank statements", fontSize = 11.sp, color = c.muted)
                    }
                }
                if (snap.statementBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { if (!snap.statementBusy) actions.onPickStatementFile() },
                    enabled = !snap.statementBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1.35f)
                ) {
                    Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF / Excel / CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenPasteSheet,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, tint = c.text, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste Text", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.Security, null, tint = c.accent, modifier = Modifier.size(13.dp))
                Text(
                    "100% on-device · Zero cloud upload · Supports password-protected PDFs",
                    fontSize = 10.sp,
                    color = c.muted
                )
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
        }
    }

    if (report.totalEntries == 0) {
        item(key = "ai_empty") {
            val c = LocalPmColors.current
            PmCard(padding = PaddingValues(18.dp)) {
                Text("No spends analyzed yet", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Upload a monthly PDF statement from CRED, Google Pay, PhonePe, or your bank's Excel/CSV export — or log a few expenses manually. Everything stays strictly on your phone.",
                    fontSize = 12.sp,
                    color = c.muted
                )
            }
        }
        return
    }

    // 1b. Quick AI Environment Tools (Income | Auto-Tag | Share Report)
    item(key = "ai_env_tools") {
        val c = LocalPmColors.current
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                onClick = onOpenIncomeSheet
            ) {
                Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (snap.monthlyIncome > 0.0) "Income Set" else "+ Income",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snap.monthlyIncome > 0.0) c.accent else c.text
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                onClick = actions.onAutoRecategorizeOther
            ) {
                Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Auto-Tag", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                onClick = { actions.onShareAiReport(LocalExpenseAI.formatShareSummary(report, currencySymbol)) }
            ) {
                Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Share Report", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                }
            }
        }
    }

    // 1c. Forecast, Safe-to-Spend, Savings Rate & Zero-Spend KPI Strip
    item(key = "ai_forecast_strip") {
        val c = LocalPmColors.current
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(11.dp)) {
                Text("FORECAST", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.muted)
                Text(formatCurrency(report.projectedMonthSpend, currencySymbol, hideBalances), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1)
                Text("End of month", fontSize = 9.5.sp, color = c.muted)
            }
            PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(11.dp)) {
                Text("SAFE / DAY", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.muted)
                Text(
                    report.safeDailySpend?.let { formatCurrency(it, currencySymbol, hideBalances) } ?: "—",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.accent,
                    maxLines = 1
                )
                Text(if (report.daysLeftInMonth > 0) "${report.daysLeftInMonth}d left" else "Done", fontSize = 9.5.sp, color = c.muted)
            }
            PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(11.dp), onClick = onOpenIncomeSheet) {
                Text(if (report.savingsRatePct != null) "SAVINGS" else "NO-SPEND", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.muted)
                Text(
                    report.savingsRatePct?.let { "${it.roundToInt()}%" } ?: "${report.zeroSpendDaysThisMonth}d",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    maxLines = 1
                )
                Text(if (report.savingsRatePct != null) "${report.zeroSpendDaysThisMonth} no-spend d" else "Zero-spend", fontSize = 9.5.sp, color = c.muted)
            }
        }
    }

    // 1d. Anomaly / Double-Charge Alerts
    if (report.anomalies.isNotEmpty()) {
        item(key = "ai_anomalies_hdr") {
            SectionLabel("ALERTS & POSSIBLE DOUBLE-CHARGES · ${report.anomalies.size}")
        }
        itemsIndexed(report.anomalies, key = { idx, a -> "anom_${idx}_${a.title}" }) { _, anomaly ->
            val c = LocalPmColors.current
            val tone = if (anomaly.isPossibleDuplicate) c.high else c.medium
            PmCard(padding = PaddingValues(13.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (anomaly.isPossibleDuplicate) "DOUBLE CHARGE?" else "UNUSUAL SPIKE",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (c.isDark) Color.White else tone
                    )
                    Text(formatCurrency(anomaly.amount, currencySymbol, hideBalances), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tone)
                }
                Spacer(Modifier.height(4.dp))
                Text(anomaly.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                Text(anomaly.detail, fontSize = 11.5.sp, color = c.muted)
            }
        }
    }

    // 2. AI Spend Health Score Card
    item(key = "ai_health") {
        val c = LocalPmColors.current
        val scoreColor = when {
            report.healthScore >= 80 -> if (c.isDark) Color(0xFF34D399) else Color(0xFF059669)
            report.healthScore >= 60 -> if (c.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
            else -> c.high
        }
        PmCard(padding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(68.dp)) {
                        val stroke = 7.dp.toPx()
                        drawArc(
                            color = c.border,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke)
                        )
                        drawArc(
                            color = scoreColor,
                            startAngle = -90f,
                            sweepAngle = 360f * (report.healthScore / 100f).coerceIn(0.05f, 1f),
                            useCenter = false,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${report.healthScore}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                        Text("/100", fontSize = 9.sp, color = c.muted)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("SPEND HEALTH · ${report.monthsCovered} MO ANALYZED", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = c.muted)
                    Spacer(Modifier.height(2.dp))
                    Text(report.verdict, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Potential saving: ${formatCurrency(report.potentialMonthlySaving, currencySymbol, hideBalances)}/mo (${formatCurrency(report.potentialMonthlySaving * 12, currencySymbol, hideBalances)}/yr)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Needs / Fixed ${report.needsPct.roundToInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text("Wants / Flexible ${report.wantsPct.roundToInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.muted)
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)).background(c.border)) {
                val nFrac = (report.needsPct / 100.0).toFloat().coerceIn(0f, 1f)
                if (nFrac > 0f) {
                    Box(Modifier.fillMaxWidth(nFrac).height(7.dp).background(c.accent))
                }
                Box(Modifier.weight(1f).height(7.dp).background(c.medium.copy(alpha = 0.85f)))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Recurring: ${formatCurrency(report.monthlyRecurringTotal, currencySymbol, hideBalances)}/mo", fontSize = 11.sp, color = c.muted)
                Text("Peak day: ${report.peakDayOfWeek}", fontSize = 11.sp, color = c.muted)
            }
        }
    }

    // 3. Offline Natural-Language Q&A ("Ask Your Spending AI")
    item(key = "ai_qa") {
        val c = LocalPmColors.current
        PmCard(padding = PaddingValues(15.dp)) {
            Text("ASK YOUR SPENDING AI (OFFLINE)", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.muted)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = aiQuestion,
                    onValueChange = onAiQuestionChange,
                    placeholder = { Text("Ask e.g. \"How to save 5000?\" or \"Swiggy\"", fontSize = 12.sp, color = c.muted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onAskQuestion(aiQuestion) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text
                    )
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.accent,
                    onClick = { onAskQuestion(aiQuestion) }
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.Send, "Ask AI", tint = c.onAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Forecast",
                    "Anomalies",
                    "How to save?",
                    "Savings rate",
                    "Subscriptions",
                    "Compare months",
                    "Zero-spend",
                    "Top merchants",
                    "Suggest budget",
                    "Weekend spend"
                ).forEach { prompt ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surfaceSoft,
                        border = BorderStroke(1.dp, c.border),
                        onClick = {
                            onAiQuestionChange(prompt)
                            onAskQuestion(prompt)
                        }
                    ) {
                        Text(prompt, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
            AnimatedVisibility(visible = aiAnswer.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = c.surfaceSoft,
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.35f))
                ) {
                    Text(
                        if (hideBalances) "Hidden — toggle the eye icon at the top to view amounts." else aiAnswer,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = c.text,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    // 4. How to Control Your Spends
    item(key = "ai_tips_hdr") {
        SectionLabel("HOW TO CONTROL YOUR SPENDS")
    }
    itemsIndexed(report.controlTips, key = { idx, t -> "tip_${idx}_${t.title}" }) { _, tip ->
        val c = LocalPmColors.current
        val checked = tip.title in snap.aiCheckedGoals
        val tone = when (tip.severity) {
            TipSeverity.HIGH -> c.high
            TipSeverity.MEDIUM -> c.medium
            TipSeverity.TIP -> c.accent
        }
        PmCard(padding = PaddingValues(14.dp), onClick = { actions.onToggleAiGoal(tip.title) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { actions.onToggleAiGoal(tip.title) },
                        modifier = Modifier.size(20.dp),
                        colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent)
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = tone.copy(alpha = 0.16f)) {
                        Text(
                            if (checked) "DONE" else tip.severity.label,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (c.isDark) Color.White else tone,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (tip.estimatedMonthlySaving >= 100.0) {
                    Text(
                        "Save ~${formatCurrency(tip.estimatedMonthlySaving, currencySymbol, hideBalances)}/mo",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.accent
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(tip.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (checked) c.muted else c.text)
            Spacer(Modifier.height(3.dp))
            Text(tip.detail, fontSize = 12.sp, lineHeight = 17.sp, color = c.muted)
        }
    }

    // 5. Detected Recurring Spends, Subscriptions & Micro-Leaks
    if (report.recurringSpends.isNotEmpty()) {
        item(key = "ai_rec_hdr") {
            SectionLabel("RECURRING SPENDS & LEAKS · ${report.recurringSpends.size}")
        }
        item(key = "ai_rec_card") {
            val c = LocalPmColors.current
            PmCard(padding = PaddingValues(14.dp)) {
                report.recurringSpends.take(10).forEachIndexed { idx, rec ->
                    if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                    val key = rec.merchant.lowercase()
                    val alreadyTracked = key in trackedBillKeys
                    val badgeColor = when (rec.kind) {
                        RecurrenceKind.MICRO_LEAK -> c.high
                        RecurrenceKind.SUBSCRIPTION -> c.accent
                        RecurrenceKind.MONTHLY_FIXED -> Color(0xFF0D9488)
                        RecurrenceKind.WEEKLY_HABIT -> c.medium
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(rec.merchant, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(shape = RoundedCornerShape(999.dp), color = badgeColor.copy(alpha = 0.16f)) {
                                    Text(
                                        rec.kind.label,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (c.isDark) Color.White else badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "${formatCurrency(rec.monthlyEquivalent, currencySymbol, hideBalances)}/mo · ${formatCurrency(rec.annualCost, currencySymbol, hideBalances)}/yr",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.text
                            )
                            Text("${rec.category} · ${rec.reason}", fontSize = 10.5.sp, color = c.muted)
                        }
                        Spacer(Modifier.width(8.dp))
                        if (rec.kind == RecurrenceKind.SUBSCRIPTION || rec.kind == RecurrenceKind.MONTHLY_FIXED) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (alreadyTracked) c.surfaceSoft else c.accent.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, if (alreadyTracked) c.border else c.accent.copy(alpha = 0.45f)),
                                onClick = { if (!alreadyTracked) onTrackRecurring(rec) }
                            ) {
                                Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (alreadyTracked) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                                        null,
                                        tint = if (alreadyTracked) c.muted else c.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        if (alreadyTracked) "Tracked" else "Track Bill",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (alreadyTracked) c.muted else c.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 6. Monthly Spend Comparison
    if (report.monthlyTrend.isNotEmpty()) {
        item(key = "ai_months") {
            val c = LocalPmColors.current
            val maxM = (report.monthlyTrend.maxOfOrNull { it.total } ?: 1.0).coerceAtLeast(1.0)
            PmCard(padding = PaddingValues(15.dp)) {
                Text("MONTHLY SPEND ANALYSIS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.muted)
                Spacer(Modifier.height(8.dp))
                report.monthlyTrend.takeLast(6).reversed().forEachIndexed { idx, m ->
                    if (idx > 0) Spacer(Modifier.height(8.dp))
                    val frac = (m.total / maxM).toFloat().coerceIn(0.05f, 1f)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(m.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("${m.count} txns · avg ${formatCurrency(m.avgDaily, currencySymbol, hideBalances)}/day · top: ${m.topCategory}", fontSize = 10.sp, color = c.muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatCurrency(m.total, currencySymbol, hideBalances), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.text)
                            m.momDeltaPct?.let { delta ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (delta >= 0) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                        null,
                                        tint = if (delta > 5) c.high else Color(0xFF059669),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        "${if (delta >= 0) "+" else ""}${delta.roundToInt()}%",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (delta > 5) c.high else Color(0xFF059669)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                        color = c.accent,
                        trackColor = c.border
                    )
                }
            }
        }
    }

    // 7. AI Suggested Budgets (1-tap Apply!)
    if (report.categoryInsights.isNotEmpty()) {
        item(key = "ai_budgets") {
            val c = LocalPmColors.current
            PmCard(padding = PaddingValues(15.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("AI SUGGESTED BUDGETS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.muted)
                        Text(
                            "Total cap: ${formatCurrency(report.recommendedTotalBudget, currencySymbol, hideBalances)}/mo",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.text
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.accent,
                        onClick = onApplyAllBudgets
                    ) {
                        Text(
                            "Apply All",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.onAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                report.categoryInsights.take(8).forEachIndexed { idx, ci ->
                    if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.5f)))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${ci.category} (${ci.sharePct.roundToInt()}%)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(ci.actionTip, fontSize = 10.5.sp, color = c.muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "Cap ${formatCurrency(ci.suggestedLimit, currencySymbol, hideBalances)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                            Text(
                                "avg ${formatCurrency(ci.avgMonthly, currencySymbol, hideBalances)}",
                                fontSize = 10.sp,
                                color = c.muted
                            )
                        }
                    }
                }
            }
        }
    }

    // 8. Top Merchants Leaderboard
    if (report.topMerchants.isNotEmpty()) {
        item(key = "ai_merchants") {
            val c = LocalPmColors.current
            PmCard(padding = PaddingValues(15.dp)) {
                Text("TOP MERCHANTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = c.muted)
                Spacer(Modifier.height(8.dp))
                report.topMerchants.take(6).forEachIndexed { idx, m ->
                    if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.5f)))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                "${idx + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = c.muted,
                                modifier = Modifier.width(20.dp)
                            )
                            Column {
                                Text(m.merchant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${m.category} · ${m.count}× · avg ${formatCurrency(m.avgAmount, currencySymbol, hideBalances)}", fontSize = 10.5.sp, color = c.muted)
                            }
                        }
                        Text(formatCurrency(m.total, currencySymbol, hideBalances), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.text)
                    }
                }
            }
        }
    }
}

/**
 * Review & Edit ModalBottomSheet before committing parsed PDF/Excel/CSV transactions to the ledger.
 * Changing a category here trains Priority Mode's local merchant memory for future statements!
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatementImportPreviewSheet(
    result: StatementParseResult,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onCommit: (List<ParsedTransaction>) -> Unit
) {
    val c = LocalPmColors.current
    val editableItems = remember(result) {
        mutableStateListOf<Pair<ParsedTransaction, Boolean>>().apply {
            result.transactions.forEach { t -> add(t to !t.isDuplicate) }
        }
    }
    val selectedList = editableItems.filter { it.second }.map { it.first }
    val selectedTotal = selectedList.sumOf { it.amount }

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
            Text("Review Statement", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            Text(
                "${result.source.label} · ${result.fileName}",
                fontSize = 12.sp,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("${result.transactions.size} FOUND", true)
                if (result.duplicateCount > 0) StatusPill("${result.duplicateCount} DUPS SKIPPED", false)
                if (result.excludedCreditsCount > 0) StatusPill("${result.excludedCreditsCount} CREDITS EXCLUDED", false)
                StatusPill(result.dateRangeLabel, false)
            }

            if (result.transactions.isEmpty()) {
                PmCard(softTint = true, padding = PaddingValues(16.dp)) {
                    Text(
                        "No debit transactions were found in this file. Make sure it's a digital PDF (not scanned image), Excel .xlsx, or CSV statement.",
                        fontSize = 13.sp,
                        color = c.muted
                    )
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surfaceSoft,
                        border = BorderStroke(1.dp, c.border),
                        onClick = {
                            for (i in editableItems.indices) editableItems[i] = editableItems[i].first to !editableItems[i].first.isDuplicate
                        }
                    ) { Text("New Only", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surfaceSoft,
                        border = BorderStroke(1.dp, c.border),
                        onClick = {
                            for (i in editableItems.indices) editableItems[i] = editableItems[i].first to true
                        }
                    ) { Text("Select All", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surfaceSoft,
                        border = BorderStroke(1.dp, c.border),
                        onClick = {
                            for (i in editableItems.indices) editableItems[i] = editableItems[i].first to false
                        }
                    ) { Text("Clear", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(editableItems) { idx, (tx, checked) ->
                        var menuOpen by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (tx.isDuplicate && !checked) c.surfaceSoft.copy(alpha = 0.5f) else c.surfaceSoft,
                            border = BorderStroke(1.dp, if (checked) c.accent.copy(alpha = 0.4f) else c.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on -> editableItems[idx] = tx to on },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.merchant, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(tx.dateIso, fontSize = 10.5.sp, color = c.muted)
                                        Box {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = c.accent.copy(alpha = 0.16f),
                                                onClick = { menuOpen = true }
                                            ) {
                                                Text(
                                                    "${tx.category} ▾",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = c.accent,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                MoneySupport.CATEGORIES.forEach { cat ->
                                                    DropdownMenuItem(
                                                        text = { Text(cat) },
                                                        onClick = {
                                                            menuOpen = false
                                                            editableItems[idx] = tx.copy(category = cat) to checked
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        if (tx.isDuplicate) {
                                            Text("DUP", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.high)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    formatCurrency(tx.amount, currencySymbol, false),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.text
                                )
                            }
                        }
                    }
                }
                Text(
                    "Tip: tap any category chip to re-label — the local AI remembers it for future imports.",
                    fontSize = 10.5.sp,
                    color = c.muted
                )
                Button(
                    onClick = { onCommit(selectedList) },
                    enabled = selectedList.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Import ${selectedList.size} Spends · ${formatCurrency(selectedTotal, currencySymbol, false)}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPasswordSheet(
    fileName: String,
    wrongPassword: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val c = LocalPmColors.current
    var password by remember { mutableStateOf("") }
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, null, tint = c.accent)
                Text("Protected PDF Statement", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            }
            Text(
                "$fileName is encrypted. Enter its password to read it locally on-device (the password is never saved).",
                fontSize = 12.sp,
                color = c.muted
            )
            Text(
                "Common hints: first 4 letters of name + DDMM, or DOB (DDMMYYYY).",
                fontSize = 11.sp,
                color = c.accent
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("PDF password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                isError = wrongPassword,
                supportingText = if (wrongPassword) ({ Text("Incorrect password — please try again.") }) else null,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text
                )
            )
            Button(
                onClick = { if (password.isNotEmpty()) onSubmit(password) },
                enabled = password.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unlock & Analyze Locally", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteStatementSheet(
    onDismiss: () -> Unit,
    onAnalyze: (String) -> Unit
) {
    val c = LocalPmColors.current
    var rawText by remember { mutableStateOf("") }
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
            Text("Paste Statement Text", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
            Text(
                "Copy rows from CRED, Google Pay, PhonePe, Excel, or a bank email/statement and paste below.",
                fontSize = 12.sp,
                color = c.muted
            )
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = { Text("29 Dec 2026  Swiggy  ₹450.00\n27 Dec 2026  Airtel  ₹799.00", fontSize = 12.sp, color = c.muted) },
                minLines = 5,
                maxLines = 9,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text
                )
            )
            Button(
                onClick = { if (rawText.isNotBlank()) onAnalyze(rawText) },
                enabled = rawText.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Analyze with Local AI", fontWeight = FontWeight.Bold)
            }
        }
    }
}
