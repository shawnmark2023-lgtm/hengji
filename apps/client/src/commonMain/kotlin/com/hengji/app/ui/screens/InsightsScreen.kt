package com.hengji.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hengji.app.model.DemoInsight
import com.hengji.app.model.DetectedSubscriptionItem
import com.hengji.app.model.InsightPriority
import com.hengji.app.model.LocalFinanceSnapshot
import com.hengji.app.model.PersonalInsightFeed
import com.hengji.app.model.formatMoney
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.tabular
import com.hengji.app.ui.components.HengjiHeroCard
import com.hengji.app.ui.components.HengjiInsetPanel
import com.hengji.app.ui.components.ScreenHeader
import com.hengji.app.ui.components.SectionCard
import com.hengji.app.ui.components.SixMonthCashflowChart
import com.hengji.app.ui.components.StatusPill
import com.hengji.domain.ExactMath
import com.hengji.insights.InsightFeedback
import com.hengji.insights.InsightLearningStage

@Composable
fun InsightsScreen(
    feed: PersonalInsightFeed,
    busyDeduplicationKey: String?,
    isResetting: Boolean,
    reduceMotion: Boolean = false,
    statusMessage: String?,
    modelAvailable: Boolean = false,
    modelConsentEnabled: Boolean = false,
    modelBusy: Boolean = false,
    modelStatusMessage: String? = null,
    onModelConsentChange: (Boolean) -> Unit = {},
    onTriggerAnalysis: () -> Unit = {},
    onExecuteAction: (DemoInsight) -> Unit = {},
    onInspectMerchant: (String) -> Unit = {},
    onFeedback: (deduplicationKey: String, feedback: InsightFeedback) -> Unit,
    onResetFeedback: () -> Unit,
) {
    val totalImpact = feed.items.sumOf { it.impactMinor }
    val interactionLocked = busyDeduplicationKey != null || isResetting
    var showResetConfirmation by rememberSaveable { mutableStateOf(false) }
    val tokens = HengjiTokens.colors

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val sidePadding = if (maxWidth < 420.dp) HengjiSpacing.md else HengjiSpacing.lg
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = sidePadding,
            top = HengjiSpacing.lg,
            end = sidePadding,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
    ) {
        item {
            ScreenHeader(
                eyebrow = "数据只留在你的设备",
                title = "智能分析",
                supporting = "消费记录覆盖三个月后，内置模型会做第一次专属分析；以后结合新记录和你的反馈继续学习。",
                action = {
                    TextButton(
                        onClick = { showResetConfirmation = true },
                        enabled = !interactionLocked,
                    ) {
                        if (isResetting && !reduceMotion) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(HengjiSpacing.xs))
                        }
                        Text(if (isResetting) "正在清除…" else "清除学习记录")
                    }
                },
            )
        }

        item { LearningProfilePanel(feed) }

        item {
            ModelEnhancementPanel(
                available = modelAvailable,
                consentEnabled = modelConsentEnabled,
                busy = modelBusy,
                statusMessage = modelStatusMessage,
                reduceMotion = reduceMotion,
                firstAnalysisEligible = feed.firstAnalysisEligible,
                daysUntilFirstAnalysis = feed.daysUntilFirstAnalysis,
                onConsentChange = onModelConsentChange,
                onTriggerAnalysis = onTriggerAnalysis,
            )
        }

        feed.localFinanceSnapshot?.let { snapshotMetrics ->
            item {
                LocalSnapshotPanel(
                    metrics = snapshotMetrics,
                    reduceMotion = reduceMotion,
                    onInspectMerchant = onInspectMerchant,
                )
            }
        }

        if (feed.detectedSubscriptions.isNotEmpty()) {
            item {
                SubscriptionTrackerPanel(
                    items = feed.detectedSubscriptions,
                    onInspectMerchant = onInspectMerchant,
                )
            }
        }

        statusMessage?.let { message ->
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.jadeTint,
                    border = BorderStroke(1.dp, tokens.jade.copy(alpha = 0.24f)),
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = HengjiSpacing.md, vertical = HengjiSpacing.sm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.onJadeTint,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = HengjiSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "这次最值得注意",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${feed.items.size} 条 · 潜在影响 ${formatMoney(totalImpact)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill("按和你的关系排序", containerColor = tokens.jadeTint, contentColor = tokens.jade)
            }
        }

        if (feed.items.isEmpty()) {
            item { EmptyInsightState(feed) }
        } else {
            itemsIndexed(
                items = feed.items,
                key = { _, insight -> insight.deduplicationKey },
            ) { index, insight ->
                InsightPanel(
                    index = index,
                    insight = insight,
                    busy = busyDeduplicationKey == insight.deduplicationKey,
                    interactionEnabled = !interactionLocked,
                    reduceMotion = reduceMotion,
                    onExecuteAction = { onExecuteAction(insight) },
                    onFeedback = { feedback -> onFeedback(insight.deduplicationKey, feedback) },
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = HengjiSpacing.xs),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(HengjiSpacing.xs))
                Text(
                    "智能分析只在本机运行，仅供你整理消费，不构成投资、借贷或税务建议。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    }

    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false },
            containerColor = tokens.cardSurface,
            title = { Text("清除智能学习记录？") },
            text = { Text("这会清除过去的专属分析和你的反馈，重新从账单学习；收入支出记录不会改变。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmation = false
                        onResetFeedback()
                    },
                ) {
                    Text("清除并恢复")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmation = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ModelEnhancementPanel(
    available: Boolean,
    consentEnabled: Boolean,
    busy: Boolean,
    statusMessage: String?,
    reduceMotion: Boolean,
    firstAnalysisEligible: Boolean,
    daysUntilFirstAnalysis: Int,
    onConsentChange: (Boolean) -> Unit,
    onTriggerAnalysis: () -> Unit,
) {
    val tokens = HengjiTokens.colors
    SectionCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = tokens.jadeTint,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (available) Icons.Outlined.AutoAwesome else Icons.Outlined.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = tokens.jade,
                            )
                        }
                    }
                    Spacer(Modifier.width(HengjiSpacing.sm))
                    Column {
                        Text("本机智能分析", style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                !available -> "完整模型没有安装，请重新安装应用"
                                consentEnabled -> "已开启 · 不联网 · 不上传账单"
                                else -> "已关闭 · 模型不会运行"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusPill(
                    text = if (consentEnabled && available) "本机运行中" else "隐私隔离",
                    containerColor = if (consentEnabled && available) tokens.jadeTint else tokens.elevatedSurface,
                    contentColor = if (consentEnabled && available) tokens.jade else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                if (firstAnalysisEligible) {
                    "已达到第一次分析条件。模型会读取本机汇总和过去反馈，原始账单不会离开设备。"
                } else {
                    "还差约 $daysUntilFirstAnalysis 天记录。三个月前只积累数据，不会提前给出不可靠结论。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (available) {
                FilledTonalButton(
                    onClick = { onConsentChange(!consentEnabled) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                ) {
                    if (busy && !reduceMotion) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(HengjiSpacing.xs))
                    }
                    Text(
                        when {
                            busy -> "正在本机分析…"
                            consentEnabled -> "关闭智能分析"
                            else -> "开启智能分析"
                        },
                    )
                }
                if (consentEnabled && firstAnalysisEligible) {
                    OutlinedButton(
                        onClick = onTriggerAnalysis,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) {
                        Text("立即重新分析")
                    }
                }
            }
            statusMessage?.let { message ->
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text(
                        text = message,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.jade,
                    )
                }
            }
        }
    }
}

@Composable
private fun LearningProfilePanel(feed: PersonalInsightFeed) {
    val tokens = HengjiTokens.colors
    val stageLabel = when (feed.learningStage) {
        InsightLearningStage.STARTING -> "正在积累记录"
        InsightLearningStage.LEARNING -> "开始了解你"
        InsightLearningStage.PERSONALIZED -> "越来越懂你"
        InsightLearningStage.ESTABLISHED -> "已形成长期习惯"
    }
    HengjiHeroCard(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        accentStripeColor = tokens.jade,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(tokens.jadeTint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = tokens.jade,
                    )
                }
                Spacer(Modifier.width(HengjiSpacing.sm))
                Column(Modifier.weight(1f)) {
                    Text("专属分析准备进度", style = MaterialTheme.typography.labelLarge, color = tokens.jade)
                    Text(stageLabel, style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    "${feed.learningPercent}%",
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    color = tokens.jade,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { feed.learningPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = tokens.jade,
                trackColor = tokens.insetWell,
            )
            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LearningStat("消费记录", "${feed.observedTransactionCount} 笔")
                    LearningStat("已记录", "${feed.observedDays} 天")
                    LearningStat("月份", "${feed.observedExpenseMonthCount} 个")
                }
            }
            Text(
                if (feed.firstAnalysisEligible) {
                    "已经可以生成专属分析。你点“有帮助”或“不适合我”，下次分析会记住。"
                } else {
                    "继续正常记账即可。覆盖至少三个月后，恒迹会自动做第一次专属分析。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LearningStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyInsightState(feed: PersonalInsightFeed) {
    SectionCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = HengjiSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = HengjiTokens.colors.jade,
            )
            Text(
                if (feed.firstAnalysisEligible) "这次没有需要特别提醒" else "先安心记满三个月",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (!feed.firstAnalysisEligible) {
                    "还差约 ${feed.daysUntilFirstAnalysis} 天。记录得越完整，第一次分析越像你。"
                } else {
                    "本期数据没有足够可靠的变化；恒迹不会为了显得聪明而编造建议。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InsightPanel(
    index: Int,
    insight: DemoInsight,
    busy: Boolean,
    interactionEnabled: Boolean,
    reduceMotion: Boolean,
    onExecuteAction: () -> Unit,
    onFeedback: (InsightFeedback) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val accent = when (insight.priority) {
        InsightPriority.High -> tokens.expenseInk
        InsightPriority.Medium -> tokens.jade
        InsightPriority.Low -> tokens.assetInk
    }
    val tint = when (insight.priority) {
        InsightPriority.High -> tokens.expenseTint
        InsightPriority.Medium -> tokens.jadeTint
        InsightPriority.Low -> tokens.assetTint
    }

    SectionCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = "建议 ${index + 1}",
                    containerColor = tint,
                    contentColor = accent,
                )
                Text(
                    text = "置信度 ${insight.confidence}%",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(insight.title, style = MaterialTheme.typography.titleLarge)
            Text(
                insight.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            insight.modelDisclosure?.let { disclosure ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = tokens.jade,
                    )
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text(
                        disclosure,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.jade,
                    )
                }
            }
            insight.personalizationReason?.let { reason ->
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("数据依据", style = MaterialTheme.typography.labelSmall, color = accent)
                    Text(
                        insight.evidence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { insight.confidence / 100f },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = accent,
                trackColor = tokens.insetWell,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("建议下一步", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(insight.action, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (insight.impactMinor > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("潜在影响", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(insight.impactMinor),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            FilledTonalButton(
                onClick = onExecuteAction,
                modifier = Modifier.fillMaxWidth(),
                enabled = interactionEnabled,
            ) {
                Text(insight.action)
            }
            if (busy) {
                Row(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!reduceMotion) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(HengjiSpacing.sm))
                    }
                    Text("正在保存到本机…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
            ) {
                Button(
                    onClick = { onFeedback(InsightFeedback.ADOPTED) },
                    modifier = Modifier.weight(1f),
                    enabled = interactionEnabled && insight.feedback != InsightFeedback.ADOPTED,
                ) {
                    Icon(Icons.Outlined.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("有帮助")
                }
                OutlinedButton(
                    onClick = { onFeedback(InsightFeedback.IGNORED) },
                    modifier = Modifier.weight(1f),
                    enabled = interactionEnabled && insight.feedback != InsightFeedback.IGNORED,
                ) {
                    Icon(Icons.Outlined.ThumbDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("不适合我")
                }
            }
            FilledTonalButton(
                onClick = { onFeedback(InsightFeedback.SNOOZED) },
                modifier = Modifier.fillMaxWidth(),
                enabled = interactionEnabled && insight.feedback != InsightFeedback.SNOOZED,
            ) {
                Text("7 天后再提醒")
            }
        }
    }
}

@Composable
private fun LocalSnapshotPanel(
    metrics: LocalFinanceSnapshot,
    reduceMotion: Boolean = false,
    onInspectMerchant: (String) -> Unit = {},
) {
    val tokens = HengjiTokens.colors
    SectionCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("账本实时统计（确定性计算）", style = MaterialTheme.typography.titleMedium)
                StatusPill(
                    text = metrics.referencePeriodLabel?.let { "最近账单月 · $it" } ?: "仅基于本机记录",
                    containerColor = tokens.jadeTint,
                    contentColor = tokens.jade,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
            ) {
                HengjiInsetPanel(Modifier.weight(1f)) {
                    Column {
                        Text(
                            if (metrics.referencePeriodLabel == null) "本月日均支出" else "当期日均支出",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            formatMoney(metrics.dailyAverageSpendMinor),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = tokens.expenseInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                HengjiInsetPanel(Modifier.weight(1f)) {
                    Column {
                        Text(
                            if (metrics.referencePeriodLabel == null) "本月结余率" else "当期结余率",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            metrics.savingsRateBasisPoints?.let { "${it / 100}%" } ?: "暂无收入基数",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = tokens.jade,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (metrics.sixMonthTrend.isNotEmpty()) {
                HorizontalDivider(color = tokens.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        metrics.referencePeriodLabel?.let { "截至 $it 近六个月净支出与收入" } ?: "近六个月净支出与收入",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "红柱支出 · 绿柱收入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SixMonthCashflowChart(points = metrics.sixMonthTrend, reduceMotion = reduceMotion)
                metrics.sixMonthTrend.takeLast(3).forEach { point ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(point.monthLabel, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "支出 ${formatMoney(point.spendMinor)} · 收入 ${formatMoney(point.incomeMinor)}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (metrics.topMerchants.isNotEmpty()) {
                HorizontalDivider(color = tokens.hairline)
                Text("高频消费商户", style = MaterialTheme.typography.labelLarge)
                val maxSpend = metrics.topMerchants.maxOf { it.netSpendMinor }.coerceAtLeast(1L)
                metrics.topMerchants.take(3).forEach { merchant ->
                    val ratio = ExactMath.multiplyDivideRounded(
                        value = merchant.netSpendMinor.coerceAtLeast(0L),
                        multiplier = 1_000L,
                        divisor = maxSpend,
                        rounding = com.hengji.domain.MoneyRounding.HALF_AWAY_FROM_ZERO,
                    ).coerceIn(40L, 1_000L) / 1000f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${merchant.merchantName}（${merchant.transactionCount} 笔）",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatMoney(merchant.netSpendMinor),
                                style = MaterialTheme.typography.labelLarge.tabular(),
                            )
                            TextButton(
                                onClick = { onInspectMerchant(merchant.merchantName) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) {
                                Text("筛选", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = tokens.expenseInk,
                            trackColor = tokens.insetWell,
                        )
                    }
                }
            }
            if (metrics.foreignCurrencyCounts.isNotEmpty()) {
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text(
                        "另含外币：" + metrics.foreignCurrencyCounts.entries.joinToString("、") { "${it.key} ${it.value} 笔" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionTrackerPanel(
    items: List<DetectedSubscriptionItem>,
    onInspectMerchant: (String) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val monthlyTotal = items.fold(0L) { acc, item -> ExactMath.add(acc, item.monthlyEquivalentMinor) }
    SectionCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("疑似固定扣款追踪", style = MaterialTheme.typography.titleMedium)
                StatusPill("本机规则识别 · 待确认", containerColor = tokens.warningTint, contentColor = tokens.warningInk)
            }
            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                Text(
                    "折合每月固定支出约 ${formatMoney(monthlyTotal)}（共 ${items.size} 项）",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = tokens.jade,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items.forEachIndexed { index, sub ->
                if (index > 0) HorizontalDivider(color = tokens.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${sub.merchantName} · ${sub.cadenceLabel}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "常见 ${formatMoney(sub.typicalAmountMinor, currencyCode = sub.currencyCode)} · 已扣 ${sub.paymentCount} 次 · 预计下次 ${sub.nextExpectedLabel}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { onInspectMerchant(sub.merchantName) }) {
                        Text("查看明细")
                    }
                }
            }
        }
    }
}
