package com.photoai.prioritymode.v9

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.PriorityLogic
import kotlinx.coroutines.delay

enum class V9Route {
    HOME, PLAN, APPS, FOCUS, MORE, MONEY, SETTINGS, STUDIO, ONBOARDING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriorityV9App(
    snap: V9Snapshot,
    appearance: AppearanceConfig,
    startInOnboarding: Boolean,
    actions: V9Actions,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onFinishOnboarding: () -> Unit,
    isHomeRoleHeld: () -> Boolean,
    hasUsageAccess: () -> Boolean
) {
    var route by remember { mutableStateOf(if (startInOnboarding) V9Route.ONBOARDING else V9Route.HOME) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Single lightweight coroutine ticker: ticks every 1s while Focus is active, otherwise every 15s for the Big Clock.
    LaunchedEffect(snap.focusActive) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            if (snap.focusActive) {
                actions.onRefresh()
                delay(1_000L)
            } else {
                delay(15_000L)
            }
        }
    }

    BackHandler(enabled = route != V9Route.HOME && route != V9Route.ONBOARDING) {
        route = when (route) {
            V9Route.MONEY, V9Route.SETTINGS -> V9Route.MORE
            V9Route.STUDIO -> V9Route.HOME
            else -> V9Route.HOME
        }
    }

    PriorityV9Theme(config = appearance) {
        val c = LocalPmColors.current
        if (route == V9Route.ONBOARDING) {
            OnboardingWizard(
                appearance = appearance,
                onAppearanceChange = onAppearanceChange,
                apps = snap.apps,
                appsLoaded = snap.appsLoaded,
                initialEssentials = snap.essentialPkgs,
                onSaveEssentials = actions.onSaveEssentials,
                onRequestHomeRole = actions.onRequestHomeRole,
                isHomeRoleHeld = isHomeRoleHeld,
                hasUsageAccess = hasUsageAccess,
                onFinish = {
                    onFinishOnboarding()
                    route = V9Route.HOME
                }
            )
            return@PriorityV9Theme
        }

        if (route == V9Route.STUDIO) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.bg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                AppearanceStudioScreen(
                    config = appearance,
                    onUpdate = onAppearanceChange,
                    onClose = { route = V9Route.HOME }
                )
            }
            return@PriorityV9Theme
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = route,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "routeTransition"
                ) { target ->
                    when (target) {
                        V9Route.HOME -> HomeScreen(
                            snap = snap,
                            actions = actions,
                            nowMillis = nowMillis,
                            onOpenSearch = { showSearchSheet = true },
                            onOpenQuickAdd = { showQuickAddSheet = true },
                            onOpenStudio = { route = V9Route.STUDIO },
                            onOpenPlan = { route = V9Route.PLAN },
                            onOpenFocusTab = { route = V9Route.FOCUS },
                            onOpenMoney = { route = V9Route.MONEY }
                        )
                        V9Route.PLAN -> PlanScreen(snap, actions)
                        V9Route.APPS -> AppsScreen(snap, actions)
                        V9Route.FOCUS -> FocusScreen(snap, actions)
                        V9Route.MORE -> MoreScreen(
                            snap = snap,
                            actions = actions,
                            onOpenMoney = { route = V9Route.MONEY },
                            onOpenStudio = { route = V9Route.STUDIO },
                            onOpenOnboarding = { route = V9Route.ONBOARDING },
                            onOpenSettings = { route = V9Route.SETTINGS }
                        )
                        V9Route.MONEY -> MoneyScreen(snap, actions, onBack = { route = V9Route.MORE })
                        V9Route.SETTINGS -> SettingsScreen(
                            snap = snap,
                            actions = actions,
                            onOpenStudio = { route = V9Route.STUDIO },
                            onOpenOnboarding = { route = V9Route.ONBOARDING },
                            onBack = { route = V9Route.MORE }
                        )
                        else -> Unit
                    }
                }
            }

            // Sleek 5-tab minimalist bottom navigation bar
            val activeNav = when (route) {
                V9Route.HOME -> V9Route.HOME
                V9Route.PLAN -> V9Route.PLAN
                V9Route.APPS -> V9Route.APPS
                V9Route.FOCUS -> V9Route.FOCUS
                else -> V9Route.MORE
            }
            Surface(
                color = c.surface,
                border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val items: List<Triple<V9Route, String, ImageVector>> = listOf(
                        Triple(V9Route.HOME, "Home", Icons.Rounded.Home),
                        Triple(V9Route.PLAN, "Plan", Icons.Rounded.CalendarMonth),
                        Triple(V9Route.APPS, "Apps", Icons.Rounded.GridView),
                        Triple(V9Route.FOCUS, "Focus", Icons.Rounded.Timer),
                        Triple(V9Route.MORE, "More", Icons.Rounded.MoreHoriz)
                    )
                    items.forEach { (r, label, icon) ->
                        val selected = r == activeNav
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) c.surfaceSoft else Color.Transparent)
                                .clickable { route = r }
                                .padding(vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) c.accent else c.muted,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                label,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) c.accent else c.muted
                            )
                        }
                    }
                }
            }
        }

        // Global Search Modal Sheet
        if (showSearchSheet) {
            var q by remember { mutableStateOf("") }
            val entries = remember(snap.tasks, snap.expenses, snap.apps, snap.appsLoaded) {
                buildList {
                    snap.tasks.forEach { add(PriorityLogic.SearchEntry("task:${it.id}", "Task", it.title, it.category)) }
                    snap.expenses.forEach { add(PriorityLogic.SearchEntry("exp:${it.index}", "Expense", it.title, "₹${it.amount} · ${it.category}")) }
                    if (snap.appsLoaded) {
                        snap.apps.filter { it.pkg !in snap.hiddenAppPkgs }.forEach {
                            add(PriorityLogic.SearchEntry("app:${it.pkg}", "App", it.label, it.pkg))
                        }
                    }
                    add(PriorityLogic.SearchEntry("nav:studio", "Shortcut", "Appearance Studio", "Themes, dials & accents"))
                    add(PriorityLogic.SearchEntry("nav:money", "Shortcut", "Money & Budgets", "Expenses & recurring bills"))
                    add(PriorityLogic.SearchEntry("nav:focus", "Shortcut", "Focus Timer", "Deep work & modes"))
                    add(PriorityLogic.SearchEntry("nav:settings", "Shortcut", "Settings", "Security, backup & permissions"))
                    add(PriorityLogic.SearchEntry("nav:wizard", "Shortcut", "Permissions Setup Wizard", "Review app permissions"))
                }
            }
            val hits = remember(q, entries) {
                if (q.isBlank()) entries.filter { it.kind == "Shortcut" }
                else PriorityLogic.rankSearchResults(q, entries, 18)
            }
            ModalBottomSheet(
                onDismissRequest = { showSearchSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.surface,
                contentColor = c.text
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp)) {
                    Text("Global Search", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        placeholder = { Text("Search tasks, expenses, apps, themes…", fontSize = 13.sp, color = c.muted) },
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
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().height(280.dp)
                    ) {
                        items(hits) { hit ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.surfaceSoft,
                                border = BorderStroke(1.dp, c.border),
                                onClick = {
                                    showSearchSheet = false
                                    when {
                                        hit.id == "nav:studio" -> route = V9Route.STUDIO
                                        hit.id == "nav:money" -> route = V9Route.MONEY
                                        hit.id == "nav:focus" -> route = V9Route.FOCUS
                                        hit.id == "nav:settings" -> route = V9Route.SETTINGS
                                        hit.id == "nav:wizard" -> route = V9Route.ONBOARDING
                                        hit.id.startsWith("task:") -> snap.tasks.firstOrNull { "task:${it.id}" == hit.id }?.let { actions.onOpenTaskEditor(it) }
                                        hit.id.startsWith("exp:") -> hit.id.removePrefix("exp:").toIntOrNull()?.let { actions.onEditExpense(it) }
                                        hit.id.startsWith("app:") -> snap.apps.firstOrNull { "app:${it.pkg}" == hit.id }?.let { actions.onLaunchApp(it) }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(hit.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                        if (hit.subtitle.isNotBlank()) Text(hit.subtitle, fontSize = 11.sp, color = c.muted)
                                    }
                                    StatusPill(hit.kind.uppercase(), hit.kind == "Shortcut" || hit.kind == "Task")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Capture Modal Sheet
        if (showQuickAddSheet) {
            var rawTask by remember { mutableStateOf("") }
            ModalBottomSheet(
                onDismissRequest = { showQuickAddSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.surface,
                contentColor = c.text
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Quick Capture", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rawTask,
                            onValueChange = { rawTask = it },
                            placeholder = { Text("Pay bill tomorrow 5pm !high 15m", fontSize = 13.sp, color = c.muted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.accent,
                                unfocusedBorderColor = c.border,
                                focusedTextColor = c.text,
                                unfocusedTextColor = c.text
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (rawTask.isNotBlank()) {
                                    actions.onQuickAddTask(rawTask)
                                    showQuickAddSheet = false
                                }
                            })
                        )
                        Button(
                            onClick = {
                                if (rawTask.isNotBlank()) {
                                    actions.onQuickAddTask(rawTask)
                                    showQuickAddSheet = false
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, "Add")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; actions.onOpenTaskEditor(null) }) {
                            Text("Full Task", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Subtasks & due date", fontSize = 11.sp, color = c.muted)
                        }
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; actions.onAddExpense() }) {
                            Text("Log Expense ₹", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Track spending", fontSize = 11.sp, color = c.muted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; actions.onManageNotes() }) {
                            Text("Quick Note", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Capture a thought", fontSize = 11.sp, color = c.muted)
                        }
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; route = V9Route.STUDIO }) {
                            Text("Customize Look", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("8 themes & dials", fontSize = 11.sp, color = c.muted)
                        }
                    }
                    SectionLabel("INSTANT FOCUS")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 25, 45).forEach { mins ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = if (mins == 25) c.accent else c.surfaceSoft,
                                border = BorderStroke(1.dp, if (mins == 25) c.accent else c.border),
                                onClick = {
                                    showQuickAddSheet = false
                                    actions.onStartFocus(mins * 60, 0L, "")
                                    route = V9Route.FOCUS
                                }
                            ) {
                                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (mins == 25) c.onAccent else c.text)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
