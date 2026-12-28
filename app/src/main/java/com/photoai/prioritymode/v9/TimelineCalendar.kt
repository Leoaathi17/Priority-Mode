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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
        isBill || s.contains("bill") || s.contains("rent") || s.contains("emi") || s.contains("pay") -> Icons.Rounded.ReceiptLong
        s.contains("meet") || s.contains("team") || s.contains("call") -> Icons.Rounded.Groups
        s.contains("coffee") || s.contains("tea") || s.contains("chai") -> Icons.Rounded.Coffee
        s.contains("lunch") || s.contains("dinner") || s.contains("breakfast") || s.contains("food") -> Icons.Rounded.Restaurant
        s.contains("gym") || s.contains("run") || s.contains("walk") || s.contains("workout") -> Icons.Rounded.DirectionsRun
        s.contains("journal") || s.contains("note") || s.contains("plan") -> Icons.Rounded.EditNote
        s.contains("deep") || s.contains("code") || s.contains("work") || s.contains("laptop") -> Icons.Rounded.LaptopMac
        else -> Icons.Rounded.TaskAlt
    }
}

/**
 * Structured-style vertical visual day timeline calendar:
 * - Expandable date header ("Tuesday, 31 March ^") with collapsible month grid
 * - Left time axis + colored vertical capsule spine + dashed line for free gaps
 * - Dimmed past/completed blocks, free gap "+ Add" pills, section pins
 * - Highlighted LIVE "in progress" card with circular ring & ticking countdown
 * - Upcoming "starts in X min" card + unscheduled day tasks + Tamil Calendar link
 */
@Composable
fun TimelineCalendarSection(
    snap: V9Snapshot,
    actions: V9Actions,
    onAddTaskAtTime: (dayIso: String, startMinute: Int, durationMinutes: Int) -> Unit,
    onEditTask: (Task) -> Unit
) {
    val c = LocalPmColors.current
    val todayIso = Store.today()
    var selectedIso by remember { mutableStateOf(todayIso) }
    var monthOffset by remember { mutableIntStateOf(0) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(selectedIso == todayIso) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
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

    val nowCal = remember(nowMs) { Calendar.getInstance().apply { timeInMillis = nowMs } }
    val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val nowSec = nowCal.get(Calendar.SECOND)

    // Collect timed tasks + bills/dates for the selected day
    val dayTasks = remember(snap.tasks, selectedIso, snap.dataVersion) {
        snap.tasks.filter { t ->
            val dueDay = if (t.due > 0L) Store.dayStr(Calendar.getInstance().apply { timeInMillis = t.due }) else ""
            dueDay == selectedIso || (dueDay.isBlank() && t.planDay == selectedIso)
        }
    }
    val timedInputs = remember(dayTasks, snap.dates, selectedIso) {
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
            if (Store.dayStr(dc) == selectedIso) {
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
        // Expandable Date Header matching reference photo
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showMonthPicker = !showMonthPicker }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerDate,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (showMonthPicker) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Toggle calendar grid",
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    onClick = { actions.onOpenTamilCalendar() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, null, tint = c.accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tamil", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text)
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

        // Quick 7-day horizontal strip for super fast day switching
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val base = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            for (i in 0 until 7) {
                val dc = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
                val iso = Store.dayStr(dc)
                val active = iso == selectedIso
                val isToday = iso == todayIso
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) c.accent else c.surface,
                    border = BorderStroke(1.dp, when {
                        active -> c.accent
                        isToday -> c.accent.copy(alpha = 0.6f)
                        else -> c.border
                    }),
                    onClick = { selectedIso = iso }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            SimpleDateFormat("E", Locale.getDefault()).format(dc.time).take(1),
                            fontSize = 10.sp,
                            color = if (active) c.onAccent.copy(alpha = 0.85f) else c.muted
                        )
                        Text(
                            dc.get(Calendar.DAY_OF_MONTH).toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) c.onAccent else c.text
                        )
                    }
                }
            }
        }

        // Collapsible Full Month Picker
        AnimatedVisibility(visible = showMonthPicker) {
            val monthCal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, monthOffset)
            }
            val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthCal.time)
            val firstDayOffset = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
            val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val taskByDay = snap.tasks.filter { !it.done }.groupBy { t ->
                if (t.due > 0L) Store.dayStr(Calendar.getInstance().apply { timeInMillis = t.due }) else t.planDay
            }
            PmCard(padding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { monthOffset-- }) { Icon(Icons.Rounded.ChevronLeft, null, tint = c.text) }
                    Text(monthTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                    IconButton(onClick = { monthOffset++ }) { Icon(Icons.Rounded.ChevronRight, null, tint = c.text) }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                        Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.muted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                val cells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
                for (w in 0 until cells / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (dow in 0 until 7) {
                            val d = w * 7 + dow - firstDayOffset + 1
                            if (d !in 1..daysInMonth) {
                                Spacer(Modifier.weight(1f).height(36.dp))
                            } else {
                                val dc = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, d) }
                                val iso = Store.dayStr(dc)
                                val sel = iso == selectedIso
                                val hasTasks = !taskByDay[iso].isNullOrEmpty()
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) c.accent else Color.Transparent)
                                        .clickable {
                                            selectedIso = iso
                                            showMonthPicker = false
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "$d",
                                        fontSize = 12.sp,
                                        fontWeight = if (sel || iso == todayIso) FontWeight.Bold else FontWeight.Normal,
                                        color = if (sel) c.onAccent else if (iso == todayIso) c.accent else c.text
                                    )
                                    if (hasTasks) {
                                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (sel) c.onAccent else c.accent))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Visual Vertical Timeline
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
                                // Time column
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

                                // Vertical colored capsule spine
                                Box(
                                    modifier = Modifier
                                        .width(9.dp)
                                        .fillMaxHeight()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(blockColor.copy(alpha = if (isPast) 0.65f else 1f))
                                )
                                Spacer(Modifier.width(10.dp))

                                // Card body
                                val cardShape = RoundedCornerShape(18.dp)
                                val cardBg = when {
                                    isActive -> Brush.horizontalGradient(
                                        listOf(blockColor.copy(alpha = if (c.isDark) 0.34f else 0.22f), blockColor.copy(alpha = if (c.isDark) 0.18f else 0.10f))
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
            SectionLabel("ANYTIME TODAY · ${unscheduled.size}")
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
}
