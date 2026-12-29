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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.PriorityLogic
import com.photoai.prioritymode.Store
import com.photoai.prioritymode.Task
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class V9Route {
    HOME, PLAN, APPS, MONEY, FOCUS, MORE, SETTINGS, STUDIO, ONBOARDING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriorityV9App(
    snap: V9Snapshot,
    appearance: AppearanceConfig,
    startInOnboarding: Boolean,
    isLocked: Boolean,
    pendingShortcutAction: String?,
    onClearShortcutAction: () -> Unit,
    actions: V9Actions,
    onAppearanceChange: (AppearanceConfig) -> Unit,
    onFinishOnboarding: () -> Unit,
    isHomeRoleHeld: () -> Boolean,
    hasUsageAccess: () -> Boolean
) {
    var route by remember { mutableStateOf(if (startInOnboarding) V9Route.ONBOARDING else V9Route.HOME) }
    var planSubTab by remember { mutableStateOf(0) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseItem?>(null) }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Task?>(null) }
    var taskPrefillDay by remember { mutableStateOf(Store.today()) }
    var taskPrefillStartMin by remember { mutableStateOf<Int?>(null) }
    var taskPrefillDurMin by remember { mutableStateOf<Int?>(null) }
    var showTaskSheet by remember { mutableStateOf(false) }
    var showBudgetsSheet by remember { mutableStateOf(false) }
    var showBillsSheet by remember { mutableStateOf(false) }
    var showHabitsSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showShoppingSheet by remember { mutableStateOf(false) }
    var showDrawerPicker by remember { mutableStateOf(false) }
    var showDockPicker by remember { mutableStateOf(false) }
    var showInsightsSheet by remember { mutableStateOf(false) }
    var showPasteStatementSheet by remember { mutableStateOf(false) }
    var showWaterSheet by remember { mutableStateOf(false) }
    var showRemindersSheet by remember { mutableStateOf(false) }
    var showIncomeSheet by remember { mutableStateOf(false) }
    var showRecurringCheckInSheet by remember { mutableStateOf(false) }
    var autoAskedRecurringThisSession by remember { mutableStateOf(false) }
    var showBillEditorSheet by remember { mutableStateOf(false) }
    var showIncomeLedgerSheet by remember { mutableStateOf(false) }
    var showSavingsGoalsSheet by remember { mutableStateOf(false) }
    var showMerchantRulesSheet by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<RecurringBillItem?>(null) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun buzz() {
        if (appearance.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Handle Android launcher app shortcuts & notification deep links
    LaunchedEffect(pendingShortcutAction) {
        when (pendingShortcutAction) {
            "new_task" -> {
                editingTask = null; taskPrefillDay = Store.today(); taskPrefillStartMin = null; taskPrefillDurMin = null
                showTaskSheet = true; onClearShortcutAction()
            }
            "new_expense" -> {
                editingExpense = null; showExpenseSheet = true; route = V9Route.MONEY; onClearShortcutAction()
            }
            "recurring_checkin" -> {
                route = V9Route.MONEY; showRecurringCheckInSheet = true; autoAskedRecurringThisSession = true; onClearShortcutAction()
            }
            "focus" -> {
                route = V9Route.FOCUS; onClearShortcutAction()
            }
            "studio" -> {
                route = V9Route.STUDIO; onClearShortcutAction()
            }
            "calendar" -> {
                planSubTab = 1; route = V9Route.PLAN; onClearShortcutAction()
            }
        }
    }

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
            V9Route.SETTINGS -> V9Route.MORE
            V9Route.STUDIO -> V9Route.HOME
            else -> V9Route.HOME
        }
    }

    PriorityV9Theme(config = appearance) {
        val c = LocalPmColors.current

        if (isLocked) {
            Box(
                modifier = Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                ThemedLockOverlay(onUnlockClick = actions.onTriggerPinUnlock)
            }
            return@PriorityV9Theme
        }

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
                onFinish = { onFinishOnboarding(); route = V9Route.HOME }
            )
            return@PriorityV9Theme
        }

        if (route == V9Route.STUDIO) {
            Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
                AppearanceStudioScreen(
                    config = appearance,
                    onUpdate = onAppearanceChange,
                    onClose = { route = V9Route.HOME }
                )
            }
            return@PriorityV9Theme
        }

        Box(modifier = Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
            Column(modifier = Modifier.fillMaxSize()) {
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
                                onOpenPlan = { planSubTab = 0; route = V9Route.PLAN },
                                onOpenApps = { route = V9Route.APPS },
                                onOpenFocusTab = { route = V9Route.FOCUS },
                                onOpenMoney = { route = V9Route.MONEY },
                                onQuickLogExpense = { editingExpense = null; showExpenseSheet = true },
                                onChooseDockApps = { showDockPicker = true },
                                onToggleHideBalances = { onAppearanceChange(appearance.copy(hideBalances = !appearance.hideBalances)) },
                                onOpenWater = { showWaterSheet = true },
                                onEditTask = { t -> editingTask = t; taskPrefillDay = t.planDay.ifBlank { Store.today() }; taskPrefillStartMin = null; taskPrefillDurMin = null; showTaskSheet = true },
                                onHaptic = ::buzz
                            )
                            V9Route.PLAN -> PlanScreen(
                                snap = snap,
                                actions = actions,
                                initialSubTab = planSubTab,
                                onSubTabChange = { planSubTab = it },
                                onAddTaskAt = { dayIso, startMin, durMin ->
                                    editingTask = null; taskPrefillDay = dayIso; taskPrefillStartMin = startMin; taskPrefillDurMin = durMin; showTaskSheet = true
                                },
                                onEditTask = { t ->
                                    editingTask = t; taskPrefillDay = t.planDay.ifBlank { Store.today() }; taskPrefillStartMin = null; taskPrefillDurMin = null; showTaskSheet = true
                                },
                                onDeleteTaskWithUndo = { t ->
                                    actions.onDeleteTask(t)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar("Deleted \"${t.title}\"", actionLabel = "Undo")
                                        if (res == SnackbarResult.ActionPerformed) actions.onRestoreTask(t)
                                    }
                                }
                            )
                            V9Route.APPS -> AppsScreen(
                                snap = snap,
                                actions = actions,
                                onChooseApps = { showDrawerPicker = true }
                            )
                            V9Route.MONEY -> MoneyTabScreen(
                                snap = snap,
                                actions = actions,
                                onToggleHideBalances = { onAppearanceChange(appearance.copy(hideBalances = !appearance.hideBalances)) },
                                onAddExpense = { editingExpense = null; showExpenseSheet = true },
                                onEditExpense = { item -> editingExpense = item; showExpenseSheet = true },
                                onOpenBudgets = { showBudgetsSheet = true },
                                onOpenRecurring = { showBillsSheet = true },
                                onEditRecurringBill = { b -> editingBill = b; showBillEditorSheet = true },
                                onOpenPasteStatement = { showPasteStatementSheet = true },
                                onOpenIncomeSheet = { showIncomeSheet = true },
                                onOpenIncomeLedger = { showIncomeLedgerSheet = true },
                                onOpenSavingsGoals = { showSavingsGoalsSheet = true },
                                onOpenMerchantRules = { showMerchantRulesSheet = true },
                                onOpenRecurringCheckIn = { showRecurringCheckInSheet = true },
                                autoPromptAllowed = !autoAskedRecurringThisSession,
                                onMarkAutoPrompted = { autoAskedRecurringThisSession = true }
                            )
                            V9Route.FOCUS -> FocusScreen(snap, actions)
                            V9Route.MORE -> MoreScreen(
                                snap = snap,
                                actions = actions,
                                onOpenMoney = { route = V9Route.MONEY },
                                onOpenStudio = { route = V9Route.STUDIO },
                                onOpenOnboarding = { route = V9Route.ONBOARDING },
                                onOpenSettings = { route = V9Route.SETTINGS },
                                onOpenHabits = { showHabitsSheet = true },
                                onOpenNotes = { showNotesSheet = true },
                                onOpenShopping = { showShoppingSheet = true },
                                onOpenInsights = { showInsightsSheet = true },
                                onOpenWater = { showWaterSheet = true }
                            )
                            V9Route.SETTINGS -> SettingsScreen(
                                snap = snap,
                                actions = actions,
                                onOpenStudio = { route = V9Route.STUDIO },
                                onOpenOnboarding = { route = V9Route.ONBOARDING },
                                onOpenWater = { showWaterSheet = true },
                                onOpenReminders = { showRemindersSheet = true },
                                onBack = { route = V9Route.MORE }
                            )
                            else -> Unit
                        }
                    }
                }

                // V10 6-tab bottom navigation bar: Home | Plan | Apps | Money | Focus | More
                val activeNav = when (route) {
                    V9Route.HOME -> V9Route.HOME
                    V9Route.PLAN -> V9Route.PLAN
                    V9Route.APPS -> V9Route.APPS
                    V9Route.MONEY -> V9Route.MONEY
                    V9Route.FOCUS -> V9Route.FOCUS
                    else -> V9Route.MORE
                }
                Surface(
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val items: List<Triple<V9Route, String, ImageVector>> = listOf(
                            Triple(V9Route.HOME, "Home", Icons.Rounded.Home),
                            Triple(V9Route.PLAN, "Plan", Icons.Rounded.CalendarMonth),
                            Triple(V9Route.APPS, "Apps", Icons.Rounded.GridView),
                            Triple(V9Route.MONEY, "Money", Icons.Rounded.AccountBalanceWallet),
                            Triple(V9Route.FOCUS, "Focus", Icons.Rounded.Timer),
                            Triple(V9Route.MORE, "More", Icons.Rounded.MoreHoriz)
                        )
                        items.forEach { (r, label, icon) ->
                            val selected = r == activeNav
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) c.surfaceSoft else Color.Transparent)
                                    .clickable { buzz(); route = r }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) c.accent else c.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    label,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) c.accent else c.muted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp)
            )
        }

        // Global Search Modal Sheet
        if (showSearchSheet) {
            var q by remember { mutableStateOf("") }
            val entries = remember(snap.tasks, snap.expenses, snap.apps, snap.appsLoaded) {
                buildList {
                    snap.tasks.forEach { add(PriorityLogic.SearchEntry("task:${it.id}", "Task", it.title, it.category)) }
                    snap.expenses.forEach { add(PriorityLogic.SearchEntry("exp:${it.index}", "Expense", it.title, "${appearance.safeCurrency}${it.amount} · ${it.category}")) }
                    if (snap.appsLoaded) {
                        snap.apps.filter { it.pkg !in snap.hiddenAppPkgs }.forEach {
                            add(PriorityLogic.SearchEntry("app:${it.pkg}", "App", it.label, it.pkg))
                        }
                    }
                    add(PriorityLogic.SearchEntry("nav:studio", "Shortcut", "Appearance Studio", "Themes, fonts & dials"))
                    add(PriorityLogic.SearchEntry("nav:money", "Shortcut", "Money & Budgets", "Expenses & recurring bills"))
                    add(PriorityLogic.SearchEntry("nav:timeline", "Shortcut", "Calendar & Timeline", "Month, holidays, moon days & schedule"))
                    add(PriorityLogic.SearchEntry("nav:insights", "Shortcut", "Insights & Assistant", "Capacity & smart suggestions"))
                    add(PriorityLogic.SearchEntry("nav:wizard", "Shortcut", "Permissions Wizard", "Review app permissions"))
                }
            }
            val hits = remember(q, entries) {
                if (q.isBlank()) entries.filter { it.kind == "Shortcut" }
                else PriorityLogic.rankSearchResults(q, entries, 18)
            }
            ModalBottomSheet(onDismissRequest = { showSearchSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp)) {
                    Text("Global Search", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = q, onValueChange = { q = it },
                        placeholder = { Text("Search tasks, expenses, apps, themes…", fontSize = 13.sp, color = c.muted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.muted) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(280.dp)) {
                        items(hits) { hit ->
                            Surface(
                                shape = RoundedCornerShape(14.dp), color = c.surfaceSoft, border = BorderStroke(1.dp, c.border),
                                onClick = {
                                    showSearchSheet = false
                                    when {
                                        hit.id == "nav:studio" -> route = V9Route.STUDIO
                                        hit.id == "nav:money" -> route = V9Route.MONEY
                                        hit.id == "nav:timeline" -> { planSubTab = 1; route = V9Route.PLAN }
                                        hit.id == "nav:insights" -> showInsightsSheet = true
                                        hit.id == "nav:wizard" -> route = V9Route.ONBOARDING
                                        hit.id.startsWith("task:") -> snap.tasks.firstOrNull { "task:${it.id}" == hit.id }?.let {
                                            editingTask = it; taskPrefillDay = it.planDay.ifBlank { Store.today() }; taskPrefillStartMin = null; taskPrefillDurMin = null; showTaskSheet = true
                                        }
                                        hit.id.startsWith("exp:") -> hit.id.removePrefix("exp:").toIntOrNull()?.let { idx ->
                                            snap.expenses.firstOrNull { it.index == idx }?.let { editingExpense = it; showExpenseSheet = true }
                                        }
                                        hit.id.startsWith("app:") -> snap.apps.firstOrNull { "app:${it.pkg}" == hit.id }?.let { actions.onLaunchApp(it) }
                                    }
                                }
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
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
            ModalBottomSheet(onDismissRequest = { showQuickAddSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.text) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Quick Capture", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rawTask, onValueChange = { rawTask = it },
                            placeholder = { Text("Pay bill tomorrow 5pm !high 15m", fontSize = 13.sp, color = c.muted) },
                            singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (rawTask.isNotBlank()) { actions.onQuickAddTask(rawTask); showQuickAddSheet = false } })
                        )
                        Button(onClick = { if (rawTask.isNotBlank()) { actions.onQuickAddTask(rawTask); showQuickAddSheet = false } }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                            Icon(Icons.Rounded.Add, "Add")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; editingTask = null; taskPrefillDay = Store.today(); taskPrefillStartMin = null; taskPrefillDurMin = null; showTaskSheet = true }) {
                            Text("Full Task", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Time block & priority", fontSize = 11.sp, color = c.muted)
                        }
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; editingExpense = null; showExpenseSheet = true }) {
                            Text("Log Expense ${appearance.safeCurrency}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Track spending", fontSize = 11.sp, color = c.muted)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; showNotesSheet = true }) {
                            Text("Quick Note", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("Capture a thought", fontSize = 11.sp, color = c.muted)
                        }
                        PmCard(Modifier.weight(1f), softTint = true, padding = PaddingValues(14.dp), onClick = { showQuickAddSheet = false; route = V9Route.STUDIO }) {
                            Text("Customize Look", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                            Text("8 themes & fonts", fontSize = 11.sp, color = c.muted)
                        }
                    }
                    SectionLabel("INSTANT FOCUS")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 25, 45).forEach { mins ->
                            Surface(
                                modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                                color = if (mins == 25) c.accent else c.surfaceSoft,
                                border = BorderStroke(1.dp, if (mins == 25) c.accent else c.border),
                                onClick = { buzz(); showQuickAddSheet = false; actions.onStartFocus(mins * 60, 0L, ""); route = V9Route.FOCUS }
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

        // Themed V10 Bottom Sheets (replacing clunky AlertDialogs!)
        if (showExpenseSheet) {
            ExpenseEditorSheet(
                existing = editingExpense,
                currencySymbol = appearance.safeCurrency,
                onDismiss = { showExpenseSheet = false },
                onSave = { title, amt, cat, dateIso ->
                    buzz()
                    actions.onSaveExpenseDirect(editingExpense?.index, title, amt, cat, dateIso)
                },
                onDelete = editingExpense?.let { ex ->
                    {
                        actions.onDeleteExpense(ex.index)
                        scope.launch {
                            val res = snackbarHostState.showSnackbar("Deleted ${ex.title}", actionLabel = "Undo")
                            if (res == SnackbarResult.ActionPerformed) actions.onRestoreLastDeletedExpense()
                        }
                    }
                },
                learnedMerchantCats = snap.learnedMerchantCats
            )
        }
        if (showTaskSheet) {
            TaskEditorSheet(
                existing = editingTask,
                prefillDayIso = taskPrefillDay,
                prefillStartMinute = taskPrefillStartMin,
                prefillDurationMinutes = taskPrefillDurMin,
                onDismiss = { showTaskSheet = false },
                onSave = { title, pri, cat, est, planDay, dueMs, notes ->
                    buzz()
                    actions.onSaveTaskDirect(editingTask?.id ?: 0L, title, pri, cat, est, planDay, dueMs, notes)
                }
            )
        }
        if (showBudgetsSheet) {
            BudgetsSheet(snap.monthlyBudgetLimit, snap.categoryBudgets, appearance.safeCurrency, actions.onSaveBudget) { showBudgetsSheet = false }
        }
        if (showBillsSheet) {
            RecurringBillsSheet(snap.recurringBills, appearance.safeCurrency, actions.onAddRecurringBill, actions.onDeleteRecurringBill, actions.onMarkBillPaid) { showBillsSheet = false }
        }
        if (showHabitsSheet) {
            SimpleListSheet("Daily Habits", "Add a habit (e.g. Read 10 min)", snap.habits, snap.doneHabitsToday, actions.onAddHabit, actions.onToggleHabit, { _, h -> actions.onDeleteHabit(h) }) { showHabitsSheet = false }
        }
        if (showNotesSheet) {
            SimpleListSheet("Quick Notes", "Jot down a thought…", snap.notes, onAdd = actions.onAddNote, onDelete = { idx, _ -> actions.onDeleteNote(idx) }) { showNotesSheet = false }
        }
        if (showShoppingSheet) {
            SimpleListSheet("Shopping List", "Add item…", snap.shopping, onAdd = actions.onAddShopping, onDelete = { idx, _ -> actions.onDeleteShopping(idx) }) { showShoppingSheet = false }
        }
        if (showDrawerPicker) {
            AppsPickerSheet("Choose Drawer Apps", snap.apps, snap.selectedAppPkgs, onSave = actions.onSaveDrawerApps) { showDrawerPicker = false }
        }
        if (showDockPicker) {
            AppsPickerSheet("Essential Dock Apps", snap.apps, snap.essentialPkgs, maxSelect = 5, onSave = actions.onSaveEssentials) { showDockPicker = false }
        }
        if (showInsightsSheet) {
            InsightsAssistantSheet(snap, actions) { showInsightsSheet = false }
        }
        snap.pendingStatementPreview?.let { preview ->
            StatementImportPreviewSheet(
                result = preview,
                currencySymbol = appearance.safeCurrency,
                onDismiss = actions.onDismissStatementPreview,
                onCommit = { items ->
                    buzz()
                    actions.onCommitStatementImport(items)
                }
            )
        }
        snap.pendingPdfPasswordName?.let { pdfName ->
            PdfPasswordSheet(
                fileName = pdfName,
                wrongPassword = snap.pendingPdfWrongPassword,
                onDismiss = actions.onDismissStatementPassword,
                onSubmit = actions.onSubmitStatementPassword
            )
        }
        if (showPasteStatementSheet) {
            PasteStatementSheet(
                onDismiss = { showPasteStatementSheet = false },
                onAnalyze = { raw ->
                    showPasteStatementSheet = false
                    actions.onParsePastedStatement(raw)
                }
            )
        }
        if (showWaterSheet) {
            DrinkWaterSheet(
                water = snap.waterState,
                onDismiss = { showWaterSheet = false },
                onToggleEnabled = { buzz(); actions.onToggleWaterEnabled(it) },
                onLogGlass = { buzz(); actions.onLogWaterGlass(it) },
                onResetToday = { buzz(); actions.onResetWaterToday() },
                onConfigure = { iv, goal, sh, eh -> actions.onConfigureWater(iv, goal, sh, eh) },
                onPickWaterTone = actions.onPickWaterTone,
                onResetWaterTone = actions.onResetWaterTone,
                onTestPopup = { buzz(); actions.onTestWaterPopup() }
            )
        }
        if (showRemindersSheet) {
            RemindersAndToneSheet(
                soundEnabled = snap.reminderSoundEnabled,
                toneMode = snap.reminderToneMode,
                toneTitle = snap.reminderToneTitle,
                quietStartLabel = snap.quietStartLabel,
                quietEndLabel = snap.quietEndLabel,
                quietHighOverride = snap.quietOverrideEnabled,
                onDismiss = { showRemindersSheet = false },
                onToggleSound = { buzz(); actions.onToggleReminderSound(it) },
                onSelectToneMode = { buzz(); actions.onSelectReminderToneMode(it) },
                onPickCustomTone = actions.onPickReminderTone,
                onToggleQuietHigh = { buzz(); actions.onToggleQuietHighOverride(it) },
                onOpenQuietHoursPicker = { showRemindersSheet = false; actions.onReminderSettingsDialog() },
                onTestAlert = { buzz(); actions.onTestReminderAlert() },
                billLeadDays = snap.billLeadDays,
                onSetBillLeadDays = { buzz(); actions.onSetBillLeadDays(it) },
                onExportIcsCalendar = { showRemindersSheet = false; actions.onExportIcsCalendar() }
            )
        }
        if (showIncomeSheet) {
            MonthlyIncomeSheet(
                currentIncome = snap.monthlyIncome,
                currencySymbol = appearance.safeCurrency,
                onDismiss = { showIncomeSheet = false },
                onSave = { buzz(); actions.onSaveMonthlyIncome(it) }
            )
        }
        if (showRecurringCheckInSheet) {
            val detected = remember(snap.expenses, snap.learnedMerchantCats, snap.dataVersion) {
                LocalExpenseAI.analyze(
                    snap.expenses,
                    snap.learnedMerchantCats,
                    snap.categoryBudgets,
                    appearance.safeCurrency,
                    monthlyIncome = snap.monthlyIncome
                ).recurringSpends
            }
            RecurringCheckInSheet(
                detectedInsights = detected,
                existingBills = snap.recurringBills,
                currencySymbol = appearance.safeCurrency,
                monthlyPopupEnabled = snap.recurringCheckInNotifEnabled,
                onToggleMonthlyPopup = { buzz(); actions.onToggleRecurringCheckInNotif(it) },
                onSaveSelected = { list ->
                    buzz()
                    actions.onSaveRecurringBatch(list)
                    showRecurringCheckInSheet = false
                },
                onSnooze3Days = {
                    buzz()
                    actions.onSnoozeRecurringCheckIn()
                    showRecurringCheckInSheet = false
                },
                onSkipThisMonth = {
                    buzz()
                    actions.onSkipRecurringCheckInThisMonth()
                    showRecurringCheckInSheet = false
                },
                onDismiss = { showRecurringCheckInSheet = false }
            )
        }
        if (showBillEditorSheet) {
            RecurringBillEditorSheet(
                existing = editingBill,
                currencySymbol = appearance.safeCurrency,
                onDismiss = { showBillEditorSheet = false },
                onSave = { id, title, amt, cat, day ->
                    buzz()
                    if (id != null) actions.onUpdateRecurringBill(id, title, amt, cat, day)
                    else actions.onAddRecurringBill(title, amt, cat, day)
                },
                onDelete = { id ->
                    buzz()
                    actions.onDeleteRecurringBill(id)
                }
            )
        }
        if (showIncomeLedgerSheet) {
            IncomeLedgerSheet(
                monthKey = MoneyPlanner.currentMonthKey(),
                entries = snap.incomeEntries,
                fallbackFlatIncome = snap.monthlyIncome,
                currencySymbol = appearance.safeCurrency,
                onSaveEntry = { id, title, amt, src, dateIso, note ->
                    buzz()
                    actions.onSaveIncomeEntry(id, title, amt, src, dateIso, note)
                },
                onDeleteEntry = { id ->
                    buzz()
                    actions.onDeleteIncomeEntry(id)
                },
                onEditFlatIncome = { showIncomeSheet = true },
                onDismiss = { showIncomeLedgerSheet = false }
            )
        }
        if (showSavingsGoalsSheet) {
            SavingsGoalsSheet(
                goals = snap.savingsGoals,
                currentMonthKey = MoneyPlanner.currentMonthKey(),
                currencySymbol = appearance.safeCurrency,
                onSaveGoal = { id, title, targetAmt, savedAmt, targetMonth ->
                    buzz()
                    actions.onSaveSavingsGoal(id, title, targetAmt, savedAmt, targetMonth)
                },
                onDeleteGoal = { id ->
                    buzz()
                    actions.onDeleteSavingsGoal(id)
                },
                onAddContribution = { id, amt ->
                    buzz()
                    actions.onAddGoalContribution(id, amt)
                },
                onDismiss = { showSavingsGoalsSheet = false }
            )
        }
        if (showMerchantRulesSheet) {
            MerchantRulesSheet(
                rules = snap.learnedMerchantCats,
                onSaveRule = { key, cat ->
                    buzz()
                    actions.onSaveMerchantRule(key, cat)
                },
                onDeleteRule = { key ->
                    buzz()
                    actions.onDeleteMerchantRule(key)
                },
                onDismiss = { showMerchantRulesSheet = false }
            )
        }
    }
}
