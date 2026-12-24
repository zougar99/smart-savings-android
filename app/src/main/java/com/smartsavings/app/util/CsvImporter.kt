package com.smartsavings.app.util

import com.smartsavings.app.data.ExpenseEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * RFC-4180-ish CSV parser with column auto-detection, preview and duplicate detection
 * for bank statement imports. Pure JVM code so it is unit-testable.
 */
object CsvImporter {

    data class ColumnMapping(
        val date: Int = -1,
        val category: Int = -1,
        val note: Int = -1,
        val amount: Int = -1,
        val source: Int = -1
    )

    data class ParsedRow(
        val date: Long,
        val category: String,
        val note: String,
        val amount: Double,
        val source: String = "csv",
        val fingerprint: String
    )

    data class ImportPreview(
        val header: List<String> = emptyList(),
        val delimiter: Char = ',',
        val mapping: ColumnMapping = ColumnMapping(),
        val rows: List<ParsedRow> = emptyList(),
        val duplicateCount: Int = 0,
        val skippedCount: Int = 0,
        val columnCount: Int = 0
    ) {
        val ready: Boolean get() = mapping.date >= 0 && mapping.amount >= 0 && rows.isNotEmpty()
    }

    private val dateNames = setOf("date", "jour", "day", "dated", "date operation", "date de l'operation", "date de l'opération", "تاريخ")
    private val categoryNames = setOf("category", "catégorie", "categorie", "type", "famille", "فئة", "صنف")
    private val noteNames = setOf("note", "description", "libelle", "libellé", "label", "merchant", "commercant", "commerçant", "detail", "détail", "beneficiaire", "bénéficiaire", "ملاحظة")
    private val amountNames = setOf("amount", "montant", "debit", "débit", "total", "value", "valeur", "somme", "المبلغ")
    private val sourceNames = setOf("source", "origine", "origin", "canal")

    fun detectDelimiter(raw: String): Char {
        val header = raw.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val candidates = listOf(',', ';', '\t')
        return candidates.maxByOrNull { delim -> header.count { c -> c == delim } }?.takeIf { header.contains(it) } ?: ','
    }

    fun parseLine(line: String, delimiter: Char = ','): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                c == delimiter && !inQuotes -> { out += cur.toString().trim(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString().trim()
        return out
    }

    private val allKnownNames = dateNames + categoryNames + noteNames + amountNames + sourceNames

    private fun normalizeHeader(cell: String): String = cell.lowercase().trim()
        .replace(Regex("[^a-z\\u0600-\\u06ff ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun suggestMapping(header: List<String>): ColumnMapping {
        fun find(names: Set<String>): Int = header.indexOfFirst { cell ->
            val normalized = normalizeHeader(cell)
            normalized in names || names.any { it.length > 3 && normalized.contains(it) }
        }
        return ColumnMapping(
            date = find(dateNames),
            category = find(categoryNames),
            note = find(noteNames),
            amount = find(amountNames),
            source = find(sourceNames)
        )
    }

    fun fingerprint(date: Long, amount: Double, category: String, note: String): String =
        listOf(date.toString(), Money.round(abs(amount)).toString(), category.trim().lowercase(), note.trim().lowercase())
            .joinToString("|")

    /** Builds a preview; [existing] supplies fingerprints already in the database. */
    fun preview(
        raw: String,
        existing: List<ExpenseEntity> = emptyList(),
        mappingOverride: ColumnMapping? = null,
        defaultCategory: String = "Other",
        source: String = "csv"
    ): ImportPreview {
        val lines = raw.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return ImportPreview()
        val delimiter = detectDelimiter(lines.first())
        val firstCols = parseLine(lines.first(), delimiter)
        val hasHeader = firstCols.any { normalizeHeader(it) in allKnownNames }
        val header = if (hasHeader) firstCols else emptyList()
        val mapping = mappingOverride ?: suggestMapping(header).let {
            // Positional fallback for exports without a header: date,category,note,amount[,currency,source]
            if (header.isEmpty() && it.date < 0 && it.amount < 0) {
                ColumnMapping(date = 0, category = 1, note = 2, amount = 3, source = 5)
            } else it
        }
        val body = if (hasHeader) lines.drop(1) else lines
        val seen = existing.map { fingerprint(it.date, it.amount, it.category, it.note) }.toMutableSet()
        val rows = mutableListOf<ParsedRow>()
        var duplicates = 0
        var skipped = 0
        var maxCols = header.size

        for (line in body) {
            val cols = parseLine(line, delimiter)
            maxCols = maxOf(maxCols, cols.size)
            val dateText = cols.getOrNull(mapping.date).orEmpty()
            val amountText = cols.getOrNull(mapping.amount).orEmpty()
            val date = parseDate(dateText)
            if (date == null) { skipped++; continue }
            val amount = parseAmount(amountText)
            if (amount == null) { skipped++; continue }
            if (amount <= 0.0) { skipped++; continue }
            val category = cols.getOrNull(mapping.category)?.takeIf { it.isNotBlank() }
                ?.take(80) ?: defaultCategory
            val note = cols.getOrNull(mapping.note)?.take(500).orEmpty()
            val rowSource = cols.getOrNull(mapping.source)?.takeIf { it.isNotBlank() }?.take(40) ?: source
            val fp = fingerprint(date, amount, category, note)
            if (fp in seen) { duplicates++; continue }
            seen += fp
            rows += ParsedRow(date, category, note, Money.round(amount), rowSource, fp)
        }
        return ImportPreview(header, delimiter, mapping, rows, duplicates, skipped, maxCols)
    }

    /** Handles French/European/US decimal and thousands separators; returns absolute value. */
    fun parseAmount(raw: String): Double? {
        var value = raw.trim()
            .replace(Regex("[^0-9.,\\-\\s]"), "")
            .replace("\u00a0", " ")
            .replace(" ", "")
        if (value.isEmpty()) return null
        val negative = value.startsWith("-")
        value = value.removePrefix("-").removePrefix("+")
        value = when {
            value.contains(',') && value.contains('.') ->
                if (value.lastIndexOf(',') > value.lastIndexOf('.')) value.replace(".", "").replace(',', '.')
                else value.replace(",", "")
            value.contains(',') -> value.replace(',', '.')
            else -> {
                val groups = value.split('.')
                if (groups.size > 1 && groups.drop(1).all { it.length == 3 }) groups.joinToString("") else value
            }
        }
        val parsed = value.toDoubleOrNull()?.let { abs(it) } ?: return null
        if (!parsed.isFinite() || parsed <= 0.0 || parsed > 1_000_000_000_000.0) return null
        return if (negative) -parsed else parsed
    }

    fun parseDate(raw: String, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val text = raw.trim().replace("\u00a0", " ")
        if (text.isEmpty()) return null
        text.toLongOrNull()?.let { millis ->
            return if (millis in 0L..4_102_444_800_000L) millis else null
        }
        val patterns = listOf(
            "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy/MM/dd",
            "dd.MM.yyyy", "d/M/yyyy", "yyyyMMdd"
        )
        for (pattern in patterns) {
            runCatching {
                LocalDate.parse(text.take(10).replace(Regex("[.\\-]"), if (pattern.contains('/')) "/" else "-"),
                    DateTimeFormatter.ofPattern(pattern))
            }.onSuccess { date ->
                return date.atStartOfDay(zone).toInstant().toEpochMilli()
            }
        }
        // Also accept ISO date-time strings such as 2026-03-14T10:15:30
        return runCatching { Instant.parse(text).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli() }
            .getOrNull()
    }
}
