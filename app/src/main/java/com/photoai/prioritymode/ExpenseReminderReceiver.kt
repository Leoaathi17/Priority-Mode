package com.photoai.prioritymode

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

class ExpenseReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Payment reminder"
        val id = intent.getLongExtra("id", System.currentTimeMillis())
        val recurringDay = intent.getIntExtra("recurringDay", 0)
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("expense_reminders", "Expense reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        nm.notify(
            (id % Int.MAX_VALUE).toInt(),
            NotificationCompat.Builder(context, "expense_reminders")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Payment reminder")
                .setContentText(title)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        )
        if (recurringDay in 1..28) {
            MoneySupport.scheduleNextBillReminder(context, id, title, recurringDay)
        }
    }
}
