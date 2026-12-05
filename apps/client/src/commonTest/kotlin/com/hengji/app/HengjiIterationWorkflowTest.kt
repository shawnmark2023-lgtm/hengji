package com.hengji.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.hengji.app.application.PreviewLedgerGateway
import com.hengji.data.ImportBatchItemRecord
import com.hengji.data.ImportBatchRecord
import com.hengji.data.ImportBatchState
import com.hengji.data.InMemoryLedgerRepository
import com.hengji.data.InsightPreferenceRecord
import com.hengji.data.LedgerSnapshot
import com.hengji.domain.Asset
import com.hengji.domain.AssetId
import com.hengji.domain.AssetStatus
import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import com.hengji.domain.TransactionSource
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

@OptIn(ExperimentalTestApi::class)
class HengjiIterationWorkflowTest {
    @Test
    fun quickEntryPrefillSavesNoteAndLinkedRefundDeductsNetSpend() = runComposeUiTest {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val gateway = PreviewLedgerGateway(InMemoryLedgerRepository(snapshotOf()))
        launchHengji(gateway)

        onNodeWithContentDescription("记一笔").performClick()
        onNode(hasText("一句话快记（如：昨天 瑞幸咖啡 19.9）") and hasSetTextAction())
            .performTextInput("昨天 瑞幸咖啡 32.5 #餐饮")
        onNode(hasText("解析预填") and hasClickAction()).performClick()
        onNode(hasText("备注（可选）") and hasSetTextAction()).performTextInput("冰美式大杯")
        onNodeWithText("保存").performClick()

        waitUntil {
            runBlocking {
                gateway.snapshot().transactions.any {
                    it.merchant?.displayName == "瑞幸咖啡" && it.note == "冰美式大杯"
                }
            }
        }
        onNodeWithText("备注：冰美式大杯").assertIsDisplayed()

        onNode(hasText("记退款") and hasClickAction()).performClick()
        onNode(hasText("退款金额") and hasSetTextAction()).performTextReplacement("12.50")
        onNodeWithText("保存退款").performClick()

        waitUntil {
            runBlocking {
                val txs = gateway.snapshot().transactions
                txs.any {
                    it.kind == TransactionKind.REFUND &&
                        it.amount.minorUnits == 1_250L &&
                        it.originalTransactionId != null &&
                        it.bookedOn <= today
                }
            }
        }
        val persisted = runBlocking { gateway.snapshot().transactions }
        val refund = persisted.first { it.kind == TransactionKind.REFUND }
        val original = persisted.first { it.kind == TransactionKind.EXPENSE }
        assertEquals(original.id, refund.originalTransactionId)
        assertEquals(2_000L, persisted.sumOf { it.spendingContribution().minorUnits })
    }

    @Test
    fun foreignCurrencyEntryStaysIsolatedFromCnyOverviewAndInsightsTotals() = runComposeUiTest {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val gateway = PreviewLedgerGateway(
            InMemoryLedgerRepository(
                snapshotOf(
                    transactions = listOf(
                        Transaction(
                            id = TransactionId("cny-seed"),
                            kind = TransactionKind.EXPENSE,
                            amount = Money(10_000, CurrencyCode.CNY),
                            bookedOn = today,
                            categoryId = CategoryId("dining"),
                            merchant = Merchant("本地早餐"),
                        ),
                    ),
                ),
            ),
        )
        launchHengji(gateway)

        onNodeWithContentDescription("记一笔").performClick()
        onNode(hasText("商户或用途（必填）") and hasSetTextAction()).performScrollTo().performTextInput("App Store US")
        onNode(hasText("USD") and hasClickAction()).performScrollTo().performClick()
        onNode(hasText("金额（必填）") and hasSetTextAction()).performScrollTo().performTextInput("15.00")
        onNode(hasText("备注（可选）") and hasSetTextAction()).performScrollTo()
        onNode(hasText("医疗") and hasClickAction()).performScrollTo().performClick()
        onNodeWithText("保存").performClick()

        waitUntil {
            runBlocking {
                gateway.snapshot().transactions.any {
                    it.amount.currency.value == "USD" && it.categoryId.value == "medical"
                }
            }
        }

        navigateTo("首页")
        onNodeWithText("另含外币记账：USD 1 笔", substring = true).assertIsDisplayed()

        navigateTo("智能分析")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("另含外币：USD 1 笔"))
        onNodeWithText("另含外币：USD 1 笔").assertIsDisplayed()
    }

    @Test
    fun assetMaintenanceAndEditWarrantyPersistAndUpdateDailyCost() = runComposeUiTest {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val purchasedOn = today.minus(DatePeriod(days = 9))
        val asset = Asset(
            id = AssetId("camera-1"),
            name = "微单相机",
            categoryId = CategoryId("digital"),
            purchasePrice = Money(500_000, CurrencyCode.CNY),
            purchasedOn = purchasedOn,
            currentEstimatedValue = Money(400_000, CurrencyCode.CNY),
        )
        val gateway = PreviewLedgerGateway(
            InMemoryLedgerRepository(snapshotOf(assets = listOf(asset))),
        )
        launchHengji(gateway)

        navigateTo("我的物品")
        onNodeWithText("微单相机").performClick()
        onNodeWithText("记录维护/配件费").performScrollTo().performClick()
        onNode(hasText("花费金额（必填）") and hasSetTextAction()).performTextInput("200")
        onNode(hasText("维护内容（如：更换电池）") and hasSetTextAction()).performTextInput("备用电池")
        onNodeWithText("保存费用").performClick()

        waitUntil {
            runBlocking {
                gateway.snapshot().maintenanceCosts.any {
                    it.assetId == asset.id && it.amount.minorUnits == 20_000L
                }
            }
        }
        onNodeWithText("微单相机").performClick()
        onNodeWithText("购买与 1 笔维护共 ¥200.00", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("维护与配件明细").performScrollTo().assertIsDisplayed()
        onNodeWithText("备用电池", substring = true).performScrollTo().assertIsDisplayed()

        onNodeWithText("编辑物品与保修").performScrollTo().performClick()
        onNode(hasText("闲置中") and hasClickAction()).performClick()
        onNode(hasText("保修到期日（可选 YYYY-MM-DD）") and hasSetTextAction())
            .performTextInput(today.toString())
        onNodeWithText("保存修改").performClick()

        waitUntil {
            runBlocking {
                gateway.snapshot().assets.first().let {
                    it.status == AssetStatus.STORED && it.warrantyEndsOn == today
                }
            }
        }
    }

    @Test
    fun insightsDetectsSubscriptionTrackerAndSettingsRollsBackImportBatch() = runComposeUiTest {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val batchTxs = (0..3).map { offset ->
            Transaction(
                id = TransactionId("sub-$offset"),
                kind = TransactionKind.EXPENSE,
                amount = Money(1_500, CurrencyCode.CNY),
                bookedOn = today.minus(DatePeriod(days = 28 * (3 - offset))),
                categoryId = CategoryId("entertainment"),
                merchant = Merchant("月度云盘"),
                source = TransactionSource.FILE_IMPORT,
                importFingerprint = "fp-sub-$offset",
            )
        }
        val batch = ImportBatchRecord(
            batchId = "batch-demo-202607",
            sourceConnectorId = "alipay-csv",
            sourceDigest = "digest-demo",
            state = ImportBatchState.COMMITTED,
            createdAtEpochMillis = 1_000L,
            committedAtEpochMillis = 2_000L,
            items = batchTxs.map {
                ImportBatchItemRecord(
                    transactionId = it.id.value,
                    fingerprint = requireNotNull(it.importFingerprint),
                )
            },
        )
        val gateway = PreviewLedgerGateway(
            InMemoryLedgerRepository(
                snapshotOf(
                    transactions = batchTxs,
                    importBatches = listOf(batch),
                ),
            ),
        )
        launchHengji(gateway)

        navigateTo("智能分析")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("疑似固定扣款追踪"))
        onNodeWithText("疑似固定扣款追踪").assertIsDisplayed()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("月度云盘 · 每月", substring = true))
        onNodeWithText("月度云盘 · 每月", substring = true).assertIsDisplayed()

        navigateTo("设置")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("撤销批次"))
        onNodeWithText("撤销批次").performClick()
        onNodeWithText("确认撤销").performClick()

        waitUntil {
            runBlocking {
                val snap = gateway.snapshot()
                snap.importBatches.first().state == ImportBatchState.ROLLED_BACK &&
                    snap.transactions.none { !it.isDeleted }
            }
        }
        assertTrue(runBlocking { gateway.snapshot().transactions.none { !it.isDeleted } })
    }

    @Test
    fun saveAndAddAnotherOverviewDuplicateAndTopMerchantFilterWorkSmoothly() = runComposeUiTest {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val gateway = PreviewLedgerGateway(InMemoryLedgerRepository(snapshotOf()))
        launchHengji(gateway)

        onNodeWithContentDescription("记一笔").performClick()
        onNode(hasText("商户或用途（必填）") and hasSetTextAction()).performTextInput("沙县小吃")
        onNode(hasText("金额（必填）") and hasSetTextAction()).performTextInput("18")
        onNodeWithText("保存并再记一笔").performClick()

        waitUntil {
            runBlocking { gateway.snapshot().transactions.any { it.merchant?.displayName == "沙县小吃" } }
        }
        onNode(hasText("商户或用途（必填）") and hasSetTextAction()).performTextInput("库迪咖啡")
        onNode(hasText("金额（必填）") and hasSetTextAction()).performTextInput("9.9")
        onNodeWithText("保存").performClick()

        waitUntil {
            runBlocking { gateway.snapshot().transactions.size == 2 }
        }

        // Filter & reset on Ledger
        onNode(hasText("支出") and hasClickAction()).performClick()
        onNodeWithText("重置筛选").assertIsDisplayed().performClick()
        onNodeWithText("沙县小吃").assertIsDisplayed()

        // Tapping a recent transaction on Overview opens edit dialog and supports duplicate-for-today
        navigateTo("首页")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("最近记的账"))
        onNodeWithText("沙县小吃").performClick()
        onNodeWithText("编辑这笔账").assertIsDisplayed()
        onNodeWithText("复制为今日新账单").performScrollTo().performClick()
        onNodeWithText("保存").performClick()

        waitUntil {
            runBlocking { gateway.snapshot().transactions.count { it.merchant?.displayName == "沙县小吃" } == 2 }
        }

        // Insights shows top merchants and inspects merchant on Ledger
        navigateTo("智能分析")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("高频消费商户"))
        onNodeWithText("高频消费商户").assertIsDisplayed()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("沙县小吃（2 笔）"))
        onNodeWithText("沙县小吃（2 笔）").assertIsDisplayed()
    }

    private fun ComposeUiTest.launchHengji(gateway: PreviewLedgerGateway) {
        setContent {
            Box(Modifier.requiredSize(width = 900.dp, height = 760.dp)) {
                HengjiApp(
                    gateway = gateway,
                    systemReduceMotion = true,
                )
            }
        }
        waitForIdle()
        waitUntilExactlyOneExists(hasText("首页") and hasClickAction())
    }

    private fun ComposeUiTest.navigateTo(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitUntilExactlyOneExists(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, label),
        )
    }

    private fun ComposeUiTest.waitUntilExactlyOneExists(
        matcher: SemanticsMatcher,
        timeoutMillis: Long = 5_000,
    ) {
        waitUntil(
            conditionDescription = "exactly one node matching $matcher",
            timeoutMillis = timeoutMillis,
        ) {
            onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }
    }

    private fun snapshotOf(
        transactions: List<Transaction> = emptyList(),
        assets: List<Asset> = emptyList(),
        importBatches: List<ImportBatchRecord> = emptyList(),
    ) = LedgerSnapshot(
        revision = 0,
        transactions = transactions,
        assets = assets,
        maintenanceCosts = emptyList(),
        usageEvents = emptyList(),
        marketQuotes = emptyList(),
        insightPreferences = InsightPreferenceRecord(onboardingCompletedAtEpochMillis = 1),
        importBatches = importBatches,
    )
}
