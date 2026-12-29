package com.photoai.prioritymode.v9

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class RecurrenceKind(val label: String) {
    SUBSCRIPTION("Subscription"),
    MONTHLY_FIXED("Monthly Fixed"),
    WEEKLY_HABIT("Weekly Habit"),
    MICRO_LEAK("Micro-Leak")
}

enum class TipSeverity(val label: String) {
    HIGH("HIGH IMPACT"),
    MEDIUM("WATCH"),
    TIP("SMART TIP")
}

data class MonthlySpendStats(
    val monthKey: String,        // yyyy-MM
    val label: String,           // Dec 2026
    val total: Double,
    val count: Int,
    val avgDaily: Double,
    val avgTicket: Double,
    val weekendTotal: Double,
    val weekdayTotal: Double,
    val momDeltaPct: Double?,    // null if first month
    val topCategory: String
)

data class MerchantStats(
    val merchant: String,
    val category: String,
    val total: Double,
    val count: Int,
    val avgAmount: Double
)

data class RecurringInsight(
    val merchant: String,
    val category: String,
    val kind: RecurrenceKind,
    val averageAmount: Double,
    val monthlyEquivalent: Double,
    val annualCost: Double,
    val occurrences: Int,
    val suggestedDayOfMonth: Int,
    val nextExpectedIso: String,
    val highConfidence: Boolean,
    val reason: String
)

data class CategoryBudgetSuggestion(
    val category: String,
    val currentMonth: Double,
    val avgMonthly: Double,
    val momDeltaPct: Double?,
    val sharePct: Double,
    val ticketAvg: Double,
    val isNeedOrFixed: Boolean,
    val suggestedLimit: Double,
    val potentialSaving: Double,
    val actionTip: String
)

data class ControlTip(
    val title: String,
    val detail: String,
    val estimatedMonthlySaving: Double,
    val severity: TipSeverity,
    val category: String = ""
)

data class SpendAnomaly(
    val title: String,
    val detail: String,
    val amount: Double,
    val dateIso: String,
    val isPossibleDuplicate: Boolean
)

data class ExpenseAiReport(
    val totalEntries: Int,
    val totalAnalyzedSpend: Double,
    val monthsCovered: Int,
    val latestMonthKey: String,
    val latestMonthLabel: String,
    val latestMonthSpend: Double,
    val healthScore: Int,
    val verdict: String,
    val needsPct: Double,
    val wantsPct: Double,
    val weekendSharePct: Double,
    val weekdayAvgDaily: Double,
    val weekendAvgDaily: Double,
    val monthlyRecurringTotal: Double,
    val annualRecurringTotal: Double,
    val potentialMonthlySaving: Double,
    val recommendedTotalBudget: Double,
    val monthlyIncome: Double = 0.0,
    val netCashflow: Double = 0.0,
    val savingsRatePct: Double? = null,
    val projectedMonthSpend: Double = 0.0,
    val safeDailySpend: Double? = null,
    val daysLeftInMonth: Int = 0,
    val zeroSpendDaysThisMonth: Int = 0,
    val monthlyTrend: List<MonthlySpendStats>,
    val categoryInsights: List<CategoryBudgetSuggestion>,
    val recurringSpends: List<RecurringInsight>,
    val topMerchants: List<MerchantStats>,
    val controlTips: List<ControlTip>,
    val anomalies: List<SpendAnomaly> = emptyList(),
    val largestTransactions: List<ExpenseItem>,
    val peakDayOfWeek: String
)

/**
 * 100% localized, on-device Expense AI Engine:
 * - Normalizes messy UPI / CRED / bank card merchant narrations
 * - Auto-categorizes into Priority Mode's 10 categories (+ learns from user history)
 * - Analyzes monthly spend trends, Needs vs Wants (50/30/20), weekend drift & spikes
 * - Detects recurring fixed bills, subscriptions, weekly habits & high-frequency micro-leaks
 * - Generates Rupee-quantified "how to control" action plans & budget caps
 * - Answers natural-language questions offline with zero cloud APIs or network calls
 */
object LocalExpenseAI {

    private val NEEDS_FIXED_CATEGORIES = setOf("Bills", "Rent", "Health", "Family", "Fuel")

    private val BRAND_CANONICAL: List<Pair<Regex, String>> = listOf(
        Regex("\\bswiggy\\b|bundl\\s*tech", RegexOption.IGNORE_CASE) to "Swiggy",
        Regex("\\bzomato\\b|eternal\\s*ltd", RegexOption.IGNORE_CASE) to "Zomato",
        Regex("\\bzepto\\b|kiranakart", RegexOption.IGNORE_CASE) to "Zepto",
        Regex("\\bblinkit\\b|grofers", RegexOption.IGNORE_CASE) to "Blinkit",
        Regex("\\bbigbasket\\b|bbdaily|supermarket\\s*grocery", RegexOption.IGNORE_CASE) to "BigBasket",
        Regex("\\binstamart\\b", RegexOption.IGNORE_CASE) to "Swiggy Instamart",
        Regex("\\bdominos?\\b|jubilant\\s*food", RegexOption.IGNORE_CASE) to "Domino's",
        Regex("\\bstarbucks\\b|tata\\s*starbucks", RegexOption.IGNORE_CASE) to "Starbucks",
        Regex("\\bmcdonald", RegexOption.IGNORE_CASE) to "McDonald's",
        Regex("\\bkfc\\b", RegexOption.IGNORE_CASE) to "KFC",
        Regex("\\bamazon\\b|amzn", RegexOption.IGNORE_CASE) to "Amazon",
        Regex("\\bflipkart\\b", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("\\bmyntra\\b", RegexOption.IGNORE_CASE) to "Myntra",
        Regex("\\bajio\\b", RegexOption.IGNORE_CASE) to "Ajio",
        Regex("\\bnykaa\\b", RegexOption.IGNORE_CASE) to "Nykaa",
        Regex("\\bmeesho\\b", RegexOption.IGNORE_CASE) to "Meesho",
        Regex("\\bd\\s*-?\\s*mart\\b|avenue\\s*super", RegexOption.IGNORE_CASE) to "DMart",
        Regex("\\buber\\b", RegexOption.IGNORE_CASE) to "Uber",
        Regex("\\bola\\b|ani\\s*tech", RegexOption.IGNORE_CASE) to "Ola",
        Regex("\\brapido\\b", RegexOption.IGNORE_CASE) to "Rapido",
        Regex("\\birctc\\b", RegexOption.IGNORE_CASE) to "IRCTC",
        Regex("\\bmakemytrip\\b|mmt\\b", RegexOption.IGNORE_CASE) to "MakeMyTrip",
        Regex("\\bredbus\\b", RegexOption.IGNORE_CASE) to "redBus",
        Regex("\\bindigo\\b|interglobe", RegexOption.IGNORE_CASE) to "IndiGo",
        Regex("\\bnetflix\\b", RegexOption.IGNORE_CASE) to "Netflix",
        Regex("\\bspotify\\b", RegexOption.IGNORE_CASE) to "Spotify",
        Regex("\\byoutube\\s*premium\\b|google\\s*youtube", RegexOption.IGNORE_CASE) to "YouTube Premium",
        Regex("\\bhotstar\\b|jiocinema|jiohotstar", RegexOption.IGNORE_CASE) to "JioHotstar",
        Regex("\\bprime\\s*video\\b|amazon\\s*prime", RegexOption.IGNORE_CASE) to "Amazon Prime",
        Regex("\\bapple\\s*services?\\b|icloud|app\\s*store", RegexOption.IGNORE_CASE) to "Apple Services",
        Regex("\\bgoogle\\s*play\\b|google\\s*one", RegexOption.IGNORE_CASE) to "Google Play",
        Regex("\\bbookmyshow\\b", RegexOption.IGNORE_CASE) to "BookMyShow",
        Regex("\\bairtel\\b", RegexOption.IGNORE_CASE) to "Airtel",
        Regex("\\bjio\\b|reliance\\s*jio", RegexOption.IGNORE_CASE) to "Jio",
        Regex("\\bact\\s*fibernet\\b|atria\\s*conv", RegexOption.IGNORE_CASE) to "ACT Fibernet",
        Regex("\\bhathway\\b", RegexOption.IGNORE_CASE) to "Hathway",
        Regex("\\btneb\\b|tangedco|bescom|msedcl|tata\\s*power|adani\\s*elec", RegexOption.IGNORE_CASE) to "Electricity Bill",
        Regex("\\bindane\\b|bharat\\s*gas|hp\\s*gas", RegexOption.IGNORE_CASE) to "LPG Gas",
        Regex("\\bfastag\\b|nhai|toll", RegexOption.IGNORE_CASE) to "FASTag / Toll",
        Regex("\\bhpcl\\b|hindustan\\s*petro", RegexOption.IGNORE_CASE) to "HPCL Fuel",
        Regex("\\bbpcl\\b|bharat\\s*petro", RegexOption.IGNORE_CASE) to "BPCL Fuel",
        Regex("\\biocl\\b|indian\\s*oil", RegexOption.IGNORE_CASE) to "IndianOil Fuel",
        Regex("\\bapollo\\s*pharm|\\bapollo\\b", RegexOption.IGNORE_CASE) to "Apollo Pharmacy",
        Regex("\\b1mg\\b|tata\\s*1mg", RegexOption.IGNORE_CASE) to "Tata 1mg",
        Regex("\\bpharmeasy\\b", RegexOption.IGNORE_CASE) to "PharmEasy",
        Regex("\\bpracto\\b", RegexOption.IGNORE_CASE) to "Practo",
        Regex("\\bcred\\s*club|\\bcred\\b", RegexOption.IGNORE_CASE) to "CRED",
        Regex("\\bopenai\\b|chatgpt", RegexOption.IGNORE_CASE) to "OpenAI / ChatGPT",
        Regex("\\baws\\b|amazon\\s*web", RegexOption.IGNORE_CASE) to "AWS Cloud",
        Regex("\\bnotion\\b", RegexOption.IGNORE_CASE) to "Notion",
        Regex("\\bcanva\\b", RegexOption.IGNORE_CASE) to "Canva",
        Regex("\\bgithub\\b", RegexOption.IGNORE_CASE) to "GitHub",
        Regex("\\blinkedin\\b", RegexOption.IGNORE_CASE) to "LinkedIn",
        Regex("\\bcult\\.?fit\\b|curefit", RegexOption.IGNORE_CASE) to "Cult.fit",
        Regex("\\bdecathlon\\b", RegexOption.IGNORE_CASE) to "Decathlon",
        Regex("\\blenskart\\b", RegexOption.IGNORE_CASE) to "Lenskart",
        Regex("\\burban\\s*company\\b|urbanclap", RegexOption.IGNORE_CASE) to "Urban Company",
        Regex("\\bzerodha\\b|groww|kuvera|coin\\s*by", RegexOption.IGNORE_CASE) to "Investments / SIP"
    )

    private val CATEGORY_KEYWORDS: List<Pair<String, List<String>>> = listOf(
        "Rent" to listOf("rent", "house rent", "flat rent", "pg ", "hostel", "lease", "maintenance", "nobroker", "mygate", "society", "landlord"),
        "Fuel" to listOf("fuel", "petrol", "diesel", "hpcl", "bpcl", "iocl", "indianoil", "bharat petro", "hindustan petro", "shell ", "nayara", "cng", "ev charge", "ather", "filling station", "petroleum"),
        "Food" to listOf("swiggy", "zomato", "zepto", "blinkit", "bigbasket", "instamart", "grofers", "domino", "pizza", "burger", "kfc", "mcdonald", "starbucks", "cafe", "coffee", "tea", "chai", "restaurant", "hotel", "bakery", "sweets", "biryani", "mess", "canteen", "tiffin", "juice", "dairy", "milk", "meat", "fish", "veg", "fruit", "grocery", "groceries", "supermarket", "dmart", "reliance smart", "more retail", "food", "dining", "lunch", "dinner", "breakfast", "snack", "eat"),
        "Travel" to listOf("uber", "ola", "rapido", "metro", "irctc", "railway", "train", "flight", "indigo", "air india", "spicejet", "vistara", "akasa", "makemytrip", "goibibo", "cleartrip", "redbus", "abhibus", "bus", "auto", "cab", "taxi", "fastag", "toll", "parking", "travel", "trip", "booking.com", "airbnb", "oyo", "airport"),
        "Health" to listOf("apollo", "pharmacy", "medical", "medicine", "hospital", "clinic", "doctor", "dental", "lab", "diagnostic", "1mg", "pharmeasy", "netmeds", "practo", "health", "gym", "cult.fit", "fitness", "yoga", "optical", "lenskart", "thyrocare", "insurance", "medplus"),
        "Bills" to listOf("bill", "electricity", "tneb", "tangedco", "bescom", "msedcl", "tata power", "adani elec", "power", "water", "gas", "indane", "bharat gas", "hp gas", "airtel", "jio", "vi ", "vodafone", "bsnl", "broadband", "fibernet", "act ", "hathway", "wifi", "recharge", "postpaid", "dth", "tata play", "emi", "loan", "bajaj fin", "nach", "ecs", "netflix", "spotify", "prime", "hotstar", "youtube premium", "apple services", "icloud", "google play", "google one", "bookmyshow", "subscription", "membership", "credit card", "utility", "lic", "tax", "gst", "sip", "mutual fund"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "tatacliq", "croma", "reliance digital", "vijay sales", "decathlon", "ikea", "westside", "zudio", "max fashion", "pantaloons", "lifestyle", "shopping", "mall", "store", "mart", "apparel", "clothing", "shoe", "watch", "electronics", "gadget", "mobile", "laptop", "furniture", "urban company", "salon", "parlour", "barber", "gift"),
        "Family" to listOf("school", "college", "tuition", "fees", "coaching", "kids", "baby", "parents", "mom", "dad", "amma", "appa", "family", "gift", "temple", "donation", "pooja", "festival", "wedding", "maid", "cook", "driver"),
        "Business" to listOf("aws", "azure", "gcp", "google cloud", "openai", "chatgpt", "claude", "github", "notion", "canva", "figma", "slack", "zoom", "microsoft 365", "workspace", "domain", "hosting", "godaddy", "cloudflare", "razorpay", "stripe", "courier", "dtdc", "bluedart", "delhivery", "print", "stationery", "office", "software", "saas", "linkedin", "ads", "meta ads", "google ads", "contractor", "vendor", "invoice", "client", "work")
    )

    private val SUBSCRIPTION_HINTS = listOf(
        "netflix", "spotify", "youtube premium", "prime", "hotstar", "apple", "icloud",
        "google one", "google play", "openai", "chatgpt", "notion", "canva", "github",
        "linkedin", "cult", "gym", "membership", "magazine", "newspaper", "subscription",
        "airtel", "jio", "act fibernet", "hathway", "broadband", "tata play", "dth"
    )

    fun normalizeMerchant(raw: String): String {
        var s = raw.trim()
        if (s.isBlank()) return "Unknown"

        // Check canonical Indian brands first against raw narration
        BRAND_CANONICAL.firstOrNull { it.first.containsMatchIn(s) }?.let { return it.second }

        // Strip common UPI / Bank / Card prefixes & noise
        s = s.replace(Regex("^(paid\\s+to|sent\\s+to|received\\s+from|upi[-/\\s]+|pos\\s+|imps[-/\\s]+|neft[-/\\s]+|rtgs[-/\\s]+|ach[-/\\s]+|ecs[-/\\s]+|mmt[-/\\s]+|bil[-/\\s]+|pay\\*\\s*|razorpay\\*\\s*|paytm\\*\\s*)", RegexOption.IGNORE_CASE), "")
        // Remove VPA handles and long reference numbers
        s = s.replace(Regex("[a-zA-Z0-9._-]+@[a-zA-Z]+"), " ")
        s = s.replace(Regex("\\b(upi\\s*transaction\\s*id|utr|ref\\s*no|txn\\s*id|rrn|order\\s*id|auth\\s*code)[:#\\s-]*[a-zA-Z0-9-]+", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("\\b\\d{6,}\\b"), " ")
        s = s.replace(Regex("\\b(dr|cr|inr|rs\\.?|pvt|ltd|private|limited|llp|inc|india|bangalore|bengaluru|chennai|mumbai|hyderabad|delhi|pune|kolkata|coimbatore|cuddalore|madurai|noida|gurgaon|gurugram)\\b", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("[/*#|_]+"), " ")
        s = s.replace(Regex("\\s+"), " ").trim(' ', '-', ',', '.', ':')

        if (s.isBlank()) return raw.trim().take(28).ifBlank { "Unknown" }

        // Title-case compactly, max 3 words / 30 chars
        val words = s.split(' ').filter { it.length > 1 || it.all(Char::isLetterOrDigit) }.take(4)
        val joined = words.joinToString(" ") { w ->
            if (w.length <= 3 && w.all(Char::isUpperCase)) w
            else w.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }
        }
        return joined.take(32).trim().ifBlank { "Unknown" }
    }

    fun classifyCategory(
        merchant: String,
        rawDescription: String = "",
        learnedCategories: Map<String, String> = emptyMap()
    ): String {
        val normKey = merchant.trim().lowercase(Locale.US)
        val rawKey = rawDescription.trim().lowercase(Locale.US)

        // 1. User's learned merchant -> category history takes top priority
        if (learnedCategories.isNotEmpty()) {
            learnedCategories[normKey]?.takeIf { it.isNotBlank() }?.let { return it }
            learnedCategories.entries.firstOrNull { (k, _) ->
                k.length >= 3 && (normKey.contains(k) || rawKey.contains(k))
            }?.value?.takeIf { it.isNotBlank() }?.let { return it }
        }

        // 2. Comprehensive Indian merchant & narration classification
        val haystack = "$normKey $rawKey"
        CATEGORY_KEYWORDS.forEach { (cat, keywords) ->
            if (keywords.any { haystack.contains(it) }) return cat
        }
        return "Other"
    }

    private fun parseDateCal(dateIso: String): Calendar? {
        if (dateIso.length < 10) return null
        val y = dateIso.substring(0, 4).toIntOrNull() ?: return null
        val m = dateIso.substring(5, 7).toIntOrNull() ?: return null
        val d = dateIso.substring(8, 10).toIntOrNull() ?: return null
        if (y !in 2000..2100 || m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance().apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun monthLabel(monthKey: String): String {
        val cal = parseDateCal("$monthKey-01") ?: return monthKey
        return SimpleDateFormat("MMM yyyy", Locale.US).format(cal.time)
    }

    private fun isoFromCal(cal: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

    private fun isWeekend(dateIso: String): Boolean {
        val cal = parseDateCal(dateIso) ?: return false
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return dow == Calendar.FRIDAY || dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    private fun daysBetween(a: String, b: String): Int {
        val ca = parseDateCal(a) ?: return 0
        val cb = parseDateCal(b) ?: return 0
        return ((cb.timeInMillis - ca.timeInMillis) / 86_400_000L).toInt()
    }

    private fun roundTo50(value: Double): Double {
        if (value <= 0) return 0.0
        return if (value < 500) (value / 50.0).roundToLong() * 50.0
        else (value / 100.0).roundToLong() * 100.0
    }

    private fun fmtRupee(amount: Double, symbol: String): String {
        val v = amount.roundToLong()
        return "$symbol${String.format(Locale.US, "%,d", v)}"
    }

    fun analyze(
        expenses: List<ExpenseItem>,
        learnedCategories: Map<String, String> = emptyMap(),
        currentBudgets: Map<String, Double> = emptyMap(),
        currencySymbol: String = "₹",
        monthlyIncome: Double = 0.0,
        todayIso: String = ""
    ): ExpenseAiReport {
        val valid = expenses.filter { it.amount.isFinite() && it.amount > 0.0 && it.date.length >= 10 }
        if (valid.isEmpty()) {
            return ExpenseAiReport(
                totalEntries = 0,
                totalAnalyzedSpend = 0.0,
                monthsCovered = 0,
                latestMonthKey = "",
                latestMonthLabel = "No data",
                latestMonthSpend = 0.0,
                healthScore = 100,
                verdict = "Upload a CRED/GPay PDF or Excel sheet to unlock AI insights",
                needsPct = 0.0,
                wantsPct = 0.0,
                weekendSharePct = 0.0,
                weekdayAvgDaily = 0.0,
                weekendAvgDaily = 0.0,
                monthlyRecurringTotal = 0.0,
                annualRecurringTotal = 0.0,
                potentialMonthlySaving = 0.0,
                recommendedTotalBudget = 0.0,
                monthlyTrend = emptyList(),
                categoryInsights = emptyList(),
                recurringSpends = emptyList(),
                topMerchants = emptyList(),
                controlTips = emptyList(),
                largestTransactions = emptyList(),
                peakDayOfWeek = "—"
            )
        }

        val totalSpend = valid.sumOf { it.amount }
        val byMonth = valid.groupBy { it.date.substring(0, 7) }.toSortedMap()
        val monthKeys = byMonth.keys.toList()
        val monthsCount = monthKeys.size.coerceAtLeast(1)
        val latestMonthKey = monthKeys.last()
        val prevMonthKey = if (monthKeys.size >= 2) monthKeys[monthKeys.size - 2] else null

        // Build Monthly Trend
        var prevTotal: Double? = null
        val monthlyTrend = monthKeys.map { mk ->
            val rows = byMonth[mk].orEmpty()
            val mTotal = rows.sumOf { it.amount }
            val uniqueDays = rows.map { it.date }.distinct().size.coerceAtLeast(1)
            val weekendTotal = rows.filter { isWeekend(it.date) }.sumOf { it.amount }
            val weekdayTotal = mTotal - weekendTotal
            val mom = prevTotal?.takeIf { it > 0.0 }?.let { ((mTotal - it) / it) * 100.0 }
            val topCat = rows.groupBy { it.category }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.key ?: "Other"
            prevTotal = mTotal
            MonthlySpendStats(
                monthKey = mk,
                label = monthLabel(mk),
                total = mTotal,
                count = rows.size,
                avgDaily = mTotal / uniqueDays,
                avgTicket = mTotal / rows.size.coerceAtLeast(1),
                weekendTotal = weekendTotal,
                weekdayTotal = weekdayTotal,
                momDeltaPct = mom,
                topCategory = topCat
            )
        }

        val latestRows = byMonth[latestMonthKey].orEmpty()
        val prevRows = prevMonthKey?.let { byMonth[it] }.orEmpty()
        val latestTotal = latestRows.sumOf { it.amount }

        // Weekend vs Weekday analysis (across full analyzed dataset)
        val weekendRows = valid.filter { isWeekend(it.date) }
        val weekdayRows = valid.filter { !isWeekend(it.date) }
        val weekendTotal = weekendRows.sumOf { it.amount }
        val weekdayTotal = weekdayRows.sumOf { it.amount }
        val weekendDays = weekendRows.map { it.date }.distinct().size.coerceAtLeast(1)
        val weekdayDays = weekdayRows.map { it.date }.distinct().size.coerceAtLeast(1)
        val weekendAvgDaily = weekendTotal / weekendDays
        val weekdayAvgDaily = weekdayTotal / weekdayDays
        val weekendSharePct = if (totalSpend > 0.0) (weekendTotal / totalSpend) * 100.0 else 0.0

        val peakDayOfWeek = valid.groupBy { item ->
            val cal = parseDateCal(item.date)
            if (cal != null) SimpleDateFormat("EEEE", Locale.US).format(cal.time) else "Unknown"
        }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.key ?: "—"

        // Merchant normalization & top merchants
        val enriched = valid.map { e ->
            val norm = normalizeMerchant(e.title)
            val cat = if (e.category.isNotBlank() && e.category != "Other") e.category
            else classifyCategory(norm, e.title, learnedCategories)
            Triple(e, norm, cat)
        }

        val topMerchants = enriched.groupBy { it.second }.map { (merchant, items) ->
            val cat = items.groupBy { it.third }.maxByOrNull { it.value.size }?.key ?: "Other"
            val sum = items.sumOf { it.first.amount }
            MerchantStats(
                merchant = merchant,
                category = cat,
                total = sum,
                count = items.size,
                avgAmount = sum / items.size.coerceAtLeast(1)
            )
        }.sortedByDescending { it.total }.take(10)

        // Needs vs Wants (50/30/20 style split)
        val needsTotal = enriched.filter { it.third in NEEDS_FIXED_CATEGORIES }.sumOf { it.first.amount }
        val wantsTotal = totalSpend - needsTotal
        val needsPct = if (totalSpend > 0.0) (needsTotal / totalSpend) * 100.0 else 0.0
        val wantsPct = if (totalSpend > 0.0) (wantsTotal / totalSpend) * 100.0 else 0.0

        // Recurring Spends, Subscriptions & Micro-Leaks Detection
        val recurringList = mutableListOf<RecurringInsight>()
        enriched.groupBy { it.second }.forEach { (merchant, group) ->
            if (merchant == "Unknown" || merchant == "CRED") return@forEach
            val sorted = group.sortedBy { it.first.date }
            val distinctDates = sorted.map { it.first.date }.distinct()
            val cat = sorted.groupBy { it.third }.maxByOrNull { it.value.size }?.key ?: "Other"
            val amounts = sorted.map { it.first.amount }
            val avgAmt = amounts.average()
            val minAmt = amounts.minOrNull() ?: avgAmt
            val maxAmt = amounts.maxOrNull() ?: avgAmt
            val variancePct = if (avgAmt > 0.0) ((maxAmt - minAmt) / avgAmt) * 100.0 else 0.0
            val lower = merchant.lowercase(Locale.US)
            val looksLikeSub = SUBSCRIPTION_HINTS.any { lower.contains(it) } || cat == "Rent"

            // Case 1: Monthly recurring / fixed bill / subscription across multiple months
            if (distinctDates.size >= 2) {
                val gaps = distinctDates.zipWithNext { a, b -> abs(daysBetween(a, b)) }.filter { it > 0 }
                val avgGap = if (gaps.isNotEmpty()) gaps.average() else 0.0
                val lastIso = distinctDates.last()
                val lastCal = parseDateCal(lastIso)
                val dayOfMonth = lastCal?.get(Calendar.DAY_OF_MONTH) ?: 1

                if (avgGap in 23.0..38.0 && (variancePct <= 22.0 || looksLikeSub)) {
                    val nextCal = lastCal?.clone() as? Calendar
                    nextCal?.add(Calendar.DAY_OF_YEAR, avgGap.roundToInt().coerceIn(28, 31))
                    val kind = if (looksLikeSub && cat != "Rent") RecurrenceKind.SUBSCRIPTION else RecurrenceKind.MONTHLY_FIXED
                    recurringList.add(
                        RecurringInsight(
                            merchant = merchant,
                            category = cat,
                            kind = kind,
                            averageAmount = avgAmt,
                            monthlyEquivalent = avgAmt,
                            annualCost = avgAmt * 12.0,
                            occurrences = sorted.size,
                            suggestedDayOfMonth = dayOfMonth,
                            nextExpectedIso = nextCal?.let { isoFromCal(it) } ?: lastIso,
                            highConfidence = variancePct <= 10.0 || sorted.size >= 3,
                            reason = "Repeats every ~${avgGap.roundToInt()} days (${sorted.size}×)"
                        )
                    )
                    return@forEach
                }

                // Case 2: Weekly / Bi-weekly habitual spend
                if (sorted.size >= 3 && avgGap in 4.0..17.0) {
                    val monthlyEq = avgAmt * (30.0 / avgGap.coerceAtLeast(1.0))
                    val nextCal = lastCal?.clone() as? Calendar
                    nextCal?.add(Calendar.DAY_OF_YEAR, avgGap.roundToInt())
                    recurringList.add(
                        RecurringInsight(
                            merchant = merchant,
                            category = cat,
                            kind = RecurrenceKind.WEEKLY_HABIT,
                            averageAmount = avgAmt,
                            monthlyEquivalent = monthlyEq,
                            annualCost = monthlyEq * 12.0,
                            occurrences = sorted.size,
                            suggestedDayOfMonth = dayOfMonth,
                            nextExpectedIso = nextCal?.let { isoFromCal(it) } ?: lastIso,
                            highConfidence = sorted.size >= 4,
                            reason = "Every ~${avgGap.roundToInt()} days · ${sorted.size} visits"
                        )
                    )
                    return@forEach
                }
            }

            // Case 3: High-frequency small micro-leak (>= 4x/mo average OR >= 5 small hits in a single month!)
            val perMonthFreq = sorted.size.toDouble() / monthsCount
            val maxInSingleMonth = sorted.groupBy { it.first.date.substring(0, 7) }.maxOfOrNull { it.value.size } ?: sorted.size
            if (avgAmt <= 450.0 && (perMonthFreq >= 4.0 || maxInSingleMonth >= 5)) {
                val monthlyEq = if (maxInSingleMonth >= 5 && perMonthFreq < 4.0) {
                    val peakMonthRows = sorted.groupBy { it.first.date.substring(0, 7) }.maxByOrNull { it.value.size }?.value.orEmpty()
                    peakMonthRows.sumOf { it.first.amount }
                } else {
                    sorted.sumOf { it.first.amount } / monthsCount
                }
                val lastCal = parseDateCal(distinctDates.last())
                val freqText = if (maxInSingleMonth >= 5 && perMonthFreq < 4.0) {
                    "${maxInSingleMonth}× in peak month avg ${fmtRupee(avgAmt, currencySymbol)}"
                } else {
                    "${String.format(Locale.US, "%.1f", perMonthFreq)}×/mo small orders avg ${fmtRupee(avgAmt, currencySymbol)}"
                }
                recurringList.add(
                    RecurringInsight(
                        merchant = merchant,
                        category = cat,
                        kind = RecurrenceKind.MICRO_LEAK,
                        averageAmount = avgAmt,
                        monthlyEquivalent = monthlyEq,
                        annualCost = monthlyEq * 12.0,
                        occurrences = sorted.size,
                        suggestedDayOfMonth = lastCal?.get(Calendar.DAY_OF_MONTH) ?: 1,
                        nextExpectedIso = "",
                        highConfidence = perMonthFreq >= 6.0 || maxInSingleMonth >= 7,
                        reason = freqText
                    )
                )
            } else if (looksLikeSub && avgAmt in 49.0..5000.0 && monthsCount == 1) {
                // Single-month upload: still highlight known OTT / telecom / SaaS subscriptions!
                val lastCal = parseDateCal(distinctDates.last())
                val nextCal = lastCal?.clone() as? Calendar
                nextCal?.add(Calendar.MONTH, 1)
                recurringList.add(
                    RecurringInsight(
                        merchant = merchant,
                        category = cat,
                        kind = RecurrenceKind.SUBSCRIPTION,
                        averageAmount = avgAmt,
                        monthlyEquivalent = avgAmt,
                        annualCost = avgAmt * 12.0,
                        occurrences = sorted.size,
                        suggestedDayOfMonth = lastCal?.get(Calendar.DAY_OF_MONTH) ?: 1,
                        nextExpectedIso = nextCal?.let { isoFromCal(it) }.orEmpty(),
                        highConfidence = false,
                        reason = "Likely monthly subscription / bill"
                    )
                )
            }
        }
        val sortedRecurring = recurringList.sortedByDescending { it.monthlyEquivalent }
        val monthlyRecurringTotal = sortedRecurring
            .filter { it.kind == RecurrenceKind.SUBSCRIPTION || it.kind == RecurrenceKind.MONTHLY_FIXED }
            .sumOf { it.monthlyEquivalent }

        // Category Insights & AI Budget Recommendations
        val latestByCat = latestRows.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        val prevByCat = prevRows.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        val allByCat = valid.groupBy { it.category }

        val categoryInsights = allByCat.map { (cat, rows) ->
            val catTotal = rows.sumOf { it.amount }
            val avgMonthly = catTotal / monthsCount
            val cur = latestByCat[cat] ?: 0.0
            val prev = prevByCat[cat] ?: 0.0
            val mom = if (prev > 0.0 && prevMonthKey != null) ((cur - prev) / prev) * 100.0 else null
            val isNeed = cat in NEEDS_FIXED_CATEGORIES
            val share = if (totalSpend > 0.0) (catTotal / totalSpend) * 100.0 else 0.0
            val ticketAvg = catTotal / rows.size.coerceAtLeast(1)

            // Discretionary wants get a 12-15% trim target; fixed needs get a realistic rounding cap
            val trimFactor = if (isNeed) 1.0 else if (share >= 20.0) 0.85 else 0.88
            val suggested = roundTo50(avgMonthly * trimFactor).coerceAtLeast(if (avgMonthly > 0) 200.0 else 0.0)
            val saving = (avgMonthly - suggested).coerceAtLeast(0.0)

            val tip = when {
                mom != null && mom >= 20.0 -> "Up ${mom.roundToInt()}% vs last month — cap at ${fmtRupee(suggested, currencySymbol)}"
                !isNeed && saving >= 300.0 -> "Trim ~${((1.0 - trimFactor) * 100).roundToInt()}% to save ${fmtRupee(saving, currencySymbol)}/mo"
                isNeed && cat == "Bills" -> "Audit unused subscriptions & auto-debits"
                isNeed -> "Fixed/essential spend (${share.roundToInt()}% share)"
                else -> "Steady — keep avg ticket near ${fmtRupee(ticketAvg, currencySymbol)}"
            }

            CategoryBudgetSuggestion(
                category = cat,
                currentMonth = cur,
                avgMonthly = avgMonthly,
                momDeltaPct = mom,
                sharePct = share,
                ticketAvg = ticketAvg,
                isNeedOrFixed = isNeed,
                suggestedLimit = suggested,
                potentialSaving = saving,
                actionTip = tip
            )
        }.sortedByDescending { it.avgMonthly }

        val recommendedTotalBudget = roundTo50(categoryInsights.sumOf { it.suggestedLimit })

        // Actionable "How to Control" Coaching Tips
        val tips = mutableListOf<ControlTip>()

        // 1. Category spike alerts
        categoryInsights.filter { it.momDeltaPct != null && it.momDeltaPct >= 20.0 && it.currentMonth >= 500.0 }
            .sortedByDescending { it.currentMonth }
            .take(2)
            .forEach { ci ->
                val prevAmt = prevByCat[ci.category] ?: 0.0
                val jump = (ci.currentMonth - prevAmt).coerceAtLeast(0.0)
                tips.add(
                    ControlTip(
                        title = "${ci.category} jumped +${ci.momDeltaPct!!.roundToInt()}%",
                        detail = "You spent ${fmtRupee(ci.currentMonth, currencySymbol)} this month vs ${fmtRupee(prevAmt, currencySymbol)} last month (+${fmtRupee(jump, currencySymbol)}). Setting a cap of ${fmtRupee(ci.suggestedLimit, currencySymbol)} puts it back in control.",
                        estimatedMonthlySaving = jump * 0.65,
                        severity = TipSeverity.HIGH,
                        category = ci.category
                    )
                )
            }

        // 2. Micro-leak cutter
        val microLeaks = sortedRecurring.filter { it.kind == RecurrenceKind.MICRO_LEAK }
        if (microLeaks.isNotEmpty()) {
            val leakTotal = microLeaks.sumOf { it.monthlyEquivalent }
            val topLeakNames = microLeaks.take(2).joinToString(" & ") { it.merchant }
            val saveEst = leakTotal * 0.30
            tips.add(
                ControlTip(
                    title = "Cut frequent small spends ($topLeakNames)",
                    detail = "Small repeated orders add up to ${fmtRupee(leakTotal, currencySymbol)}/month (${fmtRupee(leakTotal * 12, currencySymbol)}/year). Cutting just 30% saves ~${fmtRupee(saveEst, currencySymbol)}/month.",
                    estimatedMonthlySaving = saveEst,
                    severity = TipSeverity.HIGH,
                    category = microLeaks.first().category
                )
            )
        }

        // 3. Subscription audit
        val subs = sortedRecurring.filter { it.kind == RecurrenceKind.SUBSCRIPTION }
        if (subs.isNotEmpty()) {
            val subTotal = subs.sumOf { it.monthlyEquivalent }
            val subNames = subs.take(3).joinToString(", ") { it.merchant }
            tips.add(
                ControlTip(
                    title = "Audit ${subs.size} recurring subscription${if (subs.size == 1) "" else "s"}",
                    detail = "$subNames cost ~${fmtRupee(subTotal, currencySymbol)}/mo (${fmtRupee(subTotal * 12, currencySymbol)}/yr). Cancel even 1 unused plan or switch to annual billing to save ~20%.",
                    estimatedMonthlySaving = subTotal * 0.20,
                    severity = if (subTotal >= 1500.0) TipSeverity.HIGH else TipSeverity.MEDIUM,
                    category = "Bills"
                )
            )
        }

        // 4. Weekend overspending check
        if (weekdayAvgDaily > 0.0 && weekendAvgDaily >= weekdayAvgDaily * 1.55) {
            val ratio = weekendAvgDaily / weekdayAvgDaily
            val extraPerMonth = ((weekendAvgDaily - weekdayAvgDaily * 1.2) * 8.0).coerceAtLeast(0.0)
            tips.add(
                ControlTip(
                    title = "Weekend spend is ${String.format(Locale.US, "%.1f", ratio)}× higher",
                    detail = "Fri–Sun averages ${fmtRupee(weekendAvgDaily, currencySymbol)}/day vs ${fmtRupee(weekdayAvgDaily, currencySymbol)} on Mon–Thu (peak day: $peakDayOfWeek). Keep a pre-set weekend cash/UPI limit.",
                    estimatedMonthlySaving = extraPerMonth * 0.5,
                    severity = TipSeverity.MEDIUM
                )
            )
        }

        // 5. Wants vs Needs (50/30/20 alignment)
        if (wantsPct > 42.0 && totalSpend >= 3000.0) {
            val monthlyWants = wantsTotal / monthsCount
            val saveTarget = monthlyWants * 0.15
            tips.add(
                ControlTip(
                    title = "Wants take ${wantsPct.roundToInt()}% of your spend",
                    detail = "Food, Shopping & Travel are discretionary. Move ${fmtRupee(saveTarget, currencySymbol)}/mo from wants to savings using the 48-hour wait rule before non-essential orders.",
                    estimatedMonthlySaving = saveTarget,
                    severity = TipSeverity.MEDIUM
                )
            )
        }

        // 6. Largest outlier transaction check
        val avgOverallTicket = totalSpend / valid.size.coerceAtLeast(1)
        val outlier = valid.maxByOrNull { it.amount }
        if (outlier != null && valid.size >= 5 && outlier.amount >= avgOverallTicket * 3.5 && outlier.category !in setOf("Rent", "Bills")) {
            tips.add(
                ControlTip(
                    title = "Big-ticket item: ${outlier.title}",
                    detail = "${fmtRupee(outlier.amount, currencySymbol)} on ${outlier.date} (${outlier.category}) is ${String.format(Locale.US, "%.1f", outlier.amount / avgOverallTicket)}× your average transaction. Plan big buys in a separate savings bucket.",
                    estimatedMonthlySaving = 0.0,
                    severity = TipSeverity.TIP,
                    category = outlier.category
                )
            )
        }

        // 7. Budget overrun check
        val overallBudget = currentBudgets["MONTHLY_TOTAL"] ?: 0.0
        if (overallBudget > 0.0 && latestTotal > overallBudget) {
            val over = latestTotal - overallBudget
            tips.add(
                ControlTip(
                    title = "Monthly budget exceeded by ${fmtRupee(over, currencySymbol)}",
                    detail = "Switch to essential-only mode for the rest of the month and auto-apply the AI category caps below.",
                    estimatedMonthlySaving = over,
                    severity = TipSeverity.HIGH
                )
            )
        }

        // 8. Anomaly & possible duplicate / double-charge detector
        val anomalies = mutableListOf<SpendAnomaly>()
        enriched.groupBy { "${it.first.date}|${it.second.lowercase(Locale.US)}|${(it.first.amount * 100.0).roundToLong()}" }
            .values
            .filter { it.size >= 2 }
            .take(4)
            .forEach { dupGroup ->
                val sample = dupGroup.first()
                anomalies.add(
                    SpendAnomaly(
                        title = "Possible double-charge: ${sample.second}",
                        detail = "${dupGroup.size} identical charges of ${fmtRupee(sample.first.amount, currencySymbol)} on ${sample.first.date}. Check if a failed UPI/card attempt auto-reverses.",
                        amount = sample.first.amount,
                        dateIso = sample.first.date,
                        isPossibleDuplicate = true
                    )
                )
            }

        enriched.groupBy { it.third }.forEach { (cat, group) ->
            if (cat in setOf("Rent", "Bills") || group.size < 4) return@forEach
            val sortedAmts = group.map { it.first.amount }.sorted()
            val median = sortedAmts[sortedAmts.size / 2]
            if (median <= 0.0) return@forEach
            group.filter { it.first.amount >= 500.0 && it.first.amount >= median * 2.6 }
                .sortedByDescending { it.first.amount }
                .take(2)
                .forEach { (item, merchant, _) ->
                    anomalies.add(
                        SpendAnomaly(
                            title = "Unusual ${cat} spike: $merchant",
                            detail = "${fmtRupee(item.amount, currencySymbol)} on ${item.date} is ${String.format(Locale.US, "%.1f", item.amount / median)}× your typical ${cat} spend (${fmtRupee(median, currencySymbol)}).",
                            amount = item.amount,
                            dateIso = item.date,
                            isPossibleDuplicate = false
                        )
                    )
                }
        }
        val finalAnomalies = anomalies.sortedByDescending { it.isPossibleDuplicate }.take(6)

        // 9. End-of-month forecast, safe-to-spend daily allowance & zero-spend days
        val refCal = parseDateCal(todayIso) ?: Calendar.getInstance()
        val refMonthKey = String.format(Locale.US, "%04d-%02d", refCal.get(Calendar.YEAR), refCal.get(Calendar.MONTH) + 1)
        val totalDaysInLatest = parseDateCal("$latestMonthKey-01")?.getActualMaximum(Calendar.DAY_OF_MONTH) ?: 30
        val elapsedDays = if (latestMonthKey == refMonthKey) {
            refCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, totalDaysInLatest)
        } else totalDaysInLatest
        val daysLeftInMonth = (totalDaysInLatest - elapsedDays).coerceAtLeast(0)
        val latestSpendDays = latestRows.map { it.date }.distinct().size
        val zeroSpendDaysThisMonth = (elapsedDays - latestSpendDays).coerceAtLeast(0)
        val dailyBurnRate = latestTotal / elapsedDays.coerceAtLeast(1)
        val projectedMonthSpend = if (latestMonthKey == refMonthKey && daysLeftInMonth > 0) {
            latestTotal + (dailyBurnRate * daysLeftInMonth)
        } else latestTotal

        val anchorBudget = when {
            overallBudget > 0.0 -> overallBudget
            monthlyIncome > 0.0 -> monthlyIncome * 0.80 // target 20% savings rate
            else -> recommendedTotalBudget
        }
        val safeDailySpend = if (daysLeftInMonth > 0 && anchorBudget > 0.0) {
            ((anchorBudget - latestTotal) / daysLeftInMonth).coerceAtLeast(0.0)
        } else null

        val netCashflow = if (monthlyIncome > 0.0) monthlyIncome - latestTotal else 0.0
        val savingsRatePct = if (monthlyIncome > 0.0) ((monthlyIncome - latestTotal) / monthlyIncome) * 100.0 else null

        if (latestMonthKey == refMonthKey && daysLeftInMonth >= 3 && overallBudget > 0.0 && projectedMonthSpend > overallBudget * 1.12) {
            tips.add(
                0,
                ControlTip(
                    title = "Forecast warns budget overrun",
                    detail = "At your current pace (${fmtRupee(dailyBurnRate, currencySymbol)}/day), this month is projected to hit ${fmtRupee(projectedMonthSpend, currencySymbol)} vs your ${fmtRupee(overallBudget, currencySymbol)} cap. Keep the next $daysLeftInMonth days under ${fmtRupee(safeDailySpend ?: 0.0, currencySymbol)}/day.",
                    estimatedMonthlySaving = (projectedMonthSpend - overallBudget).coerceAtLeast(0.0),
                    severity = TipSeverity.HIGH
                )
            )
        }
        if (monthlyIncome > 0.0 && savingsRatePct != null && savingsRatePct < 20.0) {
            val gap = (monthlyIncome * 0.20) - netCashflow
            if (gap > 0) {
                tips.add(
                    ControlTip(
                        title = "Savings rate is ${savingsRatePct.roundToInt()}% (target 20%+)",
                        detail = "Trim ${fmtRupee(gap, currencySymbol)}/month to hit a healthy 20% savings rate on your ${fmtRupee(monthlyIncome, currencySymbol)} monthly income.",
                        estimatedMonthlySaving = gap,
                        severity = TipSeverity.HIGH
                    )
                )
            }
        }

        // Deduplicate & cap potential saving realistically (at most 35% of avg monthly spend)
        val avgMonthlyAll = totalSpend / monthsCount
        val rawPotential = maxOf(
            categoryInsights.sumOf { it.potentialSaving },
            tips.sumOf { it.estimatedMonthlySaving } * 0.55
        )
        val potentialMonthlySaving = roundTo50(rawPotential.coerceAtMost(avgMonthlyAll * 0.35))

        // Health Score (0..100)
        var score = 84
        if (wantsPct > 45.0) score -= 12 else if (wantsPct > 35.0) score -= 6
        if (overallBudget > 0.0 && latestTotal > overallBudget) score -= 14
        if (microLeaks.isNotEmpty()) score -= (microLeaks.size * 3).coerceAtMost(10)
        if (weekdayAvgDaily > 0.0 && weekendAvgDaily > weekdayAvgDaily * 1.8) score -= 8
        if (categoryInsights.any { (it.momDeltaPct ?: 0.0) >= 25.0 }) score -= 7
        if (finalAnomalies.any { it.isPossibleDuplicate }) score -= 5
        if (savingsRatePct != null && savingsRatePct >= 25.0) score += 8
        else if (savingsRatePct != null && savingsRatePct < 10.0) score -= 10
        if (overallBudget > 0.0 && latestTotal <= overallBudget * 0.9) score += 8
        if (sortedRecurring.any { it.kind == RecurrenceKind.MONTHLY_FIXED }) score += 3
        val healthScore = score.coerceIn(25, 98)

        val verdict = when {
            healthScore >= 82 -> "Strong control — steady spending habits"
            healthScore >= 65 -> "Good base — trim leaks to save ${fmtRupee(potentialMonthlySaving, currencySymbol)}/mo"
            healthScore >= 48 -> "Moderate drift — watch top discretionary categories"
            else -> "High spend pressure — apply AI caps right away"
        }

        if (tips.isEmpty()) {
            tips.add(
                ControlTip(
                    title = "Spending looks balanced",
                    detail = "Upload 2–3 months of CRED or GPay statements to unlock sharper recurring bill and MoM trend detection.",
                    estimatedMonthlySaving = potentialMonthlySaving,
                    severity = TipSeverity.TIP
                )
            )
        }

        return ExpenseAiReport(
            totalEntries = valid.size,
            totalAnalyzedSpend = totalSpend,
            monthsCovered = monthsCount,
            latestMonthKey = latestMonthKey,
            latestMonthLabel = monthLabel(latestMonthKey),
            latestMonthSpend = latestTotal,
            healthScore = healthScore,
            verdict = verdict,
            needsPct = needsPct,
            wantsPct = wantsPct,
            weekendSharePct = weekendSharePct,
            weekdayAvgDaily = weekdayAvgDaily,
            weekendAvgDaily = weekendAvgDaily,
            monthlyRecurringTotal = monthlyRecurringTotal,
            annualRecurringTotal = monthlyRecurringTotal * 12.0,
            potentialMonthlySaving = potentialMonthlySaving,
            recommendedTotalBudget = recommendedTotalBudget,
            monthlyIncome = monthlyIncome,
            netCashflow = netCashflow,
            savingsRatePct = savingsRatePct,
            projectedMonthSpend = projectedMonthSpend,
            safeDailySpend = safeDailySpend,
            daysLeftInMonth = daysLeftInMonth,
            zeroSpendDaysThisMonth = zeroSpendDaysThisMonth,
            monthlyTrend = monthlyTrend,
            categoryInsights = categoryInsights,
            recurringSpends = sortedRecurring,
            topMerchants = topMerchants,
            controlTips = tips.sortedByDescending { it.severity == TipSeverity.HIGH }.take(7),
            anomalies = finalAnomalies,
            largestTransactions = valid.sortedByDescending { it.amount }.take(5),
            peakDayOfWeek = peakDayOfWeek
        )
    }

    /** Instant offline natural-language Q&A powered strictly by the local AI report. */
    fun answerQuestion(query: String, report: ExpenseAiReport, currencySymbol: String = "₹"): String {
        val q = query.trim().lowercase(Locale.ROOT)
        if (report.totalEntries == 0) {
            return "Upload a CRED/GPay PDF, Excel (.xlsx), or CSV statement first so I can analyze your spends on-device."
        }
        if (q.isBlank()) {
            return "Ask about savings, subscriptions, top merchants, monthly comparisons, weekend spending, or any category/merchant."
        }

        // Check specific numeric savings target: "save 5000"
        val saveMatch = Regex("save\\s*[₹$€£rs.\\s]*([0-9,]+)").find(q)
        if (saveMatch != null || q.contains("how to save") || q.contains("control") || q.contains("cut") || q.contains("reduce")) {
            val target = saveMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: report.potentialMonthlySaving
            val topCuts = report.categoryInsights.filter { !it.isNeedOrFixed }.take(3)
            val lines = topCuts.joinToString("\n") {
                "• ${it.category}: cap at ${fmtRupee(it.suggestedLimit, currencySymbol)} (save ~${fmtRupee(it.potentialSaving, currencySymbol)}/mo)"
            }
            val lead = if (target > 0) "To save ~${fmtRupee(target, currencySymbol)}/month, focus on your top flexible categories:" else "Here's your best savings plan:"
            return "$lead\n$lines\n\nTotal realistic saving: ${fmtRupee(report.potentialMonthlySaving, currencySymbol)}/mo (${fmtRupee(report.potentialMonthlySaving * 12, currencySymbol)}/yr)."
        }

        // Recurring / Subscriptions / Bills
        if (q.contains("subscri") || q.contains("recurring") || q.contains("emi") || q.contains("auto") || q.contains("leak")) {
            if (report.recurringSpends.isEmpty()) return "No strong recurring patterns detected yet. Upload 2+ months of statements for accurate detection."
            val rows = report.recurringSpends.take(6).joinToString("\n") {
                "• ${it.merchant} (${it.kind.label}): ~${fmtRupee(it.monthlyEquivalent, currencySymbol)}/mo · ${it.reason}"
            }
            return "Recurring spends found (${fmtRupee(report.monthlyRecurringTotal, currencySymbol)}/mo fixed, ${fmtRupee(report.annualRecurringTotal, currencySymbol)}/yr):\n$rows"
        }

        // Compare months / Trend
        if (q.contains("month") || q.contains("trend") || q.contains("compar") || q.contains("last")) {
            val rows = report.monthlyTrend.takeLast(6).joinToString("\n") { m ->
                val delta = m.momDeltaPct?.let { " (${if (it >= 0) "+" else ""}${it.roundToInt()}%)" }.orEmpty()
                "• ${m.label}: ${fmtRupee(m.total, currencySymbol)}$delta · top: ${m.topCategory}"
            }
            return "Monthly spend summary:\n$rows"
        }

        // Budget recommendation
        if (q.contains("budget") || q.contains("cap") || q.contains("limit")) {
            val rows = report.categoryInsights.take(6).joinToString("\n") {
                "• ${it.category}: ${fmtRupee(it.suggestedLimit, currencySymbol)}/mo"
            }
            return "Recommended total budget: ${fmtRupee(report.recommendedTotalBudget, currencySymbol)}/mo.\n$rows\n\nTap 'Apply AI Budgets' below to set all caps in 1 tap."
        }

        // Forecast / Safe-to-spend daily allowance
        if (q.contains("forecast") || q.contains("project") || q.contains("safe") || q.contains("left") || q.contains("pace") || q.contains("allowance")) {
            val safeText = report.safeDailySpend?.let {
                "Safe daily spend for the next ${report.daysLeftInMonth} day(s): ${fmtRupee(it, currencySymbol)}/day."
            } ?: "Month complete — total ${fmtRupee(report.latestMonthSpend, currencySymbol)}."
            return "Month forecast (${report.latestMonthLabel}): projected ${fmtRupee(report.projectedMonthSpend, currencySymbol)} (currently ${fmtRupee(report.latestMonthSpend, currencySymbol)}).\n$safeText\nZero-spend days so far: ${report.zeroSpendDaysThisMonth}."
        }

        // Income & savings rate
        if (q.contains("income") || q.contains("salary") || q.contains("cashflow") || q.contains("rate")) {
            if (report.monthlyIncome <= 0.0) {
                return "Set your monthly income in the AI Coach tab to track your exact net cashflow, savings rate %, and safe daily spend."
            }
            val rate = report.savingsRatePct?.roundToInt() ?: 0
            return "Monthly income: ${fmtRupee(report.monthlyIncome, currencySymbol)}\nLatest spend: ${fmtRupee(report.latestMonthSpend, currencySymbol)}\nNet cashflow: ${fmtRupee(report.netCashflow, currencySymbol)} ($rate% savings rate)."
        }

        // Anomalies & duplicate double-charge check
        if (q.contains("anomal") || q.contains("double") || q.contains("dup") || q.contains("unusual") || q.contains("spike") || q.contains("fraud")) {
            if (report.anomalies.isEmpty()) return "No duplicate charges or unusual category spikes detected. Everything looks clean!"
            val rows = report.anomalies.joinToString("\n") { "• ${it.title}: ${it.detail}" }
            return "Detected ${report.anomalies.size} alert(s):\n$rows"
        }

        // Zero-spend days
        if (q.contains("zero") || q.contains("no spend") || q.contains("no-spend")) {
            return "You've achieved ${report.zeroSpendDaysThisMonth} zero-spend day(s) in ${report.latestMonthLabel}! Aim for 6–8 no-spend days per month to naturally boost savings."
        }

        // Weekend spending
        if (q.contains("weekend") || q.contains("friday") || q.contains("saturday") || q.contains("sunday") || q.contains("day")) {
            return "Fri–Sun makes up ${report.weekendSharePct.roundToInt()}% of your spends (${fmtRupee(report.weekendAvgDaily, currencySymbol)}/day vs ${fmtRupee(report.weekdayAvgDaily, currencySymbol)}/day Mon–Thu). Your highest spending day is ${report.peakDayOfWeek}."
        }

        // Biggest / largest transactions
        if (q.contains("big") || q.contains("larg") || q.contains("high") || q.contains("expensive")) {
            val rows = report.largestTransactions.joinToString("\n") {
                "• ${it.title}: ${fmtRupee(it.amount, currencySymbol)} (${it.category} · ${it.date})"
            }
            return "Your largest transactions:\n$rows"
        }

        // Top merchants
        if (q.contains("merchant") || q.contains("where") || q.contains("most") || q.contains("top") || q.contains("shop")) {
            val rows = report.topMerchants.take(5).joinToString("\n") {
                "• ${it.merchant}: ${fmtRupee(it.total, currencySymbol)} (${it.count}× · avg ${fmtRupee(it.avgAmount, currencySymbol)})"
            }
            return "Top places your money goes:\n$rows"
        }

        // Specific category match
        report.categoryInsights.firstOrNull { q.contains(it.category.lowercase(Locale.ROOT)) }?.let { ci ->
            val delta = ci.momDeltaPct?.let { ", ${if (it >= 0) "up" else "down"} ${abs(it.roundToInt())}% vs last month" }.orEmpty()
            return "${ci.category}: ${fmtRupee(ci.avgMonthly, currencySymbol)}/mo avg (${ci.sharePct.roundToInt()}% of spend$delta). Suggested cap: ${fmtRupee(ci.suggestedLimit, currencySymbol)}/mo. Tip: ${ci.actionTip}."
        }

        // Specific merchant match
        report.topMerchants.firstOrNull { m -> q.contains(m.merchant.lowercase(Locale.ROOT)) }?.let { m ->
            return "${m.merchant} (${m.category}): ${fmtRupee(m.total, currencySymbol)} across ${m.count} transactions (avg ${fmtRupee(m.avgAmount, currencySymbol)} each)."
        }

        // Fallback summary
        val topCat = report.categoryInsights.firstOrNull()
        val topMer = report.topMerchants.firstOrNull()
        return "Health Score: ${report.healthScore}/100 (${report.verdict}).\n" +
            "Latest month (${report.latestMonthLabel}): ${fmtRupee(report.latestMonthSpend, currencySymbol)} (projected ${fmtRupee(report.projectedMonthSpend, currencySymbol)}).\n" +
            (if (topCat != null) "Top category: ${topCat.category} (${fmtRupee(topCat.avgMonthly, currencySymbol)}/mo).\n" else "") +
            (if (topMer != null) "Top merchant: ${topMer.merchant} (${fmtRupee(topMer.total, currencySymbol)}).\n" else "") +
            "Try asking: \"Forecast\", \"Anomalies\", \"How to save?\", \"Subscriptions\", or \"Compare months\"."
    }

    /** Formats a clean plain-text AI summary ready for Android Share Sheet / Notes export. */
    fun formatShareSummary(report: ExpenseAiReport, currencySymbol: String = "₹"): String = buildString {
        appendLine("Priority Mode — Monthly Expense AI Report")
        appendLine("=========================================")
        appendLine("Latest Month: ${report.latestMonthLabel} (${fmtRupee(report.latestMonthSpend, currencySymbol)})")
        appendLine("Forecast: ${fmtRupee(report.projectedMonthSpend, currencySymbol)} · Zero-spend days: ${report.zeroSpendDaysThisMonth}")
        appendLine("Spend Health Score: ${report.healthScore}/100 (${report.verdict})")
        if (report.monthlyIncome > 0.0) {
            appendLine("Income: ${fmtRupee(report.monthlyIncome, currencySymbol)} · Savings rate: ${report.savingsRatePct?.roundToInt() ?: 0}%")
        }
        appendLine("Needs vs Wants: ${report.needsPct.roundToInt()}% / ${report.wantsPct.roundToInt()}%")
        appendLine("Recurring fixed: ${fmtRupee(report.monthlyRecurringTotal, currencySymbol)}/mo (${fmtRupee(report.annualRecurringTotal, currencySymbol)}/yr)")
        appendLine("Potential Saving: ${fmtRupee(report.potentialMonthlySaving, currencySymbol)}/mo (${fmtRupee(report.potentialMonthlySaving * 12, currencySymbol)}/yr)")
        appendLine()
        appendLine("Top Categories:")
        report.categoryInsights.take(6).forEach {
            appendLine("- ${it.category}: ${fmtRupee(it.avgMonthly, currencySymbol)}/mo (AI cap: ${fmtRupee(it.suggestedLimit, currencySymbol)})")
        }
        if (report.recurringSpends.isNotEmpty()) {
            appendLine()
            appendLine("Recurring & Micro-Leaks:")
            report.recurringSpends.take(6).forEach {
                appendLine("- ${it.merchant} (${it.kind.label}): ~${fmtRupee(it.monthlyEquivalent, currencySymbol)}/mo")
            }
        }
        if (report.anomalies.isNotEmpty()) {
            appendLine()
            appendLine("Alerts / Anomalies:")
            report.anomalies.forEach { appendLine("- ${it.title}") }
        }
        if (report.controlTips.isNotEmpty()) {
            appendLine()
            appendLine("Control Plan:")
            report.controlTips.take(5).forEach { appendLine("- ${it.title}: ${it.detail}") }
        }
    }
}
