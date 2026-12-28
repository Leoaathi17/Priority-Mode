package com.photoai.prioritymode

import android.app.AlertDialog
import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import android.view.View

/** V3.0 local intelligence and migration/sync readiness tools.
 * This deliberately does not pretend that cloud sync exists: cross-device transfer
 * uses the existing encrypted backup/restore flow until a trusted sync backend is configured.
 */
object V3Hub {
    fun show(c: Context) {
        val tasks = Store.tasks(c).filter { !it.done }
        val now = System.currentTimeMillis()
        val overdue = tasks.filter { it.due > 0L && it.due < now }
        val blocked = tasks.filter { it.dependsOn > 0L && tasks.any { p -> p.id == it.dependsOn } }
        val ready = tasks.filter { it !in blocked }
        val ranked = ready.sortedWith(compareByDescending<Task> { it.priority }.thenBy { if (it.due > 0L) it.due else Long.MAX_VALUE })
        val availableMinutes = if (Store.bool(c, "v3_has_daily_capacity", false)) {
            c.getSharedPreferences("priority", Context.MODE_PRIVATE).getInt("v3_daily_capacity", 240)
        } else 240
        var remaining = availableMinutes
        val suggested = ranked.filter {
            val duration = it.estimate.coerceAtLeast(15)
            if (duration <= remaining) { remaining -= duration; true } else false
        }.take(8)
        val recommendation = buildString {
            append("Suggested next actions\n\n")
            if (overdue.isNotEmpty()) append("• Review ${overdue.size} overdue task(s) first.\n")
            if (blocked.isNotEmpty()) append("• ${blocked.size} task(s) are waiting on dependencies.\n")
            if (suggested.isEmpty()) append("• Add estimates or create a task to build a daily plan.\n")
            else suggested.forEachIndexed { i, t -> append("${i + 1}. ${t.title} (${t.estimate.coerceAtLeast(15)} min)\n") }
            append("\nDaily planning capacity: $availableMinutes min. This assistant works locally using your task priorities, due dates, estimates and dependencies; it does not send data to an AI service.")
        }
        val options = arrayOf("Daily planning assistant", "Online AI assistant", "Calendar integration", "Set daily planning capacity", "Sync & migration status", "Data health check")
        AlertDialog.Builder(c).setTitle("Priority Mode Assistant")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> AlertDialog.Builder(c).setTitle("Your suggested plan").setMessage(recommendation).setPositiveButton("Done", null).show()
                    1 -> OnlineAssistant.show(c)
                    2 -> {
                        val calendarOptions = arrayOf("Open calendar", "Create calendar event", "Add a pending task to calendar")
                        AlertDialog.Builder(c).setTitle("Calendar integration").setItems(calendarOptions) { _, action ->
                            when (action) {
                                0 -> CalendarIntegration.openCalendar(c)
                                1 -> CalendarIntegration.createEvent(c)
                                2 -> {
                                    val pending = Store.tasks(c).filter { !it.done && it.deletedAt == 0L }
                                    if (pending.isEmpty()) AlertDialog.Builder(c).setMessage("No pending tasks found.").setPositiveButton("OK", null).show()
                                    else AlertDialog.Builder(c).setTitle("Choose a task").setItems(pending.map { it.title }.toTypedArray()) { _, index -> CalendarIntegration.addTask(c, pending[index]) }.setNegativeButton("Cancel", null).show()
                                }
                            }
                        }.setNegativeButton("Close", null).show()
                    }
                    3 -> {
                        val input = android.widget.EditText(c).apply {
                            hint = "Minutes available per day"
                            inputType = android.text.InputType.TYPE_CLASS_NUMBER
                            setText(availableMinutes.toString())
                        }
                        AlertDialog.Builder(c).setTitle("Daily planning capacity").setView(input)
                            .setPositiveButton("Save") { _, _ ->
                                val n = input.text.toString().toIntOrNull()?.coerceIn(15, 1440) ?: availableMinutes
                                c.getSharedPreferences("priority", Context.MODE_PRIVATE).edit()
                                    .putInt("v3_daily_capacity", n)
                                    .putBoolean("v3_has_daily_capacity", true)
                                    .apply()
                            }.setNegativeButton("Cancel", null).show()
                    }
                    4 -> AlertDialog.Builder(c).setTitle("Cross-device sync")
                        .setMessage("Your data remains local on this device. To move it to another device, use Settings → Export backup and choose an encryption password, then restore that file on the other device.\n\nAutomatic cloud sync, live multi-device updates and conflict resolution are not connected in this build. Keep the encrypted backup in a secure location.")
                        .setPositiveButton("Understood", null).show()
                    5 -> {
                        val all = Store.all(c)
                        val duplicateIds = all.groupBy { it.id }.filterValues { it.size > 1 }.size
                        val blankTitles = all.count { it.title.isBlank() }
                        val report = "Tasks: ${all.size}\nActive: ${all.count { it.deletedAt == 0L }}\nCompleted: ${all.count { it.done }}\nIn recycle bin: ${all.count { it.deletedAt > 0L }}\nDuplicate task IDs: $duplicateIds\nBlank titles: $blankTitles\n\nThis is a read-only structural check. It does not modify your data."
                        AlertDialog.Builder(c).setTitle("Local data health").setMessage(report).setPositiveButton("Close", null).show()
                    }
                }
            }.setNegativeButton("Close", null).show()
    }
}
