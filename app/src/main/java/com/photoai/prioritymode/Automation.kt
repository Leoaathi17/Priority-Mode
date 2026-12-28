package com.photoai.prioritymode

import android.content.Context
import java.util.Calendar

/** Local, deterministic automation rules. Evaluated on app resume and by the existing hourly worker hook. */
object Automation {
    data class Rule(val name: String, val start: Int, val end: Int, val mode: String, val days: Set<Int>)

    fun rules(c: Context): List<Rule> = V2Store.list(c, "automation_rules").mapNotNull { raw ->
        val p = raw.split('|')
        if (p.size < 5) null else Rule(p[0], p[1].toIntOrNull() ?: return@mapNotNull null,
            p[2].toIntOrNull() ?: return@mapNotNull null, p[3],
            p[4].split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.toSet())
    }

    fun save(c: Context, rules: List<Rule>) = V2Store.saveList(c, "automation_rules", rules.map {
        "${it.name}|${it.start.coerceIn(0,23)}|${it.end.coerceIn(0,23)}|${it.mode}|${it.days.sorted().joinToString(",")}" })

    fun evaluate(c: Context): String {
        if (!V2Store.bool(c, "automation_enabled", true)) return V2Store.text(c, "focus_mode", "Normal")
        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val day = now.get(Calendar.DAY_OF_WEEK)
        val active = rules(c).firstOrNull { r -> day in r.days &&
            if (r.start <= r.end) hour >= r.start && hour < r.end else hour >= r.start || hour < r.end }
        val mode = active?.mode ?: if (V2Store.bool(c, "automation_bedtime", false) &&
            PriorityLogic.isHourInWindow(hour, V2Store.int(c, "automation_bed_start", 22), V2Store.int(c, "automation_bed_end", 7))) "Sleep" else "Normal"
        val previousApplied = V2Store.text(c, "automation_applied_mode", "")
        if (active != null || mode == "Sleep" || previousApplied.isNotBlank()) {
            if (previousApplied != mode) applyMode(c, mode)
            V2Store.putText(c, "automation_applied_mode", if (active != null || mode == "Sleep") mode else "")
        }
        V2Store.putText(c, "automation_last", "$day:$hour:$mode")
        return V2Store.text(c, "focus_mode", "Normal")
    }

    fun applyMode(c: Context, mode: String) {
        val prevMode = V2Store.text(c, "focus_mode", "Normal")
        V2Store.putText(c, "focus_mode", mode)
        V2Store.putText(c, "focus_preset", mode.lowercase())
        val muted = mode == "Sleep" || mode == "Driving"
        Store.setBool(c, "focus_mute_nonurgent", muted)
        if (mode == "Sleep") {
            if (prevMode != "Sleep") {
                Store.setBool(c, "automation_prev_saver", Store.bool(c, "saver", false))
                Store.setBool(c, "automation_prev_dim", Store.bool(c, "dim", true))
                Store.setBool(c, "automation_sleep_saved", true)
            }
            Store.setBool(c, "saver", true)
            Store.setBool(c, "dim", true)
        } else if (prevMode == "Sleep" && Store.bool(c, "automation_sleep_saved", false)) {
            Store.setBool(c, "saver", Store.bool(c, "automation_prev_saver", false))
            Store.setBool(c, "dim", Store.bool(c, "automation_prev_dim", true))
            Store.setBool(c, "automation_sleep_saved", false)
        }
        if (mode == "Emergency") {
            Store.setBool(c, "saver", false)
            Store.setBool(c, "focus_mute_nonurgent", false)
            Store.setBool(c, "automation_sleep_saved", false)
        }
        try {
            val cfg = com.photoai.prioritymode.v9.ThemeStore.load(c)
            if (cfg.autoThemeByMode) {
                val targetPreset = com.photoai.prioritymode.v9.AppearanceCatalog.presetById(
                    com.photoai.prioritymode.v9.AppearanceCatalog.presetIdForMode(mode)
                )
                com.photoai.prioritymode.v9.ThemeStore.save(c, cfg.withPreset(targetPreset))
            }
        } catch (_: Exception) {}
    }
}
