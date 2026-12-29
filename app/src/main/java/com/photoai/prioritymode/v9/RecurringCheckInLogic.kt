package com.photoai.prioritymode.v9

import java.util.Locale

data class RecurringTemplate(
    val title: String,
    val category: String,
    val defaultDay: Int,
    val group: String,
    val hint: String
)

data class PendingRecurringDraft(
    val key: String,
    val title: String,
    val category: String,
    val amount: Double,
    val dayOfMonth: Int,
    val selected: Boolean,
    val sourceLabel: String // "Detected" | "Suggested" | "Custom"
)

/**
 * Pure JVM helper driving the proactive Expense AI Recurring EMI & Expense Check-In:
 * - Curated Indian EMI & monthly fixed expense checklist
 * - Smart filtering so already-tracked bills are never asked twice
 * - Monthly prompt cadence with 3-day snooze and post-import auto-prompt trigger
 */
object RecurringCheckInLogic {

    const val SNOOZE_3_DAYS_MS = 3L * 24L * 60L * 60L * 1000L

    val COMMON_TEMPLATES: List<RecurringTemplate> = listOf(
        RecurringTemplate("Home Rent", "Rent", 5, "Housing & Loans", "Monthly house / flat / PG rent"),
        RecurringTemplate("Home Loan EMI", "Bills", 5, "Housing & Loans", "Bank / housing finance EMI"),
        RecurringTemplate("Car / Bike Loan EMI", "Bills", 10, "Housing & Loans", "Vehicle auto-debit EMI"),
        RecurringTemplate("Personal / Card EMI", "Bills", 15, "Housing & Loans", "Personal loan or CRED/card EMI"),
        RecurringTemplate("Broadband / Wi-Fi", "Bills", 5, "Utilities & Telecom", "ACT, JioFiber, Airtel Xstream"),
        RecurringTemplate("Mobile Postpaid", "Bills", 1, "Utilities & Telecom", "Airtel, Jio, Vi monthly plan"),
        RecurringTemplate("Electricity Bill", "Bills", 15, "Utilities & Telecom", "TNEB, BESCOM, monthly power"),
        RecurringTemplate("LPG Gas", "Bills", 20, "Utilities & Telecom", "Indane, Bharat Gas, HP Gas"),
        RecurringTemplate("OTT Subscriptions", "Bills", 12, "Subscriptions & Savings", "Netflix, Prime, Hotstar, Spotify"),
        RecurringTemplate("SIP / Mutual Fund", "Other", 5, "Subscriptions & Savings", "Monthly auto-invest debit"),
        RecurringTemplate("Insurance Premium", "Health", 10, "Family & Health", "Term, health or vehicle cover"),
        RecurringTemplate("School / Tuition Fees", "Family", 5, "Family & Health", "Recurring education fees"),
        RecurringTemplate("Maid / House Help", "Family", 1, "Family & Health", "Monthly domestic help salary"),
        RecurringTemplate("Gym / Fitness", "Health", 1, "Family & Health", "Gym, yoga or Cult.fit membership")
    )

    private fun normKey(raw: String): String =
        LocalExpenseAI.normalizeMerchant(raw).lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun isAlreadyTracked(candidateTitle: String, existingTitles: Set<String>): Boolean {
        val cKey = normKey(candidateTitle)
        if (cKey.isBlank()) return false
        return existingTitles.any { ex ->
            val eKey = normKey(ex)
            eKey.isNotBlank() && (eKey == cKey || eKey.contains(cKey) || cKey.contains(eKey))
        }
    }

    fun filterUntrackedTemplates(existingTitles: Set<String>): List<RecurringTemplate> =
        COMMON_TEMPLATES.filterNot { isAlreadyTracked(it.title, existingTitles) }

    fun filterUntrackedDetected(
        insights: List<RecurringInsight>,
        existingTitles: Set<String>
    ): List<RecurringInsight> = insights.filter {
        (it.kind == RecurrenceKind.SUBSCRIPTION || it.kind == RecurrenceKind.MONTHLY_FIXED) &&
            !isAlreadyTracked(it.merchant, existingTitles)
    }

    fun buildInitialDrafts(
        detectedInsights: List<RecurringInsight>,
        existingTitles: Set<String>
    ): List<PendingRecurringDraft> {
        val out = mutableListOf<PendingRecurringDraft>()
        val seenKeys = mutableSetOf<String>()

        filterUntrackedDetected(detectedInsights, existingTitles).forEach { rec ->
            val k = normKey(rec.merchant)
            if (seenKeys.add(k)) {
                out.add(
                    PendingRecurringDraft(
                        key = "det:$k",
                        title = rec.merchant,
                        category = rec.category,
                        amount = rec.averageAmount,
                        dayOfMonth = rec.suggestedDayOfMonth.coerceIn(1, 28),
                        selected = true,
                        sourceLabel = "Detected"
                    )
                )
            }
        }

        filterUntrackedTemplates(existingTitles).forEach { tpl ->
            val k = normKey(tpl.title)
            if (seenKeys.none { it == k || it.contains(k) || k.contains(it) }) {
                out.add(
                    PendingRecurringDraft(
                        key = "tpl:$k",
                        title = tpl.title,
                        category = tpl.category,
                        amount = 0.0,
                        dayOfMonth = tpl.defaultDay,
                        selected = false,
                        sourceLabel = tpl.group
                    )
                )
            }
        }

        return out
    }

    fun shouldAutoPrompt(
        lastCompletedMonth: String,
        snoozeUntilMillis: Long,
        currentMonth: String,
        nowMillis: Long,
        hasUntrackedDetected: Boolean
    ): Boolean {
        if (hasUntrackedDetected && nowMillis >= snoozeUntilMillis) return true
        if (lastCompletedMonth == currentMonth) return false
        return nowMillis >= snoozeUntilMillis
    }
}
