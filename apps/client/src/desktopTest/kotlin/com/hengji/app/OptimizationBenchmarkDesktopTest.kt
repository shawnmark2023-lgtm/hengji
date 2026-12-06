package com.hengji.app

import com.hengji.app.application.LocalCategorySuggester
import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.DomainDemoData
import com.hengji.app.model.EntryKind
import com.hengji.connectors.ImportFieldMapping
import com.hengji.connectors.TransactionImporter
import com.hengji.data.InMemoryLedgerRepository
import com.hengji.data.LedgerCsvExporter
import com.hengji.data.LedgerSnapshot
import com.hengji.data.openDesktopProtectedLedger
import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.DateRange
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import com.hengji.domain.TransactionSource
import com.hengji.insights.InsightEngine
import com.hengji.insights.InsightSnapshot
import com.hengji.insights.SubscriptionDetector
import java.nio.file.Files
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Reproducible microbenchmark covering all major hot paths audited in 2026-12-06.
 * Active only when `-Dhengji.runBenchmark=1` or `HENGJI_RUN_BENCHMARK=1` is set.
 */
class OptimizationBenchmarkDesktopTest {
    @Test
    fun runHotPathBenchmarksWhenRequested() {
        val active = (
            System.getProperty("hengji.runBenchmark")
                ?: System.getenv("HENGJI_RUN_BENCHMARK")
            )?.trim() == "1"
        if (!active) return

        val asOf = LocalDate(2026, 6, 30)
        val startDate = LocalDate(2026, 1, 1)
        val categories = listOf("dining", "transit", "home", "digital", "apparel", "medical", "entertainment", "learning")

        // 1. Build 5,000-row dataset with 1,500 rows for one high-frequency merchant (stress-tests clusterByAmount)
        val transactions = (0 until 5_000).map { i ->
            val date = startDate.plus(DatePeriod(days = i % 180))
            val isFrequent = i < 1_500
            val merchantName = if (isFrequent) "DailyCoffeeChain" else "Merchant_${i % 120}"
            val minor = if (isFrequent) 1_500L + (i % 5) * 10L else 2_000L + (i % 50) * 137L
            Transaction(
                id = TransactionId("tx-$i"),
                kind = TransactionKind.EXPENSE,
                amount = Money(minor, CurrencyCode.CNY),
                bookedOn = date,
                categoryId = CategoryId(categories[i % categories.size]),
                merchant = Merchant(merchantName),
                source = TransactionSource.FILE_IMPORT,
                importFingerprint = "hj1_bench_$i",
                note = "Note item #$i",
            )
        }
        val demoTransactions = transactions.map { tx ->
            DemoTransaction(
                id = tx.id.value,
                merchant = tx.merchant?.displayName ?: "Other",
                category = "餐饮",
                amountMinor = tx.amount.minorUnits,
                bookedOn = tx.bookedOn,
                dateLabel = tx.bookedOn.toString(),
                sourceLabel = "导入",
                kind = EntryKind.Expense,
                note = tx.note,
                currencyCode = "CNY",
            )
        }
        val snapshot = LedgerSnapshot(
            revision = 1L,
            transactions = transactions,
            assets = emptyList(),
            maintenanceCosts = emptyList(),
            usageEvents = emptyList(),
            marketQuotes = emptyList(),
        )
        val insightSnapshot = InsightSnapshot(
            asOf = asOf,
            currency = CurrencyCode.CNY,
            currentPeriod = DateRange(LocalDate(2026, 6, 1), LocalDate(2026, 6, 30)),
            previousPeriod = DateRange(LocalDate(2026, 5, 1), LocalDate(2026, 5, 31)),
            transactions = transactions,
        )

        // Warmup JIT
        val engine = InsightEngine()
        SubscriptionDetector.detect(transactions.take(100), CurrencyCode.CNY)
        engine.generate(insightSnapshot.copy(transactions = transactions.take(200)))
        DomainDemoData.transactions(
            LedgerSnapshot(
                revision = 1L,
                transactions = transactions.take(200),
                assets = emptyList(),
                maintenanceCosts = emptyList(),
                usageEvents = emptyList(),
                marketQuotes = emptyList(),
            ),
            asOf,
        )

        val subMs = measureTimeMillis {
            repeat(3) { SubscriptionDetector.detect(transactions, CurrencyCode.CNY) }
        } / 3.0
        val insightMs = measureTimeMillis {
            repeat(3) { engine.generate(insightSnapshot) }
        } / 3.0

        val csvContent = buildString(5_000 * 96) {
            appendLine("occurredAt,amount,merchant,category,note,externalId")
            for (i in 0 until 5_000) {
                val date = startDate.plus(DatePeriod(days = i % 180))
                append(date.toString()).append(',')
                append((15.0 + (i % 100) * 1.25).toString()).append(',')
                append("CsvMerchant_").append(i % 150).append(',')
                append("餐饮").append(',')
                append("Row ").append(i).append(',')
                append("ext-").append(i).append('\n')
            }
        }
        val importer = TransactionImporter()
        val mapping = ImportFieldMapping(
            occurredAt = "occurredAt",
            amount = "amount",
            merchant = "merchant",
            category = "category",
            note = "note",
            externalId = "externalId",
        )
        importer.previewCsv("occurredAt,amount,merchant\n2026-06-01,10.00,Warmup\n", ImportFieldMapping("occurredAt", "amount", merchant = "merchant"), "bench")
        val importMs = measureTimeMillis {
            repeat(3) { importer.previewCsv(csvContent, mapping, "bench") }
        } / 3.0

        val csvExportMs = measureTimeMillis {
            repeat(3) { LedgerCsvExporter.export(snapshot) }
        } / 3.0

        val inMemoryUpsertMs = measureTimeMillis {
            runBlocking {
                val repo = InMemoryLedgerRepository()
                for (tx in transactions) {
                    repo.upsertTransaction(tx)
                }
            }
        }.toDouble()

        val tempDir = Files.createTempDirectory("hengji-bench")
        var envelopeBytes = 0L
        var protectedSaveMs = 0.0
        var protectedOpenMs = 0.0
        try {
            runBlocking {
                protectedSaveMs = measureTimeMillis {
                    val opened = openDesktopProtectedLedger(tempDir)
                    opened.repository.replaceWith(snapshot)
                }.toDouble()
                val envelopeFile = tempDir.resolve("ledger.enc.json").toFile()
                envelopeBytes = if (envelopeFile.exists()) envelopeFile.length() else tempDir.toFile().listFiles()?.sumOf { it.length() } ?: 0L
                protectedOpenMs = measureTimeMillis {
                    repeat(3) {
                        val reopened = openDesktopProtectedLedger(tempDir)
                        reopened.repository.snapshot()
                    }
                } / 3.0
            }
        } finally {
            tempDir.toFile().deleteRecursively()
        }

        val suggesterMs = measureTimeMillis {
            for (i in 0 until 500) {
                LocalCategorySuggester.suggest("QueryMerchant_$i", demoTransactions)
            }
        }.toDouble()

        val suggesterIndexedMs = measureTimeMillis {
            val index = LocalCategorySuggester.buildIndex(demoTransactions)
            for (i in 0 until 500) {
                index.suggest("QueryMerchant_$i")
            }
        }.toDouble()

        println(
            "BENCHMARK_RESULT " +
                "subscription_ms=${"%.2f".format(subMs)} " +
                "insight_ms=${"%.2f".format(insightMs)} " +
                "import_csv_5k_ms=${"%.2f".format(importMs)} " +
                "csv_export_5k_ms=${"%.2f".format(csvExportMs)} " +
                "inmemory_upsert_5k_ms=${"%.2f".format(inMemoryUpsertMs)} " +
                "protected_save_5k_ms=${"%.2f".format(protectedSaveMs)} " +
                "protected_open_5k_ms=${"%.2f".format(protectedOpenMs)} " +
                "protected_envelope_bytes=$envelopeBytes " +
                "suggester_500_queries_ms=${"%.2f".format(suggesterMs)} " +
                "suggester_indexed_500_queries_ms=${"%.2f".format(suggesterIndexedMs)}",
        )
    }
}
