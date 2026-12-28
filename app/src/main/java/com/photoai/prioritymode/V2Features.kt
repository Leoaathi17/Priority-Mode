package com.photoai.prioritymode

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Local-only V2 data. Kept in a separate preference namespace so V1 task data is untouched. */
object V2Store {
    private fun p(c: Context) = c.getSharedPreferences("priority_v2", Context.MODE_PRIVATE)
    fun text(c: Context, key: String, default: String = "") = p(c).getString(key, default) ?: default
    fun putText(c: Context, key: String, value: String) = p(c).edit().putString(key, value).apply()
    fun int(c: Context, key: String, default: Int = 0) = p(c).getInt(key, default)
    fun putInt(c: Context, key: String, value: Int) = p(c).edit().putInt(key, value).apply()
    fun bool(c: Context, key: String, default: Boolean = false) = p(c).getBoolean(key, default)
    fun putBool(c: Context, key: String, value: Boolean) = p(c).edit().putBoolean(key, value).apply()

    fun hidden(c: Context): MutableSet<String> = p(c).getStringSet("hidden_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
    fun setHidden(c: Context, v: Set<String>) = p(c).edit().putStringSet("hidden_apps", v.toSet()).apply()
    fun appGroups(c: Context): MutableMap<String,String> {
        val o = JSONObject(text(c,"app_groups","{}")); val m = mutableMapOf<String,String>()
        o.keys().forEach { m[it] = o.optString(it) }; return m
    }
    fun setAppGroup(c: Context, pkg: String, group: String) { val m=appGroups(c); if(group.isBlank())m.remove(pkg) else m[pkg]=group; val o=JSONObject();m.forEach{(k,v)->o.put(k,v)};putText(c,"app_groups",o.toString()) }

    fun list(c: Context, key: String): MutableList<String> = try { val a=JSONArray(text(c,key,"[]")); MutableList(a.length()){a.getString(it)} } catch (_:Exception){ mutableListOf() }
    fun saveList(c: Context,key:String,v:List<String>) { val a=JSONArray();v.forEach{a.put(it)};putText(c,key,a.toString()) }
    fun map(c: Context,key:String): MutableMap<String,String> { val o=JSONObject(text(c,key,"{}"));val m=mutableMapOf<String,String>();o.keys().forEach{m[it]=o.optString(it)};return m }
    fun saveMap(c:Context,key:String,m:Map<String,String>){val o=JSONObject();m.forEach{(k,v)->o.put(k,v)};putText(c,key,o.toString())}

    fun projects(c:Context)=list(c,"projects")
    fun waiting(c:Context)=list(c,"waiting")
    fun habits(c:Context)=list(c,"habits")
    fun notes(c:Context)=list(c,"notes")
    fun shopping(c:Context)=list(c,"shopping")
    fun focusSessions(c:Context)=list(c,"focus_sessions")
    fun addFocusSession(c:Context, minutes:Int){val a=focusSessions(c);a.add("${System.currentTimeMillis()}|$minutes");saveList(c,"focus_sessions",a.takeLast(500))}
    fun focusMinutesToday(c:Context):Int { val start=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis;return focusSessions(c).sumOf{val p=it.split('|');val ts=p.getOrNull(0)?.toLongOrNull()?:0L;if(ts>=start)p.getOrNull(1)?.toIntOrNull()?:0 else 0} }
    fun completedToday(c:Context)=Store.tasks(c).count{it.done && it.doneAt>=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis}
    fun completedWeek(c:Context):Int { val start=Calendar.getInstance().apply{add(Calendar.DAY_OF_YEAR,-6);set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis;return Store.tasks(c).count{it.done && it.doneAt>=start} }
    fun autoCarry(c:Context) { if(!bool(c,"auto_carry",true))return; val today=Store.today();val tasks=Store.tasks(c);var changed=false;tasks.filter{!it.done && it.planDay.isNotBlank() && it.planDay<today}.forEach{it.planDay=today;changed=true};if(changed)Store.save(c,tasks) }
}
