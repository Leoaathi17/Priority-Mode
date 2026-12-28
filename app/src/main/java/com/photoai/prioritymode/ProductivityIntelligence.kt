package com.photoai.prioritymode

import android.content.Context
import java.util.Calendar

/** Deterministic, on-device productivity summaries. No network or tracking. */
object ProductivityIntelligence {
    data class Summary(
        val completed7Days: Int,
        val completed30Days: Int,
        val focus7Days: Int,
        val focus30Days: Int,
        val averageDailyCompletions30Days: Int,
        val activeHabitStreaks: Int,
        val bestHabitStreak: Int,
        val workloadMinutes: Int,
        val overdueTasks: Int,
        val productivityScore: Int,
        val goalTasks: Int,
        val goalFocusMinutes: Int
    )

    private fun startOfDay(daysAgo: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -daysAgo)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun summarize(c: Context): Summary {
        val now = System.currentTimeMillis()
        val tasks = Store.tasks(c).filter { it.deletedAt == 0L }
        val completed = tasks.filter { it.done && it.doneAt > 0L }
        val seven = completed.count { it.doneAt >= startOfDay(6) }
        val thirty = completed.count { it.doneAt >= startOfDay(29) }
        fun focus(days: Int): Int = V2Store.focusSessions(c).sumOf { raw ->
            val p = raw.split('|'); val ts = p.getOrNull(0)?.toLongOrNull() ?: 0L
            if (ts >= startOfDay(days - 1)) p.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0 else 0
        }
        val habits = V2Store.habits(c)
        val history = V2Store.map(c, "habit_done")
        fun streak(raw: String): Int {
            val dates = raw.split(',').filter { it.isNotBlank() }.toSet()
            val day = Calendar.getInstance()
            if (Store.dayStr(day) !in dates) day.add(Calendar.DAY_OF_YEAR, -1)
            var count = 0
            while (Store.dayStr(day) in dates && count < 3660) { count++; day.add(Calendar.DAY_OF_YEAR, -1) }
            return count
        }
        val streaks = habits.map { streak(history[it].orEmpty()) }
        val pending = tasks.filter { !it.done }
        val workload = pending.sumOf { it.estimate.coerceAtLeast(0) }
        val overdue = pending.count { (it.due > 0L && it.due < now) || (it.planDay.isNotBlank() && it.planDay < Store.today()) }
        val goalTasks = V2Store.int(c, "goal_daily_tasks", 3).coerceAtLeast(1)
        val goalFocus = V2Store.int(c, "goal_daily_focus", 25).coerceAtLeast(1)
        val taskProgress = (seven.toFloat() / (goalTasks * 7).toFloat()).coerceIn(0f, 1f)
        val focusProgress = (focus(7).toFloat() / (goalFocus * 7).toFloat()).coerceIn(0f, 1f)
        val habitProgress = if (habits.isEmpty()) 0.5f else (streaks.count { it > 0 }.toFloat() / habits.size).coerceIn(0f, 1f)
        val score = ((taskProgress * 45f) + (focusProgress * 35f) + (habitProgress * 20f)).toInt().coerceIn(0, 100)
        return Summary(seven, thirty, focus(7), focus(30), (thirty / 30f).toInt(), streaks.count { it > 0 }, streaks.maxOrNull() ?: 0, workload, overdue, score, goalTasks, goalFocus)
    }
}
