package com.photoai.prioritymode

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Modular helper for the Money tab:
 * - Budgets (overall monthly + per-category with 80%/100% status)
 * - Edit / delete / search expense entries
 * - Recurring bills / EMIs / subscriptions
 * - Learned merchant -> category suggestions
 */
object MoneySupport {
    val CATEGORIES = listOf("Food", "Travel", "Fuel", "Bills", "Rent", "Shopping", "Health", "Family", "Business", "Other")

    private fun prefs(c: Context) = c.getSharedPreferences("pm_expenses", Context.MODE_PRIVATE)

    fun rows(c: Context): JSONArray = PriorityLogic.safeJsonArray(prefs(c).getString("entries", "[]"))
    fun saveRows(c: Context, rows: JSONArray) { prefs(c).edit().putString("entries", rows.toString()).apply() }

    fun budgets(c: Context): MutableMap<String, Double> {
        val o = PriorityLogic.safeJsonObject(prefs(c).getString("budgets", "{}"))
        val map = linkedMapOf<String, Double>()
        o.keys().forEach { k ->
            val v = o.optDouble(k, 0.0)
            if (v.isFinite() && v > 0.0) map[k] = v
        }
        return map
    }

    fun saveBudgets(c: Context, map: Map<String, Double>) {
        val o = JSONObject()
        map.forEach { (k, v) -> if (v.isFinite() && v > 0.0) o.put(k, v) }
        prefs(c).edit().putString("budgets", o.toString()).apply()
    }

    fun learnedCategories(c: Context): Map<String, String> {
        val o = PriorityLogic.safeJsonObject(prefs(c).getString("merchant_cats", "{}"))
        val map = mutableMapOf<String, String>()
        o.keys().forEach { k ->
            val v = o.optString(k, "")
            if (v.isNotBlank()) map[k] = v
        }
        return map
    }

    fun learnCategory(c: Context, title: String, category: String) {
        val key = title.trim().lowercase(Locale.US).take(32)
        if (key.length < 3 || category.isBlank()) return
        val o = PriorityLogic.safeJsonObject(prefs(c).getString("merchant_cats", "{}"))
        o.put(key, category)
        prefs(c).edit().putString("merchant_cats", o.toString()).apply()
    }

    fun recurringBills(c: Context): JSONArray = PriorityLogic.safeJsonArray(prefs(c).getString("recurring_bills", "[]"))
    fun saveRecurringBills(c: Context, arr: JSONArray) { prefs(c).edit().putString("recurring_bills", arr.toString()).apply() }

    // ------------------------------------------------------------------
    // V14: Income & Credit Ledger, Savings Goals, Merchant Rules, Batches
    // ------------------------------------------------------------------

    fun incomeEntries(c: Context): List<com.photoai.prioritymode.v9.IncomeEntry> {
        val arr = PriorityLogic.safeJsonArray(prefs(c).getString("income_entries", "[]"))
        val out = mutableListOf<com.photoai.prioritymode.v9.IncomeEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val amt = o.optDouble("amount", 0.0)
            if (!amt.isFinite() || amt <= 0.0) continue
            out.add(
                com.photoai.prioritymode.v9.IncomeEntry(
                    id = o.optLong("id", i.toLong() + 1L),
                    title = o.optString("title", "Income"),
                    amount = amt,
                    source = o.optString("source", "Salary"),
                    dateIso = o.optString("date", Store.today()),
                    note = o.optString("note", "")
                )
            )
        }
        return out.sortedByDescending { it.dateIso }
    }

    fun saveIncomeEntries(c: Context, list: List<com.photoai.prioritymode.v9.IncomeEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("title", e.title)
                    .put("amount", e.amount)
                    .put("source", e.source)
                    .put("date", e.dateIso)
                    .put("note", e.note)
            )
        }
        prefs(c).edit().putString("income_entries", arr.toString()).apply()
    }

    fun savingsGoals(c: Context): List<com.photoai.prioritymode.v9.SavingsGoal> {
        val arr = PriorityLogic.safeJsonArray(prefs(c).getString("savings_goals", "[]"))
        val out = mutableListOf<com.photoai.prioritymode.v9.SavingsGoal>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val target = o.optDouble("targetAmount", 0.0)
            if (!target.isFinite() || target <= 0.0) continue
            out.add(
                com.photoai.prioritymode.v9.SavingsGoal(
                    id = o.optLong("id", i.toLong() + 1L),
                    title = o.optString("title", "Goal"),
                    targetAmount = target,
                    savedAmount = o.optDouble("savedAmount", 0.0).coerceAtLeast(0.0),
                    targetMonth = o.optString("targetMonth", com.photoai.prioritymode.v9.MoneyPlanner.shiftMonth(com.photoai.prioritymode.v9.MoneyPlanner.currentMonthKey(), 6))
                )
            )
        }
        return out
    }

    fun saveSavingsGoals(c: Context, list: List<com.photoai.prioritymode.v9.SavingsGoal>) {
        val arr = JSONArray()
        list.forEach { g ->
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("title", g.title)
                    .put("targetAmount", g.targetAmount)
                    .put("savedAmount", g.savedAmount.coerceAtLeast(0.0))
                    .put("targetMonth", g.targetMonth)
            )
        }
        prefs(c).edit().putString("savings_goals", arr.toString()).apply()
    }

    fun deleteMerchantRule(c: Context, key: String) {
        val o = PriorityLogic.safeJsonObject(prefs(c).getString("merchant_cats", "{}"))
        o.remove(key)
        prefs(c).edit().putString("merchant_cats", o.toString()).apply()
    }

    fun importBatches(c: Context): List<com.photoai.prioritymode.v9.ImportBatchRecord> {
        val arr = PriorityLogic.safeJsonArray(prefs(c).getString("import_batches", "[]"))
        val out = mutableListOf<com.photoai.prioritymode.v9.ImportBatchRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val tag = o.optString("batchTag", "")
            if (tag.isBlank()) continue
            out.add(
                com.photoai.prioritymode.v9.ImportBatchRecord(
                    id = o.optLong("id", 0L),
                    timestampMs = o.optLong("timestampMs", 0L),
                    sourceLabel = o.optString("sourceLabel", "Statement"),
                    addedCount = o.optInt("addedCount", 0),
                    batchTag = tag
                )
            )
        }
        return out.sortedByDescending { it.timestampMs }
    }

    fun saveImportBatches(c: Context, list: List<com.photoai.prioritymode.v9.ImportBatchRecord>) {
        val arr = JSONArray()
        list.take(20).forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("timestampMs", b.timestampMs)
                    .put("sourceLabel", b.sourceLabel)
                    .put("addedCount", b.addedCount)
                    .put("batchTag", b.batchTag)
            )
        }
        prefs(c).edit().putString("import_batches", arr.toString()).apply()
    }

    fun billLeadDays(c: Context): Int = prefs(c).getInt("bill_lead_days", 1).coerceIn(0, 7)
    fun setBillLeadDays(c: Context, days: Int) {
        prefs(c).edit().putInt("bill_lead_days", days.coerceIn(0, 7)).apply()
        scheduleAllBillReminders(c)
    }

    fun manageBudgetsDialog(a: Activity, onChanged: () -> Unit) {
        val current = budgets(a)
        val keys = listOf("MONTHLY_TOTAL") + CATEGORIES
        val labels = keys.map { key ->
            val name = if (key == "MONTHLY_TOTAL") "Overall monthly budget" else key
            val limit = current[key]
            if (limit != null) "$name  ·  ₹${String.format(Locale.getDefault(), "%.0f", limit)}" else "$name  ·  Not set"
        }.toTypedArray()
        AlertDialog.Builder(a).setTitle("Monthly budgets")
            .setItems(labels) { _, idx ->
                val key = keys[idx]
                val name = if (key == "MONTHLY_TOTAL") "Overall monthly budget" else "$key budget"
                val existing = current[key]
                val input = EditText(a).apply {
                    hint = "Limit in ₹ (0 to remove)"
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    if (existing != null) setText(String.format(Locale.US, "%.0f", existing))
                }
                AlertDialog.Builder(a).setTitle(name).setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        val v = input.text.toString().replace(",", "").toDoubleOrNull() ?: 0.0
                        if (v > 0.0) current[key] = v else current.remove(key)
                        saveBudgets(a, current)
                        onChanged()
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Done", null).show()
    }

    fun editExpenseDialog(a: Activity, index: Int, onChanged: () -> Unit) {
        val all = rows(a)
        val obj = all.optJSONObject(index) ?: return
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(8), a.dp(20), 0) }
        val title = EditText(a).apply { hint = "Description"; setText(obj.optString("title", "")) }
        val amount = EditText(a).apply {
            hint = "Amount in ₹"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(String.format(Locale.US, "%.2f", obj.optDouble("amount", 0.0)))
        }
        val catIdx = CATEGORIES.indexOf(obj.optString("category", "Other")).coerceAtLeast(0)
        val category = Spinner(a).apply {
            adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, CATEGORIES)
            setSelection(catIdx)
        }
        val date = EditText(a).apply { hint = "YYYY-MM-DD"; setText(obj.optString("date", Store.today())) }
        val note = EditText(a).apply { hint = "Notes (optional)"; setText(obj.optString("note", "")) }
        listOf(title, amount, category, date, note).forEach { box.addView(it) }
        AlertDialog.Builder(a).setTitle("Edit expense").setView(ScrollView(a).apply { addView(box) })
            .setPositiveButton("Save") { _, _ ->
                val newTitle = title.text.toString().trim()
                val newAmount = amount.text.toString().replace(",", "").toDoubleOrNull()
                val newDate = date.text.toString().trim()
                if (newTitle.isBlank() || newAmount == null || newAmount <= 0.0 || !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(newDate)) {
                    Toast.makeText(a, "Enter valid title, amount, and date (YYYY-MM-DD)", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val newCat = category.selectedItem.toString()
                obj.put("title", newTitle).put("amount", newAmount).put("category", newCat)
                    .put("date", newDate).put("note", note.text.toString().trim())
                saveRows(a, all)
                learnCategory(a, newTitle, newCat)
                onChanged()
            }
            .setNeutralButton("Delete") { _, _ ->
                AlertDialog.Builder(a).setTitle("Delete expense?")
                    .setMessage("Remove \"${obj.optString("title", "Expense")}\"?")
                    .setPositiveButton("Delete") { _, _ ->
                        val updated = JSONArray()
                        for (i in 0 until all.length()) if (i != index) updated.put(all.optJSONObject(i))
                        val id = obj.optLong("id", 0L)
                        if (id != 0L) cancelExpenseReminder(a, id)
                        saveRows(a, updated)
                        Toast.makeText(a, "Expense deleted", Toast.LENGTH_SHORT).show()
                        onChanged()
                    }.setNegativeButton("Cancel", null).show()
            }
            .setNegativeButton("Cancel", null).show()
    }

    fun searchAllExpensesDialog(a: Activity, onChanged: () -> Unit) {
        val input = EditText(a).apply { hint = "Search merchant, category, or date (YYYY-MM)" }
        AlertDialog.Builder(a).setTitle("Search all expenses").setView(input)
            .setPositiveButton("Search") { _, _ ->
                val q = input.text.toString().trim().lowercase(Locale.US)
                val all = rows(a)
                val matches = mutableListOf<Pair<Int, String>>()
                for (i in all.length() - 1 downTo 0) {
                    val o = all.optJSONObject(i) ?: continue
                    val hay = "${o.optString("title")} ${o.optString("category")} ${o.optString("date")} ${o.optString("note")}".lowercase(Locale.US)
                    if (q.isBlank() || hay.contains(q)) {
                        matches.add(i to "${o.optString("title")}  ·  ₹${String.format(Locale.getDefault(), "%.2f", o.optDouble("amount", 0.0))}\n${o.optString("category")} · ${o.optString("date")}")
                    }
                }
                if (matches.isEmpty()) {
                    AlertDialog.Builder(a).setMessage("No matching expenses found.").setPositiveButton("OK", null).show()
                } else {
                    AlertDialog.Builder(a).setTitle("${matches.size} expense(s)")
                        .setItems(matches.map { it.second }.toTypedArray()) { _, which ->
                            editExpenseDialog(a, matches[which].first, onChanged)
                        }.setNegativeButton("Close", null).show()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    fun recurringBillsDialog(a: Activity, onChanged: () -> Unit) {
        val bills = recurringBills(a)
        val items = mutableListOf<String>()
        for (i in 0 until bills.length()) {
            val b = bills.optJSONObject(i) ?: continue
            items.add("${b.optString("title")} · ₹${String.format(Locale.getDefault(), "%.0f", b.optDouble("amount", 0.0))} · Day ${b.optInt("day", 1)}")
        }
        items.add("＋ Add recurring bill / EMI / subscription")
        AlertDialog.Builder(a).setTitle("Recurring bills & EMIs")
            .setItems(items.toTypedArray()) { _, idx ->
                if (idx == bills.length()) {
                    val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(8), a.dp(20), 0) }
                    val title = EditText(a).apply { hint = "Name (e.g. Rent, Broadband, Car EMI)" }
                    val amount = EditText(a).apply { hint = "Monthly amount in ₹"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
                    val day = EditText(a).apply { hint = "Due day of month (1–28)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("1") }
                    val category = Spinner(a).apply { adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, CATEGORIES); setSelection(CATEGORIES.indexOf("Bills").coerceAtLeast(0)) }
                    listOf(title, amount, day, category).forEach { box.addView(it) }
                    AlertDialog.Builder(a).setTitle("New recurring bill").setView(box)
                        .setPositiveButton("Save") { _, _ ->
                            val t = title.text.toString().trim()
                            val amt = amount.text.toString().replace(",", "").toDoubleOrNull()
                            val dueDay = (day.text.toString().toIntOrNull() ?: 1).coerceIn(1, 28)
                            if (t.isBlank() || amt == null || amt <= 0.0) {
                                Toast.makeText(a, "Enter a name and valid amount", Toast.LENGTH_LONG).show()
                                return@setPositiveButton
                            }
                            val id = System.currentTimeMillis()
                            val bill = JSONObject().put("id", id).put("title", t).put("amount", amt)
                                .put("day", dueDay).put("category", category.selectedItem.toString())
                            bills.put(bill)
                            saveRecurringBills(a, bills)
                            scheduleNextBillReminder(a, id, "$t (₹${String.format(Locale.getDefault(), "%.0f", amt)})", dueDay)
                            Toast.makeText(a, "Recurring bill saved & reminder scheduled", Toast.LENGTH_SHORT).show()
                            onChanged()
                        }.setNegativeButton("Cancel", null).show()
                } else {
                    val b = bills.optJSONObject(idx) ?: return@setItems
                    AlertDialog.Builder(a).setTitle(b.optString("title"))
                        .setItems(arrayOf("Log payment now", "Delete recurring bill")) { _, action ->
                            if (action == 0) {
                                val all = rows(a)
                                all.put(
                                    JSONObject()
                                        .put("id", System.currentTimeMillis())
                                        .put("title", b.optString("title"))
                                        .put("amount", b.optDouble("amount", 0.0))
                                        .put("category", b.optString("category", "Bills"))
                                        .put("note", "Recurring bill")
                                        .put("date", Store.today())
                                        .put("reminderAt", 0L)
                                        .put("source", "recurring")
                                )
                                saveRows(a, all)
                                Toast.makeText(a, "Payment logged", Toast.LENGTH_SHORT).show()
                                onChanged()
                            } else {
                                cancelExpenseReminder(a, b.optLong("id", 0L))
                                val updated = JSONArray()
                                for (i in 0 until bills.length()) if (i != idx) updated.put(bills.optJSONObject(i))
                                saveRecurringBills(a, updated)
                                onChanged()
                            }
                        }.setNegativeButton("Cancel", null).show()
                }
            }.setNegativeButton("Close", null).show()
    }

    fun scheduleNextBillReminder(c: Context, id: Long, title: String, dayOfMonth: Int) {
        val leadDays = billLeadDays(c)
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 28))
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (leadDays > 0) add(Calendar.DAY_OF_MONTH, -leadDays)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_MONTH, leadDays)
                add(Calendar.MONTH, 1)
                set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 28))
                if (leadDays > 0) add(Calendar.DAY_OF_MONTH, -leadDays)
            }
        }
        val intent = Intent(c, ExpenseReminderReceiver::class.java)
            .putExtra("id", id)
            .putExtra("title", title)
            .putExtra("recurringDay", dayOfMonth)
            .putExtra("leadDays", leadDays)
        val pi = PendingIntent.getBroadcast(
            c, (id % 1_000_000_000L).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target.timeInMillis, pi)
        else am.set(AlarmManager.RTC_WAKEUP, target.timeInMillis, pi)
    }

    fun scheduleAllBillReminders(c: Context) {
        val bills = recurringBills(c)
        for (i in 0 until bills.length()) {
            val b = bills.optJSONObject(i) ?: continue
            val id = b.optLong("id", 0L)
            if (id == 0L) continue
            val day = b.optInt("day", 1)
            val title = b.optString("title", "Bill")
            val amt = b.optDouble("amount", 0.0)
            scheduleNextBillReminder(
                c,
                id,
                "$title (₹${String.format(Locale.getDefault(), "%.0f", amt)})",
                day
            )
        }
    }

    fun cancelExpenseReminder(c: Context, id: Long) {
        if (id == 0L) return
        val pi = PendingIntent.getBroadcast(
            c, (id % 1_000_000_000L).toInt(),
            Intent(c, ExpenseReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        c.getSystemService(AlarmManager::class.java)?.cancel(pi)
    }

    /** Returns upcoming payment reminders & recurring bills due on a given YYYY-MM-DD date. */
    fun itemsForDate(c: Context, dateIso: String): List<String> {
        val out = mutableListOf<String>()
        val all = rows(c)
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            val at = o.optLong("reminderAt", 0L)
            if (at > 0L) {
                val cal = Calendar.getInstance().apply { timeInMillis = at }
                if (Store.dayStr(cal) == dateIso) {
                    out.add("₹${String.format(Locale.getDefault(), "%.0f", o.optDouble("amount", 0.0))} · ${o.optString("title")}")
                }
            }
        }
        val dayNum = dateIso.takeLast(2).toIntOrNull()
        if (dayNum != null) {
            val bills = recurringBills(c)
            for (i in 0 until bills.length()) {
                val b = bills.optJSONObject(i) ?: continue
                if (b.optInt("day", -1) == dayNum) {
                    out.add("Bill · ₹${String.format(Locale.getDefault(), "%.0f", b.optDouble("amount", 0.0))} · ${b.optString("title")}")
                }
            }
        }
        return out
    }
}
