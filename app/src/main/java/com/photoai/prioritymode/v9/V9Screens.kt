package com.photoai.prioritymode.v9

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.AppEntry
import com.photoai.prioritymode.Store
import com.photoai.prioritymode.Task
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun fmtTime(seconds: Int): String =
    String.format(Locale.US, "%02d:%02d", (seconds / 60).coerceAtLeast(0), (seconds % 60).coerceAtLeast(0))

private fun fmtMoney(amount: Double): String =
    if (amount == amount.toLong().toDouble()) String.format(Locale.getDefault(), "%,d", amount.toLong())
    else String.format(Locale.getDefault(), "%,.2f", amount)

@Composable
internal fun StatusPill(label: String, highlight: Boolean) {
    val c = LocalPmColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlight) c.accent else c.surfaceSoft,
        border = BorderStroke(1.dp, if (highlight) c.accent else c.border)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlight) c.onAccent else c.muted,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    Surface(
        shape = RoundedCornerShape((cfg.clampedRadiusDp * 0.8f).coerceAtLeast(10f).dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val active = idx == selected
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape((cfg.clampedRadiusDp * 0.6f).coerceAtLeast(8f).dp),
                    color = if (active) c.accent else Color.Transparent,
                    onClick = { onSelect(idx) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) c.onAccent else c.muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TaskListRow(
    task: Task,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onFocus: () -> Unit,
    onPostpone: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val c = LocalPmColors.current
    val pColor = when (task.priority) {
        2 -> c.high
        1 -> c.medium
        else -> c.low
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (task.done) c.accent else Color.Transparent)
                .border(2.dp, if (task.done) c.accent else pColor, CircleShape)
                .clickable { onToggle() },
            contentAlignment = Alignment.Center
        ) {
            if (task.done) {
                Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (task.done) c.muted else c.text,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                if (task.estimate > 0) add("${task.estimate}m")
                if (task.category.isNotBlank()) add("#${task.category}")
                if (task.due > 0L) add(SimpleDateFormat("h:mm a", Locale.getDefault()).format(task.due))
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, fontSize = 11.sp, color = c.muted)
            }
        }
        if (!task.done) {
            IconButton(onClick = onFocus, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.PlayArrow, "Start focus", tint = c.accent, modifier = Modifier.size(20.dp))
            }
        }
        if (onPostpone != null) {
            IconButton(onClick = onPostpone, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Schedule, "Postpone", tint = c.muted, modifier = Modifier.size(16.dp))
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = c.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun HomeScreen(
    snap: V9Snapshot,
    actions: V9Actions,
    nowMillis: Long,
    onOpenSearch: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenFocusTab: () -> Unit,
    onOpenMoney: () -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    var quickText by remember { mutableStateOf("") }

    val cal = remember(nowMillis / 60_000L) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val hr = cal.get(Calendar.HOUR_OF_DAY)
    val greeting = when {
        hr < 12 -> "Good morning"
        hr < 17 -> "Good afternoon"
        hr < 21 -> "Good evening"
        else -> "Good night"
    }
    val todayKey = Store.today()
    val pendingToday = remember(snap.tasks, snap.dataVersion) {
        snap.tasks.filter { !it.done }
            .sortedWith(compareByDescending<Task> { it.planDay == todayKey }.thenByDescending { it.priority })
    }
    val doneToday = remember(snap.tasks, snap.dataVersion) {
        snap.tasks.count { it.done && it.doneAt > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.doneAt }) == todayKey }
    }
    val dockApps = remember(snap.apps, snap.essentialPkgs, snap.appsLoaded) {
        if (!snap.appsLoaded) emptyList() else snap.apps.filter { it.pkg in snap.essentialPkgs }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Dynamic Header matching AppearanceConfig.headerStyle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    when (cfg.headerStyle) {
                        HeaderStyle.SERIF -> {
                            Text(
                                greeting,
                                fontSize = 30.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Normal,
                                color = c.text
                            )
                            Text(
                                SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(nowMillis).uppercase(Locale.getDefault()),
                                fontSize = 11.sp,
                                letterSpacing = 1.2.sp,
                                color = c.muted
                            )
                        }
                        HeaderStyle.DATE -> {
                            Text(
                                SimpleDateFormat("d MMM", Locale.getDefault()).format(nowMillis).uppercase(Locale.getDefault()),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = c.text
                            )
                            Text(
                                "${SimpleDateFormat("EEE", Locale.getDefault()).format(nowMillis).uppercase(Locale.getDefault())} · ${snap.focusMode.uppercase(Locale.getDefault())}",
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                color = c.muted
                            )
                        }
                        HeaderStyle.CLOCK -> {
                            Text(
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(nowMillis),
                                fontSize = 42.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-1).sp,
                                color = c.text
                            )
                            Text(
                                "${SimpleDateFormat("EEE · d MMM", Locale.getDefault()).format(nowMillis).uppercase(Locale.getDefault())} · ${if (snap.focusActive) "FOCUSING" else "READY"}",
                                fontSize = 11.sp,
                                letterSpacing = 1.2.sp,
                                color = if (snap.focusActive) c.accent else c.muted
                            )
                        }
                        HeaderStyle.MINIMAL -> {
                            Text(
                                "Priority Mode",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.text
                            )
                            Text(
                                "${SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(nowMillis)} · ${pendingToday.size} open",
                                fontSize = 12.sp,
                                color = c.muted
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        onClick = onOpenStudio
                    ) {
                        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Palette, "Appearance Studio", tint = c.text, modifier = Modifier.size(18.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        onClick = onOpenSearch
                    ) {
                        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Search, "Global Search", tint = c.text, modifier = Modifier.size(18.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = c.accent,
                        onClick = onOpenQuickAdd
                    ) {
                        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, "Quick Capture", tint = c.onAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // Focus Dial Card
        if (cfg.showFocus) {
            item {
                PmCard(softTint = true, padding = PaddingValues(18.dp), onClick = onOpenFocusTab) {
                    val frac = if (snap.focusActive) {
                        (snap.focusRemainingSeconds.toFloat() / snap.focusTotalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    FocusDial(
                        timeText = if (snap.focusActive) fmtTime(snap.focusRemainingSeconds) else "25:00",
                        subtitle = when {
                            snap.focusActive && snap.focusTaskTitle.isNotBlank() -> snap.focusTaskTitle
                            snap.focusActive -> "Deep work active"
                            else -> "${snap.focusMode} mode · Tap to focus"
                        },
                        progressFraction = frac,
                        active = snap.focusActive,
                        style = cfg.dialStyle,
                        diameter = 166.dp,
                        onPrimaryClick = {
                            if (snap.focusActive) actions.onExtendFocus(5)
                            else actions.onStartFocus(25 * 60, 0L, "")
                        },
                        onSecondaryClick = if (snap.focusActive) ({ actions.onStopFocus() }) else null
                    )
                }
            }
        }

        // Money & Streak Strip
        if (cfg.showMetrics) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(14.dp), onClick = onOpenMoney) {
                        Text("Money · Today", fontSize = 11.sp, color = c.muted)
                        Spacer(Modifier.height(2.dp))
                        Text("₹${fmtMoney(snap.expenseSummary.todayTotal)}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text("₹${fmtMoney(snap.expenseSummary.monthTotal)} mo", fontSize = 11.sp, color = c.muted)
                    }
                    PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(14.dp), onClick = onOpenFocusTab) {
                        Text("Focus Streak", fontSize = 11.sp, color = c.muted)
                        Spacer(Modifier.height(2.dp))
                        Text("${snap.focusStreakDays} day${if (snap.focusStreakDays == 1) "" else "s"}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text("$doneToday done today", fontSize = 11.sp, color = c.muted)
                    }
                }
            }
        }

        // Today's Tasks + Inline Quick Add
        if (cfg.showTasks) {
            item {
                PmCard(padding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TODAY", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                        Text(
                            "See all ›",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent,
                            modifier = Modifier.clickable { onOpenPlan() }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (pendingToday.isEmpty()) {
                        Text("You're all caught up for today.", fontSize = 13.sp, color = c.muted, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        pendingToday.take(4).forEachIndexed { idx, task ->
                            if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.65f)))
                            TaskListRow(
                                task = task,
                                onToggle = { actions.onToggleTaskDone(task) },
                                onOpen = { actions.onOpenTaskEditor(task) },
                                onFocus = { actions.onStartFocus((if (task.estimate > 0) task.estimate else 25) * 60, task.id, task.title) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = quickText,
                        onValueChange = { quickText = it },
                        placeholder = { Text("Quick add (e.g. Call Raj 5pm !high)", fontSize = 12.sp, color = c.muted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.border,
                            focusedTextColor = c.text,
                            unfocusedTextColor = c.text
                        ),
                        trailingIcon = {
                            IconButton(onClick = {
                                if (quickText.isNotBlank()) {
                                    actions.onQuickAddTask(quickText)
                                    quickText = ""
                                }
                            }) {
                                Icon(Icons.Rounded.Add, "Add", tint = c.accent)
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (quickText.isNotBlank()) {
                                actions.onQuickAddTask(quickText)
                                quickText = ""
                            }
                        })
                    )
                }
            }
        }

        // Habit check-off pills
        if (cfg.showHabits && snap.habits.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(snap.habits) { habit ->
                        val done = habit in snap.doneHabitsToday
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (done) c.accent else c.surface,
                            border = BorderStroke(1.dp, if (done) c.accent else c.border),
                            onClick = { actions.onToggleHabit(habit) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (done) {
                                    Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    habit,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (done) c.onAccent else c.text
                                )
                            }
                        }
                    }
                }
            }
        }

        // Essentials Dock
        if (cfg.showDock) {
            item {
                PmCard(padding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
                    if (dockApps.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { actions.onChooseDockApps() }.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Apps, null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose up to 5 essential dock apps", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            dockApps.forEach { app ->
                                val bmp = remember(app.pkg) { actions.onGetAppIconBitmap(app.pkg) }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { actions.onLaunchApp(app) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = app.label,
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(app.label.take(1), fontWeight = FontWeight.Bold, color = c.text)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        app.label,
                                        fontSize = 10.sp,
                                        color = c.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlanScreen(snap: V9Snapshot, actions: V9Actions) {
    val c = LocalPmColors.current
    var subTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("All") }
    var monthOffset by remember { mutableIntStateOf(0) }
    var selectedDayIso by remember { mutableStateOf(Store.today()) }

    val todayKey = Store.today()
    val filtered = remember(snap.tasks, filter, snap.dataVersion) {
        val pending = snap.tasks.filter { !it.done }
        when (filter) {
            "High" -> pending.filter { it.priority >= 2 }
            "Today" -> pending.filter { it.planDay == todayKey || (it.due > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.due }) == todayKey) }
            "Upcoming" -> pending.filter { it.planDay != todayKey }
            else -> pending
        }.sortedWith(compareByDescending<Task> { it.priority }.thenBy { if (it.due == 0L) Long.MAX_VALUE else it.due })
    }
    val completed = remember(snap.tasks, snap.dataVersion) {
        snap.tasks.filter { it.done }.sortedByDescending { it.doneAt }.take(15)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("PLAN", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
            Text("Your Schedule", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(listOf("My Day", "Calendar", "Dates"), subTab) { subTab = it }
        }

        when (subTab) {
            0 -> {
                item {
                    val doneToday = snap.tasks.count { it.done && it.doneAt > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.doneAt }) == todayKey }
                    val totalToday = snap.tasks.count { it.planDay == todayKey }.coerceAtLeast(1)
                    val pct = (doneToday.toFloat() / totalToday.toFloat()).coerceIn(0f, 1f)
                    PmCard(softTint = true, padding = PaddingValues(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Today's progress", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text("${(pct * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.accent)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = c.accent,
                            trackColor = c.border
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "High", "Today", "Upcoming").forEach { f ->
                            val active = filter == f
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) c.accent else c.surface,
                                border = BorderStroke(1.dp, if (active) c.accent else c.border),
                                onClick = { filter = f }
                            ) {
                                Text(f, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { actions.onOpenTaskEditor(null) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+ New Task", fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            onClick = { actions.onSmartPlan() }
                        ) {
                            Text("Smart Plan", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            onClick = { actions.onTemplates() }
                        ) {
                            Text("Templates", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
                        }
                    }
                }
                item {
                    PmCard(padding = PaddingValues(16.dp)) {
                        if (filtered.isEmpty()) {
                            Text("No pending tasks in this view.", fontSize = 13.sp, color = c.muted)
                        } else {
                            filtered.forEachIndexed { idx, task ->
                                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                                TaskListRow(
                                    task = task,
                                    onToggle = { actions.onToggleTaskDone(task) },
                                    onOpen = { actions.onOpenTaskEditor(task) },
                                    onFocus = { actions.onStartFocus((if (task.estimate > 0) task.estimate else 25) * 60, task.id, task.title) },
                                    onPostpone = { actions.onPostponeTask(task) },
                                    onDelete = { actions.onDeleteTask(task) }
                                )
                            }
                        }
                    }
                }
                if (completed.isNotEmpty()) {
                    item {
                        SectionLabel("COMPLETED · ${completed.size}")
                        Spacer(Modifier.height(6.dp))
                        PmCard(padding = PaddingValues(16.dp)) {
                            completed.forEachIndexed { idx, task ->
                                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.5f)))
                                TaskListRow(
                                    task = task,
                                    onToggle = { actions.onToggleTaskDone(task) },
                                    onOpen = { actions.onOpenTaskEditor(task) },
                                    onFocus = {},
                                    onDelete = { actions.onDeleteTask(task) }
                                )
                            }
                        }
                    }
                }
            }
            1 -> {
                val monthCal = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, monthOffset)
                }
                val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthCal.time)
                val firstDayOffset = (monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
                val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val taskByDay = snap.tasks.filter { !it.done }.groupBy { t ->
                    if (t.due > 0L) Store.dayStr(Calendar.getInstance().apply { timeInMillis = t.due })
                    else t.planDay
                }
                item {
                    PmCard(padding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { monthOffset-- }) { Icon(Icons.Rounded.ChevronLeft, null, tint = c.text) }
                            Text(monthTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                            IconButton(onClick = { monthOffset++ }) { Icon(Icons.Rounded.ChevronRight, null, tint = c.text) }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.muted)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        val totalCells = ((firstDayOffset + daysInMonth + 6) / 7) * 7
                        for (week in 0 until totalCells / 7) {
                            Row(Modifier.fillMaxWidth()) {
                                for (dow in 0 until 7) {
                                    val cell = week * 7 + dow - firstDayOffset + 1
                                    if (cell !in 1..daysInMonth) {
                                        Spacer(Modifier.weight(1f).height(42.dp))
                                    } else {
                                        val dc = (monthCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, cell) }
                                        val iso = Store.dayStr(dc)
                                        val selected = iso == selectedDayIso
                                        val dayTasks = taskByDay[iso].orEmpty()
                                        val maxPri = dayTasks.maxOfOrNull { it.priority }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) c.accent else Color.Transparent)
                                                .clickable { selectedDayIso = iso },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                "$cell",
                                                fontSize = 13.sp,
                                                fontWeight = if (selected || iso == todayKey) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    selected -> c.onAccent
                                                    iso == todayKey -> c.accent
                                                    else -> c.text
                                                }
                                            )
                                            if (maxPri != null) {
                                                Box(
                                                    Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                selected -> c.onAccent
                                                                maxPri >= 2 -> c.high
                                                                maxPri == 1 -> c.medium
                                                                else -> c.low
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    val agenda = taskByDay[selectedDayIso].orEmpty()
                    PmCard(padding = PaddingValues(16.dp)) {
                        Text("AGENDA · $selectedDayIso", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                        Spacer(Modifier.height(6.dp))
                        if (agenda.isEmpty()) Text("No tasks scheduled on this day.", fontSize = 13.sp, color = c.muted)
                        else agenda.forEach { t ->
                            TaskListRow(t, { actions.onToggleTaskDone(t) }, { actions.onOpenTaskEditor(t) }, { actions.onStartFocus(25 * 60, t.id, t.title) })
                        }
                    }
                }
                item {
                    PmCard(padding = PaddingValues(14.dp), onClick = { actions.onOpenTamilCalendar() }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("Tamil Calendar & Panchangam", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text("Festivals, Rahu Kalam, Nalla Neram & holidays", fontSize = 12.sp, color = c.muted)
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
                        }
                    }
                }
            }
            else -> {
                item {
                    Button(
                        onClick = { actions.onAddDate() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Add Important Date", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (snap.dates.isEmpty()) {
                    item { Text("No important dates saved yet. Track birthdays, renewals & expiries.", fontSize = 13.sp, color = c.muted) }
                } else {
                    items(snap.dates.sortedBy { it.date }) { d ->
                        val days = Store.daysUntil(d.date)
                        PmCard(padding = PaddingValues(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(d.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                    Text("${Store.typeLabel(d.type)} · ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(d.date)}", fontSize = 12.sp, color = c.muted)
                                }
                                StatusPill(if (days == 0) "TODAY" else if (days > 0) "IN ${days}D" else "PAST", days in 0..7)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppsScreen(snap: V9Snapshot, actions: V9Actions) {
    val c = LocalPmColors.current
    var query by remember { mutableStateOf("") }

    val selectedApps = remember(snap.apps, snap.selectedAppPkgs, snap.hiddenAppPkgs, query, snap.appsLoaded) {
        if (!snap.appsLoaded) emptyList()
        else snap.apps.filter {
            it.pkg in snap.selectedAppPkgs &&
                it.pkg !in snap.hiddenAppPkgs &&
                (query.isBlank() || it.label.contains(query, ignoreCase = true))
        }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }
    val cols = snap.appColumns.coerceIn(3, 5)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("MINIMAL DRAWER", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
                    Text("Apps", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 4, 5).forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (cols == n) c.accent else c.surface,
                            border = BorderStroke(1.dp, if (cols == n) c.accent else c.border),
                            onClick = { actions.onSetAppColumns(n) }
                        ) {
                            Text("${n}×", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (cols == n) c.onAccent else c.muted, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter selected apps…", fontSize = 13.sp, color = c.muted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { actions.onChooseDrawerApps() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Choose Apps for Drawer", fontWeight = FontWeight.SemiBold)
            }
        }

        if (!snap.appsLoaded) {
            item { Text("Loading your apps…", fontSize = 14.sp, color = c.muted) }
        } else if (selectedApps.isEmpty()) {
            item {
                PmCard(padding = PaddingValues(18.dp)) {
                    Text("Your distraction-free drawer is empty.", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap above to keep only the apps you intentionally use every day.", fontSize = 13.sp, color = c.muted)
                }
            }
        } else {
            items(selectedApps.chunked(cols)) { rowApps ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowApps.forEach { app ->
                        val bmp = remember(app.pkg) { actions.onGetAppIconBitmap(app.pkg) }
                        PmCard(
                            modifier = Modifier.weight(1f),
                            padding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
                            onClick = { actions.onLaunchApp(app) }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (bmp != null) {
                                    Image(bmp.asImageBitmap(), app.label, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
                                } else {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceSoft), contentAlignment = Alignment.Center) {
                                        Text(app.label.take(1), fontWeight = FontWeight.Bold, color = c.text)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, fontSize = 11.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    repeat(cols - rowApps.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun FocusScreen(snap: V9Snapshot, actions: V9Actions) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    var subTab by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("DEEP WORK", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
            Text("Focus", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(listOf("Timer", "Stats", "Modes"), subTab) { subTab = it }
        }

        when (subTab) {
            0 -> {
                item {
                    PmCard(softTint = true, padding = PaddingValues(20.dp)) {
                        val frac = if (snap.focusActive) {
                            (snap.focusRemainingSeconds.toFloat() / snap.focusTotalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        FocusDial(
                            timeText = if (snap.focusActive) fmtTime(snap.focusRemainingSeconds) else "25:00",
                            subtitle = when {
                                snap.focusActive && snap.focusTaskTitle.isNotBlank() -> snap.focusTaskTitle
                                snap.focusActive -> "Stay with your priority"
                                else -> "Tap a preset below to begin"
                            },
                            progressFraction = frac,
                            active = snap.focusActive,
                            style = cfg.dialStyle,
                            diameter = 212.dp,
                            onPrimaryClick = {
                                if (snap.focusActive) actions.onExtendFocus(5)
                                else actions.onStartFocus(25 * 60, 0L, "")
                            },
                            onSecondaryClick = if (snap.focusActive) ({ actions.onStopFocus() }) else null
                        )
                    }
                }
                if (!snap.focusActive) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 15, 25, 45, 60).forEach { mins ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (mins == 25) c.accent else c.surface,
                                    border = BorderStroke(1.dp, if (mins == 25) c.accent else c.border),
                                    onClick = { actions.onStartFocus(mins * 60, 0L, "") }
                                ) {
                                    Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                        Text("${mins}m", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (mins == 25) c.onAccent else c.text)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    PmCard(padding = PaddingValues(14.dp), onClick = { actions.onChooseFocusApps() }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Allowed apps during Focus", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
                        }
                    }
                }
                item {
                    PmCard(padding = PaddingValues(14.dp), onClick = { if (!snap.usageAccessGranted) actions.onOpenUsageSettings() }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("App-switch detection", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(
                                    if (snap.usageAccessGranted) "Monitoring distractions during active sessions" else "Optional: allow Usage Access to track switches",
                                    fontSize = 12.sp,
                                    color = c.muted
                                )
                            }
                            StatusPill(if (snap.usageAccessGranted) "ON" else "ALLOW", snap.usageAccessGranted)
                        }
                    }
                }
            }
            1 -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                            Text("Today", fontSize = 11.sp, color = c.muted)
                            Text("${snap.focusTodaySeconds / 60}m", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.text)
                        }
                        PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                            Text("7 Days", fontSize = 11.sp, color = c.muted)
                            Text("${snap.focusWeekSeconds / 60}m", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.text)
                        }
                        PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp)) {
                            Text("Sessions", fontSize = 11.sp, color = c.muted)
                            Text("${snap.focusCompletedSessions}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.text)
                        }
                    }
                }
                item {
                    PmCard(softTint = true, padding = PaddingValues(16.dp)) {
                        Text("CONSISTENCY STREAK", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                        Spacer(Modifier.height(4.dp))
                        Text("${snap.focusStreakDays} day${if (snap.focusStreakDays == 1) "" else "s"}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = c.accent)
                        Text("${snap.focusCompletedSessions} completed focus sessions total", fontSize = 12.sp, color = c.muted)
                    }
                }
                item {
                    val maxSec = (snap.focusLast7Days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    PmCard(padding = PaddingValues(16.dp)) {
                        Text("LAST 7 DAYS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            snap.focusLast7Days.forEach { (day, sec) ->
                                val barFrac = (sec.toFloat() / maxSec.toFloat()).coerceIn(0.06f, 1f)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text("${sec / 60}m", fontSize = 9.sp, color = c.muted)
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(22.dp)
                                            .height((78 * barFrac).dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sec > 0) c.accent else c.border)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(day, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = c.muted)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val modes = listOf(
                    "Normal" to "All selected apps and standard alerts",
                    "Work" to "Deep work priorities and quiet notifications",
                    "Study" to "Distraction-free learning window",
                    "Personal" to "Evening balance and family time",
                    "Sleep" to "Calm wind-down and dim screen tone",
                    "Driving" to "Essential navigation and calls only",
                    "Emergency" to "Unrestricted access when urgent"
                )
                items(modes) { (mode, desc) ->
                    val active = snap.focusMode.equals(mode, ignoreCase = true)
                    PmCard(
                        softTint = active,
                        padding = PaddingValues(14.dp),
                        onClick = { actions.onSetFocusMode(mode) }
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(mode, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text(desc, fontSize = 12.sp, color = c.muted)
                            }
                            StatusPill(if (active) "ACTIVE" else "TAP", active)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp), onClick = { actions.onAutomationDialog() }) {
                            Text("Automation", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                        PmCard(Modifier.weight(1f), padding = PaddingValues(12.dp), onClick = { actions.onLauncherProfilesDialog() }) {
                            Text("Profiles", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoneyScreen(snap: V9Snapshot, actions: V9Actions, onBack: () -> Unit) {
    val c = LocalPmColors.current
    var catFilter by remember { mutableStateOf("All") }
    val s = snap.expenseSummary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = c.text) }
                Column {
                    Text("MONEY & BUDGETS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = c.muted)
                    Text("Money", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
            }
        }
        item {
            PmCard(softTint = true, padding = PaddingValues(18.dp)) {
                Text("THIS MONTH", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                Text("₹${fmtMoney(s.monthTotal)}", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column { Text("Today", fontSize = 11.sp, color = c.muted); Text("₹${fmtMoney(s.todayTotal)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text) }
                    Column { Text("This Week", fontSize = 11.sp, color = c.muted); Text("₹${fmtMoney(s.weekTotal)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text) }
                    Column { Text("Entries", fontSize = 11.sp, color = c.muted); Text("${s.monthCount}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text) }
                }
                if (snap.monthlyBudgetLimit > 0.0) {
                    val pct = (s.monthTotal / snap.monthlyBudgetLimit).toFloat().coerceIn(0f, 1f)
                    Spacer(Modifier.height(12.dp))
                    Text("${(pct * 100).toInt()}% of ₹${fmtMoney(snap.monthlyBudgetLimit)} budget", fontSize = 11.sp, color = if (pct >= 1f) c.high else c.accent)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)), color = if (pct >= 1f) c.high else c.accent, trackColor = c.border)
                }
            }
        }
        item {
            val quick = listOf(
                "+ Expense" to actions.onAddExpense,
                "Budgets" to actions.onManageBudgets,
                "Recurring" to actions.onManageRecurring,
                "Reminders" to actions.onExpenseReminders,
                "Import" to actions.onImportExpenseShare,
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
                                Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (primary) c.onAccent else c.text)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (s.categoryTotals.isNotEmpty()) {
            item {
                val maxCat = (s.categoryTotals.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                PmCard(padding = PaddingValues(16.dp)) {
                    Text("BY CATEGORY", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                    Spacer(Modifier.height(10.dp))
                    s.categoryTotals.entries.sortedByDescending { it.value }.take(5).forEach { (cat, amt) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat, fontSize = 12.sp, color = c.text)
                            Text("₹${fmtMoney(amt)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        }
                        LinearProgressIndicator(
                            progress = { (amt / maxCat).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                            color = c.accent,
                            trackColor = c.border
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Food", "Travel", "Bills", "Shopping", "Other").forEach { cat ->
                    val active = catFilter == cat
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) c.accent else c.surface,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { catFilter = cat }
                    ) {
                        Text(cat, fontSize = 12.sp, color = if (active) c.onAccent else c.text, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                    }
                }
            }
        }
        val shown = snap.expenses.filter { catFilter == "All" || it.category.equals(catFilter, ignoreCase = true) }.take(30)
        if (shown.isEmpty()) {
            item { Text("No expenses recorded in this category yet.", fontSize = 13.sp, color = c.muted) }
        } else {
            items(shown) { e ->
                PmCard(padding = PaddingValues(14.dp), onClick = { actions.onEditExpense(e.index) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text("${e.category} · ${e.date}", fontSize = 11.sp, color = c.muted)
                        }
                        Text("₹${fmtMoney(e.amount)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                    }
                }
            }
        }
    }
}

@Composable
fun MoreScreen(
    snap: V9Snapshot,
    actions: V9Actions,
    onOpenMoney: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current
    val cards: List<Triple<String, String, Pair<ImageVector, () -> Unit>>> = listOf(
        Triple("Money", "₹${fmtMoney(snap.expenseSummary.monthTotal)} this month", Icons.Rounded.Wallet to onOpenMoney),
        Triple("Appearance", cfg.preset.name, Icons.Rounded.Palette to onOpenStudio),
        Triple("Permissions", "Setup wizard", Icons.Rounded.Tune to onOpenOnboarding),
        Triple("Explore", "Hobbies & breaks", Icons.Rounded.Explore to actions.onOpenExplore),
        Triple("Habits", "${snap.habits.size} tracked", Icons.Rounded.TrackChanges to actions.onManageHabits),
        Triple("Notes", "${snap.notesCount} saved", Icons.AutoMirrored.Rounded.StickyNote2 to actions.onManageNotes),
        Triple("Shopping", "${snap.shoppingCount} items", Icons.Rounded.ShoppingBag to actions.onManageShopping),
        Triple("Tamil Cal", "Panchangam", Icons.Rounded.CalendarMonth to actions.onOpenTamilCalendar),
        Triple("Assistant", "AI & insights", Icons.Rounded.AutoAwesome to actions.onOpenAssistant),
        Triple("Backup", "Encrypted export", Icons.Rounded.Backup to actions.onExportBackup),
        Triple("Settings", "Privacy & system", Icons.Rounded.Settings to onOpenSettings)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("WORKSPACE", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
            Text("More", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.text)
            Spacer(Modifier.height(4.dp))
        }
        items(cards.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (title, sub, meta) ->
                    val (icon, onClick) = meta
                    PmCard(modifier = Modifier.weight(1f), padding = PaddingValues(16.dp), onClick = onClick) {
                        Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text(sub, fontSize = 11.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SettingsScreen(
    snap: V9Snapshot,
    actions: V9Actions,
    onOpenStudio: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val c = LocalPmColors.current
    val cfg = LocalAppearance.current

    @Composable
    fun SettingRow(title: String, badge: String? = null, badgeOn: Boolean = false, onClick: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontSize = 14.sp, color = c.text, modifier = Modifier.weight(1f))
            if (badge != null) {
                StatusPill(badge, badgeOn)
            } else {
                Icon(Icons.Rounded.ChevronRight, null, tint = c.muted, modifier = Modifier.size(18.dp))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = c.text) }
                Column {
                    Text("PREFERENCES", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = c.muted)
                    Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
            }
        }
        item {
            SectionLabel("DESIGN & SETUP")
            Spacer(Modifier.height(6.dp))
            PmCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                SettingRow("Appearance Studio · ${cfg.preset.name}", "CUSTOM", true, onOpenStudio)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("First-Open Setup & Permissions Wizard", if (snap.usageAccessGranted) "OK" else "SETUP", snap.usageAccessGranted, onOpenOnboarding)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Default Home Launcher Role", if (snap.homeRoleHeld) "ON" else "OFF", snap.homeRoleHeld, actions.onLauncherModeDialog)
            }
        }
        item {
            SectionLabel("FOCUS & PRIVACY")
            Spacer(Modifier.height(6.dp))
            PmCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                SettingRow("Bedtime window & wake-up briefing", onClick = actions.onBedtimeDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Quiet hours & reminder sound", if (snap.quietOverrideEnabled) "HI OVR" else "STD", snap.quietOverrideEnabled, actions.onReminderSettingsDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Distraction controls & 5s mindful pause", if (snap.mindfulPauseEnabled) "ON" else "OFF", snap.mindfulPauseEnabled, actions.onDistractionDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("App security · Fingerprint & PIN", if (snap.appLockEnabled) "ON" else "OFF", snap.appLockEnabled, actions.onAppSecurityDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Protect apps with PIN", onClick = actions.onProtectAppsDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Daily app usage limits", onClick = actions.onUsageLimitsDialog)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Permissions & POCO/HyperOS reliability", if (snap.usageAccessGranted) "OK" else "CHECK", snap.usageAccessGranted, actions.onPermissionsDialog)
            }
        }
        item {
            SectionLabel("DATA & TOOLS")
            Spacer(Modifier.height(6.dp))
            PmCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                SettingRow("Export encrypted backup", onClick = actions.onExportBackup)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Restore backup", onClick = actions.onRestoreBackup)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Export expenses as CSV", onClick = actions.onExportExpensesCsv)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Floating task window", if (snap.floatingEnabled) "ON" else "OFF", snap.floatingEnabled, actions.onToggleFloating)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.6f)))
                SettingRow("Advanced settings", onClick = actions.onAdvancedSettingsDialog)
            }
        }
        item {
            Text(
                "Priority Mode V9.0.0 · Privacy-first · Zero SMS or Accessibility access",
                fontSize = 11.sp,
                color = c.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
    }
}
