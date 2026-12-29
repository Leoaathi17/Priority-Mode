package com.photoai.prioritymode.v9

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.roundToLong

enum class StatementSource(val label: String) {
    GPAY("Google Pay"),
    CRED("CRED / Card"),
    PHONEPE_PAYTM("PhonePe / Paytm"),
    BANK_CARD("Bank / Card PDF"),
    EXCEL_CSV("Excel / CSV"),
    TEXT("Pasted Text"),
    UNKNOWN("Statement")
}

data class ParsedTransaction(
    val dateIso: String,
    val rawDescription: String,
    val merchant: String,
    val amount: Double,
    val category: String,
    val isCredit: Boolean,
    val source: StatementSource,
    val fingerprint: String,
    val isDuplicate: Boolean = false
)

data class StatementParseResult(
    val source: StatementSource,
    val fileName: String,
    val transactions: List<ParsedTransaction>,
    val excludedCreditsCount: Int,
    val excludedCreditsTotal: Double,
    val duplicateCount: Int,
    val rawRowCount: Int,
    val dateRangeLabel: String
) {
    val importableCount: Int get() = transactions.count { !it.isDuplicate && !it.isCredit }
    val importableTotal: Double get() = transactions.filter { !it.isDuplicate && !it.isCredit }.sumOf { it.amount }
}

/**
 * Pure JVM statement parser supporting:
 * - Native Excel .xlsx (ZipInputStream + XML, zero POI bloat)
 * - CSV / TSV (RFC-4180 quote-aware)
 * - Extracted PDF text & pasted text from GPay, CRED, PhonePe, Paytm, HDFC/ICICI/SBI/Axis cards & banks
 * - Automatic debit vs credit filtering (avoids double-counting CRED repayments / refunds)
 * - Deterministic duplicate fingerprinting against existing ledger entries
 */
object StatementParser {

    private val VALID_CATEGORIES = setOf(
        "Food", "Travel", "Fuel", "Bills", "Rent", "Shopping", "Health", "Family", "Business", "Other"
    )

    private val MONTH_MAP = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val SKIP_LINE_REGEX = Regex(
        "\\b(opening\\s*balance|closing\\s*balance|available\\s*balance|brought\\s*forward|carried\\s*forward|page\\s+\\d+\\s+of\\s+\\d+|statement\\s+period|statement\\s+date|account\\s+number|customer\\s+id|ifsc\\s+code|branch\\s+address|total\\s+amount\\s+due|minimum\\s+amount\\s+due|credit\\s+limit|payment\\s+due\\s+date|grand\\s+total|summary\\s+of|gstin|cin\\s*:|disclaimer|computer\\s+generated)\\b",
        RegexOption.IGNORE_CASE
    )

    private val CREDIT_KEYWORDS = Regex(
        "\\b(received\\s+from|credited|credit\\s+to|cashback|refund|reversal|payment\\s+received|thank\\s+you\\s+for\\s+payment|bbps\\s+payment\\s+received|neft\\s+cr|imps\\s+cr|upi\\s+cr|salary|interest\\s+credited|dividend|autopay\\s+payment\\s+received|card\\s+payment\\s+received|settlement)\\b",
        RegexOption.IGNORE_CASE
    )

    private val DATE_PATTERNS: List<Regex> = listOf(
        Regex("\\b(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\b"),                                      // 2026-12-29
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b"),                            // 29/12/2026 or 29-12-26
        Regex("\\b(\\d{1,2})\\s+([A-Za-z]{3,9})[,\\s-]+(\\d{4}|\\d{2})\\b"),                     // 29 Dec 2026 / 29 Dec, 2026
        Regex("\\b([A-Za-z]{3,9})\\s+(\\d{1,2})[,\\s-]+(\\d{4}|\\d{2})\\b")                      // Dec 29, 2026
    )

    private val AMOUNT_TOKEN_REGEX = Regex(
        "(?:[₹$€£]|rs\\.?|inr)?\\s*([+-]?\\d{1,3}(?:,\\d{2,3})*(?:\\.\\d{1,2})|[+-]?\\d{1,9}(?:\\.\\d{1,2})?)\\s*(cr|dr|credit|debit)?\\b",
        RegexOption.IGNORE_CASE
    )

    private val EXPLICIT_CURRENCY_AMOUNT_REGEX = Regex(
        "(?:₹|\\brs\\.?\\s*|\\binr\\s*|[+$€£])\\s*([+-]?\\d{1,3}(?:,\\d{2,3})*(?:\\.\\d{1,2})?|[+-]?\\d+(?:\\.\\d{1,2})?)\\s*(cr|dr)?",
        RegexOption.IGNORE_CASE
    )

    fun fingerprint(dateIso: String, amount: Double, merchant: String): String {
        val paise = (amount * 100.0).roundToLong()
        val key = merchant.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "").take(18)
        return "$dateIso|$paise|$key"
    }

    fun buildExistingFingerprints(existing: List<ExpenseItem>): Set<String> =
        existing.map { e ->
            val norm = LocalExpenseAI.normalizeMerchant(e.title)
            fingerprint(e.date, e.amount, norm)
        }.toSet()

    /**
     * Marks cross-format duplicates (e.g. GPay export + HDFC bank statement showing the
     * same UPI debit within ±1 day and ±₹1 with matching merchant prefix).
     */
    fun applyFuzzyDeduplication(
        result: StatementParseResult,
        existing: List<ExpenseItem>
    ): StatementParseResult {
        if (existing.isEmpty() || result.transactions.isEmpty()) return result
        val updated = result.transactions.map { txn ->
            if (txn.isDuplicate || txn.isCredit) {
                txn
            } else {
                val fuzzy = V14MoneyEngines.isFuzzyDuplicate(existing, txn.dateIso, txn.amount, txn.merchant)
                if (fuzzy) txn.copy(isDuplicate = true) else txn
            }
        }
        val dupCount = updated.count { it.isDuplicate }
        return result.copy(transactions = updated, duplicateCount = dupCount)
    }

    fun detectSource(fileName: String, contentSample: String): StatementSource {
        val f = fileName.lowercase(Locale.ROOT)
        val s = contentSample.take(6000).lowercase(Locale.ROOT)
        return when {
            s.contains("google pay") || s.contains("gpay") || s.contains("upi transaction id") && s.contains("paid to") -> StatementSource.GPAY
            s.contains("cred club") || s.contains("cred statement") || s.contains("dreamplug") || f.contains("cred") -> StatementSource.CRED
            s.contains("phonepe") || s.contains("paytm") || f.contains("phonepe") || f.contains("paytm") -> StatementSource.PHONEPE_PAYTM
            f.endsWith(".xlsx") || f.endsWith(".xls") || f.endsWith(".csv") || f.endsWith(".tsv") -> StatementSource.EXCEL_CSV
            f.endsWith(".pdf") || s.contains("statement") || s.contains("account summary") || s.contains("card ending") -> StatementSource.BANK_CARD
            else -> StatementSource.TEXT
        }
    }

    // -------------------------------------------------------------------------
    // Native Excel (.xlsx) Reader via ZipInputStream + DOM XML (no POI dependency)
    // -------------------------------------------------------------------------
    fun parseXlsxStream(
        input: InputStream,
        fileName: String,
        learnedCategories: Map<String, String> = emptyMap(),
        existingFingerprints: Set<String> = emptySet()
    ): StatementParseResult {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && (
                        entry.name.equals("xl/sharedStrings.xml", ignoreCase = true) ||
                            (entry.name.startsWith("xl/worksheets/sheet", ignoreCase = true) && entry.name.endsWith(".xml", ignoreCase = true))
                        )
                ) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val sharedStrings = entries.entries.firstOrNull { it.key.equals("xl/sharedStrings.xml", ignoreCase = true) }
            ?.value?.let { parseSharedStrings(it) }.orEmpty()

        val sheetTables = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet", ignoreCase = true) }
            .sortedBy { it.key }
            .map { parseWorksheetXml(it.value, sharedStrings) }

        val bestRows = sheetTables.maxByOrNull { it.size }.orEmpty()
        return parseTableRows(
            rows = bestRows,
            fileName = fileName,
            sourceHint = detectSource(fileName, bestRows.take(15).joinToString(" ") { it.joinToString(" ") }),
            learnedCategories = learnedCategories,
            existingFingerprints = existingFingerprints
        )
    }

    private fun newXmlBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        try { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) {}
        try { setFeature("http://xml.org/sax/features/external-general-entities", false) } catch (_: Exception) {}
        try { setFeature("http://xml.org/sax/features/external-parameter-entities", false) } catch (_: Exception) {}
    }.newDocumentBuilder()

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = newXmlBuilder().parse(ByteArrayInputStream(bytes))
        val items = doc.getElementsByTagName("si")
        val out = ArrayList<String>(items.length)
        for (i in 0 until items.length) {
            val el = items.item(i) as? Element ?: continue
            val tNodes = el.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            out.add(sb.toString())
        }
        return out
    }

    private fun colIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') col = col * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') col = col * 26 + (ch - 'a' + 1)
            else break
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = newXmlBuilder().parse(ByteArrayInputStream(bytes))
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cellMap = sortedMapOf<Int, String>()
            val children = rowEl.childNodes
            for (j in 0 until children.length) {
                val node = children.item(j)
                if (node.nodeType != Node.ELEMENT_NODE || node.nodeName != "c") continue
                val cellEl = node as Element
                val ref = cellEl.getAttribute("r")
                val colIdx = if (ref.isNotBlank()) colIndexFromRef(ref) else (cellMap.lastKeyOrNull()?.plus(1) ?: 0)
                val type = cellEl.getAttribute("t")
                val value = when (type) {
                    "s" -> {
                        val v = cellEl.getElementsByTagName("v").item(0)?.textContent?.trim()?.toIntOrNull()
                        if (v != null && v in sharedStrings.indices) sharedStrings[v] else ""
                    }
                    "inlineStr" -> {
                        val tNodes = cellEl.getElementsByTagName("t")
                        val sb = StringBuilder()
                        for (k in 0 until tNodes.length) sb.append(tNodes.item(k).textContent.orEmpty())
                        sb.toString()
                    }
                    "str" -> cellEl.getElementsByTagName("v").item(0)?.textContent.orEmpty()
                    else -> cellEl.getElementsByTagName("v").item(0)?.textContent.orEmpty()
                }.trim()
                if (value.isNotBlank()) cellMap[colIdx] = value
            }
            if (cellMap.isNotEmpty()) {
                val maxCol = cellMap.lastKey()
                val dense = (0..maxCol).map { cellMap[it].orEmpty() }
                if (dense.any { it.isNotBlank() }) rows.add(dense)
            }
        }
        return rows
    }

    private fun <K, V> java.util.SortedMap<K, V>.lastKeyOrNull(): K? =
        if (isEmpty()) null else lastKey()

    // -------------------------------------------------------------------------
    // RFC-4180 CSV / TSV Reader
    // -------------------------------------------------------------------------
    fun parseCsvText(
        text: String,
        fileName: String,
        learnedCategories: Map<String, String> = emptyMap(),
        existingFingerprints: Set<String> = emptySet()
    ): StatementParseResult {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = when {
            fileName.endsWith(".tsv", ignoreCase = true) || firstLine.count { it == '\t' } >= 2 -> '\t'
            firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
            else -> ','
        }
        val rows = splitDelimitedRows(clean, delimiter)
        return parseTableRows(
            rows = rows,
            fileName = fileName,
            sourceHint = detectSource(fileName, clean),
            learnedCategories = learnedCategories,
            existingFingerprints = existingFingerprints
        )
    }

    private fun splitDelimitedRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    currentRow.add(field.toString().trim())
                    field.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(field.toString().trim())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString().trim())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    // -------------------------------------------------------------------------
    // Structured Table Row Parser (Excel / CSV)
    // -------------------------------------------------------------------------
    fun parseTableRows(
        rows: List<List<String>>,
        fileName: String,
        sourceHint: StatementSource = StatementSource.EXCEL_CSV,
        learnedCategories: Map<String, String> = emptyMap(),
        existingFingerprints: Set<String> = emptySet()
    ): StatementParseResult {
        if (rows.isEmpty()) {
            return StatementParseResult(sourceHint, fileName, emptyList(), 0, 0.0, 0, 0, "—")
        }

        var headerIdx = -1
        var dateCol = -1
        var descCol = -1
        var amountCol = -1
        var debitCol = -1
        var creditCol = -1
        var typeCol = -1
        var catCol = -1

        for (i in 0 until minOf(rows.size, 30)) {
            val row = rows[i].map { it.lowercase(Locale.ROOT).trim() }
            if (row.size < 2) continue
            val dCol = row.indexOfFirst {
                it.contains("txn date") || it.contains("transaction date") ||
                    it.contains("value dt") || it.contains("value date") || it.contains("date")
            }
            val nCol = row.indexOfFirst {
                it.contains("description") || it.contains("narration") || it.contains("merchant") ||
                    it.contains("particular") || it.contains("paid to") || it.contains("details") ||
                    it.contains("title") || it.contains("remark") || it.contains("payee")
            }
            val debCol = row.indexOfFirst {
                it.contains("debit") || it.contains("withdrawal") || it == "dr" ||
                    it.contains("dr amt") || it.contains("spent") || it.contains("paid")
            }
            val crCol = row.indexOfFirst {
                it.contains("credit") || it.contains("deposit") || it == "cr" ||
                    it.contains("cr amt") || it.contains("received")
            }
            val aCol = row.indexOfFirst { (it.contains("amount") || it.contains("value") || it == "amt") && !it.contains("balance") }
            val tCol = row.indexOfFirst { it.contains("dr/cr") || it.contains("cr/dr") || it == "type" || it.contains("txn type") || it.contains("transaction type") }
            val cCol = row.indexOfFirst { it.contains("category") || it == "cat" }

            if (dCol >= 0 && (aCol >= 0 || debCol >= 0 || crCol >= 0)) {
                headerIdx = i
                dateCol = dCol
                descCol = if (nCol >= 0) nCol else row.indices.firstOrNull { it != dCol && it != aCol && it != debCol && it != crCol } ?: -1
                amountCol = aCol
                debitCol = debCol
                creditCol = crCol
                typeCol = tCol
                catCol = cCol
                break
            }
        }

        // Fallback: if no clean header row found, parse flattened lines via free-text parser!
        if (headerIdx < 0) {
            return parseStatementText(
                text = rows.joinToString("\n") { it.joinToString("  ") },
                fileName = fileName,
                learnedCategories = learnedCategories,
                existingFingerprints = existingFingerprints
            )
        }

        val txns = mutableListOf<ParsedTransaction>()
        val seen = HashSet<String>(existingFingerprints)
        var excludedCredits = 0
        var excludedCreditTotal = 0.0
        var dupCount = 0

        for (i in (headerIdx + 1) until rows.size) {
            val row = rows[i]
            val joined = row.joinToString(" ")
            if (joined.isBlank() || SKIP_LINE_REGEX.containsMatchIn(joined)) continue

            val rawDate = row.getOrNull(dateCol).orEmpty()
            val dateIso = parseFlexibleDate(rawDate) ?: continue
            val rawDesc = row.getOrNull(descCol).orEmpty().ifBlank { "Transaction" }
            val typeStr = row.getOrNull(typeCol).orEmpty().lowercase(Locale.ROOT)
            val rawCat = row.getOrNull(catCol).orEmpty()

            var amount = 0.0
            var isCredit = false

            if (debitCol >= 0 || creditCol >= 0) {
                val dAmt = parseSingleAmount(row.getOrNull(debitCol).orEmpty())
                val cAmt = parseSingleAmount(row.getOrNull(creditCol).orEmpty())
                when {
                    dAmt != null && abs(dAmt.first) > 0.0 -> {
                        amount = abs(dAmt.first)
                        isCredit = false
                    }
                    cAmt != null && abs(cAmt.first) > 0.0 -> {
                        amount = abs(cAmt.first)
                        isCredit = true
                    }
                    amountCol >= 0 -> {
                        val aParsed = parseSingleAmount(row.getOrNull(amountCol).orEmpty()) ?: continue
                        amount = abs(aParsed.first)
                        isCredit = aParsed.second || typeStr.contains("cr") || typeStr.contains("credit") || typeStr.contains("income")
                    }
                    else -> continue
                }
            } else {
                val aParsed = parseSingleAmount(row.getOrNull(amountCol).orEmpty()) ?: continue
                amount = abs(aParsed.first)
                isCredit = aParsed.second ||
                    typeStr.contains("cr") || typeStr.contains("credit") || typeStr.contains("refund") ||
                    typeStr.contains("cashback") || typeStr.contains("received") ||
                    (aParsed.first > 0 && typeStr.isBlank() && CREDIT_KEYWORDS.containsMatchIn(rawDesc))
            }

            if (amount <= 0.0 || amount > 10_000_000.0) continue

            // Skip CRED repayment / refund credits from spend totals
            if (isCredit || (sourceHint == StatementSource.CRED && isCardRepayment(rawDesc))) {
                excludedCredits++
                excludedCreditTotal += amount
                continue
            }

            val merchant = LocalExpenseAI.normalizeMerchant(rawDesc)
            val category = rawCat.takeIf { it in VALID_CATEGORIES }
                ?: LocalExpenseAI.classifyCategory(merchant, rawDesc, learnedCategories)
            val fp = fingerprint(dateIso, amount, merchant)
            val isDup = !seen.add(fp)
            if (isDup) dupCount++

            txns.add(
                ParsedTransaction(
                    dateIso = dateIso,
                    rawDescription = rawDesc,
                    merchant = merchant,
                    amount = amount,
                    category = category,
                    isCredit = false,
                    source = sourceHint,
                    fingerprint = fp,
                    isDuplicate = isDup
                )
            )
        }

        return finalizeResult(sourceHint, fileName, txns, excludedCredits, excludedCreditTotal, dupCount, rows.size - headerIdx - 1)
    }

    // -------------------------------------------------------------------------
    // Free-Text / PDF Statement Parser (GPay, CRED, PhonePe, Bank Cards)
    // -------------------------------------------------------------------------
    fun parseStatementText(
        text: String,
        fileName: String,
        learnedCategories: Map<String, String> = emptyMap(),
        existingFingerprints: Set<String> = emptySet()
    ): StatementParseResult {
        val source = detectSource(fileName, text)
        val lines = text.lines().map { it.replace('\u00A0', ' ').trim() }.filter { it.isNotBlank() }
        val txns = mutableListOf<ParsedTransaction>()
        val seen = HashSet<String>(existingFingerprints)
        var excludedCredits = 0
        var excludedCreditTotal = 0.0
        var dupCount = 0

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (SKIP_LINE_REGEX.containsMatchIn(line)) {
                i++
                continue
            }

            val dateHit = findDateInLine(line)
            if (dateHit == null) {
                i++
                continue
            }

            val (dateIso, dateMatchRange) = dateHit
            val withoutDate = (line.substring(0, dateMatchRange.first) + " " + line.substring(dateMatchRange.last + 1)).trim()

            // Try extracting transaction amount from the same line first
            val sameLineAmt = extractTransactionAmount(withoutDate)
            var amountPair: Pair<Double, Boolean>? = sameLineAmt?.first
            var rawDesc = sameLineAmt?.let { (_, range) ->
                (withoutDate.substring(0, range.first) + " " + withoutDate.substring(range.last + 1)).trim()
            } ?: withoutDate

            // Multi-line block fallback (common in GPay & CRED PDF exports!)
            var consumed = 1
            if (amountPair == null) {
                val descParts = mutableListOf<String>()
                if (rawDesc.isNotBlank()) descParts.add(rawDesc)
                var j = i + 1
                while (j < minOf(lines.size, i + 6)) {
                    val next = lines[j]
                    if (findDateInLine(next) != null || SKIP_LINE_REGEX.containsMatchIn(next)) break
                    val nextAmt = extractTransactionAmount(next)
                    if (nextAmt != null) {
                        amountPair = nextAmt.first
                        val leftover = (next.substring(0, nextAmt.second.first) + " " + next.substring(nextAmt.second.last + 1)).trim()
                        if (leftover.length >= 3 && !isNoiseLine(leftover)) descParts.add(leftover)
                        consumed = (j - i) + 1
                        break
                    } else if (!isNoiseLine(next)) {
                        descParts.add(next)
                    }
                    consumed = (j - i) + 1
                    j++
                }
                rawDesc = descParts.joinToString(" ")
            }

            i += consumed

            val amtVal = amountPair?.first ?: continue
            val isExplicitCredit = amountPair.second
            val cleanDesc = rawDesc
                .replace(Regex("\\b(upi\\s*transaction\\s*id[:\\s]*[a-zA-Z0-9-]+|paid\\s+using\\s+[a-zA-Z0-9\\s*]+|debited\\s+from\\s+[a-zA-Z0-9\\s*]+|\\d{1,2}:\\d{2}\\s*(?:am|pm)?)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '-', '|', ',', '.', ':')

            if (amtVal <= 0.0 || amtVal > 10_000_000.0 || cleanDesc.length < 2) continue

            val isCredit = isExplicitCredit ||
                CREDIT_KEYWORDS.containsMatchIn(cleanDesc) ||
                (source == StatementSource.CRED && isCardRepayment(cleanDesc))

            if (isCredit) {
                excludedCredits++
                excludedCreditTotal += amtVal
                continue
            }

            val merchant = LocalExpenseAI.normalizeMerchant(cleanDesc)
            if (merchant.equals("Unknown", ignoreCase = true) && cleanDesc.all { it.isDigit() || it == '-' }) continue

            val category = LocalExpenseAI.classifyCategory(merchant, cleanDesc, learnedCategories)
            val fp = fingerprint(dateIso, amtVal, merchant)
            val isDup = !seen.add(fp)
            if (isDup) dupCount++

            txns.add(
                ParsedTransaction(
                    dateIso = dateIso,
                    rawDescription = cleanDesc.take(90),
                    merchant = merchant,
                    amount = amtVal,
                    category = category,
                    isCredit = false,
                    source = source,
                    fingerprint = fp,
                    isDuplicate = isDup
                )
            )
        }

        return finalizeResult(source, fileName, txns, excludedCredits, excludedCreditTotal, dupCount, lines.size)
    }

    private fun finalizeResult(
        source: StatementSource,
        fileName: String,
        txns: List<ParsedTransaction>,
        excludedCredits: Int,
        excludedCreditTotal: Double,
        dupCount: Int,
        rawRowCount: Int
    ): StatementParseResult {
        val sorted = txns.sortedByDescending { it.dateIso }
        val dates = sorted.map { it.dateIso }
        val rangeLabel = if (dates.isNotEmpty()) {
            val min = dates.last()
            val max = dates.first()
            if (min == max) min else "$min → $max"
        } else "—"
        return StatementParseResult(
            source = source,
            fileName = fileName,
            transactions = sorted,
            excludedCreditsCount = excludedCredits,
            excludedCreditsTotal = excludedCreditTotal,
            duplicateCount = dupCount,
            rawRowCount = rawRowCount,
            dateRangeLabel = rangeLabel
        )
    }

    private fun isCardRepayment(desc: String): Boolean {
        val l = desc.lowercase(Locale.ROOT)
        return l.contains("bill payment received") ||
            l.contains("payment received") ||
            l.contains("thank you for your payment") ||
            l.contains("cred payment") ||
            l.contains("autopay cr")
    }

    private fun isNoiseLine(line: String): Boolean {
        val l = line.lowercase(Locale.ROOT)
        return l.startsWith("upi transaction id") ||
            l.startsWith("utr:") ||
            l.startsWith("rrn:") ||
            l.startsWith("to: ") && l.length < 4 ||
            l.startsWith("paid by ") ||
            l.startsWith("debited from") ||
            l.matches(Regex("^\\d{1,2}:\\d{2}\\s*(am|pm)$"))
    }

    fun findDateInLine(line: String): Pair<String, IntRange>? {
        for (idx in DATE_PATTERNS.indices) {
            val m = DATE_PATTERNS[idx].find(line) ?: continue
            val iso = parseMatchToIso(idx, m.groupValues) ?: continue
            return iso to m.range
        }
        return null
    }

    private fun parseMatchToIso(patternIdx: Int, groups: List<String>): String? {
        val y: Int
        val mo: Int
        val d: Int
        when (patternIdx) {
            0 -> {
                y = groups[1].toIntOrNull() ?: return null
                mo = groups[2].toIntOrNull() ?: return null
                d = groups[3].toIntOrNull() ?: return null
            }
            1 -> {
                d = groups[1].toIntOrNull() ?: return null
                mo = groups[2].toIntOrNull() ?: return null
                val rawY = groups[3].toIntOrNull() ?: return null
                y = if (rawY < 100) 2000 + rawY else rawY
            }
            2 -> {
                d = groups[1].toIntOrNull() ?: return null
                mo = MONTH_MAP[groups[2].lowercase(Locale.ROOT)] ?: return null
                val rawY = groups[3].toIntOrNull() ?: return null
                y = if (rawY < 100) 2000 + rawY else rawY
            }
            else -> {
                mo = MONTH_MAP[groups[1].lowercase(Locale.ROOT)] ?: return null
                d = groups[2].toIntOrNull() ?: return null
                val rawY = groups[3].toIntOrNull() ?: return null
                y = if (rawY < 100) 2000 + rawY else rawY
            }
        }
        if (y !in 2000..2100 || mo !in 1..12 || d !in 1..31) return null
        return String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
    }

    fun parseFlexibleDate(raw: String): String? {
        val s = raw.trim()
        if (s.isBlank()) return null

        // Excel serial date (e.g. 46020 -> 2025-12-29; range covers ~2000..2100)
        s.toDoubleOrNull()?.let { num ->
            if (num in 36526.0..73415.0) {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, num.toInt())
                }
                return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            }
        }

        return findDateInLine(s)?.first
    }

    private fun parseSingleAmount(raw: String): Pair<Double, Boolean>? {
        val s = raw.trim()
        if (s.isBlank()) return null
        val lower = s.lowercase(Locale.ROOT)
        val isCr = lower.endsWith("cr") || lower.contains(" cr") || lower.contains("credit") ||
            (s.startsWith("+") && !s.startsWith("+-"))
        val numStr = s.replace(Regex("[^0-9.-]"), "")
        if (numStr.isBlank() || numStr == "-" || numStr == ".") return null
        val v = numStr.toDoubleOrNull() ?: return null
        if (!v.isFinite() || v == 0.0) return null
        return v to isCr
    }

    /**
     * Extracts the most likely transaction amount from a PDF/text line.
     * Prefers explicit currency tokens (`₹450.00`, `Rs. 1,299`, `INR 499`),
     * otherwise selects the first decimal/comma amount while ignoring running balances.
     */
    private fun extractTransactionAmount(text: String): Pair<Pair<Double, Boolean>, IntRange>? {
        val explicit = EXPLICIT_CURRENCY_AMOUNT_REGEX.findAll(text).toList()
        if (explicit.isNotEmpty()) {
            val pick = explicit.first()
            val num = pick.groupValues[1].replace(",", "").toDoubleOrNull()
            if (num != null && num > 0.0 && num <= 10_000_000.0) {
                val crFlag = pick.groupValues[2].lowercase(Locale.ROOT) == "cr" ||
                    pick.value.trim().startsWith("+")
                return (num to crFlag) to pick.range
            }
        }

        val candidates = AMOUNT_TOKEN_REGEX.findAll(text).filter { m ->
            val rawNum = m.groupValues[1]
            val cleanNum = rawNum.replace(",", "")
            // Skip plain integers that look like years (2024..2030), tiny refs, or huge IDs (>10 digits)
            val hasDecimalOrComma = rawNum.contains('.') || rawNum.contains(',')
            val digitsOnly = cleanNum.filter { it.isDigit() }
            if (!hasDecimalOrComma && digitsOnly.length >= 6) return@filter false
            if (!hasDecimalOrComma && cleanNum.toIntOrNull() in 2000..2099 && text.contains(Regex("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\b", RegexOption.IGNORE_CASE))) return@filter false
            val v = cleanNum.toDoubleOrNull() ?: return@filter false
            hasDecimalOrComma && v > 0.0 && v <= 10_000_000.0
        }.toList()

        if (candidates.isEmpty()) return null
        // When a bank line has [Transaction Amt, Running Balance], pick the FIRST amount (not balance)
        val pick = candidates.first()
        val num = abs(pick.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null)
        val suffix = pick.groupValues[2].lowercase(Locale.ROOT)
        val isCr = suffix == "cr" || suffix == "credit" || pick.groupValues[1].startsWith("+")
        return (num to isCr) to pick.range
    }
}
