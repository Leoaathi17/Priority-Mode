package com.photoai.prioritymode.v9

import android.graphics.Bitmap
import com.photoai.prioritymode.AppEntry
import com.photoai.prioritymode.ImportantDate
import com.photoai.prioritymode.PriorityLogic
import com.photoai.prioritymode.Task

data class ExpenseItem(
    val index: Int,
    val title: String,
    val category: String,
    val amount: Double,
    val date: String
)

data class V9Snapshot(
    val tasks: List<Task> = emptyList(),
    val dates: List<ImportantDate> = emptyList(),
    val expenses: List<ExpenseItem> = emptyList(),
    val expenseSummary: PriorityLogic.ExpenseSummary = PriorityLogic.ExpenseSummary(
        0.0, 0.0, 0.0, 0, emptyMap(), emptyMap(), emptyMap(), emptyMap()
    ),
    val monthlyBudgetLimit: Double = 0.0,
    val habits: List<String> = emptyList(),
    val doneHabitsToday: Set<String> = emptySet(),
    val notesCount: Int = 0,
    val shoppingCount: Int = 0,
    val apps: List<AppEntry> = emptyList(),
    val selectedAppPkgs: Set<String> = emptySet(),
    val hiddenAppPkgs: Set<String> = emptySet(),
    val essentialPkgs: Set<String> = emptySet(),
    val appGroups: Map<String, String> = emptyMap(),
    val appColumns: Int = 4,
    val appsLoaded: Boolean = false,
    val focusActive: Boolean = false,
    val focusRemainingSeconds: Int = 0,
    val focusTotalSeconds: Int = 25 * 60,
    val focusTaskTitle: String = "",
    val focusMode: String = "Normal",
    val focusCompletedSessions: Int = 0,
    val focusTodaySeconds: Int = 0,
    val focusWeekSeconds: Int = 0,
    val focusStreakDays: Int = 0,
    val focusLast7Days: List<Pair<String, Int>> = emptyList(),
    val homeRoleHeld: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val appLockEnabled: Boolean = false,
    val mindfulPauseEnabled: Boolean = false,
    val floatingEnabled: Boolean = false,
    val quietOverrideEnabled: Boolean = false,
    val dataVersion: Int = 0
)

data class V9Actions(
    val onRefresh: () -> Unit,
    val onQuickAddTask: (String) -> Unit,
    val onOpenTaskEditor: (Task?) -> Unit,
    val onToggleTaskDone: (Task) -> Unit,
    val onDeleteTask: (Task) -> Unit,
    val onPostponeTask: (Task) -> Unit,
    val onStartFocus: (seconds: Int, taskId: Long, taskTitle: String) -> Unit,
    val onExtendFocus: (minutes: Int) -> Unit,
    val onStopFocus: () -> Unit,
    val onSetFocusMode: (String) -> Unit,
    val onToggleHabit: (String) -> Unit,
    val onLaunchApp: (AppEntry) -> Unit,
    val onAppInfo: (AppEntry) -> Unit,
    val onChooseDrawerApps: () -> Unit,
    val onChooseDockApps: () -> Unit,
    val onChooseFocusApps: () -> Unit,
    val onSaveEssentials: (Set<String>) -> Unit,
    val onSetAppColumns: (Int) -> Unit,
    val onAddExpense: () -> Unit,
    val onEditExpense: (Int) -> Unit,
    val onManageBudgets: () -> Unit,
    val onManageRecurring: () -> Unit,
    val onExpenseReminders: () -> Unit,
    val onSearchExpenses: () -> Unit,
    val onImportExpenseShare: () -> Unit,
    val onExportExpensesCsv: () -> Unit,
    val onAddDate: () -> Unit,
    val onOpenTamilCalendar: () -> Unit,
    val onTemplates: () -> Unit,
    val onSmartPlan: () -> Unit,
    val onManageHabits: () -> Unit,
    val onManageNotes: () -> Unit,
    val onManageShopping: () -> Unit,
    val onOpenExplore: () -> Unit,
    val onOpenAssistant: () -> Unit,
    val onExportBackup: () -> Unit,
    val onRestoreBackup: () -> Unit,
    val onToggleFloating: () -> Unit,
    val onLauncherModeDialog: () -> Unit,
    val onRequestHomeRole: () -> Unit,
    val onBedtimeDialog: () -> Unit,
    val onReminderSettingsDialog: () -> Unit,
    val onAutomationDialog: () -> Unit,
    val onLauncherProfilesDialog: () -> Unit,
    val onDistractionDialog: () -> Unit,
    val onAppSecurityDialog: () -> Unit,
    val onProtectAppsDialog: () -> Unit,
    val onUsageLimitsDialog: () -> Unit,
    val onPermissionsDialog: () -> Unit,
    val onAdvancedSettingsDialog: () -> Unit,
    val onOpenUsageSettings: () -> Unit,
    val onGetAppIconBitmap: (String) -> Bitmap?
)
