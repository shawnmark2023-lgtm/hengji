package com.hengji.app.application

import com.hengji.app.importflow.ImportCommitSelection
import com.hengji.app.importflow.ImportDocumentFormat
import com.hengji.app.importflow.ImportDocumentSummary
import com.hengji.app.importflow.ImportFlowPort
import com.hengji.app.importflow.ImportSource
import com.hengji.app.importflow.LocalCaptureMode
import com.hengji.connectors.CandidateStatus
import com.hengji.connectors.ChineseBillCsvNormalizer
import com.hengji.connectors.ImportCommitResult
import com.hengji.connectors.ImportFieldMapping
import com.hengji.connectors.ImportPreview
import com.hengji.connectors.ImportRollbackResult
import com.hengji.connectors.TransactionDirection
import com.hengji.connectors.TransactionImporter
import com.hengji.connectors.ReviewedDocumentBatch
import com.hengji.data.CommitImportBatchRequest
import com.hengji.app.model.HengjiCategories
import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import com.hengji.domain.TransactionSource
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.time.Clock

data class PickedImportDocument(
    val displayName: String,
    val content: String,
    val format: ImportDocumentFormat,
)

enum class UserDocumentPurpose {
    TransactionImport,
    LedgerRestore,
}

object UserDocumentPolicy {
    const val MAX_TRANSACTION_IMPORT_BYTES: Int = 5 * 1024 * 1024
    const val MAX_LEDGER_RESTORE_BYTES: Int = 25 * 1024 * 1024

    fun maximumBytes(purpose: UserDocumentPurpose): Int = when (purpose) {
        UserDocumentPurpose.TransactionImport -> MAX_TRANSACTION_IMPORT_BYTES
        UserDocumentPurpose.LedgerRestore -> MAX_LEDGER_RESTORE_BYTES
    }

    fun decode(
        displayName: String,
        bytes: ByteArray,
        format: ImportDocumentFormat,
        purpose: UserDocumentPurpose,
    ): PickedImportDocument {
        val safeDisplayName = displayName
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
        require(safeDisplayName.isNotEmpty()) { "文件名不能为空" }
        require(bytes.isNotEmpty()) { "文件为空" }
        require(bytes.size <= maximumBytes(purpose)) {
            when (purpose) {
                UserDocumentPurpose.TransactionImport -> "文件超过 5 MiB 安全上限"
                UserDocumentPurpose.LedgerRestore -> "账本备份超过 25 MiB 安全上限"
            }
        }
        val expectedExtension = format.name.lowercase()
        require(safeDisplayName.substringAfterLast('.', "").equals(expectedExtension, ignoreCase = true)) {
            "文件扩展名与所选格式不一致"
        }
        return PickedImportDocument(
            displayName = safeDisplayName,
            content = bytes.decodeToString(throwOnInvalidSequence = true),
            format = format,
        )
    }
}

fun interface UserImportDocumentPicker {
    suspend fun pick(
        format: ImportDocumentFormat,
        purpose: UserDocumentPurpose,
    ): PickedImportDocument?
}

object UnavailableUserImportDocumentPicker : UserImportDocumentPicker {
    override suspend fun pick(
        format: ImportDocumentFormat,
        purpose: UserDocumentPurpose,
    ): PickedImportDocument =
        throw UnsupportedOperationException("此平台的系统文件选择器尚未接入；可先体验明确标注的沙箱样例。")
}

interface UserLocalCapturePicker {
    val isAvailable: Boolean

    suspend fun pick(mode: LocalCaptureMode): PickedImportDocument?
}

object UnavailableUserLocalCapturePicker : UserLocalCapturePicker {
    override val isAvailable: Boolean = false

    override suspend fun pick(mode: LocalCaptureMode): PickedImportDocument =
        throw UnsupportedOperationException("当前平台尚未接入本机截图识别；仍可选择 CSV/JSON 或手动记账。")
}

object CapturedDocumentCsvEncoder {
    fun encode(
        batch: ReviewedDocumentBatch,
        mode: LocalCaptureMode,
    ): PickedImportDocument {
        val repeatedKeys = mutableMapOf<String, Int>()
        val rows = batch.candidates.map { candidate ->
            val stableKey = listOf(
                candidate.bookedOn,
                candidate.amountMinor,
                candidate.merchant,
                candidate.currency,
                candidate.direction,
            ).joinToString("|")
            val occurrence = repeatedKeys.getOrElse(stableKey) { 0 } + 1
            repeatedKeys[stableKey] = occurrence
            listOf(
                candidate.bookedOn.toString(),
                candidate.amountMinor.toMajorDecimal(),
                candidate.merchant,
                candidate.categoryHint,
                candidate.direction,
                candidate.currency,
                "ocr-${stableHash(stableKey)}-$occurrence",
                "本机 OCR 候选；原图与 OCR 原文未保存",
            ).joinToString(",", transform = ::escapeCsv)
        }
        val title = when (mode) {
            LocalCaptureMode.LongScreenshot -> "长截图识别"
            LocalCaptureMode.ImageOrPdf -> "图片或PDF识别"
            LocalCaptureMode.SharedDocument -> "系统分享识别"
        }
        val skipped = batch.skippedAmountCount.takeIf { it > 0 }?.let { "-跳过${it}项" }.orEmpty()
        val content = buildString {
            appendLine("date,amount,merchant,category,direction,currency,orderId,note")
            append(rows.joinToString("\n"))
        }
        require(content.encodeToByteArray().size <= UserDocumentPolicy.MAX_TRANSACTION_IMPORT_BYTES) {
            "识别结果超过 5 MiB 导入上限，请拆分后重试"
        }
        return PickedImportDocument(
            displayName = "$title-${batch.candidates.size}笔$skipped.csv",
            content = content,
            format = ImportDocumentFormat.Csv,
        )
    }

    private fun Long.toMajorDecimal(): String =
        "${this / 100}.${(this % 100).toString().padStart(2, '0')}"

    private fun escapeCsv(value: Any): String {
        val text = value.toString()
        return if (text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${text.replace("\"", "\"\"")}\""
        } else {
            text
        }
    }

    private fun stableHash(value: String): String {
        var hash = 0xcbf29ce484222325UL
        value.encodeToByteArray().forEach { byte ->
            hash = (hash xor byte.toUByte().toULong()) * 0x100000001b3UL
        }
        return hash.toString(16).padStart(16, '0')
    }
}

/** Local-only import adapter. Raw document contents remain in this short-lived object and never enter Compose state. */
class LocalImportFlowPort(
    private val ledger: AppLedgerGateway,
    private val picker: UserImportDocumentPicker = UnavailableUserImportDocumentPicker,
    private val capturePicker: UserLocalCapturePicker = UnavailableUserLocalCapturePicker,
    private val importer: TransactionImporter = TransactionImporter(),
) : ImportFlowPort {
    private val rawDocuments = mutableMapOf<String, String>()
    private val sourceConnectorIds = mutableMapOf<String, String>()

    override suspend fun openSource(source: ImportSource): ImportDocumentSummary? {
        rawDocuments.clear()
        sourceConnectorIds.clear()
        val picked = when (source) {
            ImportSource.CsvSandboxSample -> PickedImportDocument(
                displayName = "恒迹 CSV 沙箱样例.csv",
                content = CSV_SANDBOX,
                format = ImportDocumentFormat.Csv,
            )
            ImportSource.JsonSandboxSample -> PickedImportDocument(
                displayName = "恒迹 JSON 沙箱样例.json",
                content = JSON_SANDBOX,
                format = ImportDocumentFormat.Json,
            )
            is ImportSource.UserFile -> picker.pick(
                format = source.format,
                purpose = UserDocumentPurpose.TransactionImport,
            ) ?: return null
            is ImportSource.LocalCapture -> capturePicker.pick(source.mode) ?: return null
        }
        val documentId = documentId(picked.content, picked.format)
        rawDocuments[documentId] = picked.content
        sourceConnectorIds[documentId] = when (source) {
            ImportSource.CsvSandboxSample -> "sandbox-csv"
            ImportSource.JsonSandboxSample -> "sandbox-json"
            is ImportSource.UserFile -> if (source.format == ImportDocumentFormat.Csv) {
                "local-file-csv"
            } else {
                "local-file-json"
            }
            is ImportSource.LocalCapture -> when (source.mode) {
                LocalCaptureMode.LongScreenshot -> "local-ocr-long-screenshot"
                LocalCaptureMode.ImageOrPdf -> "local-ocr-document"
                LocalCaptureMode.SharedDocument -> "local-ocr-system-share"
            }
        }
        return inspect(
            documentId = documentId,
            picked = picked,
            isSandbox = source.isSandbox,
        )
    }

    override suspend fun preview(
        document: ImportDocumentSummary,
        mapping: ImportFieldMapping,
    ): ImportPreview {
        val content = requireNotNull(rawDocuments[document.documentId]) { "导入内容已过期，请重新选择来源" }
        val sourceId = sourceConnectorId(document)
        val existing = ledger.snapshot(includeDeleted = true).transactions
            .mapNotNullTo(mutableSetOf()) { it.importFingerprint }
        return when (document.format) {
            ImportDocumentFormat.Csv -> importer.previewCsv(content, mapping, sourceId, existing)
            ImportDocumentFormat.Json -> importer.previewJson(content, mapping, sourceId, existing)
        }
    }

    override suspend fun commitAtomically(selection: ImportCommitSelection): ImportCommitResult {
        val accepted = selection.preview.candidates
            .filter { it.status == CandidateStatus.READY }
            .mapNotNull { it.transaction }
            .filter { it.fingerprint in selection.acceptedFingerprints }
        require(accepted.isNotEmpty()) { "没有可提交的记录" }
        val now = Clock.System.now()
        val batchId = "batch_${now.toEpochMilliseconds()}_${accepted.first().fingerprint.takeLast(8)}"
        val domainTransactions = accepted.map { external ->
            Transaction(
                id = TransactionId("import-${external.fingerprint.removePrefix("hj1_")}"),
                kind = when (external.direction) {
                    TransactionDirection.EXPENSE -> TransactionKind.EXPENSE
                    TransactionDirection.INCOME -> TransactionKind.INCOME
                    TransactionDirection.REFUND -> TransactionKind.REFUND
                },
                amount = Money(external.amountMinor, CurrencyCode(external.currency)),
                bookedOn = parseBookedDate(external.occurredAt),
                categoryId = CategoryId(normalizeCategory(external.category, external.merchant, external.note)),
                merchant = external.merchant?.takeIf { it.isNotBlank() }?.let(::Merchant),
                source = TransactionSource.FILE_IMPORT,
                note = external.note?.take(2_000),
                importFingerprint = external.fingerprint,
            )
        }
        val result = ledger.commitImportBatch(
            CommitImportBatchRequest(
                batchId = batchId,
                sourceConnectorId = selection.preview.sourceConnectorId,
                sourceDigest = "document:${selection.document.documentId}",
                createdAtEpochMillis = now.toEpochMilliseconds(),
                committedAtEpochMillis = now.toEpochMilliseconds(),
                transactions = domainTransactions,
            ),
        )
        val insertedIds = result.insertedTransactionIds.toSet()
        val insertedFingerprints = domainTransactions
            .filter { it.id.value in insertedIds }
            .mapNotNull { it.importFingerprint }
        rawDocuments.remove(selection.document.documentId)
        sourceConnectorIds.remove(selection.document.documentId)
        return ImportCommitResult(batchId, insertedFingerprints, now.toString())
    }

    override suspend fun rollbackBatch(batchId: String): ImportRollbackResult {
        val snapshot = ledger.snapshot(includeDeleted = true)
        val fingerprints = snapshot.importBatches
            .firstOrNull { it.batchId == batchId }
            ?.items
            ?.map { it.fingerprint }
            .orEmpty()
        val now = Clock.System.now()
        val result = ledger.rollbackImportBatch(batchId, now.toEpochMilliseconds())
        return ImportRollbackResult(
            batchId = batchId,
            removedFingerprints = if (result.alreadyRolledBack) emptyList() else fingerprints,
            rolledBackAt = now.toString(),
            alreadyRolledBack = result.alreadyRolledBack,
        )
    }

    private fun inspect(
        documentId: String,
        picked: PickedImportDocument,
        isSandbox: Boolean,
    ): ImportDocumentSummary {
        val (fields, rows) = when (picked.format) {
            ImportDocumentFormat.Csv -> inspectCsv(picked.content)
            ImportDocumentFormat.Json -> inspectJson(picked.content)
        }
        return ImportDocumentSummary(
            documentId = documentId,
            displayName = picked.displayName,
            format = picked.format,
            byteCount = picked.content.encodeToByteArray().size.toLong(),
            fields = fields,
            sampleRows = rows.take(5),
            isSandbox = isSandbox,
        )
    }

    private fun inspectCsv(content: String): Pair<List<String>, List<Map<String, String>>> {
        val normalized = ChineseBillCsvNormalizer.normalize(content)
        val lines = normalized.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.take(6).toList()
        require(lines.isNotEmpty()) { "CSV 文件为空" }
        val fields = parseSimpleCsvLine(lines.first()).mapIndexed { index, raw ->
            raw.trim().ifEmpty { "column_${index + 1}" }
        }
        require(fields.distinct().size == fields.size) { "CSV 表头无效或重复" }
        val rows = lines.drop(1).map { line ->
            val cells = parseSimpleCsvLine(line)
            fields.mapIndexed { index, field -> field to cells.getOrElse(index) { "" } }.toMap()
        }
        return fields to rows
    }

    private fun inspectJson(content: String): Pair<List<String>, List<Map<String, String>>> {
        val root = Json.parseToJsonElement(content)
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> root["transactions"]?.jsonArray ?: error("JSON 必须包含 transactions 数组")
            else -> error("JSON 根节点必须是数组或对象")
        }
        val objects = array.take(5).map { it.jsonObject }
        val fields = (array.firstOrNull() as? JsonObject)?.keys?.toList().orEmpty()
        require(fields.isNotEmpty()) { "JSON 没有可映射字段" }
        val rows = objects.map { obj ->
            fields.associateWith { field -> (obj[field] as? JsonPrimitive)?.content.orEmpty() }
        }
        return fields to rows
    }

    private fun parseSimpleCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    cell.append('"')
                    index++
                }
                char == '"' -> if (!quoted && cell.isEmpty()) {
                    quoted = true
                } else if (quoted) {
                    quoted = false
                } else {
                    cell.append('"')
                }
                char == ',' && !quoted -> {
                    cells += cell.toString()
                    cell.clear()
                }
                else -> cell.append(char)
            }
            index++
        }
        require(!quoted) { "CSV 引号未闭合" }
        cells += cell.toString()
        return cells
    }

    private fun parseBookedDate(value: String): LocalDate =
        LocalDate.parse(value.replace('/', '-').take(10))

    private fun normalizeCategory(
        value: String?,
        merchant: String? = null,
        note: String? = null,
    ): String {
        val normalizedRaw = value?.trim()?.lowercase()
        val specificDirect = when (normalizedRaw) {
            "餐饮", "餐饮美食", "food", "dining", "eating-out", "groceries", "restaurant", "coffee" -> "dining"
            "交通", "交通出行", "transport", "transportation", "car", "travel", "transit", "commute", "fuel" -> "transport"
            "居家", "家居", "家居家装", "日用百货", "生活日用", "充值缴费", "住房物业",
            "home", "housing", "rent", "mortgage & rent", "utilities",
            -> "home"
            "数码", "数码电器", "digital", "electronics", "technology", "technology/software", "software" -> "digital"
            "服饰", "服饰装扮", "穿戴", "clothing", "apparel" -> "clothing"
            "医疗", "医疗健康", "medical", "health", "health-fitness", "healthcare", "pharmacy" -> "medical"
            "娱乐", "文化休闲", "运动户外", "休闲娱乐", "entertainment", "games" -> "entertainment"
            "学习", "教育培训", "读书学习", "education", "books", "tuition" -> "education"
            else -> null
        }
        if (specificDirect != null) return specificDirect

        val hintText = listOfNotNull(merchant, note).joinToString(" ").trim()
        if (hintText.isNotEmpty()) {
            val suggestedLabel = LocalCategorySuggester.suggest(hintText)
            if (suggestedLabel != "其他") {
                return HengjiCategories.idForLabel(suggestedLabel)
            }
        }

        return when (normalizedRaw) {
            "shopping", "购物", "网购", "亲友代付", "亲属卡交易" -> "home"
            "subscriptions", "subscription", "订阅" -> "entertainment"
            else -> "other"
        }
    }

    private fun sourceConnectorId(document: ImportDocumentSummary): String =
        requireNotNull(sourceConnectorIds[document.documentId]) { "导入来源已过期，请重新选择" }

    private fun documentId(content: String, format: ImportDocumentFormat): String {
        var hash = 0xcbf29ce484222325UL
        content.encodeToByteArray().forEach { byte ->
            hash = (hash xor byte.toUByte().toULong()) * 0x100000001b3UL
        }
        return "${format.name.lowercase()}-${hash.toString(16).padStart(16, '0')}"
    }

    private companion object {
        val CSV_SANDBOX = """
            date,amount,merchant,category,direction,currency,orderId,note
            2026-07-02,36.80,虚构早餐店,餐饮,expense,CNY,demo-csv-001,沙箱样例
            2026-07-03,128.00,虚构出行,交通,expense,CNY,demo-csv-002,沙箱样例
            2026-07-04,19.90,虚构咖啡店,餐饮,expense,CNY,demo-csv-003,沙箱样例
        """.trimIndent()

        val JSON_SANDBOX = """
            {"transactions":[
              {"date":"2026-07-05","amount":"68.00","merchant":"虚构生活店","category":"居家","direction":"expense","currency":"CNY","orderId":"demo-json-001"},
              {"date":"2026-07-06","amount":"22.50","merchant":"虚构交通卡","category":"交通","direction":"expense","currency":"CNY","orderId":"demo-json-002"},
              {"date":"2026-07-07","amount":"18.00","merchant":"虚构退款商户","category":"其他","direction":"refund","currency":"CNY","orderId":"demo-json-003"}
            ]}
        """.trimIndent()
    }
}
