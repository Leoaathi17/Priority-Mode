package com.photoai.prioritymode.v9

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.Store
import com.photoai.prioritymode.Task
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun timelineIcon(title: String, category: String, isBill: Boolean): ImageVector {
    val s = "$title $category".lowercase(Locale.US)
    return when {
        isBill || s.contains("bill") || s.contains("rent") || s.contains("emi") || s.contains("pay") ->
            Icons.AutoMirrored.Rounded.ReceiptLong
        s.contains("meet") || s.contains("team") || s.contains("call") -> Icons.Rounded.Groups
        s.contains("coffee") || s.contains("tea") || s.contains("chai") -> Icons.Rounded.Coffee
        s.contains("lunch") || s.contains("dinner") || s.contains("breakfast") || s.contains("food") -> Icons.Rounded.Restaurant
        s.contains("gym") || s.contains("run") || s.contains("walk") || s.contains("workout") ->
            Icons.AutoMirrored.Rounded.DirectionsRun
        s.contains("journal") || s.contains("note") || s.contains("plan") -> Icons.Rounded.EditNote
        s.contains("deep") || s.contains("code") || s.contains("work") || s.contains("laptop") -> Icons.Rounded.LaptopMac
        else -> Icons.Rounded.TaskAlt
    }
}

private data class CalendarPalette(
    val holiday: Color,
    val fullMoon: Color,
    val newMoon: Color,
    val festival: Color,
    val important: Color,
    val bill: Color
)

@Composable
private fun calendarPalette(isDark: Boolean): CalendarPalette = if (isDark) {
    CalendarPalette(
        holiday = Color(0xFFF87171),
        fullMoon = Color(0xFFFCD34D),
        newMoon = Color(0xFFCBD5E1),
        festival = Color(0xFF2DD4BF),
        important = Color(0xFFA78BFA),
        bill = Color(0xFFFB923C)
    )
} else {
    CalendarPalette(
        holiday = Color(0xFFDC2626),
        fullMoon = Color(0xFFD97706),
        newMoon = Color(0xFF334155),
        festival = Color(0xFF0D9488),
        important = Color(0xFF7C3AED),
        bill = Color(0xFFEA580C)
    )
}

@Composable
private fun MoonPhaseDot(
    phase: MoonPhase,
    fullColor: Color,
    newColor: Color,
    size: Dp = 9.dp
) {
    if (phase == MoonPhase.NONE) return
    Canvas(modifier = Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        if (phase == MoonPhase.FULL_MOON) {
            drawCircle(color = fullColor.copy(alpha = 0.25f), radius = radius, center = center)
            drawCircle(color = fullColor, radius = radius * 0.72f, center = center)
        } else {
            drawCircle(color = newColor, radius = radius * 0.68f, center = center, style = Stroke(width = 1.6.dp.toPx()))
            drawCircle(color = newColor.copy(alpha = 0.16f), radius = radius * 0.60f, center = center)
        }
    }
}

@Composable
private fun LegendItem(label: String, dot: @Composable () -> Unit) {
    val c = LocalPmColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        dot()
        Text(label, fontSize = 10.sp, color = c.muted, maxLines = 1)
    }
}

@Composable
private fun MarkerChip(label: String, accent: Color, prefixDot: (@Composable () -> Unit)? = null) {
    val c = LocalPmColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = if (c.isDark) 0.20f else 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            prefixDot?.invoke()
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (c.isDark) Color.White else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unified Calendar tab combining:
 * - Full Monthly Calendar Grid with Holiday, Full Moon (பௌர்ணமி), No Moon (அமாவாசை),
 *   Festival/Observance, Important Date, Recurring Bill, and Task markers + legend
 * - Collapsible 7-day quick strip (also carrying special-day markers)
 * - Selected-day Tamil Panchangam card (Tamil date, holiday, moon day, festivals, timings)
 * - Structured-style vertical visual day timeline with live in-progress ring & free gaps
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimelineCalendarSection(
    snap: V9Snapshot,
    actions: V9Actions,
    onAddTaskAtTime: (dayIso: String, startMinute: Int, durationMinutes: Int) -> Unit,
    onEditTask: (Task) -> Unit
) {
    val c = LocalPmColors.current
    val calPal = calendarPalette(c.isDark)
    val todayIso = Store.today()
    var selectedIso by remember { mutableStateOf(todayIso) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var showMonthGrid by remember { mutableStateOf(true) }
    var showPanchangTimings by remember { mutableStateOf(false) }
    var showPlaceSheet by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(selectedIso == todayIso) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val monthCal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val visibleYear = monthCal.get(Calendar.YEAR)
    val visibleMonth1 = monthCal.get(Calendar.MONTH) + 1

    // Load month Panchangam / holiday / moon-day data whenever month or place changes
    LaunchedEffect(visibleYear, visibleMonth1, snap.calendarPlace) {
        actions.onLoadCalendarMonth(visibleYear, visibleMonth1)
    }
    // Load detailed Panchangam timings for the selected date
    LaunchedEffect(selectedIso, snap.calendarPlace) {
        actions.onLoadCalendarDay(selectedIso)
    }

    val selectedCal = remember(selectedIso) {
        val parts = selectedIso.split('-').mapNotNull { it.toIntOrNull() }
        Calendar.getInstance().apply {
            if (parts.size == 3) set(parts[0], parts[1] - 1, parts[2], 9, 0, 0)
        }
    }
    val headerDate = remember(selectedIso) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(selectedCal.time)
    }
    val shortPlace = remember(snap.calendarPlace) {
        snap.calendarPlace.substringBefore(',').trim().ifBlank { "Location" }
    }

    val selectedBadge = remember(selectedIso, snap.calendarBadges, snap.dates, snap.recurringBills) {
        CalendarDayMeta.badgeForDate(selectedIso, snap.calendarBadges, snap.dates, snap.recurringBills)
    }

    val nowCal = remember(nowMs) { Calendar.getInstance().apply { timeInMillis = nowMs } }
    val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val nowSec = nowCal.get(Calendar.SECOND)

    // Group active tasks by day ISO for calendar dot markers
    val pendingTasksByDay = remember(snap.tasks, snap.dataVersion) {
        snap.tasks.filter { !it.done }.groupBy { t ->
            if (t.due > 0L) Store.dayStr(Calendar.getInstance().apply { timeInMillis = t.due }) else t.planDay
        }
    }

    // Collect timed tasks + important dates + recurring bills for selected day timeline
    val dayTasks = remember(snap.tasks, selectedIso, snap.dataVersion) {
        snap.tasks.filter { t ->
            val dueDay = if (t.due > 0L) Store.dayStr(Calendar.getInstance().apply { timeInMillis = t.due }) else ""
            dueDay == selectedIso || (dueDay.isBlank() && t.planDay == selectedIso)
        }
    }
    val timedInputs = remember(dayTasks, snap.dates, selectedIso) {
        val parts = selectedIso.split('-').mapNotNull { it.toIntOrNull() }
        val sy = parts.getOrNull(0) ?: 0
        val sm = parts.getOrNull(1) ?: 0
        val sd = parts.getOrNull(2) ?: 0
        val list = mutableListOf<TimelineEventInput>()
        dayTasks.filter { it.due > 0L }.forEach { t ->
            val tc = Calendar.getInstance().apply { timeInMillis = t.due }
            val startMin = tc.get(Calendar.HOUR_OF_DAY) * 60 + tc.get(Calendar.MINUTE)
            list.add(
                TimelineEventInput(
                    id = t.id,
                    title = t.title,
                    category = t.category.ifBlank { if (t.priority >= 2) "Work" else "" },
                    startMinuteOfDay = startMin,
                    durationMinutes = if (t.estimate > 0) t.estimate else 30,
                    priority = t.priority,
                    done = t.done
                )
            )
        }
        snap.dates.forEach { d ->
            val dc = Calendar.getInstance().apply { timeInMillis = d.date }
            val match = if (d.yearly) {
                (dc.get(Calendar.MONTH) + 1) == sm && dc.get(Calendar.DAY_OF_MONTH) == sd
            } else {
                dc.get(Calendar.YEAR) == sy && (dc.get(Calendar.MONTH) + 1) == sm && dc.get(Calendar.DAY_OF_MONTH) == sd
            }
            if (match) {
                list.add(
                    TimelineEventInput(
                        id = -d.id,
                        title = d.title,
                        category = Store.typeLabel(d.type),
                        startMinuteOfDay = 9 * 60,
                        durationMinutes = 30,
                        priority = 1,
                        done = false,
                        isBillOrDate = true
                    )
                )
            }
        }
        list
    }
    val unscheduled = remember(dayTasks) { dayTasks.filter { it.due == 0L } }
    val rows = remember(timedInputs, selectedIso, nowMin, nowSec) {
        TimelineLogic.buildRows(timedInputs, selectedIso == todayIso, nowMin, nowSec, minGapMinutes = 10)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header row with expandable month toggle, Today button, Location switcher, and + Add block
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showMonthGrid = !showMonthGrid }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerDate,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (showMonthGrid) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Toggle month calendar",
                    tint = c.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedIso != todayIso) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.surfaceSoft,
                        border = BorderStroke(1.dp, c.border),
                        onClick = { selectedIso = todayIso; monthOffset = 0 }
                    ) {
                        Text(
                            "Today",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.accent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    onClick = { showPlaceSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LocationOn, null, tint = c.accent, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            shortPlace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = c.accent,
                    onClick = { onAddTaskAtTime(selectedIso, (nowMin + 15).coerceAtMost(23 * 60), 30) }
                ) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, "Add block", tint = c.onAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Full Monthly Calendar Grid (default expanded) with Holidays, Full Moon, No Moon & Important Days
        AnimatedVisibility(visible = showMonthGrid) {
            val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthCal.time)
            val firstDayOffset = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
            val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)

            PmCard(padding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { monthOffset-- }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, "Previous month", tint = c.text)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(monthTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                        if (snap.calendarLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = c.accent
                            )
                        }
                    }
                    IconButton(onClick = { monthOffset++ }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ChevronRight, "Next month", tint = c.text)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEachIndexed { idx, lbl ->
                        Text(
                            lbl,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == 0) calPal.holiday.copy(alpha = 0.85f) else c.muted
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))

                val cells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
                val visibleMonthBadges = remember(visibleYear, visibleMonth1, daysInMonth, snap.calendarBadges, snap.dates, snap.recurringBills) {
                    (1..daysInMonth).associate { dayNo ->
                        val isoKey = String.format(Locale.US, "%04d-%02d-%02d", visibleYear, visibleMonth1, dayNo)
                        isoKey to CalendarDayMeta.badgeForDate(isoKey, snap.calendarBadges, snap.dates, snap.recurringBills)
                    }
                }
                for (w in 0 until cells / 7) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 1.5.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (dow in 0 until 7) {
                            val d = w * 7 + dow - firstDayOffset + 1
                            if (d !in 1..daysInMonth) {
                                Spacer(Modifier.weight(1f).height(44.dp))
                            } else {
                                val iso = String.format(Locale.US, "%04d-%02d-%02d", visibleYear, visibleMonth1, d)
                                val sel = iso == selectedIso
                                val isToday = iso == todayIso
                                val hasTasks = !pendingTasksByDay[iso].isNullOrEmpty()
                                val badge = visibleMonthBadges[iso] ?: CalendarDayBadge(iso)
                                val cellBg = when {
                                    sel -> c.accent
                                    badge.isHoliday -> calPal.holiday.copy(alpha = if (c.isDark) 0.18f else 0.11f)
                                    badge.moonPhase == MoonPhase.FULL_MOON -> calPal.fullMoon.copy(alpha = if (c.isDark) 0.14f else 0.10f)
                                    else -> Color.Transparent
                                }
                                val cellBorder = when {
                                    sel -> c.accent
                                    isToday -> c.accent.copy(alpha = 0.7f)
                                    badge.isHoliday -> calPal.holiday.copy(alpha = 0.4f)
                                    else -> Color.Transparent
                                }
                                val numColor = when {
                                    sel -> c.onAccent
                                    badge.isHoliday -> calPal.holiday
                                    isToday -> c.accent
                                    dow == 0 -> calPal.holiday.copy(alpha = 0.85f)
                                    else -> c.text
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(cellBg)
                                        .border(if (cellBorder == Color.Transparent) 0.dp else 1.dp, cellBorder, RoundedCornerShape(11.dp))
                                        .clickable { selectedIso = iso }
                                ) {
                                    // Top-right Full Moon / No Moon marker
                                    if (badge.hasMoonPhase) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 4.dp, end = 4.dp)
                                        ) {
                                            MoonPhaseDot(
                                                phase = badge.moonPhase,
                                                fullColor = if (sel) Color(0xFFFDE68A) else calPal.fullMoon,
                                                newColor = if (sel) c.onAccent else calPal.newMoon,
                                                size = 8.dp
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.align(Alignment.Center).padding(top = 1.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            "$d",
                                            fontSize = 13.sp,
                                            fontWeight = if (sel || isToday || badge.isHoliday || badge.hasMoonPhase) FontWeight.Bold else FontWeight.Medium,
                                            color = numColor,
                                            lineHeight = 14.sp
                                        )
                                        // Bottom marker dot row
                                        val dots = buildList {
                                            if (badge.isHoliday) add(if (sel) c.onAccent else calPal.holiday)
                                            if (badge.hasFestival) add(if (sel) c.onAccent.copy(alpha = 0.9f) else calPal.festival)
                                            if (badge.hasImportant) add(if (sel) c.onAccent else calPal.important)
                                            if (badge.hasBill) add(if (sel) c.onAccent else calPal.bill)
                                            if (hasTasks) add(if (sel) c.onAccent.copy(alpha = 0.85f) else c.accent)
                                        }.take(4)

                                        Spacer(Modifier.height(3.dp))
                                        if (dots.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                dots.forEach { dotColor ->
                                                    Box(Modifier.size(4.5.dp).clip(CircleShape).background(dotColor))
                                                }
                                            }
                                        } else {
                                            Spacer(Modifier.height(4.5.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                Spacer(Modifier.height(8.dp))

                // Clear marker legend
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    LegendItem("Holiday") { Box(Modifier.size(7.dp).clip(CircleShape).background(calPal.holiday)) }
                    LegendItem("Full Moon") { MoonPhaseDot(MoonPhase.FULL_MOON, calPal.fullMoon, calPal.newMoon, 8.dp) }
                    LegendItem("No Moon") { MoonPhaseDot(MoonPhase.NEW_MOON, calPal.fullMoon, calPal.newMoon, 8.dp) }
                    LegendItem("Festival") { Box(Modifier.size(7.dp).clip(CircleShape).background(calPal.festival)) }
                    LegendItem("Important") { Box(Modifier.size(7.dp).clip(CircleShape).background(calPal.important)) }
                    LegendItem("Bill") { Box(Modifier.size(7.dp).clip(CircleShape).background(calPal.bill)) }
                    LegendItem("Task") { Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent)) }
                }

                if (snap.calendarOfflineNotice) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceSoft)
                            .clickable {
                                actions.onLoadCalendarMonth(visibleYear, visibleMonth1)
                                actions.onLoadCalendarDay(selectedIso)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Offline · Fixed holidays & your dates shown. Tap to retry Tamil calendar.",
                            fontSize = 10.sp,
                            color = c.muted,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.Refresh, "Retry", tint = c.accent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Quick 7-day horizontal strip (shown when month grid is collapsed, with special-day markers!)
        AnimatedVisibility(visible = !showMonthGrid) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val stripDays = remember(selectedIso, snap.calendarBadges, snap.dates, snap.recurringBills) {
                    val base = (selectedCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                    (0 until 7).map { i ->
                        val dc = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
                        val iso = Store.dayStr(dc)
                        Triple(dc, iso, CalendarDayMeta.badgeForDate(iso, snap.calendarBadges, snap.dates, snap.recurringBills))
                    }
                }
                stripDays.forEach { (dc, iso, badge) ->
                    val active = iso == selectedIso
                    val isToday = iso == todayIso
                    val hasTasks = !pendingTasksByDay[iso].isNullOrEmpty()
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            active -> c.accent
                            badge.isHoliday -> calPal.holiday.copy(alpha = if (c.isDark) 0.18f else 0.11f)
                            else -> c.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                active -> c.accent
                                isToday -> c.accent.copy(alpha = 0.65f)
                                badge.isHoliday -> calPal.holiday.copy(alpha = 0.45f)
                                else -> c.border
                            }
                        ),
                        onClick = { selectedIso = iso }
                    ) {
                        Box(modifier = Modifier.padding(vertical = 7.dp)) {
                            if (badge.hasMoonPhase) {
                                Box(modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp)) {
                                    MoonPhaseDot(
                                        phase = badge.moonPhase,
                                        fullColor = if (active) Color(0xFFFDE68A) else calPal.fullMoon,
                                        newColor = if (active) c.onAccent else calPal.newMoon,
                                        size = 7.dp
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    SimpleDateFormat("E", Locale.getDefault()).format(dc.time).take(1),
                                    fontSize = 10.sp,
                                    color = if (active) c.onAccent.copy(alpha = 0.85f) else if (badge.isHoliday) calPal.holiday else c.muted
                                )
                                Text(
                                    dc.get(Calendar.DAY_OF_MONTH).toString(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) c.onAccent else if (badge.isHoliday) calPal.holiday else c.text
                                )
                                Spacer(Modifier.height(2.dp))
                                val dots = buildList {
                                    if (badge.isHoliday) add(if (active) c.onAccent else calPal.holiday)
                                    if (badge.hasFestival) add(if (active) c.onAccent else calPal.festival)
                                    if (badge.hasImportant) add(if (active) c.onAccent else calPal.important)
                                    if (badge.hasBill) add(if (active) c.onAccent else calPal.bill)
                                    if (hasTasks) add(if (active) c.onAccent.copy(alpha = 0.85f) else c.accent)
                                }.take(3)
                                if (dots.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        dots.forEach { Box(Modifier.size(4.dp).clip(CircleShape).background(it)) }
                                    }
                                } else {
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Tamil / Holiday / Moon / Festival / Important Dates Banner
        if (selectedBadge.hasDetails) {
            PmCard(softTint = selectedBadge.isHoliday || selectedBadge.hasMoonPhase, padding = PaddingValues(13.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPanchangTimings = !showPanchangTimings },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            selectedBadge.tamilDate.ifBlank { "Day highlights" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.text
                        )
                        val sub = buildList {
                            if (selectedBadge.vara.isNotBlank()) add(selectedBadge.vara)
                            if (selectedBadge.tithi.isNotBlank()) add(selectedBadge.tithi)
                            if (selectedBadge.nakshatra.isNotBlank()) add(selectedBadge.nakshatra)
                        }.joinToString(" · ")
                        if (sub.isNotBlank()) {
                            Text(sub, fontSize = 11.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (selectedBadge.panchangWindows.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (showPanchangTimings) "Hide" else "Timings",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent
                            )
                            Icon(
                                if (showPanchangTimings) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (selectedBadge.hasSpecialMarker) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (selectedBadge.isHoliday) {
                            MarkerChip("Holiday · ${selectedBadge.holiday}", calPal.holiday)
                        }
                        if (selectedBadge.hasMoonPhase) {
                            MarkerChip(
                                label = selectedBadge.moonLabel.ifBlank {
                                    if (selectedBadge.moonPhase == MoonPhase.FULL_MOON) "Full Moon · பௌர்ணமி"
                                    else "No Moon · அமாவாசை"
                                },
                                accent = if (selectedBadge.moonPhase == MoonPhase.FULL_MOON) calPal.fullMoon else calPal.newMoon,
                                prefixDot = {
                                    MoonPhaseDot(selectedBadge.moonPhase, calPal.fullMoon, calPal.newMoon, 8.dp)
                                }
                            )
                        }
                        selectedBadge.festivals.forEach { MarkerChip(it, calPal.festival) }
                        selectedBadge.observances.forEach { MarkerChip(it, calPal.festival) }
                        selectedBadge.importantDates.forEach { MarkerChip("★ $it", calPal.important) }
                        selectedBadge.recurringBills.forEach { MarkerChip("Bill · $it", calPal.bill) }
                    }
                }

                AnimatedVisibility(visible = showPanchangTimings && selectedBadge.panchangWindows.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                        Spacer(Modifier.height(2.dp))
                        selectedBadge.panchangWindows.forEach { (label, range) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.muted)
                                Text(range, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = c.text)
                            }
                        }
                        Text(
                            "Panchangam: fatcalendar.com · CC BY 4.0",
                            fontSize = 9.5.sp,
                            color = c.muted.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }

        // Visual Vertical Day Timeline
        SectionLabel("DAY TIMELINE · ${if (selectedIso == todayIso) "TODAY" else SimpleDateFormat("d MMM", Locale.getDefault()).format(selectedCal.time).uppercase(Locale.getDefault())}")

        if (rows.isEmpty()) {
            PmCard(softTint = true, padding = PaddingValues(18.dp)) {
                Text("Open day ahead", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Schedule timed blocks to see them laid out vertically with free-time gaps and a live in-progress ring.",
                    fontSize = 13.sp,
                    color = c.muted
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.accent,
                        onClick = { onAddTaskAtTime(selectedIso, 9 * 60, 60) }
                    ) {
                        Text("+ Block 9:00 AM", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.onAccent, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        onClick = { actions.onSmartPlan() }
                    ) {
                        Text("Smart-Plan Day", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEach { row ->
                    when (row.kind) {
                        TimelineRowKind.SECTION -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    TimelineLogic.formatClock(row.startMinute),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFB5A0F0),
                                    modifier = Modifier.width(46.dp),
                                    textAlign = TextAlign.End
                                )
                                Spacer(Modifier.width(10.dp))
                                Icon(Icons.Rounded.PushPin, null, tint = Color(0xFFB5A0F0), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.WorkOutline, null, tint = Color(0xFFB5A0F0), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(row.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB5A0F0))
                            }
                        }
                        TimelineRowKind.FREE_GAP -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Spacer(Modifier.width(46.dp))
                                Spacer(Modifier.width(14.dp))
                                Canvas(modifier = Modifier.width(4.dp).fillMaxHeight()) {
                                    drawLine(
                                        color = c.muted.copy(alpha = 0.45f),
                                        start = Offset(size.width / 2f, 0f),
                                        end = Offset(size.width / 2f, size.height),
                                        strokeWidth = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    "${TimelineLogic.formatDuration(row.durationMinutes)} free",
                                    fontSize = 12.sp,
                                    color = c.muted,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.border),
                                    onClick = { onAddTaskAtTime(selectedIso, row.startMinute, row.durationMinutes.coerceAtMost(60)) }
                                ) {
                                    Text(
                                        "Add",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.text,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        TimelineRowKind.EVENT -> {
                            val blockColor = Color(row.colorArgb)
                            val isActive = row.status == TimelineStatus.IN_PROGRESS
                            val isPast = row.status == TimelineStatus.PAST
                            val taskObj = if (row.taskId > 0L) snap.tasks.firstOrNull { it.id == row.taskId } else null

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.width(46.dp).fillMaxHeight(),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        TimelineLogic.formatClock(row.startMinute),
                                        fontSize = 11.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (isActive) blockColor else c.muted
                                    )
                                    if (isPast || row.durationMinutes >= 30) {
                                        Text(
                                            TimelineLogic.formatClock(row.endMinute),
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = c.muted.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))

                                Box(
                                    modifier = Modifier
                                        .width(9.dp)
                                        .fillMaxHeight()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(blockColor.copy(alpha = if (isPast) 0.65f else 1f))
                                )
                                Spacer(Modifier.width(10.dp))

                                val cardShape = RoundedCornerShape(18.dp)
                                val cardBg = when {
                                    isActive -> Brush.horizontalGradient(
                                        listOf(
                                            blockColor.copy(alpha = if (c.isDark) 0.34f else 0.22f),
                                            blockColor.copy(alpha = if (c.isDark) 0.18f else 0.10f)
                                        )
                                    )
                                    row.status == TimelineStatus.UPCOMING && row.startsInMinutes in 1..60 -> Brush.horizontalGradient(
                                        listOf(blockColor.copy(alpha = if (c.isDark) 0.18f else 0.12f), c.surface)
                                    )
                                    else -> Brush.horizontalGradient(listOf(c.surface, c.surface))
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(if (isPast) 0.58f else 1f)
                                        .clip(cardShape)
                                        .background(cardBg)
                                        .border(
                                            width = if (isActive) 1.5.dp else 1.dp,
                                            color = if (isActive) blockColor.copy(alpha = 0.7f) else c.border,
                                            shape = cardShape
                                        )
                                        .clickable {
                                            if (isActive && taskObj != null) {
                                                actions.onStartFocus((row.remainingSeconds).coerceAtLeast(60), taskObj.id, taskObj.title)
                                            } else if (taskObj != null) {
                                                onEditTask(taskObj)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = if (isActive) 16.dp else 12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isActive) {
                                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                                Canvas(Modifier.size(48.dp)) {
                                                    val s = 4.dp.toPx()
                                                    drawArc(
                                                        color = blockColor.copy(alpha = 0.25f),
                                                        startAngle = -90f,
                                                        sweepAngle = 360f,
                                                        useCenter = false,
                                                        style = Stroke(s, cap = StrokeCap.Round),
                                                        topLeft = Offset(s / 2, s / 2),
                                                        size = Size(size.width - s, size.height - s)
                                                    )
                                                    drawArc(
                                                        color = blockColor,
                                                        startAngle = -90f,
                                                        sweepAngle = 360f * (1f - row.progressFraction),
                                                        useCenter = false,
                                                        style = Stroke(s, cap = StrokeCap.Round),
                                                        topLeft = Offset(s / 2, s / 2),
                                                        size = Size(size.width - s, size.height - s)
                                                    )
                                                }
                                                Icon(
                                                    timelineIcon(row.title, row.category, row.isBillOrDate),
                                                    null,
                                                    tint = blockColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                timelineIcon(row.title, row.category, row.isBillOrDate),
                                                null,
                                                tint = blockColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    row.title,
                                                    fontSize = if (isActive) 16.sp else 14.sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                    color = c.text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    TimelineLogic.formatDuration(row.durationMinutes),
                                                    fontSize = 11.sp,
                                                    color = c.muted
                                                )
                                            }
                                            if (isActive) {
                                                Spacer(Modifier.height(6.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = blockColor.copy(alpha = 0.25f)
                                                    ) {
                                                        Text(
                                                            "● in progress",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (c.isDark) Color.White else c.text,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Rounded.Schedule, null, tint = c.muted, modifier = Modifier.size(13.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            String.format(Locale.US, "%02d:%02d", row.remainingSeconds / 60, row.remainingSeconds % 60),
                                                            fontSize = 17.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = c.text
                                                        )
                                                    }
                                                }
                                            } else if (row.status == TimelineStatus.UPCOMING && row.startsInMinutes in 1..180) {
                                                Text(
                                                    "starts in ${row.startsInMinutes} min",
                                                    fontSize = 11.sp,
                                                    color = blockColor,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        if (taskObj != null && !isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(if (taskObj.done) blockColor else Color.Transparent)
                                                    .border(1.5.dp, if (taskObj.done) blockColor else c.muted.copy(alpha = 0.5f), CircleShape)
                                                    .clickable { actions.onToggleTaskDone(taskObj) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (taskObj.done) Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unscheduled tasks tray
        if (unscheduled.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionLabel("ANYTIME · ${unscheduled.size}")
            PmCard(padding = PaddingValues(14.dp)) {
                unscheduled.forEachIndexed { idx, task ->
                    if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                    TaskListRow(
                        task = task,
                        onToggle = { actions.onToggleTaskDone(task) },
                        onOpen = { onEditTask(task) },
                        onFocus = { actions.onStartFocus((if (task.estimate > 0) task.estimate else 25) * 60, task.id, task.title) }
                    )
                }
            }
        }
    }

    if (showPlaceSheet) {
        var input by remember(snap.calendarPlace) { mutableStateOf(snap.calendarPlace) }
        ModalBottomSheet(
            onDismissRequest = { showPlaceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface,
            contentColor = c.text
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Calendar Location", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                Text(
                    "Tamil dates, moon phases & Panchangam timings adjust for your city.",
                    fontSize = 12.sp,
                    color = c.muted
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Town or city") },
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CalendarDayMeta.QUICK_PLACES.forEach { placeOption ->
                        val active = input.equals(placeOption, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) c.accent else c.surfaceSoft,
                            border = BorderStroke(1.dp, if (active) c.accent else c.border),
                            onClick = { input = placeOption }
                        ) {
                            Text(
                                placeOption.substringBefore(','),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) c.onAccent else c.text,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val cleaned = input.trim()
                        if (cleaned.length >= 2) {
                            actions.onChangeCalendarPlace(cleaned)
                            showPlaceSheet = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Location", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
