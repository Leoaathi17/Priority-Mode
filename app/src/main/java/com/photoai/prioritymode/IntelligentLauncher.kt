package com.photoai.prioritymode

import android.content.Context
import java.util.Calendar

/** V2.3 context and profile rules. All settings remain local to this device. */
object IntelligentLauncher {
    data class Profile(val name: String, val mode: String, val startHour: Int, val endHour: Int, val days: Set<Int>)

    fun profiles(c: Context): List<Profile> {
        val raw = V2Store.list(c, "launcher_profiles")
        return raw.mapNotNull { row ->
            val p = row.split('|')
            if (p.size < 5) null else Profile(p[0], p[1], p[2].toIntOrNull() ?: 0,
                p[3].toIntOrNull() ?: 23, p[4].split(',').mapNotNull { it.toIntOrNull() }.toSet())
        }
    }

    fun saveProfiles(c: Context, profiles: List<Profile>) = V2Store.saveList(c, "launcher_profiles",
        profiles.map { "${it.name}|${it.mode}|${it.startHour}|${it.endHour}|${it.days.sorted().joinToString(",")}" })

    fun evaluate(c: Context): String {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val day = cal.get(Calendar.DAY_OF_WEEK)
        val active = profiles(c).firstOrNull { p ->
            day in p.days && if (p.startHour <= p.endHour) hour >= p.startHour && hour < p.endHour
            else hour >= p.startHour || hour < p.endHour
        }
        val mode = active?.mode ?: V2Store.text(c, "focus_mode", "Normal")
        if (active != null && V2Store.text(c, "launcher_auto_mode", "on") == "on" &&
            V2Store.text(c, "launcher_last_auto", "") != "$day:$hour:$mode") {
            V2Store.putText(c, "focus_mode", mode)
            V2Store.putText(c, "launcher_last_auto", "$day:$hour:$mode")
        }
        return if (V2Store.text(c, "launcher_auto_mode", "on") == "on") mode else V2Store.text(c, "focus_mode", "Normal")
    }

    fun isDistracting(c: Context, pkg: String): Boolean {
        if (!V2Store.bool(c, "distraction_filter", false)) return false
        val category = V2Store.appGroups(c)[pkg].orEmpty().lowercase()
        val blocked = V2Store.list(c, "blocked_app_categories").map { it.lowercase() }.toSet()
        return category in blocked
    }
}
