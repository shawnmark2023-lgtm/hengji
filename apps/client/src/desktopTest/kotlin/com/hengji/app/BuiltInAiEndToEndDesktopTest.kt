package com.hengji.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.hengji.data.InsightPreferenceRecord
import com.hengji.data.LedgerSnapshot
import com.hengji.data.PersistentLedgerRepository
import com.hengji.data.PersonalAnalysisRecord
import com.hengji.data.openDesktopProtectedLedger
import com.hengji.domain.Asset
import com.hengji.domain.AssetId
import com.hengji.domain.AssetStatus
import com.hengji.domain.CategoryId
import com.hengji.domain.Confidence
import com.hengji.domain.CurrencyCode
import com.hengji.domain.ItemCondition
import com.hengji.domain.MarketQuote
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.QuoteProvenance
import com.hengji.domain.QuoteProviderId
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import com.hengji.domain.TransactionSource
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

@OptIn(ExperimentalTestApi::class)
class BuiltInAiEndToEndDesktopTest {
    @Test
    fun fullStackDesktopProtectedLedgerRunsRealBundledAiPersistsAcrossRestartAndRespectsToggle() {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
        val modelDirectory = File(checkNotNull(System.getProperty("hengji.testModelDir")))
        val storageDirectory = Files.createTempDirectory("hengji-ai-e2e")
        try {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val opened = runBlocking {
                openDesktopProtectedLedger(storageDirectory).also { ledger ->
                    ledger.repository.replaceWith(realisticNinetyFiveDaySnapshot(today))
                }
            }
            val persistedHistory = AtomicReference<List<PersonalAnalysisRecord>>(emptyList())
            val observedRepository = object : PersistentLedgerRepository by opened.repository {
                override suspend fun saveInsightPreferences(preferences: InsightPreferenceRecord) {
                    opened.repository.saveInsightPreferences(preferences)
                    persistedHistory.set(preferences.personalAnalysisHistory)
                }
            }

            BuiltInPersonalInsightModelProvider { modelDirectory.absolutePath }.use { provider ->
                runComposeUiTest {
                    setContent {
                        Box(Modifier.requiredSize(1024.dp, 760.dp)) {
                            HengjiApp(
                                repository = observedRepository,
                                seedDemoData = false,
                                personalInsightModelProvider = provider,
                            )
                        }
                    }
                    waitForIdle()
                    waitUntilRealTime(timeoutMillis = 10_000L, description = "navigation tab ready") {
                        onAllNodes(hasText("智能分析") and hasClickAction()).fetchSemanticsNodes().size == 1
                    }

                    onNode(hasText("智能分析") and hasClickAction()).performClick()
                    waitUntilRealTime(timeoutMillis = 10_000L, description = "insights pane opened") {
                        onAllNodes(
                            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "智能分析"),
                        ).fetchSemanticsNodes().size == 1
                    }

                    waitUntilRealTime(timeoutMillis = 30_000L, description = "first bundled AI analysis saved") {
                        val fallbackNodes = onAllNodes(hasText("模型本次未通过本机校验", substring = true))
                            .fetchSemanticsNodes()
                        check(fallbackNodes.isEmpty()) {
                            "Model fell back unexpectedly: ${fallbackNodes.first().config}"
                        }
                        persistedHistory.get().isNotEmpty()
                    }
                    val firstRecord = persistedHistory.get().single()
                    println(
                        "[AI-E2E] first_record key=${firstRecord.localDeduplicationKey} " +
                            "headline=${firstRecord.headline} summary=${firstRecord.summary} " +
                            "action=${firstRecord.actionLabel} evidence=${firstRecord.evidenceCodes}",
                    )
                    assertTrue(firstRecord.headline.any { it.code in 0x4E00..0x9FFF })
                    assertFalse((firstRecord.headline + firstRecord.summary + firstRecord.actionLabel).any(Char::isDigit))

                    val verticalPage = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
                    onNode(verticalPage).performScrollToNode(hasText("专属分析已保存在本机（耗时", substring = true))
                    onNodeWithText("专属分析已保存在本机（耗时", substring = true).assertIsDisplayed()

                    onNode(verticalPage).performScrollToNode(hasText(firstRecord.headline))
                    onNodeWithText(firstRecord.headline).assertIsDisplayed()
                    onNode(verticalPage).performScrollToNode(hasText("Qwen2.5-0.5B", substring = true))
                    onNodeWithText("Qwen2.5-0.5B", substring = true).assertIsDisplayed()

                    onAllNodes(hasText("budget.pace", substring = true)).assertCountEquals(0)
                    onAllNodes(hasText("category.share", substring = true)).assertCountEquals(0)
                    onAllNodes(hasText("subscription.payment_count", substring = true)).assertCountEquals(0)

                    onNode(verticalPage).performScrollToNode(hasText("立即重新分析"))
                    onNodeWithText("立即重新分析").performClick()
                    waitUntilRealTime(timeoutMillis = 30_000L, description = "manual re-analysis saved") {
                        persistedHistory.get().size >= 2
                    }
                    val secondRecord = persistedHistory.get().last()
                    println(
                        "[AI-E2E] second_record key=${secondRecord.localDeduplicationKey} " +
                            "headline=${secondRecord.headline} summary=${secondRecord.summary}",
                    )
                    assertFalse((secondRecord.headline + secondRecord.summary + secondRecord.actionLabel).any(Char::isDigit))

                    waitUntilRealTime(timeoutMillis = 5_000L, description = "re-analysis UI settled") {
                        onAllNodesWithText("正在本机分析…").fetchSemanticsNodes().isEmpty()
                    }
                    onNode(verticalPage).performScrollToNode(hasText("关闭智能分析"))
                    onNodeWithText("关闭智能分析").performClick()
                    waitUntilRealTime(timeoutMillis = 5_000L, description = "AI toggled off") {
                        onAllNodesWithText("开启智能分析").fetchSemanticsNodes().size == 1
                    }
                    onAllNodesWithText(secondRecord.headline).assertCountEquals(0)

                    onNode(verticalPage).performScrollToNode(hasText("开启智能分析"))
                    onNodeWithText("开启智能分析").performClick()
                    waitUntilRealTime(timeoutMillis = 5_000L, description = "AI toggled back on") {
                        onAllNodesWithText("关闭智能分析").fetchSemanticsNodes().size == 1
                    }
                    onNode(verticalPage).performScrollToNode(hasText(secondRecord.headline))
                    onNodeWithText(secondRecord.headline).assertIsDisplayed()
                }
            }

            val encryptedFile = storageDirectory.resolve("hengji.ledger.hjenc")
            assertTrue(Files.isRegularFile(encryptedFile))
            assertTrue(Files.isRegularFile(storageDirectory.resolve("key-vault/hengji-ledger-primary.dpapi")))
            assertFalse(Files.exists(storageDirectory.resolve("hengji.db")))
            val rawCipherBytes = Files.readAllBytes(encryptedFile).decodeToString()
            assertFalse(rawCipherBytes.contains("瑞幸咖啡"))
            assertFalse(rawCipherBytes.contains("Sony A7M4"))

            val reopened = runBlocking { openDesktopProtectedLedger(storageDirectory) }
            val persistedAcrossRestart = runBlocking {
                reopened.repository.snapshot().insightPreferences.personalAnalysisHistory
            }
            assertEquals(2, persistedAcrossRestart.size)
        } finally {
            deleteTree(storageDirectory)
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.waitUntilRealTime(
        timeoutMillis: Long,
        description: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        waitUntil(timeoutMillis = timeoutMillis) {
            if (condition()) {
                true
            } else if (System.currentTimeMillis() >= deadline) {
                error("Timed out after ${timeoutMillis}ms waiting for $description")
            } else {
                Thread.sleep(40)
                false
            }
        }
    }

    private fun realisticNinetyFiveDaySnapshot(today: LocalDate): LedgerSnapshot {
        fun daysAgo(days: Int): LocalDate = today.minus(DatePeriod(days = days))
        val cny = CurrencyCode.CNY
        fun expense(
            id: String,
            minor: Long,
            bookedOn: LocalDate,
            category: String,
            merchantName: String,
            normalized: String,
        ) = Transaction(
            id = TransactionId(id),
            kind = TransactionKind.EXPENSE,
            amount = Money(minor, cny),
            bookedOn = bookedOn,
            categoryId = CategoryId(category),
            merchant = Merchant(merchantName, normalized),
            source = TransactionSource.MANUAL,
        )

        return LedgerSnapshot(
            revision = 0,
            transactions = listOf(
                expense("tx-01", 4_200, daysAgo(96), "dining", "瑞幸咖啡", "luckin"),
                expense("tx-02", 1_500, daysAgo(92), "digital", "Video Plus", "video-plus"),
                expense("tx-03", 1_500, daysAgo(62), "digital", "Video Plus", "video-plus"),
                expense("tx-04", 1_500, daysAgo(32), "digital", "Video Plus", "video-plus"),
                expense("tx-05", 1_500, daysAgo(2), "digital", "Video Plus", "video-plus"),
                expense("tx-06", 18_000, daysAgo(20), "transport", "滴滴出行", "didi"),
                expense("tx-07", 3_800, daysAgo(2), "dining", "星巴克咖啡", "starbucks"),
                expense("tx-08", 3_800, daysAgo(1), "dining", "星巴克咖啡", "starbucks"),
                expense("tx-09", 86_000, daysAgo(1), "dining", "盒马鲜生", "freshippo"),
                expense("tx-10", 95_000, today, "dining", "盒马鲜生", "freshippo"),
                Transaction(
                    id = TransactionId("tx-11"),
                    kind = TransactionKind.INCOME,
                    amount = Money(1_200_000, cny),
                    bookedOn = daysAgo(5),
                    categoryId = CategoryId("other"),
                    merchant = Merchant("工资入账", "salary"),
                    source = TransactionSource.MANUAL,
                ),
            ),
            assets = listOf(
                Asset(
                    id = AssetId("asset-sony"),
                    name = "Sony A7M4 相机",
                    categoryId = CategoryId("digital"),
                    purchasePrice = Money(1_499_900, cny),
                    purchasedOn = daysAgo(150),
                    status = AssetStatus.ACTIVE,
                    currentEstimatedValue = Money(1_150_000, cny),
                    saleTargetPrice = Money(1_120_000, cny),
                ),
            ),
            maintenanceCosts = emptyList(),
            usageEvents = emptyList(),
            marketQuotes = listOf(
                MarketQuote(
                    id = "q-1",
                    assetId = AssetId("asset-sony"),
                    providerId = QuoteProviderId("manual-1"),
                    provenance = QuoteProvenance.MANUAL,
                    specification = "国行机身成色良好",
                    condition = ItemCondition.GOOD,
                    price = Money(1_140_000, cny),
                    collectedOn = daysAgo(3),
                    confidence = Confidence(8_500),
                ),
                MarketQuote(
                    id = "q-2",
                    assetId = AssetId("asset-sony"),
                    providerId = QuoteProviderId("manual-2"),
                    provenance = QuoteProvenance.MANUAL,
                    specification = "国行机身成色良好",
                    condition = ItemCondition.GOOD,
                    price = Money(1_160_000, cny),
                    collectedOn = daysAgo(2),
                    confidence = Confidence(8_500),
                ),
                MarketQuote(
                    id = "q-3",
                    assetId = AssetId("asset-sony"),
                    providerId = QuoteProviderId("manual-3"),
                    provenance = QuoteProvenance.MANUAL,
                    specification = "国行机身成色良好",
                    condition = ItemCondition.GOOD,
                    price = Money(1_180_000, cny),
                    collectedOn = daysAgo(1),
                    confidence = Confidence(8_500),
                ),
            ),
            insightPreferences = InsightPreferenceRecord(
                personalAiEnabled = true,
                onboardingCompletedAtEpochMillis = 1L,
                monthlyBudgetMinor = 300_000L,
            ),
        )
    }

    private fun deleteTree(root: Path) {
        if (!Files.exists(root)) return
        Files.walk(root).use { stream ->
            stream.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }
}
