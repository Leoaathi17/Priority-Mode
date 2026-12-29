package com.photoai.prioritymode.v9

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BatchAlertTask(
    val id: Long,
    val title: String,
    val priority: Int,
    val minuteBucket: String
)

/**
 * Pure JVM coalescing logic ensuring multiple tasks due at the same minute
 * (or within a short burst window) trigger ONLY ONE notification sound and
 * merge cleanly into a single combined notification.
 */
object ReminderBatchLogic {

    const val DEFAULT_COOLDOWN_MS = 90_000L

    fun minuteBucket(epochMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(epochMillis))

    fun shouldPlaySound(
        lastSoundBucket: String,
        lastSoundMillis: Long,
        nowMillis: Long,
        currentBucket: String,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Boolean {
        if (lastSoundBucket.isNotBlank() && lastSoundBucket == currentBucket) return false
        if (lastSoundMillis > 0L && nowMillis >= lastSoundMillis && (nowMillis - lastSoundMillis) < cooldownMs) {
            return false
        }
        return true
    }

    fun mergeBatch(
        existing: List<BatchAlertTask>,
        incoming: BatchAlertTask,
        maxItems: Int = 12
    ): List<BatchAlertTask> {
        val sameBucket = existing.filter { it.minuteBucket == incoming.minuteBucket && it.id != incoming.id }
        return (sameBucket + incoming).takeLast(maxItems)
    }

    fun formatCombinedTitle(tasks: List<BatchAlertTask>): String = when (tasks.size) {
        0 -> "Task reminder"
        1 -> tasks.first().title
        else -> "${tasks.size} tasks due now"
    }

    fun formatCombinedSummary(tasks: List<BatchAlertTask>): String = when (tasks.size) {
        0 -> "Tap to view your schedule"
        1 -> "This task is due now"
        else -> tasks.take(3).joinToString(" • ") { it.title } +
            if (tasks.size > 3) " +${tasks.size - 3} more" else ""
    }
}
