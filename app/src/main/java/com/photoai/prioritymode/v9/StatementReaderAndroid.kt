package com.photoai.prioritymode.v9

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream
import java.util.Locale

sealed class StatementReadOutcome {
    data class Ready(val result: StatementParseResult) : StatementReadOutcome()
    data class PasswordRequired(val uri: Uri, val fileName: String, val wrongPassword: Boolean = false) : StatementReadOutcome()
    data class Failed(val message: String) : StatementReadOutcome()
}

object StatementReaderAndroid {
    private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB safety limit
    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBox(context: Context) {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxInitialized = true
                }
            }
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0) else null
            } ?: uri.lastPathSegment ?: "statement"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "statement"
        }
    }

    fun readAndParse(
        context: Context,
        uri: Uri,
        password: String? = null,
        learnedCategories: Map<String, String> = emptyMap(),
        existingFingerprints: Set<String> = emptySet()
    ): StatementReadOutcome {
        val fileName = resolveDisplayName(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val lowerName = fileName.lowercase(Locale.ROOT)

        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_FILE_BYTES) {
                        return StatementReadOutcome.Failed("File is larger than 25 MB. Export a single month or quarter.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return StatementReadOutcome.Failed("Could not open the selected file.")
        } catch (e: Exception) {
            return StatementReadOutcome.Failed("Could not read file: ${e.message ?: "unknown error"}")
        }

        if (bytes.isEmpty()) {
            return StatementReadOutcome.Failed("The selected file is empty.")
        }

        val isPdf = lowerName.endsWith(".pdf") || mime.contains("pdf") ||
            (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF")
        val isXlsx = lowerName.endsWith(".xlsx") || mime.contains("spreadsheetml") ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())
        val isLegacyXls = lowerName.endsWith(".xls") && !isXlsx
        val isCsv = lowerName.endsWith(".csv") || lowerName.endsWith(".tsv") || mime.contains("csv") || mime.contains("tab-separated")

        return when {
            isLegacyXls -> StatementReadOutcome.Failed("Legacy .xls binary format isn't supported yet. Save/export as .xlsx, .csv, or PDF.")
            isPdf -> readPdf(context, uri, bytes, fileName, password, learnedCategories, existingFingerprints)
            isXlsx -> try {
                val parsed = StatementParser.parseXlsxStream(
                    ByteArrayInputStream(bytes),
                    fileName,
                    learnedCategories,
                    existingFingerprints
                )
                StatementReadOutcome.Ready(parsed)
            } catch (e: Exception) {
                StatementReadOutcome.Failed("Could not parse Excel file: ${e.message ?: "invalid .xlsx"}")
            }
            isCsv -> try {
                val text = String(bytes, Charsets.UTF_8)
                val parsed = StatementParser.parseCsvText(text, fileName, learnedCategories, existingFingerprints)
                StatementReadOutcome.Ready(parsed)
            } catch (e: Exception) {
                StatementReadOutcome.Failed("Could not parse CSV file: ${e.message ?: "invalid format"}")
            }
            else -> try {
                val text = String(bytes, Charsets.UTF_8)
                val parsed = if (text.lineSequence().firstOrNull()?.count { it == ',' } ?: 0 >= 2) {
                    StatementParser.parseCsvText(text, fileName, learnedCategories, existingFingerprints)
                } else {
                    StatementParser.parseStatementText(text, fileName, learnedCategories, existingFingerprints)
                }
                StatementReadOutcome.Ready(parsed)
            } catch (e: Exception) {
                StatementReadOutcome.Failed("Unsupported file format. Please upload PDF, Excel (.xlsx), CSV, or TXT.")
            }
        }
    }

    private fun readPdf(
        context: Context,
        uri: Uri,
        bytes: ByteArray,
        fileName: String,
        password: String?,
        learnedCategories: Map<String, String>,
        existingFingerprints: Set<String>
    ): StatementReadOutcome {
        ensurePdfBox(context)
        var doc: PDDocument? = null
        return try {
            doc = if (password.isNullOrEmpty()) {
                PDDocument.load(bytes)
            } else {
                PDDocument.load(bytes, password)
            }
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            val text = stripper.getText(doc).orEmpty()
            if (text.isBlank()) {
                return StatementReadOutcome.Failed("This PDF appears to be a scanned image with no selectable text. Export a digital PDF, Excel, or CSV statement.")
            }
            val parsed = StatementParser.parseStatementText(text, fileName, learnedCategories, existingFingerprints)
            StatementReadOutcome.Ready(parsed)
        } catch (_: InvalidPasswordException) {
            StatementReadOutcome.PasswordRequired(
                uri = uri,
                fileName = fileName,
                wrongPassword = !password.isNullOrEmpty()
            )
        } catch (e: Exception) {
            StatementReadOutcome.Failed("Could not read PDF: ${e.message ?: "corrupted or unsupported PDF"}")
        } finally {
            try { doc?.close() } catch (_: Exception) {}
        }
    }
}
