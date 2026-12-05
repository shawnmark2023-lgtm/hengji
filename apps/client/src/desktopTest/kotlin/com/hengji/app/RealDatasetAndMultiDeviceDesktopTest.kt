package com.hengji.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hengji.app.application.LocalImportFlowPort
import com.hengji.app.application.PersistentAppLedgerGateway
import com.hengji.app.application.PickedImportDocument
import com.hengji.app.application.PreviewLedgerGateway
import com.hengji.app.application.UserDocumentPurpose
import com.hengji.app.application.UserImportDocumentPicker
import com.hengji.app.importflow.ImportCommitSelection
import com.hengji.app.importflow.ImportDocumentFormat
import com.hengji.app.importflow.ImportFlowEvent
import com.hengji.app.importflow.ImportFlowReducer
import com.hengji.app.importflow.ImportSource
import com.hengji.app.importflow.ImportWizardState
import com.hengji.app.model.DomainDemoData
import com.hengji.app.model.toPersonalAnalysisRecord
import com.hengji.app.ui.WindowFoldPosture
import com.hengji.connectors.CandidateStatus
import com.hengji.data.InMemoryLedgerRepository
import com.hengji.data.InsightPreferenceRecord
import com.hengji.data.LedgerSnapshot
import com.hengji.data.openDesktopProtectedLedger
import com.hengji.domain.TransactionKind
import com.hengji.insights.InsightExplanationConsent
import com.hengji.insights.PersonalInsightGenerationResult
import com.hengji.insights.PersonalInsightModelOrchestrator
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Comparator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

@OptIn(ExperimentalTestApi::class)
class RealDatasetAndMultiDeviceDesktopTest {
    @Test
    fun realWorldSignedBankAlipayGbkAndWechatCsvsMatchBaselineExactTotals() = runBlocking {
        // 1. Deterministic inline baseline check (always runs in CI even without external dataset directory)
        val bankCsv = """
            date,description,amount,category
            2026-03-01,PAYROLL HARBOR & PINE LTD,3150.00,salary
            2026-03-01,KEYSTONE LETTINGS RENT MAR,-1250.00,housing
            2026-03-02,TESCO STORES 2291 LEEDS,-54.18,groceries
            2026-03-02,NETFLIX.COM 866-579-7172,-15.99,subscriptions
            2026-03-03,UBER *TRIP HELP.UBER.COM,-18.40,transport
            2026-03-04,AMZN Mktp UK*2K3L81,-23.99,shopping
            2026-03-07,PUREGYM MONTHLY,-24.99,health-fitness
            2026-03-09,TRANSFER TO SAVINGS 4471,-500.00,transfers
            2026-03-13,FREELANCE INV-0311 BRIGHTLINE,720.00,freelance-income
            2026-03-15,ADOBE *CREATIVE CLOUD,-19.97,subscriptions
            2026-03-16,REFUND AMZN Mktp UK,23.99,refunds
        """.trimIndent()
        val bankGateway = PreviewLedgerGateway(InMemoryLedgerRepository(emptySnapshot()))
        val bankPort = LocalImportFlowPort(
            ledger = bankGateway,
            picker = UserImportDocumentPicker { _, _ ->
                PickedImportDocument("jev_transactions.csv", bankCsv, ImportDocumentFormat.Csv)
            },
        )
        val bankSummary = requireNotNull(bankPort.openSource(ImportSource.UserFile(ImportDocumentFormat.Csv)))
        val bankDraft = ImportFlowReducer.reduce(
            ImportWizardState(activeRequestId = 1L),
            ImportFlowEvent.SourceLoaded(1L, bankSummary),
        ).state.mapping
        val bankPreview = bankPort.preview(bankSummary, requireNotNull(bankDraft.toConnectorMapping()))
        assertEquals(10, bankPreview.readyCount)
        assertEquals(1, bankPreview.invalidCount)
        val accepted = bankPreview.candidates
            .filter { it.status == CandidateStatus.READY }
            .mapNotNullTo(mutableSetOf()) { it.transaction?.fingerprint }
        bankPort.commitAtomically(ImportCommitSelection(bankSummary, bankPreview, accepted))

        val bankPersisted = bankGateway.snapshot().transactions
        assertEquals(387_000L, bankPersisted.filter { it.kind == TransactionKind.INCOME }.sumOf { it.amount.minorUnits })
        assertEquals(2_399L, bankPersisted.filter { it.kind == TransactionKind.REFUND }.sumOf { it.amount.minorUnits })
        assertEquals(
            138_353L,
            bankPersisted.filter { it.kind != TransactionKind.INCOME }.sumOf { it.spendingContribution().minorUnits },
        )
        assertEquals(
            "digital",
            bankPersisted.first { it.merchant?.displayName?.contains("ADOBE") == true }.categoryId.value,
        )

        // 2. Real Alipay GB18030 CSV with preamble, trailing header comma, closed order, and Alipay refund + 商品说明 note
        val alipayText = """
            ------------------------------------------------------------------------------------
            导出信息：
            支付宝账户：xx@gmail.com
            起始时间：[2023-02-10 00:00:00] 终止时间：[2023-02-13 23:59:59]
            ------------------------支付宝（中国）网络技术有限公司 电子客户回单------------------------
            交易时间 ,交易分类 ,交易对方 ,对方账号 ,商品说明 ,收/支 ,金额 ,收/付款方式 ,交易状态 ,交易订单号 ,商家订单号 ,备注 ,
            2023-02-12 21:32:14 ,亲友代付 ,亲属商户 ,/ ,亲情卡 ,支出 ,49.74 ,信用卡 ,交易成功 ,ali-001 ,m-001 , ,
            2023-02-04 18:21:04 ,退款 ,xxxxxx ,/ ,退款-亲情卡 ,不计收支 ,16.03 ,信用卡 ,退款成功 ,ali-002 ,m-002 , ,
            2023-01-09 18:22:28 ,退款 ,一卡通 ,/ ,退款-一卡通充值 ,不计收支 ,50.00 ,余额宝 ,退款成功 ,ali-002b ,m-002b , ,
            2023-01-09 18:21:50 ,交通出行 ,一卡通 ,/ ,一卡通充值 ,支出 ,50.00 ,余额宝 ,交易关闭 ,ali-003 ,m-003 , ,
            2023-01-18 10:17:29 ,转账红包 ,工资发放 ,/ ,转账 ,收入 ,8500.00 ,余额 ,交易成功 ,ali-004 , , ,
        """.trimIndent()
        val gbkBytes = alipayText.toByteArray(Charset.forName("GB18030"))
        val decodedAlipay = JvmCsvBytesDecoder.decodeWithChineseCsvFallback(
            displayName = "alipay_records.csv",
            bytes = gbkBytes,
            format = ImportDocumentFormat.Csv,
            purpose = UserDocumentPurpose.TransactionImport,
        )
        val aliGateway = PreviewLedgerGateway(InMemoryLedgerRepository(emptySnapshot()))
        val aliPort = LocalImportFlowPort(
            ledger = aliGateway,
            picker = UserImportDocumentPicker { _, _ -> decodedAlipay },
        )
        val aliSummary = requireNotNull(aliPort.openSource(ImportSource.UserFile(ImportDocumentFormat.Csv)))
        val aliDraft = ImportFlowReducer.reduce(
            ImportWizardState(activeRequestId = 1L),
            ImportFlowEvent.SourceLoaded(1L, aliSummary),
        ).state.mapping
        val aliPreview = aliPort.preview(aliSummary, requireNotNull(aliDraft.toConnectorMapping()))
        assertEquals(4, aliPreview.readyCount)
        assertEquals(1, aliPreview.invalidCount)
        aliPort.commitAtomically(
            ImportCommitSelection(
                aliSummary,
                aliPreview,
                aliPreview.candidates.mapNotNullTo(mutableSetOf()) { it.transaction?.fingerprint },
            ),
        )
        val aliTxs = aliGateway.snapshot().transactions
        assertEquals("亲情卡", aliTxs.first { it.merchant?.displayName == "亲属商户" }.note)
        assertEquals("home", aliTxs.first { it.note == "退款-亲情卡" }.categoryId.value)
        assertEquals("transport", aliTxs.first { it.note == "退款-一卡通充值" }.categoryId.value)

        // 3. Full-volume verification against all downloaded public files when HENGJI_REAL_DATASET_DIR is provided
        val datasetDir = (System.getProperty("hengji.realDatasetDir") ?: System.getenv("HENGJI_REAL_DATASET_DIR"))
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isDirectory } ?: return@runBlocking

        // 3a. Full jev_transactions.csv (36 rows)
        val jevFile = File(datasetDir, "jev_transactions.csv")
        if (jevFile.isFile) {
            val g = PreviewLedgerGateway(InMemoryLedgerRepository(emptySnapshot()))
            val p = importCsvFileInto(g, jevFile)
            assertEquals(35, p.readyCount)
            assertEquals(1, p.invalidCount)
            val txs = g.snapshot().transactions
            assertEquals(387_412L, txs.filter { it.kind == TransactionKind.INCOME }.sumOf { it.amount.minorUnits })
            assertEquals(2_399L, txs.filter { it.kind == TransactionKind.REFUND }.sumOf { it.amount.minorUnits })
            assertEquals(352_961L, txs.filter { it.kind != TransactionKind.INCOME }.sumOf { it.spendingContribution().minorUnits })
            val byCat = txs.filter { it.kind != TransactionKind.INCOME }
                .groupBy { it.categoryId.value }
                .mapValues { (_, rows) -> rows.sumOf { it.spendingContribution().minorUnits } }
            assertEquals(
                mapOf(
                    "home" to 167_750L,
                    "other" to 86_000L,
                    "transport" to 61_288L,
                    "dining" to 18_785L,
                    "medical" to 10_244L,
                    "entertainment" to 6_897L,
                    "digital" to 1_997L,
                ),
                byCat,
            )
        }

        // 3b. Full alipay_records_gb18030.csv (10 rows, raw GB18030 file bytes)
        val aliFile = File(datasetDir, "alipay_records_gb18030.csv")
        if (aliFile.isFile) {
            val g = PreviewLedgerGateway(InMemoryLedgerRepository(emptySnapshot()))
            val p = importCsvFileInto(g, aliFile)
            assertEquals(7, p.readyCount)
            assertEquals(3, p.invalidCount)
            val txs = g.snapshot().transactions
            assertEquals(22_222_850L, txs.filter { it.kind == TransactionKind.INCOME }.sumOf { it.amount.minorUnits })
            assertEquals(16_164L, txs.filter { it.kind == TransactionKind.EXPENSE }.sumOf { it.amount.minorUnits })
            assertEquals(6_603L, txs.filter { it.kind == TransactionKind.REFUND }.sumOf { it.amount.minorUnits })
            assertEquals(9_561L, txs.filter { it.kind != TransactionKind.INCOME }.sumOf { it.spendingContribution().minorUnits })
            assertTrue(txs.filter { it.kind != TransactionKind.INCOME }.none { it.categoryId.value == "other" })
        }

        // 3c. Full wechat_records.csv (27 rows, including unquoted inner quotes and trailing tabs after closing quotes)
        val wxFile = File(datasetDir, "wechat_records.csv")
        if (wxFile.isFile) {
            val g = PreviewLedgerGateway(InMemoryLedgerRepository(emptySnapshot()))
            val p = importCsvFileInto(g, wxFile)
            assertEquals(16, p.readyCount)
            assertEquals(11, p.invalidCount)
            val txs = g.snapshot().transactions
            assertEquals(290_453L, txs.filter { it.kind == TransactionKind.EXPENSE }.sumOf { it.amount.minorUnits })
            assertEquals(2_849L, txs.filter { it.kind == TransactionKind.INCOME }.sumOf { it.amount.minorUnits })
            assertEquals("home", txs.first { it.merchant?.displayName == "房东" }.categoryId.value)
            assertEquals("home", txs.first { it.merchant?.displayName == "哈哈" }.categoryId.value)
            assertEquals("dining", txs.first { it.merchant?.displayName == "美团平台商户" }.categoryId.value)
            assertEquals("dining", txs.first { it.merchant?.displayName?.contains("过桥米线") == true }.categoryId.value)
        }
    }

    @Test
    fun fullFiveThousandRowDatasetMeetsGroundTruthBaselineOnDpapiUiAndBundledAi() = runBlocking {
        val datasetPath = (System.getProperty("hengji.realDatasetCsv") ?: System.getenv("HENGJI_REAL_DATASET_CSV"))
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isFile } ?: return@runBlocking
        val stageDesktop4Dir = (System.getProperty("hengji.stageDesktop4Dir") ?: System.getenv("HENGJI_STAGE_DESKTOP4_DIR"))
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
        val visualAuditDir = (System.getProperty("hengji.visualAuditDir") ?: System.getenv("HENGJI_VISUAL_AUDIT_DIR"))
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.also { it.mkdirs() }

        val tempDir = Files.createTempDirectory("hengji-full-5000-dpapi")
        try {
            val opened = openDesktopProtectedLedger(tempDir)
            val gateway = PersistentAppLedgerGateway(opened.repository)
            val importStartMs = System.currentTimeMillis()
            val preview = importCsvFileInto(gateway, datasetPath)
            val importElapsedMs = System.currentTimeMillis() - importStartMs
            println("[FULL-BASELINE] imported ${preview.readyCount} rows into DPAPI encrypted ledger in ${importElapsedMs}ms")
            assertTrue(importElapsedMs < 15_000L, "5000-row encrypted import should be fast, took ${importElapsedMs}ms")

            val snapshot = gateway.snapshot()
            val isFull5000 = snapshot.transactions.size == 5_000
            if (isFull5000) {
                assertEquals(126_995_203L, snapshot.transactions.sumOf { it.spendingContribution().minorUnits })
                assertTrue(snapshot.transactions.none { it.categoryId.value == "other" })
                val byCat = snapshot.transactions.groupBy { it.categoryId.value }
                    .mapValues { (_, rows) -> rows.sumOf { it.spendingContribution().minorUnits } }
                assertEquals(
                    mapOf(
                        "home" to 39_053_369L,
                        "transport" to 27_804_977L,
                        "entertainment" to 25_989_932L,
                        "dining" to 14_481_829L,
                        "medical" to 14_303_608L,
                        "digital" to 3_431_689L,
                        "clothing" to 1_929_799L,
                    ),
                    byCat,
                )

                // Verify historical-month anchoring when opened on today's host date (2026-12-04 > 2026-03-20)
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val nowMs = Clock.System.now().toEpochMilliseconds()
                val computation = DomainDemoData.insightComputation(snapshot, today, nowMs)
                assertTrue(computation.feed.firstAnalysisEligible)
                val finSnapshot = requireNotNull(computation.feed.localFinanceSnapshot)
                assertEquals("2026 年 3 月", finSnapshot.referencePeriodLabel)
                assertEquals(7_232_117L, finSnapshot.currentMonthSpendMinor)
                assertEquals("Nueplex", finSnapshot.topMerchants.firstOrNull()?.merchantName)
                assertEquals(
                    listOf(10_496_877L, 9_895_189L, 9_976_652L, 10_579_334L, 9_760_364L, 7_232_117L),
                    finSnapshot.sixMonthTrend.map { it.spendMinor },
                )
                assertTrue(computation.feed.items.isNotEmpty(), "Expected deterministic insights on 5000-row dataset")

                val modelRoot = (
                    System.getProperty("hengji.testModelDir")?.takeIf { it.isNotBlank() }?.let(::File)
                        ?: File("../../third_party/ai/model/common/models/${BuiltInAiModelManifest.DIRECTORY_NAME}")
                    ).canonicalFile
                val request = requireNotNull(computation.modelRequest)
                if (modelRoot.isDirectory) {
                    BuiltInPersonalInsightModelProvider { modelRoot.absolutePath }.use { provider ->
                        val aiResult = PersonalInsightModelOrchestrator(provider).generate(
                            consent = InsightExplanationConsent(enabled = true, consentedAtEpochMillis = 0L),
                            request = request,
                        )
                        assertTrue(
                            aiResult is PersonalInsightGenerationResult.Generated,
                            "Expected Generated AI insight on 5000-row dataset, got $aiResult",
                        )
                        val record = aiResult.toPersonalAnalysisRecord(nowMs)
                        println("[FULL-BASELINE-AI] headline=${record.headline} | summary=${record.summary} | action=${record.actionLabel}")
                        assertTrue(record.headline.isNotBlank())
                        assertFalse((record.headline + record.summary + record.actionLabel).any(Char::isDigit))
                        gateway.saveInsightPreferences(
                            snapshot.insightPreferences.copy(
                                onboardingCompletedAtEpochMillis = 1L,
                                personalAiEnabled = true,
                                monthlyBudgetMinor = 10_000_000L,
                                personalAnalysisHistory = listOf(record),
                                updatedAtEpochMillis = nowMs,
                            ),
                        )
                    }
                }

                // Render and audit live Compose UI against all 5,000 rows (Overview jump, 5000-row ByAmount lazy sort, Insights)
                val uiProvider = if (modelRoot.isDirectory) {
                    BuiltInPersonalInsightModelProvider { modelRoot.absolutePath }
                } else {
                    null
                }
                try {
                    runComposeUiTest {
                        setContent {
                            CompositionLocalProvider(LocalDensity provides Density(0.8f, 1f)) {
                                Box(Modifier.fillMaxSize()) {
                                    HengjiApp(
                                        gateway = gateway,
                                        systemReduceMotion = true,
                                        personalInsightModelProvider = uiProvider,
                                    )
                                }
                            }
                        }
                        waitForIdle()
                        val loadDeadline = System.currentTimeMillis() + 10_000L
                        waitUntil(timeoutMillis = 10_000L) {
                            if (onAllNodes(hasText("看最近账单月")).fetchSemanticsNodes().size == 1) {
                                true
                            } else if (System.currentTimeMillis() >= loadDeadline) {
                                false
                            } else {
                                Thread.sleep(25)
                                false
                            }
                        }
                        onNodeWithText("看最近账单月").assertIsDisplayed().performClick()
                        waitForIdle()
                        onNodeWithText("2026 年 3 月 概览").assertIsDisplayed()
                        if (visualAuditDir != null) {
                            savePng(File(visualAuditDir, "real5000-overview-2026-03.png"))
                        }

                        onNode(hasText("账单") and hasClickAction()).performClick()
                        waitForIdle()
                        onNodeWithText("本机账本 · 5000 笔记录").assertIsDisplayed()
                        onNode(hasText("按金额") and hasClickAction()).performClick()
                        waitForIdle()
                        if (visualAuditDir != null) {
                            savePng(File(visualAuditDir, "real5000-ledger-by-amount.png"))
                        }

                        onNode(hasText("智能分析") and hasClickAction()).performClick()
                        waitForIdle()
                        onNodeWithText("最近账单月 · 2026 年 3 月").assertIsDisplayed()
                        if (visualAuditDir != null) {
                            savePng(File(visualAuditDir, "real5000-insights-ai.png"))
                        }
                    }
                } finally {
                    uiProvider?.close()
                }

                // Stage encrypted 5,000-row ledger for live Desktop 4 Hengji.exe verification if requested
                if (stageDesktop4Dir != null) {
                    if (stageDesktop4Dir.exists()) {
                        stageDesktop4Dir.deleteRecursively()
                    }
                    Files.walk(tempDir).use { stream ->
                        stream.forEach { source ->
                            val target = stageDesktop4Dir.toPath().resolve(tempDir.relativize(source))
                            if (Files.isDirectory(source)) {
                                Files.createDirectories(target)
                            } else {
                                Files.createDirectories(target.parent)
                                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
                            }
                        }
                    }
                }
            } else {
                // 4-month slice compatibility check (1,592 rows)
                assertEquals(40_211_539L, snapshot.transactions.sumOf { it.spendingContribution().minorUnits })
                assertTrue(snapshot.transactions.none { it.categoryId.value == "other" })
            }
        } finally {
            Files.walk(tempDir)
                .sorted(Comparator.reverseOrder())
                .forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun multiDeviceMatrixAdaptsAcrossIphoneSe16ProMaxLandscapeFoldableTabletAndSurfaceDuo() {
        val outputDir = (System.getProperty("hengji.visualAuditDir") ?: System.getenv("HENGJI_VISUAL_AUDIT_DIR"))
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.also { it.mkdirs() }

        data class DeviceSpec(
            val id: String,
            val widthDp: Int,
            val heightDp: Int,
            val densityScale: Float = 1f,
            val foldPosture: WindowFoldPosture? = null,
        )

        val specs = listOf(
            DeviceSpec("iphone-se-320x568", 320, 568),
            DeviceSpec("iphone-16-393x852", 393, 852, densityScale = 0.85f),
            DeviceSpec("iphone-16-promax-440x956", 440, 956, densityScale = 0.78f),
            DeviceSpec("iphone-16-landscape-852x393", 852, 393),
            DeviceSpec("huawei-purax-cover-340x340", 340, 340),
            DeviceSpec("huawei-purax-16x10-572x915", 572, 915, densityScale = 0.78f),
            DeviceSpec("galaxy-zfold-unfolded-673x841", 673, 841, densityScale = 0.85f),
            DeviceSpec("ipad-mini-768x1024", 768, 1024, densityScale = 0.72f),
            DeviceSpec("huawei-matext-trifold-1092x756", 1092, 756, densityScale = 0.85f),
            DeviceSpec(
                id = "surface-duo-spanned-1114x720",
                widthDp = 1114,
                heightDp = 720,
                densityScale = 0.85f,
                foldPosture = WindowFoldPosture(hingeLeft = 540.dp, hingeRight = 574.dp, isSeparating = true),
            ),
        )

        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val baseDemo = DomainDemoData.initialSnapshot
        val maxDemoDate = baseDemo.transactions.maxOf { it.bookedOn }
        val deltaDays = today.toEpochDays() - maxDemoDate.toEpochDays()
        val shiftedTransactions = baseDemo.transactions.map { tx ->
            tx.copy(bookedOn = tx.bookedOn.plus(DatePeriod(days = deltaDays.toInt())))
        }

        specs.forEach { spec ->
            runComposeUiTest {
                val seeded = baseDemo.copy(
                    transactions = shiftedTransactions,
                    insightPreferences = baseDemo.insightPreferences.copy(
                        onboardingCompletedAtEpochMillis = 1_700_000_000_000L,
                        monthlyBudgetMinor = 500_000L,
                    ),
                )
                val gateway = PreviewLedgerGateway(InMemoryLedgerRepository(seeded))
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(spec.densityScale, 1f)) {
                        Box(
                            Modifier.requiredSize(
                                spec.widthDp.dp,
                                spec.heightDp.dp,
                            ),
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                HengjiApp(
                                    gateway = gateway,
                                    foldPosture = spec.foldPosture,
                                    systemReduceMotion = true,
                                )
                            }
                        }
                    }
                }
                waitForIdle()
                onNodeWithText("这个月过得怎么样").assertIsDisplayed()
                onNodeWithContentDescription("记一笔").assertIsDisplayed()
                if (spec.foldPosture != null) {
                    onNodeWithText("双屏铰链防遮挡布局 · 本机加密留存").assertIsDisplayed()
                }
                if (outputDir != null) {
                    savePng(File(outputDir, "device-${spec.id}.png"))
                }
                onNode(hasText("账单") and hasClickAction()).performClick()
                waitForIdle()
                val verticalScroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
                onNode(verticalScroll).performScrollToNode(hasText("家居旗舰店"))
                onNodeWithText("家居旗舰店").assertIsDisplayed()
            }
        }
    }

    private suspend fun importCsvFileInto(
        gateway: com.hengji.app.application.AppLedgerGateway,
        csvFile: File,
    ): com.hengji.connectors.ImportPreview {
        val decoded = JvmCsvBytesDecoder.decodeWithChineseCsvFallback(
            displayName = csvFile.name,
            bytes = csvFile.readBytes(),
            format = ImportDocumentFormat.Csv,
            purpose = UserDocumentPurpose.TransactionImport,
        )
        val port = LocalImportFlowPort(
            ledger = gateway,
            picker = UserImportDocumentPicker { _, _ -> decoded },
        )
        val summary = requireNotNull(port.openSource(ImportSource.UserFile(ImportDocumentFormat.Csv)))
        val draft = ImportFlowReducer.reduce(
            ImportWizardState(activeRequestId = 1L),
            ImportFlowEvent.SourceLoaded(1L, summary),
        ).state.mapping
        val preview = port.preview(summary, requireNotNull(draft.toConnectorMapping()))
        val accepted = preview.candidates
            .filter { it.status == CandidateStatus.READY }
            .mapNotNullTo(mutableSetOf()) { it.transaction?.fingerprint }
        port.commitAtomically(ImportCommitSelection(summary, preview, accepted))
        return preview
    }

    private fun androidx.compose.ui.test.ComposeUiTest.savePng(file: File) {
        val bitmap = onRoot().captureToImage().asSkiaBitmap()
        val encoded = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)
            ?: error("Failed to encode PNG for ${file.name}")
        file.writeBytes(encoded.bytes)
    }

    private fun emptySnapshot(): LedgerSnapshot =
        DomainDemoData.initialSnapshot.copy(
            transactions = emptyList(),
            assets = emptyList(),
            usageEvents = emptyList(),
            maintenanceCosts = emptyList(),
            marketQuotes = emptyList(),
            importBatches = emptyList(),
            insightPreferences = InsightPreferenceRecord(onboardingCompletedAtEpochMillis = 1L),
        )
}
