package com.hengji.connectors

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TransactionImporterTest {
    private val mapping = ImportFieldMapping(
        occurredAt = "date",
        amount = "amount",
        merchant = "merchant",
        category = "category",
        externalId = "id",
    )

    @Test
    fun parsesQuotedCsvAndDetectsDuplicatesWithinFile() {
        val csv = "date,amount,merchant,category,id\n2026-07-01,12.34,\"Coffee, Inc\",餐饮,same\n2026-07-01,12.34,\"Coffee, Inc\",餐饮,same"
        val preview = TransactionImporter().previewCsv(csv, mapping, "csv-local")

        assertEquals(1, preview.readyCount)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1_234, preview.candidates.first().transaction?.amountMinor)
        assertEquals("Coffee, Inc", preview.candidates.first().transaction?.merchant)
    }

    @Test
    fun rejectsFormulaLikeText() {
        val csv = "date,amount,merchant,category,id\n2026-07-01,12.34,=HYPERLINK(1),餐饮,x"
        val candidate = TransactionImporter().previewCsv(csv, mapping, "csv-local").candidates.single()

        assertEquals(CandidateStatus.INVALID, candidate.status)
        assertTrue(candidate.issues.any { it.code == ImportErrorCode.DANGEROUS_FORMULA })
    }

    @Test
    fun parsesJsonWrapperAndMinorUnitsWithoutFloatingPoint() {
        val json = """{"transactions":[{"occurredAt":"2026-07-01","amountMinor":1234,"currency":"CNY","merchant":"本地商户"}]}"""
        val jsonMapping = ImportFieldMapping(
            occurredAt = "occurredAt",
            amount = "amountMinor",
            amountEncoding = AmountEncoding.MINOR_UNITS,
            currency = "currency",
            merchant = "merchant",
        )

        val transaction = TransactionImporter().previewJson(json, jsonMapping, "json-local").candidates.single().transaction
        assertEquals(1_234, transaction?.amountMinor)
    }

    @Test
    fun rejectsOversizedInputBeforeParsing() {
        val importer = TransactionImporter(ImportLimits(maxBytes = 16))
        val error = assertFailsWith<ImportFormatException> {
            importer.previewCsv("date,amount\n2026-07-01,12.34", mapping, "csv-local")
        }
        assertEquals(ImportErrorCode.FILE_TOO_LARGE, error.issue.code)
    }

    @Test
    fun commitsAndRollsBackAnEntireBatch() {
        val preview = TransactionImporter().previewCsv(
            "date,amount,merchant,category,id\n2026-07-01,12.34,商户,餐饮,x",
            mapping,
            "csv-local",
        )
        val transaction = requireNotNull(preview.candidates.single().transaction)
        val ledger = InMemoryImportLedger()
        ledger.commit(ImportCommitRequest("batch_123456", "csv-local", listOf(transaction)), "2026-07-15T10:00:00Z")

        assertEquals(1, ledger.snapshot().size)
        val rollback = ledger.rollbackBatch("batch_123456", "2026-07-15T10:01:00Z")
        assertEquals(1, rollback.removedFingerprints.size)
        assertTrue(ledger.snapshot().isEmpty())
        assertTrue(ledger.rollbackBatch("batch_123456", "2026-07-15T10:02:00Z").alreadyRolledBack)
    }

    @Test
    fun parsesRedactedWechatAndAlipayStyleCsvAndSkipsNeutralTransfers() {
        val billCsv = """
            微信支付账单明细
            起始时间：2026-07-01 00:00:00
            ----------------------微信支付账单明细列表--------------------
            交易时间,交易类型,交易对方,商品,收/支,金额(元),交易单号,备注
            2026-07-01 08:30:12,商户消费,瑞幸咖啡,拿铁,支出,¥19.90,wx-001,早餐
            2026/07/02 12:15:00,转账,公司报销,差旅,收入,¥350.00,wx-002,入账
            2026-07-03 18:00:00,零钱通转入,零钱通,申购,不计收支,¥500.00,wx-003,/
            ---导出结束---
        """.trimIndent()
        val billMapping = ImportFieldMapping(
            occurredAt = "交易时间",
            amount = "金额(元)",
            merchant = "交易对方",
            category = "交易类型",
            direction = "收/支",
            note = "备注",
            externalId = "交易单号",
        )
        val preview = TransactionImporter().previewCsv(billCsv, billMapping, "local-file-csv")

        assertEquals(2, preview.readyCount)
        assertEquals(1, preview.invalidCount)
        assertEquals(1_990L, preview.candidates[0].transaction?.amountMinor)
        assertEquals(TransactionDirection.EXPENSE, preview.candidates[0].transaction?.direction)
        assertEquals(35_000L, preview.candidates[1].transaction?.amountMinor)
        assertEquals(TransactionDirection.INCOME, preview.candidates[1].transaction?.direction)
        assertEquals(CandidateStatus.INVALID, preview.candidates[2].status)
        assertTrue(preview.candidates[2].issues.any { it.code == ImportErrorCode.INVALID_DIRECTION })
    }

    @Test
    fun rejectsMalformedCommaGroupingAndStripsBomWithoutChinesePreamble() {
        val malformed = MinorUnitsParser.parse("1,23.45", "CNY", AmountEncoding.MAJOR_DECIMAL)
        assertEquals(null, malformed)
        assertEquals(null, MinorUnitsParser.parse("+-12.00", "CNY", AmountEncoding.MAJOR_DECIMAL))

        val bomCsv = "\uFEFFdate,amount,merchant,category,id\n2026-07-01,12.34,Tea,餐饮,bom1"
        val preview = TransactionImporter().previewCsv(bomCsv, mapping, "csv-local")
        assertEquals(1, preview.readyCount)
        assertEquals(1_234L, preview.candidates.single().transaction?.amountMinor)
    }
}
