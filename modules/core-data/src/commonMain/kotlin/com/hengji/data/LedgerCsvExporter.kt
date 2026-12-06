package com.hengji.data

import com.hengji.domain.CurrencyCode

/** Spreadsheet-safe transaction export. Amounts stay in integer minor units for exact round-tripping. */
object LedgerCsvExporter {
    private val headers = listOf(
        "id",
        "kind",
        "minorUnits",
        "amountDisplay",
        "currency",
        "bookedOn",
        "categoryId",
        "merchant",
        "source",
        "note",
        "assetId",
        "originalTransactionId",
        "importFingerprint",
        "deletedAtEpochMillis",
    )

    private val headerLine: String = headers.joinToString(",", transform = ::safeCell)

    fun export(snapshot: LedgerSnapshot): String = buildString(snapshot.transactions.size * 112 + headerLine.length + 16) {
        appendLine(headerLine)
        snapshot.transactions.forEach { transaction ->
            appendCell(transaction.id.value)
            append(','); appendCell(transaction.kind.name)
            append(','); appendCell(transaction.amount.minorUnits.toString())
            append(','); appendCell(formatDisplayDecimal(transaction.amount.minorUnits, transaction.amount.currency))
            append(','); appendCell(transaction.amount.currency.value)
            append(','); appendCell(transaction.bookedOn.toString())
            append(','); appendCell(transaction.categoryId.value)
            append(','); appendCell(transaction.merchant?.displayName.orEmpty())
            append(','); appendCell(transaction.source.name)
            append(','); appendCell(transaction.note.orEmpty())
            append(','); appendCell(transaction.assetId?.value.orEmpty())
            append(','); appendCell(transaction.originalTransactionId?.value.orEmpty())
            append(','); appendCell(transaction.importFingerprint.orEmpty())
            append(','); appendCell(transaction.deletedAtEpochMillis?.toString().orEmpty())
            append('\n')
        }
    }

    private fun formatDisplayDecimal(minorUnits: Long, currency: CurrencyCode): String {
        val scale = currency.minorUnitScale()
        val negative = minorUnits < 0
        if (scale == 0) return minorUnits.toString()
        var factor = 1L
        repeat(scale) { factor *= 10L }
        val whole = minorUnits / factor
        val fracRemainder = minorUnits % factor
        val fracAbs = if (fracRemainder < 0) -fracRemainder else fracRemainder
        val wholeAbs = if (whole < 0) -whole else whole
        val fracText = fracAbs.toString().padStart(scale, '0')
        return if (negative) "-$wholeAbs.$fracText" else "$wholeAbs.$fracText"
    }

    private fun StringBuilder.appendCell(raw: String) {
        val trimmedFirst = raw.dropWhile(Char::isWhitespace).firstOrNull()
        val rawFirst = raw.firstOrNull()
        val needsPrefix = rawFirst == '\t' || rawFirst == '\r' ||
            trimmedFirst == '=' || trimmedFirst == '+' || trimmedFirst == '-' || trimmedFirst == '@'
        append('"')
        if (needsPrefix) append('\'')
        for (i in 0 until raw.length) {
            val ch = raw[i]
            if (ch == '"') append("\"\"") else append(ch)
        }
        append('"')
    }

    private fun safeCell(raw: String): String = buildString(raw.length + 4) { appendCell(raw) }
}
