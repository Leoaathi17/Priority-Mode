package com.photoai.prioritymode

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONObject

class ExpenseReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_MARK_PAID) {
            val title = intent.getStringExtra("title") ?: "Bill payment"
            val amount = intent.getDoubleExtra("amount", 0.0)
            val category = intent.getStringExtra("category") ?: "Bills"
            val id = intent.getLongExtra("id", 0L)
            if (amount > 0.0) {
                val rows = MoneySupport.rows(context)
                rows.put(
                    JSONObject()
                        .put("title", title)
                        .put("amount", amount)
                        .put("category", category)
                        .put("date", Store.today())
                        .put("source", "recurring")
                )
                MoneySupport.saveRows(context, rows)
            }
            context.getSystemService(NotificationManager::class.java)?.cancel((id % Int.MAX_VALUE).toInt())
            return
        }

        val title = intent.getStringExtra("title") ?: "Payment reminder"
        val id = intent.getLongExtra("id", System.currentTimeMillis())
        val recurringDay = intent.getIntExtra("recurringDay", 0)
        val amount = intent.getDoubleExtra("amount", 0.0)
        val category = intent.getStringExtra("category") ?: "Bills"
        val leadDays = intent.getIntExtra("leadDays", 0)

        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("expense_reminders", "Expense reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val notifTitle = when {
            leadDays > 1 -> "Bill due in $leadDays days"
            leadDays == 1 -> "Bill due tomorrow"
            else -> "Payment reminder"
        }
        val builder = NotificationCompat.Builder(context, "expense_reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(notifTitle)
            .setContentText(title)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (amount > 0.0) {
            val paidIntent = Intent(context, ExpenseReminderReceiver::class.java).apply {
                action = ACTION_MARK_PAID
                putExtra("id", id)
                putExtra("title", title)
                putExtra("amount", amount)
                putExtra("category", category)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
            builder.addAction(0, "Mark Paid", PendingIntent.getBroadcast(context, (id % 10000).toInt() + 7000, paidIntent, flags))
        }

        nm.notify((id % Int.MAX_VALUE).toInt(), builder.build())
        if (recurringDay in 1..28) {
            MoneySupport.scheduleNextBillReminder(context, id, title, recurringDay)
        }
    }

    companion object {
        const val ACTION_MARK_PAID = "com.photoai.prioritymode.ACTION_MARK_BILL_PAID"
    }
}
