package com.photoai.prioritymode.v9

import java.util.Locale

enum class TimelineRowKind { EVENT, FREE_GAP, SECTION }

enum class TimelineStatus { PAST, IN_PROGRESS, UPCOMING }

data class TimelineEventInput(
    val id: Long,
    val title: String,
    val category: String,
    val startMinuteOfDay: Int, // 0..1439
    val durationMinutes: Int,
    val priority: Int,
    val done: Boolean,
    val isBillOrDate: Boolean = false
)

data class TimelineRow(
    val kind: TimelineRowKind,
    val id: String,
    val startMinute: Int,
    val endMinute: Int,
    val title: String = "",
    val category: String = "",
    val durationMinutes: Int = 0,
    val colorArgb: Long = 0xFF7DD3FC,
    val status: TimelineStatus = TimelineStatus.UPCOMING,
    val progressFraction: Float = 0f,
    val remainingSeconds: Int = 0,
    val startsInMinutes: Int = 0,
    val taskId: Long = 0L,
    val done: Boolean = false,
    val isBillOrDate: Boolean = false,
    val priority: Int = 1
)

object TimelineLogic {
    private val CATEGORY_COLORS = listOf(
        0xFFF299A7L, // soft coral pink
        0xFFE8914FL, // warm orange
        0xFFEBD771L, // muted lemon gold
        0xFF8FD9B6L, // soft mint
        0xFF9AC2F5L, // sky blue
        0xFFB5A0F0L, // soft lavender
        0xFF5DC4B8L  // calm teal
    )

    fun colorFor(category: String, priority: Int, isBillOrDate: Boolean): Long {
        if (isBillOrDate) return 0xFFEBD771L
        val lower = category.lowercase(Locale.US)
        return when {
            lower.contains("work") || lower.contains("code") || lower.contains("focus") -> 0xFF9AC2F5L
            lower.contains("meet") || lower.contains("call") -> 0xFFB5A0F0L
            lower.contains("food") || lower.contains("lunch") || lower.contains("coffee") || lower.contains("break") -> 0xFFE8914FL
            lower.contains("gym") || lower.contains("run") || lower.contains("health") || lower.contains("walk") -> 0xFF5DC4B8L
            lower.contains("study") || lower.contains("read") || lower.contains("journal") -> 0xFF8FD9B6L
            lower.contains("bill") || lower.contains("money") || lower.contains("rent") -> 0xFFEBD771L
            priority >= 2 -> 0xFFF299A7L
            priority == 1 -> CATEGORY_COLORS[(category.hashCode().let { if (it < 0) -it else it }) % CATEGORY_COLORS.size]
            else -> 0xFF8FD9B6L
        }
    }

    fun formatDuration(mins: Int): String {
        val m = mins.coerceAtLeast(1)
        val h = m / 60
        val rem = m % 60
        return when {
            h > 0 && rem > 0 -> "$h h $rem min"
            h > 0 -> "$h h"
            else -> "$rem min"
        }
    }

    fun formatClock(minuteOfDay: Int): String {
        val safe = minuteOfDay.coerceIn(0, 1439)
        val h24 = safe / 60
        val m = safe % 60
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d", h12, m)
    }

    /**
     * Converts raw timed events into a Structured-style vertical day timeline with
     * colored blocks, free-time gap rows ("15 min free"), live "in progress" state,
     * and "starts in X min" countdowns.
     */
    fun buildRows(
        events: List<TimelineEventInput>,
        isToday: Boolean,
        nowMinuteOfDay: Int,
        nowSecondOfMinute: Int = 0,
        minGapMinutes: Int = 10
    ): List<TimelineRow> {
        if (events.isEmpty()) return emptyList()
        val sorted = events.sortedWith(compareBy<TimelineEventInput> { it.startMinuteOfDay }.thenByDescending { it.priority })
        val out = mutableListOf<TimelineRow>()
        var prevEnd = -1
        var prevCategory = ""

        sorted.forEachIndexed { idx, ev ->
            val start = ev.startMinuteOfDay.coerceIn(0, 1439)
            val dur = ev.durationMinutes.coerceIn(10, 480)
            val end = (start + dur).coerceAtMost(1440)

            if (prevEnd in 0 until start && (start - prevEnd) >= minGapMinutes) {
                out.add(
                    TimelineRow(
                        kind = TimelineRowKind.FREE_GAP,
                        id = "gap_${prevEnd}_$start",
                        startMinute = prevEnd,
                        endMinute = start,
                        durationMinutes = start - prevEnd
                    )
                )
            }

            if (ev.category.isNotBlank() && ev.category != prevCategory && !ev.isBillOrDate && idx > 0) {
                if (ev.category.equals("Work", true) || ev.category.equals("Study", true) || ev.category.equals("Personal", true)) {
                    out.add(
                        TimelineRow(
                            kind = TimelineRowKind.SECTION,
                            id = "sec_${ev.category}_$start",
                            startMinute = start,
                            endMinute = start,
                            title = ev.category,
                            category = ev.category
                        )
                    )
                }
            }
            prevCategory = ev.category

            val status = when {
                !isToday -> if (ev.done) TimelineStatus.PAST else TimelineStatus.UPCOMING
                ev.done || nowMinuteOfDay >= end -> TimelineStatus.PAST
                nowMinuteOfDay in start until end -> TimelineStatus.IN_PROGRESS
                else -> TimelineStatus.UPCOMING
            }

            val totalSec = dur * 60
            val elapsedSec = if (status == TimelineStatus.IN_PROGRESS) {
                ((nowMinuteOfDay - start) * 60 + nowSecondOfMinute).coerceIn(0, totalSec)
            } else 0
            val remainingSec = (totalSec - elapsedSec).coerceAtLeast(0)
            val progress = if (totalSec > 0) (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f) else 0f
            val startsIn = if (status == TimelineStatus.UPCOMING && isToday) (start - nowMinuteOfDay).coerceAtLeast(0) else 0

            out.add(
                TimelineRow(
                    kind = TimelineRowKind.EVENT,
                    id = "ev_${ev.id}_$start",
                    startMinute = start,
                    endMinute = end,
                    title = ev.title,
                    category = ev.category,
                    durationMinutes = dur,
                    colorArgb = colorFor(ev.category, ev.priority, ev.isBillOrDate),
                    status = status,
                    progressFraction = progress,
                    remainingSeconds = remainingSec,
                    startsInMinutes = startsIn,
                    taskId = ev.id,
                    done = ev.done,
                    isBillOrDate = ev.isBillOrDate,
                    priority = ev.priority
                )
            )
            if (end > prevEnd) prevEnd = end
        }
        return out
    }
}
