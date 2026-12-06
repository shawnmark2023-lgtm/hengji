package com.hengji.connectors

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class ImportFormatException(
    val issue: ImportIssue,
) : IllegalArgumentException(issue.message)

object StableTransactionFingerprint {
    fun create(
        occurredAt: String,
        amountMinor: Long,
        currency: String,
        direction: TransactionDirection,
        merchant: String?,
        externalId: String?,
        sourceConnectorId: String,
    ): String {
        val canonical = listOf(
            sourceConnectorId.trim().lowercase(),
            occurredAt.trim(),
            amountMinor.toString(),
            currency.trim().uppercase(),
            direction.name,
            normalizeText(merchant),
            normalizeText(externalId),
        ).joinToString("\u001f")
        val first = fnv1a64(canonical, 0xcbf29ce484222325UL)
        val second = fnv1a64(canonical, 0x84222325cbf29ce4UL)
        return "hj1_${first.toString(16).padStart(16, '0')}${second.toString(16).padStart(16, '0')}"
    }

    private val WHITESPACE_REGEX = Regex("\\s+")

    private fun normalizeText(value: String?): String =
        value.orEmpty().trim().lowercase().replace(WHITESPACE_REGEX, " ")

    private fun fnv1a64(value: String, seed: ULong): ULong {
        var hash = seed
        var index = 0
        val length = value.length
        while (index < length) {
            val ch = value[index].code
            when {
                ch < 0x80 -> hash = updateFnv(hash, ch)
                ch < 0x800 -> {
                    hash = updateFnv(hash, 0xC0 or (ch shr 6))
                    hash = updateFnv(hash, 0x80 or (ch and 0x3F))
                }
                ch in 0xD800..0xDBFF && index + 1 < length && value[index + 1].code in 0xDC00..0xDFFF -> {
                    val codePoint = 0x10000 + ((ch - 0xD800) shl 10) + (value[index + 1].code - 0xDC00)
                    index += 1
                    hash = updateFnv(hash, 0xF0 or (codePoint shr 18))
                    hash = updateFnv(hash, 0x80 or ((codePoint shr 12) and 0x3F))
                    hash = updateFnv(hash, 0x80 or ((codePoint shr 6) and 0x3F))
                    hash = updateFnv(hash, 0x80 or (codePoint and 0x3F))
                }
                else -> {
                    hash = updateFnv(hash, 0xE0 or (ch shr 12))
                    hash = updateFnv(hash, 0x80 or ((ch shr 6) and 0x3F))
                    hash = updateFnv(hash, 0x80 or (ch and 0x3F))
                }
            }
            index += 1
        }
        return hash
    }

    private fun updateFnv(hash: ULong, byteValue: Int): ULong =
        (hash xor (byteValue and 0xFF).toULong()) * 0x100000001b3UL
}

object MinorUnitsParser {
    private val scales = mapOf(
        "JPY" to 0, "KRW" to 0, "CLP" to 0, "VND" to 0,
        "BHD" to 3, "IQD" to 3, "JOD" to 3, "KWD" to 3, "LYD" to 3, "OMR" to 3, "TND" to 3,
        "CLF" to 4,
        "CNY" to 2, "USD" to 2, "EUR" to 2, "GBP" to 2,
    )

    private val DECIMAL_WITH_GROUPING_REGEX = Regex("^([+-]?)([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.([0-9]+))?$")

    fun parse(raw: String, currency: String, encoding: AmountEncoding): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val unwrapped = if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.startsWith("-") || inner.startsWith("+")) return null
            "-$inner"
        } else {
            trimmed
        }
        val signPrefix = when {
            unwrapped.startsWith("-") -> "-"
            unwrapped.startsWith("+") -> "+"
            else -> ""
        }
        val unsignedBody = unwrapped
            .removePrefix("-")
            .removePrefix("+")
            .trim()
            .removePrefix("US$")
            .removePrefix("HK$")
            .removePrefix("CN¥")
            .removePrefix("¥")
            .removePrefix("￥")
            .removePrefix("$")
            .removePrefix("€")
            .removePrefix("£")
            .trim()
        if (unsignedBody.isEmpty() || unsignedBody.startsWith("-") || unsignedBody.startsWith("+")) return null
        if (encoding == AmountEncoding.MINOR_UNITS) {
            val compact = unsignedBody.replace(",", "")
            return (signPrefix + compact).toLongOrNull()?.let { if (it == Long.MIN_VALUE) null else kotlin.math.abs(it) }
        }
        val match = DECIMAL_WITH_GROUPING_REGEX.matchEntire(unsignedBody) ?: return null
        val scale = scales[currency] ?: 2
        val fraction = match.groupValues[3]
        if (fraction.length > scale) return null
        val factor = powerOfTen(scale) ?: return null
        val whole = match.groupValues[2].replace(",", "").toLongOrNull() ?: return null
        val fractionMinor = fraction.padEnd(scale, '0').ifEmpty { "0" }.toLongOrNull() ?: return null
        return try {
            MathCompat.addExact(MathCompat.multiplyExact(whole, factor), fractionMinor)
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun powerOfTen(scale: Int): Long? {
        var result = 1L
        repeat(scale) {
            if (result > Long.MAX_VALUE / 10) return null
            result *= 10
        }
        return result
    }
}

private object MathCompat {
    fun multiplyExact(left: Long, right: Long): Long {
        if (left == 0L || right == 0L) return 0L
        val result = left * right
        if (result / right != left) throw ArithmeticException("long overflow")
        return result
    }

    fun addExact(left: Long, right: Long): Long {
        val result = left + right
        if (((left xor result) and (right xor result)) < 0) throw ArithmeticException("long overflow")
        return result
    }
}

internal data class TabularDocument(
    val rows: List<Map<String, String>>,
)

object ChineseBillCsvNormalizer {
    private val preambleMarkers = listOf("微信支付", "支付宝", "交易明细", "起始时间", "导出信息", "------")

    fun normalize(content: String): String {
        val clean = content.removePrefix("\uFEFF")
        val lines = clean.lines()
        val limit = lines.size.coerceAtMost(40)
        var headerIndex = -1
        for (i in 0 until limit) {
            val line = lines[i].trim()
            val hasTimeHeader = line.contains("交易时间") || line.contains("交易创建时间") || line.contains("记账日期")
            val hasAmountHeader = line.contains("金额(元)") || line.contains("金额（元）") || line.contains("金额")
            if (hasTimeHeader && hasAmountHeader) {
                headerIndex = i
                break
            }
        }
        if (headerIndex <= 0) return clean
        val preamble = lines.subList(0, headerIndex).joinToString("\n")
        val looksLikeChineseBill = preambleMarkers.any { marker -> preamble.contains(marker) }
        if (!looksLikeChineseBill) return clean
        return lines.subList(headerIndex, lines.size)
            .filterNot { line ->
                val trimmed = line.trim()
                trimmed.startsWith("---") || trimmed.startsWith("特别提示")
            }
            .joinToString("\n")
    }
}

internal object CsvDocumentParser {
    fun parse(content: String, limits: ImportLimits): TabularDocument {
        enforceSize(content, limits)
        val normalizedContent = ChineseBillCsvNormalizer.normalize(content)
        val records = mutableListOf<MutableList<String>>()
        var record = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var afterQuote = false
        var index = 0

        fun finishCell() {
            if (cell.length > limits.maxCellCharacters) fail(ImportErrorCode.CELL_TOO_LARGE, "CSV cell exceeds limit")
            record += cell.toString()
            cell.clear()
            afterQuote = false
            if (record.size > limits.maxColumns) fail(ImportErrorCode.TOO_MANY_COLUMNS, "CSV has too many columns")
        }

        fun finishRecord() {
            finishCell()
            records += record
            record = mutableListOf()
            if (records.size > limits.maxRows + 1) fail(ImportErrorCode.TOO_MANY_ROWS, "CSV has too many rows")
        }

        while (index < normalizedContent.length) {
            val char = normalizedContent[index]
            if (quoted) {
                when {
                    char == '"' && index + 1 < normalizedContent.length && normalizedContent[index + 1] == '"' -> {
                        cell.append('"')
                        index++
                    }
                    char == '"' -> {
                        quoted = false
                        afterQuote = true
                    }
                    else -> cell.append(char)
                }
            } else {
                when (char) {
                    '"' -> if (cell.isEmpty() && !afterQuote) {
                        quoted = true
                    } else if (!afterQuote) {
                        cell.append('"')
                    } else {
                        fail(ImportErrorCode.MALFORMED_CSV, "Unexpected quote")
                    }
                    ',' -> finishCell()
                    '\n' -> finishRecord()
                    '\r' -> {
                        finishRecord()
                        if (index + 1 < normalizedContent.length && normalizedContent[index + 1] == '\n') index++
                    }
                    else -> {
                        if (afterQuote && !char.isWhitespace()) fail(ImportErrorCode.MALFORMED_CSV, "Unexpected content after closing quote")
                        if (!afterQuote) cell.append(char)
                    }
                }
            }
            if (cell.length > limits.maxCellCharacters) fail(ImportErrorCode.CELL_TOO_LARGE, "CSV cell exceeds limit")
            index++
        }
        if (quoted) fail(ImportErrorCode.MALFORMED_CSV, "Unclosed quoted field")
        if (cell.isNotEmpty() || record.isNotEmpty()) finishRecord()
        if (records.isEmpty()) return TabularDocument(emptyList())

        val headers = records.first().mapIndexed { headerIndex, value ->
            value.removePrefix("\uFEFF").trim().ifEmpty { "column_${headerIndex + 1}" }
        }
        if (headers.toSet().size != headers.size) fail(ImportErrorCode.DUPLICATE_HEADER, "CSV headers must be unique")
        val rows = records.drop(1).filterNot { values -> values.all { it.isBlank() } }.map { values ->
            if (values.size != headers.size) fail(ImportErrorCode.MALFORMED_CSV, "CSV row width does not match its header")
            headers.mapIndexed { colIndex, header -> header to values.getOrElse(colIndex) { "" } }.toMap()
        }
        return TabularDocument(rows)
    }
}

internal object JsonDocumentParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    fun parse(content: String, limits: ImportLimits): TabularDocument {
        enforceSize(content, limits)
        val root = try {
            json.parseToJsonElement(content)
        } catch (_: IllegalArgumentException) {
            fail(ImportErrorCode.MALFORMED_JSON, "JSON is malformed")
        }
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> root["transactions"] as? JsonArray
                ?: fail(ImportErrorCode.UNSUPPORTED_JSON_SHAPE, "JSON must be an array or contain a transactions array")
            else -> fail(ImportErrorCode.UNSUPPORTED_JSON_SHAPE, "JSON root must be an object or array")
        }
        if (array.size > limits.maxRows) fail(ImportErrorCode.TOO_MANY_ROWS, "JSON has too many rows")
        val rows = array.mapIndexed { index, element ->
            val objectValue = element as? JsonObject
                ?: fail(ImportErrorCode.UNSUPPORTED_JSON_SHAPE, "JSON transaction at index $index must be an object")
            if (objectValue.size > limits.maxColumns) fail(ImportErrorCode.TOO_MANY_COLUMNS, "JSON object has too many fields")
            objectValue.mapValues { (_, value) -> primitiveContent(value, limits) }
        }
        return TabularDocument(rows)
    }

    private fun primitiveContent(value: JsonElement, limits: ImportLimits): String {
        val result = when (value) {
            JsonNull -> ""
            is JsonPrimitive -> value.content
            else -> fail(ImportErrorCode.UNSUPPORTED_JSON_SHAPE, "Nested JSON values are not accepted in transaction fields")
        }
        if (result.length > limits.maxCellCharacters) fail(ImportErrorCode.CELL_TOO_LARGE, "JSON value exceeds limit")
        return result
    }
}

private fun enforceSize(content: String, limits: ImportLimits) {
    if (content.length > limits.maxBytes || (content.length > limits.maxBytes / 3 && utf8ByteLength(content) > limits.maxBytes)) {
        fail(ImportErrorCode.FILE_TOO_LARGE, "Import exceeds ${limits.maxBytes} bytes")
    }
}

private fun utf8ByteLength(text: CharSequence): Int {
    var bytes = 0
    var index = 0
    val length = text.length
    while (index < length) {
        val code = text[index].code
        bytes += when {
            code < 0x80 -> 1
            code < 0x800 -> 2
            code in 0xD800..0xDBFF && index + 1 < length && text[index + 1].code in 0xDC00..0xDFFF -> {
                index += 1
                4
            }
            else -> 3
        }
        index += 1
    }
    return bytes
}

private fun fail(code: ImportErrorCode, message: String): Nothing =
    throw ImportFormatException(ImportIssue(code = code, message = message))

class TransactionImporter(
    private val limits: ImportLimits = ImportLimits(),
) {
    fun previewCsv(
        content: String,
        mapping: ImportFieldMapping,
        sourceConnectorId: String,
        existingFingerprints: Set<String> = emptySet(),
    ): ImportPreview = preview(CsvDocumentParser.parse(content, limits), mapping, sourceConnectorId, existingFingerprints)

    fun previewJson(
        content: String,
        mapping: ImportFieldMapping,
        sourceConnectorId: String,
        existingFingerprints: Set<String> = emptySet(),
    ): ImportPreview = preview(JsonDocumentParser.parse(content, limits), mapping, sourceConnectorId, existingFingerprints)

    private fun preview(
        document: TabularDocument,
        mapping: ImportFieldMapping,
        sourceConnectorId: String,
        existingFingerprints: Set<String>,
    ): ImportPreview {
        val seen = existingFingerprints.toMutableSet()
        val hasSignedNegativeAmounts = mapping.direction == null && document.rows.any { row ->
            val raw = row[mapping.amount]?.trim().orEmpty()
            raw.startsWith("-") || (raw.startsWith("(") && raw.endsWith(")"))
        }
        val candidates = document.rows.mapIndexed { index, row ->
            toCandidate(
                rowNumber = index + 2,
                row = row,
                mapping = mapping,
                sourceConnectorId = sourceConnectorId,
                seen = seen,
                hasSignedNegativeAmounts = hasSignedNegativeAmounts,
            ).also { candidate ->
                candidate.transaction?.let { seen += it.fingerprint }
            }
        }
        return ImportPreview(sourceConnectorId, candidates, emptyList())
    }

    private fun toCandidate(
        rowNumber: Int,
        row: Map<String, String>,
        mapping: ImportFieldMapping,
        sourceConnectorId: String,
        seen: Set<String>,
        hasSignedNegativeAmounts: Boolean = false,
    ): ImportCandidate {
        val issues = mutableListOf<ImportIssue>()
        fun mapped(column: String?, required: Boolean = false): String? {
            if (column == null) return null
            val value = row[column]?.trim()
            if (required && value.isNullOrEmpty()) {
                issues += ImportIssue(ImportErrorCode.MISSING_REQUIRED_FIELD, "Required value is missing", rowNumber, column)
            }
            return value?.ifEmpty { null }
        }

        val occurredAt = mapped(mapping.occurredAt, required = true)
        if (occurredAt != null && !isSupportedDate(occurredAt)) {
            issues += ImportIssue(ImportErrorCode.INVALID_DATE, "Use YYYY-MM-DD or an ISO-8601 timestamp", rowNumber, mapping.occurredAt)
        }
        val currency = (mapped(mapping.currency) ?: mapping.defaultCurrency).uppercase()
        if (!currency.matches(CURRENCY_CODE_REGEX)) {
            issues += ImportIssue(ImportErrorCode.INVALID_CURRENCY, "Currency must be a three-letter uppercase code", rowNumber, mapping.currency)
        }
        val rawAmount = mapped(mapping.amount, required = true)
        val amountMinor = rawAmount?.let { MinorUnitsParser.parse(it, currency, mapping.amountEncoding) }
        if (rawAmount != null && amountMinor == null) {
            issues += ImportIssue(ImportErrorCode.INVALID_AMOUNT, "Amount is invalid, too precise, or outside 64-bit range", rowNumber, mapping.amount)
        }
        val rawMerchant = mapped(mapping.merchant)
        val rawCategory = mapped(mapping.category)
        val rawNote = mapped(mapping.note)?.takeUnless { it == "/" }
        val productDesc = (row["商品说明"] ?: row["商品"])?.trim()?.takeIf { it.isNotEmpty() && it != "/" }
        val merchant = rawMerchant?.takeUnless { it == "/" }
            ?: productDesc
            ?: rawCategory?.takeUnless { it == "/" }
        val note = when {
            rawNote != null && productDesc != null && rawNote != productDesc && productDesc != merchant ->
                "$productDesc · $rawNote"
            rawNote != null -> rawNote
            productDesc != null && productDesc != merchant -> productDesc
            else -> null
        }
        val category = rawCategory?.takeUnless { it == "/" }
        val externalId = mapped(mapping.externalId)?.takeUnless { it == "/" }

        val tradeStatus = (row["交易状态"] ?: row["当前状态"])?.trim().orEmpty()
        if (tradeStatus in CLOSED_TRADE_STATUSES) {
            issues += ImportIssue(ImportErrorCode.INVALID_DIRECTION, "未成交或已关闭记录已跳过", rowNumber, mapping.direction ?: "交易状态")
        }

        val rawDirection = mapped(mapping.direction)
        val direction = when {
            rawDirection != null -> {
                val parsed = parseDirection(rawDirection)
                if (parsed != null) {
                    parsed
                } else if (rawDirection.trim() in NEUTRAL_DIRECTION_LABELS &&
                    (tradeStatus in REFUND_SUCCESS_STATUSES || category == "退款" || note?.startsWith("退款") == true)
                ) {
                    TransactionDirection.REFUND
                } else {
                    val trimmedDir = rawDirection.trim()
                    val message = if (trimmedDir in NEUTRAL_DIRECTION_LABELS) {
                        "中性或不计收支记录已跳过"
                    } else {
                        "Direction must be expense, income, or refund"
                    }
                    issues += ImportIssue(ImportErrorCode.INVALID_DIRECTION, message, rowNumber, mapping.direction)
                    mapping.defaultDirection
                }
            }
            isNeutralTransferCategory(category) -> {
                issues += ImportIssue(ImportErrorCode.INVALID_DIRECTION, "内部划转或储蓄转存记录已跳过", rowNumber, mapping.category)
                mapping.defaultDirection
            }
            isRefundHint(category, merchant) -> TransactionDirection.REFUND
            isIncomeCategory(category) -> TransactionDirection.INCOME
            hasSignedNegativeAmounts && rawAmount != null -> {
                val trimmedAmount = rawAmount.trim()
                if (trimmedAmount.startsWith("-") || (trimmedAmount.startsWith("(") && trimmedAmount.endsWith(")"))) {
                    TransactionDirection.EXPENSE
                } else {
                    TransactionDirection.INCOME
                }
            }
            else -> mapping.defaultDirection
        }

        listOf(mapping.merchant to merchant, mapping.category to category, mapping.note to note).forEach { (field, value) ->
            if (value != null && isFormula(value)) {
                issues += ImportIssue(ImportErrorCode.DANGEROUS_FORMULA, "Formula-like text is rejected to prevent spreadsheet injection", rowNumber, field)
            }
        }

        if (issues.isNotEmpty() || occurredAt == null || amountMinor == null) {
            return ImportCandidate(rowNumber, null, CandidateStatus.INVALID, issues)
        }
        val fingerprint = StableTransactionFingerprint.create(
            occurredAt = occurredAt,
            amountMinor = amountMinor,
            currency = currency,
            direction = direction,
            merchant = merchant,
            externalId = externalId,
            sourceConnectorId = sourceConnectorId,
        )
        val transaction = ExternalTransaction(
            occurredAt = occurredAt,
            amountMinor = amountMinor,
            currency = currency,
            direction = direction,
            merchant = merchant,
            category = category,
            note = note,
            externalId = externalId,
            sourceConnectorId = sourceConnectorId,
            fingerprint = fingerprint,
        )
        return ImportCandidate(
            sourceRowNumber = rowNumber,
            transaction = transaction,
            status = if (fingerprint in seen) CandidateStatus.DUPLICATE else CandidateStatus.READY,
        )
    }

    private fun parseDirection(value: String): TransactionDirection? = when (value.trim().lowercase()) {
        "expense", "debit", "outflow", "支出", "消费" -> TransactionDirection.EXPENSE
        "income", "credit", "inflow", "收入" -> TransactionDirection.INCOME
        "refund", "退款", "退回" -> TransactionDirection.REFUND
        else -> null
    }

    private fun isNeutralTransferCategory(category: String?): Boolean =
        category?.trim()?.lowercase() in NEUTRAL_TRANSFER_CATEGORIES

    private fun isRefundHint(category: String?, merchant: String?): Boolean {
        val cat = category?.trim()?.lowercase()
        if (cat in REFUND_CATEGORIES) return true
        val mer = merchant?.trim()?.lowercase().orEmpty()
        return mer.startsWith("refund ") || mer.startsWith("refund:") || mer.startsWith("退款-") || mer.startsWith("退款：")
    }

    private fun isIncomeCategory(category: String?): Boolean =
        category?.trim()?.lowercase() in INCOME_CATEGORIES

    private companion object {
        val NEUTRAL_DIRECTION_LABELS = setOf("不计收支", "中性交易", "/")
        val CLOSED_TRADE_STATUSES = setOf("交易关闭", "还款失败", "支付失败", "已关闭")
        val REFUND_SUCCESS_STATUSES = setOf("退款成功", "已全额退款")
        val NEUTRAL_TRANSFER_CATEGORIES = setOf(
            "transfer", "transfers", "internal-transfer", "内部转账", "储蓄转存", "零钱通转入", "信用卡还款",
        )
        val REFUND_CATEGORIES = setOf("refund", "refunds", "退款", "退货")
        val INCOME_CATEGORIES = setOf(
            "salary", "income", "freelance-income", "other-income", "payroll", "interest", "dividend", "bonus",
            "工资", "薪资", "收入", "奖金", "兼职", "利息", "报销",
        )
        val CURRENCY_CODE_REGEX = Regex("[A-Z]{3}")
        val DATE_TIME_REGEX = Regex("^(\\d{4})[-/](\\d{2})[-/](\\d{2})(?:\\s+\\d{2}:\\d{2}(?::\\d{2})?)?$")
        val FORMULA_PREFIX_CHARS = setOf('=', '+', '-', '@', '\t', '\r')
    }

    private fun isSupportedDate(value: String): Boolean = try {
        val dateTimeMatch = DATE_TIME_REGEX.matchEntire(value)
        if (dateTimeMatch != null) {
            LocalDate(
                dateTimeMatch.groupValues[1].toInt(),
                dateTimeMatch.groupValues[2].toInt(),
                dateTimeMatch.groupValues[3].toInt(),
            )
        } else {
            Instant.parse(value)
        }
        true
    } catch (_: IllegalArgumentException) {
        false
    }

    private fun isFormula(value: String): Boolean =
        value.dropWhile { it == ' ' }.firstOrNull() in FORMULA_PREFIX_CHARS
}
