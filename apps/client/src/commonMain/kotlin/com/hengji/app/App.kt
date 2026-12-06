package com.hengji.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hengji.app.application.AppLedgerGateway
import com.hengji.app.application.AppAppearanceMode
import com.hengji.app.application.AssetSaleTargetEditor
import com.hengji.app.application.DemoDataSeedPolicy
import com.hengji.app.application.InsightFeedbackReducer
import com.hengji.app.application.LocalImportFlowPort
import com.hengji.app.application.LocalCaptureLaunchRequest
import com.hengji.app.application.ManualMarketQuoteFactory
import com.hengji.app.application.PersistentAppLedgerGateway
import com.hengji.app.application.PendingTransactionUndo
import com.hengji.app.application.PreviewLedgerGateway
import com.hengji.app.application.TransactionDeletionCoordinator
import com.hengji.app.application.TransactionDeletionResult
import com.hengji.app.application.rememberImportFlowHost
import com.hengji.app.application.UnavailableUserImportDocumentPicker
import com.hengji.app.application.UnavailableUserLocalCapturePicker
import com.hengji.app.application.UserDocumentPurpose
import com.hengji.app.application.UserImportDocumentPicker
import com.hengji.app.application.UserLocalCapturePicker
import com.hengji.app.application.LedgerExportWriter
import com.hengji.app.application.LocalCategorySuggester
import com.hengji.app.application.MoneyInputSanitizer
import com.hengji.app.application.PreviewOnlyLedgerExportWriter
import com.hengji.app.application.QuickEntryRequest
import com.hengji.app.application.QuickEntryTextParser
import com.hengji.app.application.PriceNotificationControl
import com.hengji.app.application.shouldReduceMotion
import com.hengji.app.application.shouldDisplay
import com.hengji.app.importflow.ImportWizard
import com.hengji.app.importflow.ImportDocumentFormat
import com.hengji.app.importflow.ImportFlowEvent
import com.hengji.app.importflow.ImportSource
import com.hengji.app.importflow.LocalCaptureMode
import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.DomainDemoData
import com.hengji.app.model.HengjiCategories
import com.hengji.app.model.currencyDisplayPrefix
import com.hengji.app.model.formatMinorUnitsInput
import com.hengji.app.model.formatMoney
import com.hengji.app.model.parseMoneyToMinor
import com.hengji.app.model.withModelResult
import com.hengji.app.model.toGeneratedModelResult
import com.hengji.app.model.toPersonalAnalysisRecord
import com.hengji.app.navigation.AppDestination
import com.hengji.app.theme.HengjiTheme
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.ui.AdaptiveAppShell
import com.hengji.app.ui.WindowFoldPosture
import com.hengji.app.ui.screens.AssetsScreen
import com.hengji.app.ui.screens.InsightsScreen
import com.hengji.app.ui.screens.LedgerScreen
import com.hengji.app.ui.screens.OverviewScreen
import com.hengji.app.ui.screens.SettingsScreen
import com.hengji.app.ui.screens.FirstRunGuide
import com.hengji.data.InMemoryLedgerRepository
import com.hengji.data.InsightPreferenceRecord
import com.hengji.data.LedgerJsonExporter
import com.hengji.data.LedgerCsvExporter
import com.hengji.data.LedgerRepository
import com.hengji.data.LedgerSnapshot
import com.hengji.data.MAX_MONTHLY_BUDGET_MINOR
import com.hengji.data.PersistentLedgerRepository
import com.hengji.domain.AssetId
import com.hengji.domain.Asset
import com.hengji.domain.AssetStatus
import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.ItemCondition
import com.hengji.domain.MaintenanceCost
import com.hengji.domain.MaintenanceCostId
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import com.hengji.domain.TransactionSource
import com.hengji.domain.UsageEvent
import com.hengji.domain.UsageEventId
import com.hengji.insights.InsightFeedback
import com.hengji.insights.InsightExplanationConsent
import com.hengji.insights.PersonalInsightGenerationResult
import com.hengji.insights.PersonalInsightModelOrchestrator
import com.hengji.insights.PersonalInsightModelProvider
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.time.Clock

private const val PERSONAL_ANALYSIS_INTERVAL_MILLIS: Long = 30L * 24L * 60L * 60L * 1_000L

@Composable
fun HengjiApp() {
    val repository = remember { InMemoryLedgerRepository(DomainDemoData.initialSnapshot) }
    HengjiApp(repository)
}

/**
 * Application composition root. Platform entry points inject the durable repository here;
 * the no-argument overload remains an explicitly in-memory preview fallback.
 */
@Composable
fun HengjiApp(repository: LedgerRepository) {
    val gateway = remember(repository) { PreviewLedgerGateway(repository) }
    HengjiApp(
        gateway = gateway,
        userImportDocumentPicker = UnavailableUserImportDocumentPicker,
        ledgerExportWriter = PreviewOnlyLedgerExportWriter,
    )
}

/** Durable platform entry point. All Room access remains coroutine-first and off the UI blocking path. */
@Composable
fun HengjiApp(
    repository: PersistentLedgerRepository,
    userImportDocumentPicker: UserImportDocumentPicker = UnavailableUserImportDocumentPicker,
    userLocalCapturePicker: UserLocalCapturePicker = UnavailableUserLocalCapturePicker,
    ledgerExportWriter: LedgerExportWriter = PreviewOnlyLedgerExportWriter,
    seedDemoData: Boolean = false,
    quickEntryRequest: QuickEntryRequest? = null,
    localCaptureLaunchRequest: LocalCaptureLaunchRequest? = null,
    quickEntryShortcutStatus: String? = null,
    priceNotificationControl: PriceNotificationControl? = null,
    systemReduceMotion: Boolean = false,
    foldPosture: WindowFoldPosture? = null,
    personalInsightModelProvider: PersonalInsightModelProvider? = null,
) {
    val gateway = remember(repository) { PersistentAppLedgerGateway(repository) }
    HengjiApp(
        gateway,
        userImportDocumentPicker,
        userLocalCapturePicker,
        ledgerExportWriter,
        seedDemoData,
        quickEntryRequest,
        localCaptureLaunchRequest,
        quickEntryShortcutStatus,
        priceNotificationControl,
        systemReduceMotion = systemReduceMotion,
        foldPosture = foldPosture,
        personalInsightModelProvider = personalInsightModelProvider,
    )
}

@Composable
fun HengjiApp(
    gateway: AppLedgerGateway,
    userImportDocumentPicker: UserImportDocumentPicker = UnavailableUserImportDocumentPicker,
    userLocalCapturePicker: UserLocalCapturePicker = UnavailableUserLocalCapturePicker,
    ledgerExportWriter: LedgerExportWriter = PreviewOnlyLedgerExportWriter,
    seedDemoData: Boolean = false,
    quickEntryRequest: QuickEntryRequest? = null,
    localCaptureLaunchRequest: LocalCaptureLaunchRequest? = null,
    quickEntryShortcutStatus: String? = null,
    priceNotificationControl: PriceNotificationControl? = null,
    systemReduceMotion: Boolean = false,
    foldPosture: WindowFoldPosture? = null,
    personalInsightModelProvider: PersonalInsightModelProvider? = null,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.Overview) }
    var appearanceMode by rememberSaveable { mutableStateOf(AppAppearanceMode.SYSTEM) }
    var reduceMotionOverride by rememberSaveable { mutableStateOf(false) }
    var showAddTransaction by rememberSaveable { mutableStateOf(false) }
    var showMonthlyBudgetDialog by rememberSaveable { mutableStateOf(false) }
    var showAddAsset by rememberSaveable { mutableStateOf(false) }
    var manualQuoteAssetId by rememberSaveable { mutableStateOf<String?>(null) }
    var showImportWizard by rememberSaveable { mutableStateOf(false) }
    var showFirstRunGuideAgain by rememberSaveable { mutableStateOf(false) }
    var firstRunGuideDismissedThisSession by rememberSaveable { mutableStateOf(false) }
    var editingTransactionId by rememberSaveable { mutableStateOf<String?>(null) }
    var refundTargetTransaction by remember { mutableStateOf<DemoTransaction?>(null) }
    var editingAssetId by rememberSaveable { mutableStateOf<String?>(null) }
    var maintenanceAssetId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedAssetId by rememberSaveable { mutableStateOf<String?>(null) }
    var assetFocusNonce by remember { mutableStateOf(0) }
    var ledgerCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var ledgerSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var ledgerMonthFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var ledgerFilterNonce by remember { mutableStateOf(0) }
    var lastExportLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var actionToastMessage by remember { mutableStateOf<String?>(null) }
    var transactionPendingDeletionId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingTransactionUndo by remember { mutableStateOf<PendingTransactionUndo?>(null) }
    var exportPreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var dataActionStatus by remember { mutableStateOf<String?>(null) }
    var snapshot by remember(gateway) { mutableStateOf<LedgerSnapshot?>(null) }
    var storageBusy by remember { mutableStateOf(false) }
    var storageError by remember { mutableStateOf<String?>(null) }
    var insightFeedbackBusyKey by remember { mutableStateOf<String?>(null) }
    var insightFeedbackResetting by remember { mutableStateOf(false) }
    var insightFeedbackStatus by remember { mutableStateOf<String?>(null) }
    var insightModelResult by remember { mutableStateOf<PersonalInsightGenerationResult.Generated?>(null) }
    var insightModelBusy by remember { mutableStateOf(false) }
    var insightModelStatus by remember { mutableStateOf<String?>(null) }
    var lastSavedAnalysisCreatedAtMillis by remember { mutableStateOf<Long?>(null) }
    var lastSavedAnalysisElapsedLabel by remember { mutableStateOf<String?>(null) }
    var manualAnalysisNonce by remember { mutableStateOf(0) }
    var handledManualNonce by remember { mutableStateOf(0) }
    var quickEntryMerchant by rememberSaveable { mutableStateOf("") }
    var quickEntryAmountMinor by rememberSaveable { mutableStateOf<Long?>(null) }
    var quickEntryCategory by rememberSaveable { mutableStateOf("其他") }
    var quickEntryKind by remember { mutableStateOf(TransactionKind.EXPENSE) }
    var quickEntryNote by rememberSaveable { mutableStateOf("") }
    var quickEntryCurrencyCode by rememberSaveable { mutableStateOf("CNY") }
    var quickEntrySessionNonce by remember { mutableStateOf(0) }
    var quickEntryDisclosure by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val transactionDeletionCoordinator = remember(gateway) { TransactionDeletionCoordinator(gateway) }
    val importPort = remember(gateway, userImportDocumentPicker, userLocalCapturePicker) {
        LocalImportFlowPort(gateway, userImportDocumentPicker, userLocalCapturePicker)
    }
    val importHost = rememberImportFlowHost(importPort) {
        scope.launch {
            snapshot = gateway.snapshot()
        }
    }

    LaunchedEffect(localCaptureLaunchRequest?.sequence) {
        val request = localCaptureLaunchRequest ?: return@LaunchedEffect
        showAddTransaction = false
        showImportWizard = true
        importHost.dispatch(
            ImportFlowEvent.SourceChosen(ImportSource.LocalCapture(request.mode)),
        )
    }

    LaunchedEffect(gateway) {
        storageBusy = true
        try {
            var loaded = gateway.snapshot()
            if (DemoDataSeedPolicy.shouldSeed(seedDemoData, loaded)) {
                gateway.replaceWith(DomainDemoData.initialSnapshot)
                loaded = gateway.snapshot()
            }
            snapshot = loaded
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            storageError = "无法打开本机受保护账本；原有文件保持不变，请重试。"
        } finally {
            storageBusy = false
        }
    }

    LaunchedEffect(quickEntryRequest?.sequence) {
        val request = quickEntryRequest ?: return@LaunchedEffect
        if (request.sequence == 0L) return@LaunchedEffect
        quickEntryMerchant = request.merchant
        quickEntryAmountMinor = request.amountMinor
        quickEntryCategory = request.categoryLabel
        quickEntryKind = TransactionKind.EXPENSE
        quickEntryNote = ""
        quickEntryCurrencyCode = "CNY"
        quickEntrySessionNonce += 1
        quickEntryDisclosure = request.sourceDisclosure
        editingTransactionId = null
        showAddTransaction = true
    }

    LaunchedEffect(actionToastMessage) {
        val currentToast = actionToastMessage ?: return@LaunchedEffect
        delay(3_200L)
        if (actionToastMessage == currentToast) {
            actionToastMessage = null
        }
    }

    LaunchedEffect(pendingTransactionUndo) {
        val pending = pendingTransactionUndo ?: return@LaunchedEffect
        val remainingMillis =
            (pending.expiresAtEpochMillis - Clock.System.now().toEpochMilliseconds()).coerceAtLeast(0)
        delay(remainingMillis)
        if (pendingTransactionUndo == pending) {
            pendingTransactionUndo = null
        }
    }

    fun mutate(block: suspend () -> Unit) {
        if (storageBusy) return
        scope.launch {
            storageBusy = true
            storageError = null
            try {
                block()
                snapshot = gateway.snapshot()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                storageError = "本机账本操作未完成；本次更改没有确认写入，请重试。"
            } finally {
                storageBusy = false
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        if (storageBusy) return
        scope.launch {
            storageBusy = true
            storageError = null
            val deletedAtEpochMillis = Clock.System.now().toEpochMilliseconds()
            try {
                when (
                    val result = transactionDeletionCoordinator.delete(
                        transactionId = TransactionId(transactionId),
                        nowEpochMillis = deletedAtEpochMillis,
                    )
                ) {
                    is TransactionDeletionResult.Deleted -> {
                        snapshot = gateway.snapshot()
                        transactionPendingDeletionId = null
                        pendingTransactionUndo = result.pendingUndo
                    }
                    TransactionDeletionResult.Rejected -> {
                        transactionPendingDeletionId = null
                        storageError = "这笔消费已有退款记录关联，请先删除对应的退款记录后再删原账单（若记录已不在账本，请刷新后重试）。"
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                transactionPendingDeletionId = null
                storageError = "这笔消费已有退款记录关联，请先删除对应的退款记录后再删原账单。"
            } finally {
                storageBusy = false
            }
        }
    }

    fun undoTransactionDeletion(pending: PendingTransactionUndo) {
        if (storageBusy) return
        scope.launch {
            storageBusy = true
            storageError = null
            try {
                val restored = transactionDeletionCoordinator.undo(
                    pending = pending,
                    nowEpochMillis = Clock.System.now().toEpochMilliseconds(),
                )
                pendingTransactionUndo = null
                if (restored) {
                    snapshot = gateway.snapshot()
                } else {
                    storageError = "撤销失败：账单已再次变化或撤销窗口已过期。"
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                pendingTransactionUndo = null
                storageError = "撤销失败：账单已再次变化或撤销窗口已过期。"
            } finally {
                storageBusy = false
            }
        }
    }

    fun updateInsightPreferences(
        busyKey: String?,
        resetting: Boolean,
        successMessage: String,
        transform: (InsightPreferenceRecord) -> InsightPreferenceRecord,
    ) {
        if (storageBusy) return
        scope.launch {
            storageBusy = true
            storageError = null
            insightFeedbackStatus = null
            insightFeedbackBusyKey = busyKey
            insightFeedbackResetting = resetting
            try {
                val latest = gateway.snapshot().insightPreferences
                gateway.saveInsightPreferences(transform(latest))
                snapshot = gateway.snapshot()
                insightFeedbackStatus = successMessage
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                storageError = "建议反馈未能保存到本机；原账本保持不变。"
            } finally {
                insightFeedbackBusyKey = null
                insightFeedbackResetting = false
                storageBusy = false
            }
        }
    }

    val currentSnapshot = snapshot
    val today = remember(currentSnapshot) { currentLocalDate() }
    val nowEpochMillis = remember(currentSnapshot) { Clock.System.now().toEpochMilliseconds() }
    val darkTheme = appearanceMode.resolve(isSystemInDarkTheme())
    val reduceMotion = shouldReduceMotion(
        systemRequestsReduction = systemReduceMotion,
        userRequestsAdditionalReduction = reduceMotionOverride,
    )

    if (currentSnapshot == null) {
        HengjiTheme(darkTheme = darkTheme) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            storageError?.let { message ->
                AlertDialog(
                    onDismissRequest = { storageError = null },
                    title = { Text("无法打开本机账本") },
                    text = { Text(message) },
                    confirmButton = { TextButton(onClick = { storageError = null }) { Text("知道了") } },
                )
            }
        }
        return
    }

    val transactions = remember(currentSnapshot, today) { DomainDemoData.transactions(currentSnapshot, today) }
    val assets = remember(currentSnapshot, today) { DomainDemoData.assets(currentSnapshot, today) }
    val insightComputation = remember(currentSnapshot, today, nowEpochMillis) {
        DomainDemoData.insightComputation(currentSnapshot, today, nowEpochMillis)
    }
    val localInsightFeed = insightComputation.feed
    val insightModelRequest = insightComputation.modelRequest
    val personalAiEnabled = currentSnapshot.insightPreferences.personalAiEnabled
    val recentEntryPresets = remember(currentSnapshot.transactions) {
        currentSnapshot.transactions
            .asSequence()
            .filter { !it.isDeleted && it.kind != TransactionKind.REFUND && it.merchant != null }
            .sortedByDescending { it.bookedOn }
            .distinctBy { "${it.kind}:${it.merchant?.normalizedName}" }
            .take(5)
            .map { transaction ->
                QuickEntryPreset(
                    merchant = requireNotNull(transaction.merchant).displayName,
                    category = categoryLabelForId(transaction.categoryId.value),
                    amountMinor = transaction.amount.minorUnits,
                    kind = transaction.kind,
                    currencyCode = transaction.amount.currency.value,
                )
            }
            .toList()
    }
    val savedAnalysis = currentSnapshot.insightPreferences.personalAnalysisHistory.lastOrNull()
    val insightModelConsent = InsightExplanationConsent(
        enabled = personalAiEnabled,
        consentedAtEpochMillis = if (personalAiEnabled) savedAnalysis?.createdAtEpochMillis ?: 0L else null,
    )
    LaunchedEffect(
        insightModelRequest,
        personalAiEnabled,
        personalInsightModelProvider,
        savedAnalysis?.createdAtEpochMillis,
        manualAnalysisNonce,
    ) {
        if (!insightModelConsent.enabled) {
            insightModelResult = null
            insightModelStatus = "智能分析已关闭；不会加载模型，记账和账单仍可正常使用。"
            insightModelBusy = false
            return@LaunchedEffect
        }
        val request = insightModelRequest
        if (request == null) {
            insightModelResult = null
            insightModelStatus = if (localInsightFeed.firstAnalysisEligible) {
                "这期没有足够可靠的重点，恒迹不会为了显得聪明而编造结论。"
            } else {
                "再积累 ${localInsightFeed.daysUntilFirstAnalysis} 天左右的消费记录，就会生成第一次专属分析。"
            }
            insightModelBusy = false
            return@LaunchedEffect
        }
        val manualRequested = manualAnalysisNonce > handledManualNonce
        handledManualNonce = manualAnalysisNonce
        val analysisDue = manualRequested ||
            savedAnalysis == null ||
            nowEpochMillis - savedAnalysis.createdAtEpochMillis >= PERSONAL_ANALYSIS_INTERVAL_MILLIS
        if (!analysisDue) {
            val savedJustNow = savedAnalysis.createdAtEpochMillis == lastSavedAnalysisCreatedAtMillis &&
                lastSavedAnalysisElapsedLabel != null
            if (!savedJustNow) {
                insightModelResult = null
            }
            insightModelStatus = if (savedJustNow) {
                "专属分析已保存在本机（耗时 $lastSavedAnalysisElapsedLabel 秒）；以后会结合新记录和你的反馈继续学习。"
            } else {
                "已显示最近一次专属分析；满一个月后会结合新记录和反馈再次分析，也可随时手动重新分析。"
            }
            return@LaunchedEffect
        }
        insightModelResult = null
        insightModelBusy = true
        val startedAtMillis = Clock.System.now().toEpochMilliseconds()
        val result = PersonalInsightModelOrchestrator(personalInsightModelProvider).generate(
            consent = insightModelConsent,
            request = request,
        )
        val elapsedMillis = (Clock.System.now().toEpochMilliseconds() - startedAtMillis).coerceAtLeast(1L)
        val elapsedLabel = formatSecondsTenths(elapsedMillis)
        when (result) {
            is PersonalInsightGenerationResult.Generated -> {
                val createdAt = Clock.System.now().toEpochMilliseconds()
                val previousSavedAt = lastSavedAnalysisCreatedAtMillis
                val previousElapsed = lastSavedAnalysisElapsedLabel
                try {
                    val latestPreferences = gateway.snapshot().insightPreferences
                    if (!latestPreferences.personalAiEnabled) {
                        insightModelResult = null
                        insightModelStatus = "智能分析已关闭；不会加载模型，记账和账单仍可正常使用。"
                    } else {
                        val history = (
                            latestPreferences.personalAnalysisHistory +
                                result.toPersonalAnalysisRecord(createdAt)
                            ).takeLast(12)
                        insightModelResult = result
                        lastSavedAnalysisCreatedAtMillis = createdAt
                        lastSavedAnalysisElapsedLabel = elapsedLabel
                        insightModelStatus = "专属分析已保存在本机（耗时 $elapsedLabel 秒）；以后会结合新记录和你的反馈继续学习。"
                        gateway.saveInsightPreferences(
                            latestPreferences.copy(
                                updatedAtEpochMillis = createdAt,
                                personalAnalysisHistory = history,
                            ),
                        )
                        snapshot = gateway.snapshot()
                    }
                } catch (error: CancellationException) {
                    lastSavedAnalysisCreatedAtMillis = previousSavedAt
                    lastSavedAnalysisElapsedLabel = previousElapsed
                    throw error
                } catch (_: Exception) {
                    lastSavedAnalysisCreatedAtMillis = previousSavedAt
                    lastSavedAnalysisElapsedLabel = previousElapsed
                    insightModelStatus = "分析已生成（耗时 $elapsedLabel 秒），但没有成功保存；账本数据没有改变。"
                }
            }
            is PersonalInsightGenerationResult.LocalFallback -> {
                insightModelStatus = when (result.reason) {
                    "model-provider-unavailable" -> "内置模型不可用，已安全回退；请重新安装完整应用包。"
                    "model-provider-not-privacy-reviewed" -> "模型未通过隐私评审，本次不会生成智能建议。"
                    else -> "模型本次未通过本机校验（${result.reason}），已改为显示经过验证的普通建议。"
                }
            }
        }
        insightModelBusy = false
    }
    val displayedModelResult = if (personalAiEnabled) {
        insightModelResult ?: savedAnalysis?.toGeneratedModelResult()
    } else {
        null
    }
    val insightFeed = remember(localInsightFeed, displayedModelResult) {
        localInsightFeed.withModelResult(displayedModelResult)
    }
    val insights = insightFeed.items

    HengjiTheme(darkTheme = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                val effectiveWidth = maxWidth / fontScale
                val effectiveHeight = maxHeight / fontScale
                val validDualPane = foldPosture != null &&
                    foldPosture.isSeparating &&
                    foldPosture.hingeLeft >= 280.dp &&
                    (maxWidth - foldPosture.hingeRight) >= 280.dp
                val usesBottomDock = !validDualPane &&
                    !(effectiveHeight < 480.dp && effectiveWidth >= 480.dp) &&
                    effectiveWidth < 600.dp
                val overlayBottomPadding = if (usesBottomDock) 96.dp else HengjiSpacing.lg
                val overlayStartPadding = if (validDualPane) foldPosture.hingeRight + HengjiSpacing.md else HengjiSpacing.lg
                AdaptiveAppShell(
                    destination = destination,
                    paneTitle = if (showImportWizard) "导入账单" else destination.label,
                    onDestinationChange = {
                        showImportWizard = false
                        destination = it
                    },
                    onAddTransaction = { showAddTransaction = true },
                    allowPageSwipe = !showImportWizard,
                    reduceMotion = reduceMotion,
                    foldPosture = foldPosture,
                ) { page ->
                    if (showImportWizard) {
                        ImportWizard(
                            state = importHost.state,
                            onEvent = importHost.dispatch,
                            localCaptureAvailable = userLocalCapturePicker.isAvailable,
                            reduceMotion = reduceMotion,
                        )
                    } else when (page) {
                    AppDestination.Overview -> OverviewScreen(
                        transactions = transactions,
                        assets = assets,
                        insights = insights,
                        asOf = today,
                        onAddTransaction = { showAddTransaction = true },
                        onOpenImport = { showImportWizard = true },
                        onOpenLedger = { destination = AppDestination.Ledger },
                        onOpenInsights = { destination = AppDestination.Insights },
                        onEditTransaction = { editingTransactionId = it },
                        onOpenAssets = { destination = AppDestination.Assets },
                        onLoadDemoLedger = {
                            mutate {
                                val completedAt = currentSnapshot.insightPreferences.onboardingCompletedAtEpochMillis
                                    ?: Clock.System.now().toEpochMilliseconds()
                                val baseDemo = DomainDemoData.initialSnapshot
                                val latestDemoDate = baseDemo.transactions.maxOfOrNull { it.bookedOn } ?: today
                                val shiftDays = today.toEpochDays() - latestDemoDate.toEpochDays()
                                val shiftedDemoTransactions = baseDemo.transactions.map { tx ->
                                    tx.copy(
                                        bookedOn = LocalDate.fromEpochDays(tx.bookedOn.toEpochDays() + shiftDays),
                                    )
                                }
                                val demoSnapshot = baseDemo.copy(
                                    transactions = shiftedDemoTransactions,
                                    insightPreferences = baseDemo.insightPreferences.copy(
                                        onboardingCompletedAtEpochMillis = completedAt,
                                    ),
                                )
                                gateway.replaceWith(demoSnapshot)
                                actionToastMessage = "已载入演示账本，可随时在设置中清除"
                            }
                        },
                        reduceMotion = reduceMotion,
                        onSelectCategory = { category, monthKey ->
                            ledgerCategoryFilter = category
                            ledgerSearchQuery = null
                            ledgerMonthFilter = monthKey
                            ledgerFilterNonce += 1
                            destination = AppDestination.Ledger
                        },
                        monthlyBudgetMinor = currentSnapshot.insightPreferences.monthlyBudgetMinor,
                        onEditMonthlyBudget = { showMonthlyBudgetDialog = true },
                    )
                    AppDestination.Ledger -> LedgerScreen(
                        transactions = transactions,
                        onAddTransaction = { showAddTransaction = true },
                        onEditTransaction = { editingTransactionId = it },
                        onDeleteTransaction = { transactionPendingDeletionId = it },
                        onCreateLinkedRefund = { refundTargetTransaction = it },
                        onOpenImport = { showImportWizard = true },
                        initialCategoryFilter = ledgerCategoryFilter,
                        initialSearchQuery = ledgerSearchQuery,
                        initialMonthFilter = ledgerMonthFilter,
                        filterNonce = ledgerFilterNonce,
                    )
                    AppDestination.Assets -> AssetsScreen(
                        assets = assets,
                        onAddAsset = { showAddAsset = true },
                        onEditAsset = { editingAssetId = it },
                        onAddMaintenanceCost = { maintenanceAssetId = it },
                        onAddManualQuote = { manualQuoteAssetId = it },
                        onSaleTargetChange = { assetId, targetPriceMinor ->
                            mutate {
                                val asset = currentSnapshot.assets.firstOrNull { it.id.value == assetId }
                                    ?: return@mutate
                                gateway.upsertAsset(
                                    if (targetPriceMinor == null) {
                                        AssetSaleTargetEditor.clear(asset)
                                    } else {
                                        AssetSaleTargetEditor.set(asset, targetPriceMinor)
                                    },
                                )
                            }
                        },
                        onRecordUsage = { assetId ->
                            mutate {
                                gateway.addUsageEvent(
                                    UsageEvent(
                                        id = UsageEventId(generateLocalId("local-usage", currentSnapshot.revision)),
                                        assetId = AssetId(assetId),
                                        occurredOn = currentLocalDate(),
                                    ),
                                )
                            }
                        },
                        focusedAssetId = focusedAssetId,
                        focusNonce = assetFocusNonce,
                    )
                    AppDestination.Insights -> InsightsScreen(
                        feed = insightFeed,
                        busyDeduplicationKey = insightFeedbackBusyKey,
                        isResetting = insightFeedbackResetting,
                        reduceMotion = reduceMotion,
                        statusMessage = insightFeedbackStatus,
                        modelAvailable = personalInsightModelProvider != null,
                        modelConsentEnabled = insightModelConsent.enabled,
                        modelBusy = insightModelBusy,
                        modelStatusMessage = insightModelStatus,
                        onTriggerAnalysis = {
                            if (!insightModelBusy && insightModelConsent.enabled && localInsightFeed.firstAnalysisEligible) {
                                manualAnalysisNonce += 1
                            }
                        },
                        onExecuteAction = { insight ->
                            when (insight.actionCode) {
                                "asset.review_sale", "asset.add_usage_or_plan" -> {
                                    val targetId = insight.actionTargetId
                                    if (!targetId.isNullOrBlank()) {
                                        focusedAssetId = targetId
                                        assetFocusNonce += 1
                                    }
                                    destination = AppDestination.Assets
                                }
                                "transactions.filter_category" -> {
                                    ledgerCategoryFilter = HengjiCategories.labelForId(insight.actionTargetId.orEmpty())
                                    ledgerSearchQuery = null
                                    ledgerMonthFilter = null
                                    ledgerFilterNonce += 1
                                    destination = AppDestination.Ledger
                                }
                                "transactions.filter_merchant" -> {
                                    ledgerCategoryFilter = null
                                    ledgerSearchQuery = insight.actionTargetId
                                    ledgerMonthFilter = null
                                    ledgerFilterNonce += 1
                                    destination = AppDestination.Ledger
                                }
                                "subscription.confirm" -> {
                                    ledgerCategoryFilter = null
                                    ledgerSearchQuery = insight.actionTargetId
                                        ?.substringBefore(":")
                                        ?.takeIf { it.isNotBlank() }
                                    ledgerMonthFilter = null
                                    ledgerFilterNonce += 1
                                    destination = AppDestination.Ledger
                                }
                                "transaction.review" -> {
                                    val txId = insight.actionTargetId
                                    if (!txId.isNullOrBlank() &&
                                        currentSnapshot.transactions.any { !it.isDeleted && it.id.value == txId }
                                    ) {
                                        editingTransactionId = txId
                                    } else {
                                        destination = AppDestination.Ledger
                                    }
                                }
                                "budget.review" -> {
                                    showMonthlyBudgetDialog = true
                                }
                                else -> {
                                    destination = AppDestination.Ledger
                                }
                            }
                        },
                        onInspectMerchant = { merchant ->
                            ledgerCategoryFilter = null
                            ledgerSearchQuery = merchant
                            ledgerMonthFilter = null
                            ledgerFilterNonce += 1
                            destination = AppDestination.Ledger
                        },
                        onModelConsentChange = { enabled ->
                            if (!enabled) {
                                insightModelResult = null
                            }
                            val updatedAt = Clock.System.now().toEpochMilliseconds()
                            updateInsightPreferences(
                                busyKey = null,
                                resetting = false,
                                successMessage = if (enabled) {
                                    "智能分析已开启，所有推理只在本机进行"
                                } else {
                                    "智能分析已关闭，模型不会再运行"
                                },
                            ) { latest ->
                                latest.copy(
                                    personalAiEnabled = enabled,
                                    updatedAtEpochMillis = updatedAt,
                                )
                            }
                        },
                        onFeedback = { deduplicationKey, feedback ->
                            val updatedAt = Clock.System.now().toEpochMilliseconds()
                            val targetInsightType = insights.first { it.deduplicationKey == deduplicationKey }.type
                            val message = when (feedback) {
                                InsightFeedback.ADOPTED -> "已采纳建议，反馈已保存到本机"
                                InsightFeedback.SNOOZED -> "已稍后 7 天，届时建议会重新出现"
                                InsightFeedback.IGNORED -> "已忽略建议，可通过“恢复默认”找回"
                                InsightFeedback.NEW -> error("NEW is not a user feedback action")
                            }
                            updateInsightPreferences(
                                busyKey = deduplicationKey,
                                resetting = false,
                                successMessage = message,
                            ) { latest ->
                                InsightFeedbackReducer.apply(
                                    current = latest,
                                    deduplicationKey = deduplicationKey,
                                    insightType = targetInsightType,
                                    feedback = feedback,
                                    nowEpochMillis = updatedAt,
                                )
                            }
                        },
                        onResetFeedback = {
                            val updatedAt = Clock.System.now().toEpochMilliseconds()
                            updateInsightPreferences(
                                busyKey = null,
                                resetting = true,
                                successMessage = "已恢复默认建议偏好",
                            ) { latest ->
                                InsightFeedbackReducer.reset(updatedAt).copy(
                                    personalAiEnabled = latest.personalAiEnabled,
                                    onboardingCompletedAtEpochMillis = latest.onboardingCompletedAtEpochMillis,
                                    monthlyBudgetMinor = latest.monthlyBudgetMinor,
                                    personalAnalysisHistory = latest.personalAnalysisHistory,
                                )
                            }
                        },
                    )
                    AppDestination.Settings -> SettingsScreen(
                        appearanceMode = appearanceMode,
                        onAppearanceModeChange = { appearanceMode = it },
                        reduceMotion = reduceMotionOverride,
                        systemReduceMotion = systemReduceMotion,
                        onReduceMotionChange = { reduceMotionOverride = it },
                        dataActionStatus = dataActionStatus,
                        onExportData = {
                            mutate {
                                val json = LedgerJsonExporter.export(gateway.snapshot(includeDeleted = true))
                                val location = ledgerExportWriter.save(
                                    suggestedFileName = "hengji-ledger-${today}.json",
                                    utf8Content = json,
                                    mediaType = "application/json",
                                )
                                lastExportLabel = "$today · JSON"
                                if (location == null) {
                                    exportPreview = "JSON 数据导出" to json
                                    dataActionStatus = "已生成当前账本的 JSON 导出内容"
                                } else {
                                    dataActionStatus = "账本已导出到 $location"
                                }
                            }
                        },
                        onExportCsv = {
                            mutate {
                                val csv = LedgerCsvExporter.export(gateway.snapshot(includeDeleted = true))
                                val location = ledgerExportWriter.save(
                                    suggestedFileName = "hengji-transactions-${today}.csv",
                                    utf8Content = csv,
                                    mediaType = "text/csv",
                                )
                                lastExportLabel = "$today · CSV"
                                if (location == null) {
                                    exportPreview = "CSV 账单导出" to csv
                                    dataActionStatus = "已生成当前账单的 CSV 导出内容"
                                } else {
                                    dataActionStatus = "账单已导出到 $location"
                                }
                            }
                        },
                        onRestoreData = {
                            mutate {
                                val picked = userImportDocumentPicker.pick(
                                    format = ImportDocumentFormat.Json,
                                    purpose = UserDocumentPurpose.LedgerRestore,
                                )
                                if (picked != null) {
                                    val restored = LedgerJsonExporter.restore(picked.content)
                                    gateway.replaceWith(restored)
                                    pendingTransactionUndo = null
                                    transactionPendingDeletionId = null
                                    dataActionStatus = "已从 ${picked.displayName} 恢复本机账本"
                                }
                            }
                        },
                        onClearData = { confirmClear = true },
                        onOpenImport = { showImportWizard = true },
                        onOpenFirstRunGuide = { showFirstRunGuideAgain = true },
                        importBatches = currentSnapshot.importBatches,
                        onRollbackImportBatch = { batchId ->
                            mutate {
                                val rollbackResult = gateway.rollbackImportBatch(
                                    batchId = batchId,
                                    rolledBackAtEpochMillis = Clock.System.now().toEpochMilliseconds(),
                                )
                                dataActionStatus = if (rollbackResult.alreadyRolledBack) {
                                    "该导入批次之前已撤销"
                                } else {
                                    "已撤销导入批次，移除 ${rollbackResult.removedTransactionIds.size} 笔记录"
                                }
                            }
                        },
                        transactionCount = transactions.size,
                        assetCount = assets.size,
                        quoteCount = currentSnapshot.marketQuotes.size,
                        lastExportLabel = lastExportLabel,
                        storageStatus = if (gateway is PersistentAppLedgerGateway) {
                            "认证加密账本已跨重启持久化 · 平台密钥保护"
                        } else {
                            "内存预览 · 关闭后不保留"
                        },
                        quickEntryShortcutStatus = quickEntryShortcutStatus,
                        localCaptureAvailable = userLocalCapturePicker.isAvailable,
                        priceNotificationControl = priceNotificationControl?.takeIf { control ->
                            control.shouldDisplay(
                                hasAuthorizedLiveQuotes =
                                    currentSnapshot.marketQuotes.any { quote -> quote.isLiveSource },
                            )
                        },
                    )
                    }
                }
                pendingTransactionUndo?.let { pending ->
                    Snackbar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = overlayStartPadding,
                                end = HengjiSpacing.lg,
                                bottom = overlayBottomPadding,
                            )
                            .semantics { liveRegion = LiveRegionMode.Assertive },
                        action = {
                            TextButton(onClick = { undoTransactionDeletion(pending) }) {
                                Text("撤销")
                            }
                        },
                    ) {
                        Text("这笔账已删除；8 秒内可撤销")
                    }
                }
                AnimatedVisibility(
                    visible = actionToastMessage != null && pendingTransactionUndo == null,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            start = overlayStartPadding,
                            end = HengjiSpacing.lg,
                            top = HengjiSpacing.md,
                        ),
                    enter = if (reduceMotion) fadeIn() else fadeIn() + slideInVertically { -it / 2 },
                    exit = if (reduceMotion) fadeOut() else fadeOut() + slideOutVertically { -it / 2 },
                ) {
                    actionToastMessage?.let { toastText ->
                        val tokens = HengjiTokens.colors
                        Surface(
                            shape = CircleShape,
                            color = tokens.jade,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shadowElevation = 4.dp,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Text(
                                text = toastText,
                                modifier = Modifier.padding(horizontal = HengjiSpacing.md, vertical = 10.dp),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        val editingTransaction = editingTransactionId?.let { id ->
            currentSnapshot.transactions.firstOrNull { it.id.value == id }
        }
        val editingHasLinkedRefund = editingTransaction != null && currentSnapshot.transactions.any {
            !it.isDeleted && it.originalTransactionId == editingTransaction.id
        }
        if (showAddTransaction || editingTransaction != null) {
            val activeCurrencyCode = editingTransaction?.amount?.currency?.value ?: quickEntryCurrencyCode
            AddTransactionDialog(
                title = if (editingTransaction == null) "记一笔" else "编辑这笔账",
                dialogKey = editingTransaction?.id?.value ?: "new-$quickEntrySessionNonce",
                initialMerchant = editingTransaction?.merchant?.displayName ?: quickEntryMerchant,
                initialAmount = editingTransaction?.let {
                    formatMinorUnitsInput(it.amount.minorUnits, it.amount.currency.value)
                } ?: quickEntryAmountMinor?.let { formatMinorUnitsInput(it, activeCurrencyCode) }.orEmpty(),
                initialCategory = editingTransaction?.categoryId?.value?.let(::categoryLabelForId)
                    ?: quickEntryCategory,
                initialKind = editingTransaction?.kind ?: quickEntryKind,
                initialBookedOn = editingTransaction?.bookedOn ?: today,
                initialNote = editingTransaction?.note ?: quickEntryNote,
                initialCurrencyCode = activeCurrencyCode,
                currencyEditable = editingTransaction == null ||
                    (editingTransaction.kind != TransactionKind.REFUND && !editingHasLinkedRefund),
                isNewEntry = editingTransaction == null,
                asOf = today,
                history = transactions,
                recentPresets = if (editingTransaction == null) recentEntryPresets else emptyList(),
                sourceDisclosure = if (editingTransaction == null) quickEntryDisclosure else null,
                localCaptureAvailable = editingTransaction == null && userLocalCapturePicker.isAvailable,
                onLongScreenshot = {
                    showAddTransaction = false
                    showImportWizard = true
                    importHost.dispatch(
                        ImportFlowEvent.SourceChosen(
                            ImportSource.LocalCapture(LocalCaptureMode.LongScreenshot),
                        ),
                    )
                },
                onOneClickCapture = {
                    showAddTransaction = false
                    showImportWizard = true
                    importHost.dispatch(
                        ImportFlowEvent.SourceChosen(
                            ImportSource.LocalCapture(LocalCaptureMode.ImageOrPdf),
                        ),
                    )
                },
                onDismiss = {
                    showAddTransaction = false
                    editingTransactionId = null
                    quickEntryMerchant = ""
                    quickEntryAmountMinor = null
                    quickEntryCategory = "其他"
                    quickEntryKind = TransactionKind.EXPENSE
                    quickEntryNote = ""
                    quickEntryCurrencyCode = "CNY"
                    quickEntryDisclosure = null
                },
                onDuplicateAsToday = { merchant, category, amountMinor, duplicatedKind, duplicatedNote, duplicatedCurrencyCode ->
                    editingTransactionId = null
                    quickEntryMerchant = merchant
                    quickEntryAmountMinor = amountMinor
                    quickEntryCategory = category
                    quickEntryKind = duplicatedKind
                    quickEntryNote = duplicatedNote
                    quickEntryCurrencyCode = duplicatedCurrencyCode
                    quickEntrySessionNonce += 1
                    quickEntryDisclosure = "已按原账单预填为今日新账单，请确认后保存"
                    showAddTransaction = true
                },
                onAdd = { merchant, category, amountMinor, kind, bookedOn, note, currencyCode, keepOpen ->
                    mutate {
                        val normalizedNote = note.trim().ifBlank { null }
                        val resolvedCurrency = CurrencyCode(currencyCode)
                        val updated = editingTransaction?.copy(
                            merchant = Merchant(merchant),
                            categoryId = CategoryId(categoryIdForLabel(category)),
                            amount = Money(
                                minorUnits = amountMinor,
                                currency = if (editingTransaction.kind == TransactionKind.REFUND || editingHasLinkedRefund) {
                                    editingTransaction.amount.currency
                                } else {
                                    resolvedCurrency
                                },
                            ),
                            kind = if (editingTransaction.kind == TransactionKind.REFUND) {
                                TransactionKind.REFUND
                            } else {
                                kind
                            },
                            bookedOn = bookedOn,
                            note = normalizedNote,
                        ) ?: Transaction(
                            id = TransactionId(generateLocalId("local", currentSnapshot.revision)),
                            kind = kind,
                            amount = Money(amountMinor, resolvedCurrency),
                            bookedOn = bookedOn,
                            categoryId = CategoryId(categoryIdForLabel(category)),
                            merchant = Merchant(merchant),
                            source = TransactionSource.MANUAL,
                            note = normalizedNote,
                        )
                        gateway.upsertTransaction(updated)
                        if (keepOpen) {
                            quickEntryMerchant = ""
                            quickEntryAmountMinor = null
                            quickEntryCategory = "其他"
                            quickEntryKind = TransactionKind.EXPENSE
                            quickEntryNote = ""
                            quickEntryCurrencyCode = "CNY"
                            quickEntryDisclosure = null
                            actionToastMessage = "已保存「$merchant」，可继续记下一笔"
                        } else {
                            showAddTransaction = false
                            editingTransactionId = null
                            quickEntryMerchant = ""
                            quickEntryAmountMinor = null
                            quickEntryCategory = "其他"
                            quickEntryKind = TransactionKind.EXPENSE
                            quickEntryNote = ""
                            quickEntryCurrencyCode = "CNY"
                            quickEntryDisclosure = null
                            destination = AppDestination.Ledger
                            actionToastMessage = if (editingTransaction == null) {
                                "已记录「$merchant」"
                            } else {
                                "已更新「$merchant」"
                            }
                        }
                    }
                },
            )
        }

        refundTargetTransaction?.let { original ->
            LinkedRefundDialog(
                original = original,
                asOf = today,
                onDismiss = { refundTargetTransaction = null },
                onSave = { refundMinor, bookedOn, note ->
                    mutate {
                        gateway.upsertTransaction(
                            Transaction(
                                id = TransactionId(generateLocalId("local-refund", currentSnapshot.revision)),
                                kind = TransactionKind.REFUND,
                                amount = Money(refundMinor, CurrencyCode(original.currencyCode)),
                                bookedOn = bookedOn,
                                categoryId = CategoryId(categoryIdForLabel(original.category)),
                                merchant = Merchant(original.merchant),
                                source = TransactionSource.MANUAL,
                                note = note.trim().ifBlank { null },
                                originalTransactionId = TransactionId(original.id),
                            ),
                        )
                        refundTargetTransaction = null
                        dataActionStatus = "已记录「${original.merchant}」关联退款"
                        actionToastMessage = "已记录「${original.merchant}」关联退款"
                    }
                },
            )
        }

        if (showMonthlyBudgetDialog) {
            MonthlyBudgetDialog(
                initialBudgetMinor = currentSnapshot.insightPreferences.monthlyBudgetMinor,
                onDismiss = { showMonthlyBudgetDialog = false },
                onSave = { budgetMinor ->
                    val updatedAt = Clock.System.now().toEpochMilliseconds()
                    showMonthlyBudgetDialog = false
                    updateInsightPreferences(
                        busyKey = null,
                        resetting = false,
                        successMessage = if (budgetMinor == null) "月预算已清除" else "月预算已保存到本机",
                    ) { latest ->
                        latest.copy(
                            monthlyBudgetMinor = budgetMinor,
                            updatedAtEpochMillis = updatedAt,
                        )
                    }
                    actionToastMessage = if (budgetMinor == null) "月预算已清除" else "月预算已更新"
                },
            )
        }

        val transactionPendingDeletion = transactionPendingDeletionId?.let { id ->
            currentSnapshot.transactions.firstOrNull { it.id.value == id && !it.isDeleted }
        }
        transactionPendingDeletion?.let { transaction ->
            AlertDialog(
                onDismissRequest = { transactionPendingDeletionId = null },
                title = { Text("删除这笔账？") },
                text = {
                    Text(
                        "“${transaction.merchant?.displayName ?: "未命名交易"}”将从账单、首页和智能分析中移除。" +
                            "删除成功后可在 8 秒内撤销；如记录已变化或存在关联退款，系统会拒绝删除。",
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = !storageBusy,
                        onClick = { deleteTransaction(transaction.id.value) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("确认删除")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { transactionPendingDeletionId = null }) {
                        Text("取消")
                    }
                },
            )
        }

        if (showAddAsset) {
            AddAssetDialog(
                asOf = today,
                onDismiss = { showAddAsset = false },
                onAdd = { name, category, purchaseMinor, estimatedMinor, purchasedOn, warrantyEndsOn, recordExpense ->
                    mutate {
                        val assetId = AssetId(generateLocalId("local-asset", currentSnapshot.revision))
                        val asset = Asset(
                            id = assetId,
                            name = name,
                            categoryId = CategoryId(categoryIdForLabel(category)),
                            purchasePrice = Money(purchaseMinor, CurrencyCode.CNY),
                            purchasedOn = purchasedOn,
                            warrantyEndsOn = warrantyEndsOn,
                            currentEstimatedValue = Money(estimatedMinor ?: purchaseMinor, CurrencyCode.CNY),
                        )
                        val transaction = if (recordExpense) {
                            Transaction(
                                id = TransactionId(generateLocalId("local-purchase", currentSnapshot.revision)),
                                kind = TransactionKind.EXPENSE,
                                amount = Money(purchaseMinor, CurrencyCode.CNY),
                                bookedOn = purchasedOn,
                                categoryId = CategoryId(categoryIdForLabel(category)),
                                merchant = Merchant(name),
                                source = TransactionSource.MANUAL,
                                assetId = assetId,
                            )
                        } else {
                            null
                        }
                        gateway.upsertAssetWithOptionalTransaction(asset, transaction)
                        showAddAsset = false
                        destination = AppDestination.Assets
                        actionToastMessage = "已添加物品「$name」"
                    }
                },
            )
        }

        editingAssetId?.let { targetId ->
            val asset = currentSnapshot.assets.firstOrNull { it.id.value == targetId }
            if (asset != null) {
                EditAssetDialog(
                    asset = asset,
                    onDismiss = { editingAssetId = null },
                    onSave = { name, category, status, warrantyEndsOn, estimatedMinor ->
                        mutate {
                            gateway.upsertAsset(
                                asset.copy(
                                    name = name,
                                    categoryId = CategoryId(categoryIdForLabel(category)),
                                    status = status,
                                    warrantyEndsOn = warrantyEndsOn,
                                    currentEstimatedValue = estimatedMinor?.let { Money(it, asset.purchasePrice.currency) },
                                ),
                            )
                            editingAssetId = null
                            dataActionStatus = "已更新「$name」的持有状态与保修信息"
                            actionToastMessage = "已更新「$name」"
                        }
                    },
                )
            }
        }

        maintenanceAssetId?.let { targetId ->
            val asset = currentSnapshot.assets.firstOrNull { it.id.value == targetId }
            if (asset != null) {
                AddMaintenanceCostDialog(
                    asset = asset,
                    asOf = today,
                    onDismiss = { maintenanceAssetId = null },
                    onSave = { amountMinor, occurredOn, description ->
                        mutate {
                            gateway.addMaintenanceCost(
                                MaintenanceCost(
                                    id = MaintenanceCostId(generateLocalId("local-maint", currentSnapshot.revision)),
                                    assetId = asset.id,
                                    amount = Money(amountMinor, asset.purchasePrice.currency),
                                    occurredOn = occurredOn,
                                    description = description.trim().ifBlank { null },
                                ),
                            )
                            maintenanceAssetId = null
                            dataActionStatus = "已记录「${asset.name}」的维护/配件支出"
                            actionToastMessage = "已记录「${asset.name}」维护支出"
                        }
                    },
                )
            }
        }

        manualQuoteAssetId?.let { assetIdValue ->
            val asset = currentSnapshot.assets.firstOrNull { it.id.value == assetIdValue }
            if (asset != null) {
                AddManualQuoteDialog(
                    assetName = asset.name,
                    currency = asset.purchasePrice.currency,
                    onDismiss = { manualQuoteAssetId = null },
                    onAdd = { specification, condition, priceMinor, shippingMinor ->
                        mutate {
                            gateway.addMarketQuote(
                                ManualMarketQuoteFactory.create(
                                    id = generateLocalId("manual-quote", currentSnapshot.revision),
                                    assetId = AssetId(assetIdValue),
                                    specification = specification,
                                    condition = condition,
                                    priceMinor = priceMinor,
                                    shippingMinor = shippingMinor,
                                    collectedOn = today,
                                    asOf = today,
                                    currency = asset.purchasePrice.currency,
                                ),
                            )
                            manualQuoteAssetId = null
                            destination = AppDestination.Assets
                            actionToastMessage = "已保存「${asset.name}」手工报价"
                        }
                    },
                )
            }
        }

        exportPreview?.let { (title, content) ->
            AlertDialog(
                onDismissRequest = { exportPreview = null },
                title = { Text(title) },
                text = {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            if (title.startsWith("CSV")) {
                                "这是账单表格内容；金额使用整数最小单位。为审计与恢复，软删除记录及删除时间也会导出，日常界面仍会隐藏这些记录。"
                            } else {
                                "这是完整的本机账本备份内容，可用于恢复当前数据；其中包含用于审计与恢复的软删除记录。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.foundation.layout.Box(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        ) {
                            Text(content, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { exportPreview = null }) { Text("完成") }
                },
            )
        }

        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("清除所有本机数据？") },
                text = { Text("此操作会删除账单、物品、使用记录和本机估值。建议先导出；清除后不可撤销。") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            mutate {
                                gateway.clear()
                                pendingTransactionUndo = null
                                transactionPendingDeletionId = null
                                confirmClear = false
                                dataActionStatus = "本机账本已清除"
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) { Text("确认清除") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmClear = false }) { Text("取消") }
                },
            )
        }

        val shouldShowFirstRunGuide = showFirstRunGuideAgain ||
            (currentSnapshot.insightPreferences.onboardingCompletedAtEpochMillis == null &&
                !firstRunGuideDismissedThisSession)
        if (shouldShowFirstRunGuide) {
            fun finishFirstRunGuide() {
                showFirstRunGuideAgain = false
                firstRunGuideDismissedThisSession = true
                val completedAt = Clock.System.now().toEpochMilliseconds()
                updateInsightPreferences(
                    busyKey = null,
                    resetting = false,
                    successMessage = "使用教程已完成，可在设置里重新打开",
                ) { latest ->
                    latest.copy(
                        onboardingCompletedAtEpochMillis = completedAt,
                        updatedAtEpochMillis = completedAt,
                    )
                }
            }
            FirstRunGuide(
                onFinished = ::finishFirstRunGuide,
                onTryAddTransaction = { showAddTransaction = true },
                onTryImport = { showImportWizard = true },
            )
        }

        storageError?.let { message ->
            AlertDialog(
                onDismissRequest = { storageError = null },
                title = { Text("本机操作未完成") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = { storageError = null }) { Text("知道了") } },
            )
        }
    }
}

private fun currentLocalDate(): LocalDate =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTransactionDialog(
    title: String,
    dialogKey: String,
    initialMerchant: String,
    initialAmount: String,
    initialCategory: String,
    initialKind: TransactionKind,
    initialBookedOn: LocalDate,
    initialNote: String = "",
    initialCurrencyCode: String = "CNY",
    currencyEditable: Boolean = true,
    isNewEntry: Boolean = true,
    asOf: LocalDate,
    history: List<DemoTransaction> = emptyList(),
    recentPresets: List<QuickEntryPreset> = emptyList(),
    sourceDisclosure: String? = null,
    localCaptureAvailable: Boolean = false,
    onLongScreenshot: () -> Unit = {},
    onOneClickCapture: () -> Unit = {},
    onDuplicateAsToday: (
        merchant: String,
        category: String,
        amountMinor: Long,
        kind: TransactionKind,
        note: String,
        currencyCode: String,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onDismiss: () -> Unit,
    onAdd: (
        merchant: String,
        category: String,
        amountMinor: Long,
        kind: TransactionKind,
        bookedOn: LocalDate,
        note: String,
        currencyCode: String,
        keepOpen: Boolean,
    ) -> Unit,
) {
    var quickLine by remember(dialogKey) { mutableStateOf("") }
    var quickParseFeedback by remember(dialogKey) { mutableStateOf<String?>(null) }
    var merchant by remember(dialogKey, initialMerchant) { mutableStateOf(initialMerchant) }
    var amount by remember(dialogKey, initialAmount) { mutableStateOf(initialAmount) }
    var category by remember(dialogKey, initialCategory) { mutableStateOf(initialCategory) }
    var categoryManuallyPicked by remember(dialogKey, initialCategory) { mutableStateOf(!isNewEntry) }
    var autoCategoryApplied by remember(dialogKey) { mutableStateOf(false) }
    var kind by remember(dialogKey, initialKind) { mutableStateOf(initialKind) }
    var bookedOnInput by remember(dialogKey, initialBookedOn) { mutableStateOf(initialBookedOn.toString()) }
    var note by remember(dialogKey, initialNote) { mutableStateOf(initialNote) }
    var currencyCode by remember(dialogKey, initialCurrencyCode) { mutableStateOf(initialCurrencyCode) }
    val currencyScale = remember(currencyCode) {
        if (currencyCode.length == 3 && currencyCode.all { it in 'A'..'Z' }) {
            CurrencyCode(currencyCode).minorUnitScale()
        } else {
            2
        }
    }
    val categoryIndex = remember(history) { LocalCategorySuggester.buildIndex(history) }
    val amountMinor = parseMoneyToMinor(amount, currencyCode)
    val amountError = amount.isNotEmpty() && (amountMinor == null || amountMinor <= 0)
    val bookedOn = runCatching { LocalDate.parse(bookedOnInput) }.getOrNull()
    val dateError = bookedOnInput.isNotEmpty() && (bookedOn == null || bookedOn > asOf)
    val valid = merchant.isNotBlank() && amountMinor != null && amountMinor > 0 && bookedOn != null && bookedOn <= asOf
    val yesterday = LocalDate.fromEpochDays(asOf.toEpochDays() - 1)
    val dayBeforeYesterday = LocalDate.fromEpochDays(asOf.toEpochDays() - 2)

    fun applyQuickParse() {
        val parsed = QuickEntryTextParser.parse(quickLine, asOf, history, categoryIndex, currencyCode)
        if (parsed == null) {
            quickParseFeedback = "请输入包含商户或金额的短句"
        } else {
            if (parsed.merchant.isNotBlank()) merchant = parsed.merchant
            parsed.amountMinor?.let { amount = formatMinorUnitsInput(it, currencyCode) }
            bookedOnInput = parsed.bookedOn.toString()
            kind = parsed.kind
            category = parsed.categoryLabel
            categoryManuallyPicked = false
            autoCategoryApplied = parsed.categoryLabel != "其他"
            quickParseFeedback = "已预填：${parsed.categoryLabel} · ${parsed.bookedOn}"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HengjiTokens.colors.cardSurface,
        title = { Text(title) },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "无需登录，仅写入本机账本，不会上传。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sourceDisclosure?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (isNewEntry) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = quickLine,
                            onValueChange = { quickLine = it.take(120) },
                            modifier = Modifier.weight(1f),
                            label = { Text("一句话快记（如：昨天 瑞幸咖啡 19.9）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { applyQuickParse() }),
                        )
                        FilledTonalButton(
                            onClick = ::applyQuickParse,
                            enabled = quickLine.isNotBlank(),
                        ) {
                            Text("解析预填")
                        }
                    }
                    quickParseFeedback?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (initialKind == TransactionKind.REFUND && !isNewEntry) {
                    Text(
                        "退款记录 · 类型保持不变",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            TransactionKind.EXPENSE to "支出",
                            TransactionKind.INCOME to "收入",
                            TransactionKind.REFUND to "退款",
                        ).forEach { item ->
                            FilterChip(
                                selected = kind == item.first,
                                onClick = { kind = item.first },
                                label = { Text(item.second) },
                            )
                        }
                    }
                }
                if (localCaptureAvailable) {
                    Text(
                        "不想手填？",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FilledTonalButton(
                        onClick = onLongScreenshot,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("识别长截图（可提取多笔）")
                    }
                    OutlinedButton(
                        onClick = onOneClickCapture,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("一键读取图片或 PDF")
                    }
                    Text(
                        "只读取你主动选择的文件，识别后先预览，不会直接入账。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { updated ->
                        merchant = updated
                        if (isNewEntry && !categoryManuallyPicked) {
                            val suggested = categoryIndex.suggest(updated)
                            if (suggested != "其他" || updated.isBlank()) {
                                category = suggested
                                autoCategoryApplied = suggested != "其他" && updated.isNotBlank()
                            } else {
                                autoCategoryApplied = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("商户或用途（必填）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = MoneyInputSanitizer.sanitize(it, maxDecimals = currencyScale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("金额（必填）") },
                    prefix = { Text(currencyDisplayPrefix(currencyCode)) },
                    singleLine = true,
                    isError = amountError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = {
                        if (amountError) {
                            Text(
                                if (amountMinor == null) {
                                    if (currencyScale == 0) "请输入整数金额" else "请输入最多 $currencyScale 位小数"
                                } else {
                                    "金额必须大于 0"
                                },
                            )
                        } else if (currencyCode != "CNY") {
                            Text("外币记录会保留原币种，不参与人民币预算与月统计折算")
                        }
                    },
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HengjiCategories.labels.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = {
                                category = item
                                categoryManuallyPicked = true
                                autoCategoryApplied = false
                            },
                            label = { Text(item) },
                        )
                    }
                }
                if (autoCategoryApplied && !categoryManuallyPicked) {
                    Text(
                        "已按习惯自动归类为「$category」，可随时点选修改",
                        style = MaterialTheme.typography.bodySmall,
                        color = HengjiTokens.colors.jade,
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = bookedOn == asOf,
                        onClick = { bookedOnInput = asOf.toString() },
                        label = { Text("今天") },
                    )
                    FilterChip(
                        selected = bookedOn == yesterday,
                        onClick = { bookedOnInput = yesterday.toString() },
                        label = { Text("昨天") },
                    )
                    FilterChip(
                        selected = bookedOn == dayBeforeYesterday,
                        onClick = { bookedOnInput = dayBeforeYesterday.toString() },
                        label = { Text("前天") },
                    )
                }
                OutlinedTextField(
                    value = bookedOnInput,
                    onValueChange = { value ->
                        bookedOnInput = value.filter { it.isDigit() || it == '-' }.take(10)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("日期（YYYY-MM-DD）") },
                    singleLine = true,
                    isError = dateError,
                    supportingText = {
                        if (dateError) {
                            Text(if (bookedOn == null) "请输入有效日期" else "不能记录未来账单")
                        }
                    },
                )
                if (currencyEditable) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("CNY", "USD", "EUR", "GBP", "JPY").forEach { code ->
                            FilterChip(
                                selected = currencyCode == code,
                                onClick = {
                                    currencyCode = code
                                    amount = MoneyInputSanitizer.sanitize(
                                        amount,
                                        maxDecimals = CurrencyCode(code).minorUnitScale(),
                                    )
                                },
                                label = { Text(code) },
                            )
                        }
                    }
                }
                if (recentPresets.isNotEmpty()) {
                    Text("最近常用", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recentPresets.forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    merchant = preset.merchant
                                    currencyCode = preset.currencyCode
                                    amount = formatMinorUnitsInput(preset.amountMinor, preset.currencyCode)
                                    category = preset.category
                                    kind = preset.kind
                                    categoryManuallyPicked = true
                                    autoCategoryApplied = false
                                },
                                label = {
                                    Text(
                                        "${preset.merchant} · ${formatMoney(preset.amountMinor, currencyCode = preset.currencyCode)}",
                                    )
                                },
                            )
                        }
                    }
                    Text(
                        "快捷项只会预填，仍需确认后保存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                if (!isNewEntry && valid) {
                    OutlinedButton(
                        onClick = {
                            onDuplicateAsToday(
                                merchant.trim(),
                                category,
                                amountMinor,
                                kind,
                                note,
                                currencyCode,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("复制为今日新账单")
                    }
                } else if (!valid) {
                    val hint = when {
                        merchant.isBlank() && (amountMinor == null || amountMinor <= 0) -> "还差一步：填写商户和大于 0 的金额即可保存"
                        merchant.isBlank() -> "还差一步：填写商户或用途即可保存"
                        amountMinor == null || amountMinor <= 0 -> "还差一步：填写大于 0 的金额即可保存"
                        else -> "请修正日期（不能晚于今天）"
                    }
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isNewEntry) {
                    TextButton(
                        onClick = {
                            val savedMerchant = merchant.trim()
                            onAdd(
                                savedMerchant,
                                category,
                                amountMinor ?: 0L,
                                kind,
                                requireNotNull(bookedOn),
                                note,
                                currencyCode,
                                true,
                            )
                            merchant = ""
                            amount = ""
                            note = ""
                            quickLine = ""
                            categoryManuallyPicked = false
                            autoCategoryApplied = false
                            quickParseFeedback = "已保存「$savedMerchant」，可继续记下一笔"
                        },
                        enabled = valid,
                    ) {
                        Text("保存并再记一笔")
                    }
                }
                TextButton(
                    onClick = {
                        onAdd(
                            merchant.trim(),
                            category,
                            amountMinor ?: 0L,
                            kind,
                            requireNotNull(bookedOn),
                            note,
                            currencyCode,
                            false,
                        )
                    },
                    enabled = valid,
                ) {
                    Text("保存")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun LinkedRefundDialog(
    original: DemoTransaction,
    asOf: LocalDate,
    onDismiss: () -> Unit,
    onSave: (refundMinor: Long, bookedOn: LocalDate, note: String) -> Unit,
) {
    val refundScale = remember(original.currencyCode) {
        CurrencyCode(original.currencyCode).minorUnitScale()
    }
    var refundAmount by remember(original.id) {
        mutableStateOf(formatMinorUnitsInput(original.amountMinor, original.currencyCode))
    }
    var bookedOnInput by remember(original.id) { mutableStateOf(asOf.toString()) }
    var note by remember(original.id) { mutableStateOf("退款：${original.merchant}") }
    val refundMinor = parseMoneyToMinor(refundAmount, original.currencyCode)
    val amountError = refundAmount.isNotEmpty() &&
        (refundMinor == null || refundMinor !in 1..original.amountMinor)
    val bookedOn = runCatching { LocalDate.parse(bookedOnInput) }.getOrNull()
    val dateError = bookedOnInput.isNotEmpty() &&
        (bookedOn == null || bookedOn > asOf || bookedOn < original.bookedOn)
    val valid = refundMinor != null &&
        refundMinor in 1..original.amountMinor &&
        bookedOn != null &&
        bookedOn in original.bookedOn..asOf

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("关联退款") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "原消费：${original.merchant} · ${formatMoney(original.amountMinor, currencyCode = original.currencyCode)}（${original.bookedOn}）。退款会按原消费分类与日期扣减净支出。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = refundAmount,
                    onValueChange = { refundAmount = MoneyInputSanitizer.sanitize(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("退款金额") },
                    prefix = { Text(currencyDisplayPrefix(original.currencyCode)) },
                    singleLine = true,
                    isError = amountError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = {
                        if (amountError) {
                            Text("退款金额须大于 0 且不超过原金额 ${formatMoney(original.amountMinor, currencyCode = original.currencyCode)}")
                        }
                    },
                )
                OutlinedTextField(
                    value = bookedOnInput,
                    onValueChange = { valStr -> bookedOnInput = valStr.filter { it.isDigit() || it == '-' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("退款入账日期（YYYY-MM-DD）") },
                    singleLine = true,
                    isError = dateError,
                    supportingText = {
                        if (dateError) Text("日期须在 ${original.bookedOn} 与 $asOf 之间")
                    },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注（可选）") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(requireNotNull(refundMinor), requireNotNull(bookedOn), note) },
                enabled = valid,
            ) { Text("保存退款") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private data class QuickEntryPreset(
    val merchant: String,
    val category: String,
    val amountMinor: Long,
    val kind: TransactionKind,
    val currencyCode: String = "CNY",
)

@Composable
private fun MonthlyBudgetDialog(
    initialBudgetMinor: Long?,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit,
) {
    var amount by remember(initialBudgetMinor) {
        mutableStateOf(initialBudgetMinor?.let { formatMinorUnitsInput(it, "CNY") }.orEmpty())
    }
    val amountMinor = parseMoneyToMinor(amount)
    val amountError = amount.isNotEmpty() &&
        (amountMinor == null || amountMinor !in 1..MAX_MONTHLY_BUDGET_MINOR)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialBudgetMinor == null) "设置月预算" else "修改月预算") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
                Text(
                    "预算只保存在本机，用于计算本月可用额度和消费节奏。退款会从支出中扣除。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = MoneyInputSanitizer.sanitize(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("每月预算") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    isError = amountError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    supportingText = {
                        if (amountError) Text("请输入大于 0 的有效金额")
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(amountMinor) },
                enabled = amountMinor != null && amountMinor in 1..MAX_MONTHLY_BUDGET_MINOR,
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (initialBudgetMinor != null) {
                    TextButton(onClick = { onSave(null) }) {
                        Text("清除预算", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun AddAssetDialog(
    asOf: LocalDate,
    onDismiss: () -> Unit,
    onAdd: (
        name: String,
        category: String,
        purchaseMinor: Long,
        estimatedMinor: Long?,
        purchasedOn: LocalDate,
        warrantyEndsOn: LocalDate?,
        recordExpense: Boolean,
    ) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("数码") }
    var purchaseAmount by remember { mutableStateOf("") }
    var estimatedAmount by remember { mutableStateOf("") }
    var purchasedOnInput by remember { mutableStateOf(asOf.toString()) }
    var warrantyEndsOnInput by remember { mutableStateOf("") }
    var recordExpense by remember { mutableStateOf(true) }
    val purchaseMinor = parseMoneyToMinor(purchaseAmount)
    val estimatedMinor = if (estimatedAmount.isBlank()) null else parseMoneyToMinor(estimatedAmount)
    val purchasedOn = runCatching { LocalDate.parse(purchasedOnInput) }.getOrNull()
    val warrantyEndsOn = if (warrantyEndsOnInput.isBlank()) null else runCatching { LocalDate.parse(warrantyEndsOnInput) }.getOrNull()
    val purchaseError = purchaseAmount.isNotEmpty() && (purchaseMinor == null || purchaseMinor <= 0)
    val estimatedError = estimatedAmount.isNotEmpty() && (estimatedMinor == null || estimatedMinor < 0)
    val purchaseDateError = purchasedOnInput.isNotEmpty() && (purchasedOn == null || purchasedOn > asOf)
    val warrantyDateError = warrantyEndsOnInput.isNotEmpty() &&
        (warrantyEndsOn == null || (purchasedOn != null && warrantyEndsOn < purchasedOn))
    val valid = name.isNotBlank() &&
        purchaseMinor != null && purchaseMinor > 0 &&
        (estimatedAmount.isBlank() || estimatedMinor != null && estimatedMinor >= 0) &&
        purchasedOn != null && purchasedOn <= asOf &&
        (warrantyEndsOnInput.isBlank() || (warrantyEndsOn != null && warrantyEndsOn >= purchasedOn))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增物品") },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "购买价用于计算日均拥有成本；当前估值为空时先按购买价记录，后续可用手工或授权报价更新。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("产品名称（必填）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HengjiCategories.labels.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item) },
                        )
                    }
                }
                OutlinedTextField(
                    value = purchaseAmount,
                    onValueChange = { purchaseAmount = MoneyInputSanitizer.sanitize(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("购买价格（必填）") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    isError = purchaseError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = {
                        if (purchaseError) {
                            Text(if (purchaseMinor == null) "请输入最多两位小数" else "购买价格必须大于 0")
                        }
                    },
                )
                OutlinedTextField(
                    value = estimatedAmount,
                    onValueChange = { estimatedAmount = MoneyInputSanitizer.sanitize(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("当前手工估值（可选）") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    isError = estimatedError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = {
                        if (estimatedError) {
                            Text(if (estimatedMinor == null) "请输入最多两位小数" else "估值不能小于 0")
                        }
                    },
                )
                OutlinedTextField(
                    value = purchasedOnInput,
                    onValueChange = { valStr -> purchasedOnInput = valStr.filter { it.isDigit() || it == '-' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("购买日期（YYYY-MM-DD）") },
                    singleLine = true,
                    isError = purchaseDateError,
                    supportingText = { if (purchaseDateError) Text("请输入不晚于今天的日期") },
                )
                OutlinedTextField(
                    value = warrantyEndsOnInput,
                    onValueChange = { valStr -> warrantyEndsOnInput = valStr.filter { it.isDigit() || it == '-' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("保修到期日（可选 YYYY-MM-DD）") },
                    singleLine = true,
                    isError = warrantyDateError,
                    supportingText = { if (warrantyDateError) Text("保修日期需不早于购买日") },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = recordExpense,
                            role = Role.Switch,
                            onValueChange = { recordExpense = it },
                        ),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("同时记入消费账单", style = MaterialTheme.typography.titleMedium)
                        Text("可在账单页继续编辑商户和分类", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = recordExpense, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(
                        name.trim(),
                        category,
                        purchaseMinor ?: 0L,
                        estimatedMinor,
                        requireNotNull(purchasedOn),
                        warrantyEndsOn,
                        recordExpense,
                    )
                },
                enabled = valid,
            ) { Text("保存物品") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun EditAssetDialog(
    asset: Asset,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        category: String,
        status: AssetStatus,
        warrantyEndsOn: LocalDate?,
        estimatedMinor: Long?,
    ) -> Unit,
) {
    val assetCurrencyCode = asset.purchasePrice.currency.value
    val assetScale = remember(assetCurrencyCode) { asset.purchasePrice.currency.minorUnitScale() }
    var name by remember(asset.id) { mutableStateOf(asset.name) }
    var category by remember(asset.id) { mutableStateOf(categoryLabelForId(asset.categoryId.value)) }
    var status by remember(asset.id) { mutableStateOf(asset.status) }
    var warrantyInput by remember(asset.id) { mutableStateOf(asset.warrantyEndsOn?.toString().orEmpty()) }
    var estimatedInput by remember(asset.id) {
        mutableStateOf(
            asset.currentEstimatedValue?.minorUnits?.let { formatMinorUnitsInput(it, assetCurrencyCode) }.orEmpty(),
        )
    }
    val estimatedMinor = if (estimatedInput.isBlank()) null else parseMoneyToMinor(estimatedInput, assetCurrencyCode)
    val estimatedError = estimatedInput.isNotEmpty() && (estimatedMinor == null || estimatedMinor < 0)
    val warrantyEndsOn = if (warrantyInput.isBlank()) null else runCatching { LocalDate.parse(warrantyInput) }.getOrNull()
    val warrantyError = warrantyInput.isNotEmpty() && (warrantyEndsOn == null || warrantyEndsOn < asset.purchasedOn)
    val valid = name.isNotBlank() &&
        (estimatedInput.isBlank() || estimatedMinor != null && estimatedMinor >= 0) &&
        (warrantyInput.isBlank() || (warrantyEndsOn != null && warrantyEndsOn >= asset.purchasedOn))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑物品与保修") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("物品名称（必填）") },
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        AssetStatus.ACTIVE to "使用中",
                        AssetStatus.STORED to "闲置中",
                        AssetStatus.SOLD to "已出售",
                        AssetStatus.DISPOSED to "已处置",
                    ).forEach { (itemStatus, label) ->
                        FilterChip(
                            selected = status == itemStatus,
                            onClick = { status = itemStatus },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HengjiCategories.labels.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item) },
                        )
                    }
                }
                OutlinedTextField(
                    value = warrantyInput,
                    onValueChange = { valStr -> warrantyInput = valStr.filter { it.isDigit() || it == '-' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("保修到期日（可选 YYYY-MM-DD）") },
                    singleLine = true,
                    isError = warrantyError,
                    supportingText = { if (warrantyError) Text("需不早于购买日期 ${asset.purchasedOn}") },
                )
                OutlinedTextField(
                    value = estimatedInput,
                    onValueChange = { estimatedInput = MoneyInputSanitizer.sanitize(it, maxDecimals = assetScale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("当前手工估值（可选）") },
                    prefix = { Text(currencyDisplayPrefix(assetCurrencyCode)) },
                    singleLine = true,
                    isError = estimatedError,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim(), category, status, warrantyEndsOn, estimatedMinor) },
                enabled = valid,
            ) { Text("保存修改") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AddMaintenanceCostDialog(
    asset: Asset,
    asOf: LocalDate,
    onDismiss: () -> Unit,
    onSave: (amountMinor: Long, occurredOn: LocalDate, description: String) -> Unit,
) {
    val assetCurrencyCode = asset.purchasePrice.currency.value
    val assetScale = remember(assetCurrencyCode) { asset.purchasePrice.currency.minorUnitScale() }
    var amountInput by remember(asset.id) { mutableStateOf("") }
    var dateInput by remember(asset.id) { mutableStateOf(asOf.toString()) }
    var description by remember(asset.id) { mutableStateOf("") }
    val amountMinor = parseMoneyToMinor(amountInput, assetCurrencyCode)
    val amountError = amountInput.isNotEmpty() && (amountMinor == null || amountMinor <= 0)
    val occurredOn = runCatching { LocalDate.parse(dateInput) }.getOrNull()
    val dateError = dateInput.isNotEmpty() && (occurredOn == null || occurredOn > asOf)
    val valid = amountMinor != null && amountMinor > 0 && occurredOn != null && occurredOn <= asOf

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记录维护/配件费") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "为「${asset.name}」记入贴膜、电池、维修或配件费用，将计入物品总投入与日均成本。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = MoneyInputSanitizer.sanitize(it, maxDecimals = assetScale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("花费金额（必填）") },
                    prefix = { Text(currencyDisplayPrefix(assetCurrencyCode)) },
                    singleLine = true,
                    isError = amountError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                )
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { valStr -> dateInput = valStr.filter { it.isDigit() || it == '-' }.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("发生日期（YYYY-MM-DD）") },
                    singleLine = true,
                    isError = dateError,
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(200) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("维护内容（如：更换电池）") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(requireNotNull(amountMinor), requireNotNull(occurredOn), description) },
                enabled = valid,
            ) { Text("保存费用") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AddManualQuoteDialog(
    assetName: String,
    currency: CurrencyCode,
    onDismiss: () -> Unit,
    onAdd: (specification: String, condition: ItemCondition, priceMinor: Long, shippingMinor: Long) -> Unit,
) {
    val quoteScale = remember(currency) { currency.minorUnitScale() }
    var specification by remember(assetName) { mutableStateOf(assetName) }
    var condition by remember { mutableStateOf(ItemCondition.GOOD) }
    var priceAmount by remember { mutableStateOf("") }
    var shippingAmount by remember { mutableStateOf("") }
    val priceMinor = parseMoneyToMinor(priceAmount, currency.value)
    val shippingMinor = if (shippingAmount.isBlank()) 0L else parseMoneyToMinor(shippingAmount, currency.value)
    val priceError = priceAmount.isNotEmpty() && (priceMinor == null || priceMinor <= 0)
    val shippingError = shippingAmount.isNotEmpty() && (shippingMinor == null || shippingMinor < 0)
    val valid = specification.isNotBlank() &&
        specification.length <= 120 &&
        priceMinor != null &&
        priceMinor > 0 &&
        shippingMinor != null &&
        shippingMinor >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加手工二手报价") },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "报价仅写入本机，用于更新区间、残值和相关建议；不会访问二手平台，也不会标记为实时行情。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = specification,
                    onValueChange = { specification = it.take(120) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("规格说明（必填）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    supportingText = { Text("${specification.length}/120") },
                )
                Text("成色", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        ItemCondition.NEW to "全新",
                        ItemCondition.LIKE_NEW to "近新",
                        ItemCondition.GOOD to "良好",
                        ItemCondition.FAIR to "一般",
                        ItemCondition.POOR to "较差",
                    ).forEach { (item, label) ->
                        FilterChip(
                            selected = condition == item,
                            onClick = { condition = item },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = priceAmount,
                    onValueChange = { priceAmount = MoneyInputSanitizer.sanitize(it, maxDecimals = quoteScale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("标价（${currency.value}，必填）") },
                    prefix = { Text(currencyDisplayPrefix(currency.value)) },
                    singleLine = true,
                    isError = priceError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    supportingText = {
                        if (priceError) {
                            Text(if (priceMinor == null) "请输入有效金额" else "标价必须大于 0")
                        }
                    },
                )
                OutlinedTextField(
                    value = shippingAmount,
                    onValueChange = { shippingAmount = MoneyInputSanitizer.sanitize(it, maxDecimals = quoteScale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("预计运费（${currency.value}，可选）") },
                    prefix = { Text(currencyDisplayPrefix(currency.value)) },
                    singleLine = true,
                    isError = shippingError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    supportingText = {
                        if (shippingError) {
                            Text(if (shippingMinor == null) "请输入最多两位小数" else "运费不能小于 0")
                        } else {
                            Text("估值使用标价与运费之和")
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(
                        specification.trim(),
                        condition,
                        priceMinor ?: 0L,
                        shippingMinor ?: 0L,
                    )
                },
                enabled = valid,
            ) { Text("保存报价") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun categoryIdForLabel(label: String): String = HengjiCategories.idForLabel(label)

private fun categoryLabelForId(id: String): String = HengjiCategories.labelForId(id)

private fun generateLocalId(prefix: String, revision: Long): String =
    "$prefix-${Clock.System.now().toEpochMilliseconds()}-${revision + 1}"

private fun formatSecondsTenths(elapsedMillis: Long): String {
    val tenths = ((elapsedMillis + 50L) / 100L).coerceAtLeast(1L)
    return "${tenths / 10}.${tenths % 10}"
}
