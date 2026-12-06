package com.hengji.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hengji.app.model.DemoAsset
import com.hengji.app.model.DemoInsight
import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.EntryKind
import com.hengji.app.model.formatMoney
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.categoryAccentColor
import com.hengji.app.theme.tabular
import com.hengji.app.ui.components.BudgetPaceGauge
import com.hengji.app.ui.components.CategoryAvatar
import com.hengji.app.ui.components.CategoryDonutChart
import com.hengji.app.ui.components.CategoryProgress
import com.hengji.app.ui.components.ChartSegment
import com.hengji.app.ui.components.HengjiHeroCard
import com.hengji.app.ui.components.HengjiInsetPanel
import com.hengji.app.ui.components.HengjiListDivider
import com.hengji.app.ui.components.LocalOnlyBadge
import com.hengji.app.ui.components.ScreenHeader
import com.hengji.app.ui.components.SectionCard
import com.hengji.app.ui.components.StatusPill
import com.hengji.domain.ExactMath
import com.hengji.domain.MoneyRounding
import kotlinx.datetime.LocalDate

@Composable
fun OverviewScreen(
    transactions: List<DemoTransaction>,
    assets: List<DemoAsset>,
    insights: List<DemoInsight>,
    asOf: LocalDate,
    onAddTransaction: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenInsights: () -> Unit,
    onSelectCategory: (category: String, monthKey: String) -> Unit = { _, _ -> },
    onEditTransaction: (String) -> Unit = {},
    onOpenAssets: () -> Unit = {},
    onLoadDemoLedger: (() -> Unit)? = null,
    reduceMotion: Boolean = false,
    monthlyBudgetMinor: Long? = null,
    onEditMonthlyBudget: () -> Unit = {},
) {
    var monthOffset by remember { mutableIntStateOf(0) }
    val selectedMonthStart = shiftOverviewMonth(LocalDate(asOf.year, asOf.month, 1), monthOffset)
    val nextMonthStart = shiftOverviewMonth(selectedMonthStart, 1)
    val prevMonthStart = shiftOverviewMonth(selectedMonthStart, -1)
    val selectedMonthKey = "${selectedMonthStart.year} 年 ${selectedMonthStart.month.ordinal + 1} 月"
    val currentTransactions = transactions.filter {
        it.bookedOn >= selectedMonthStart && it.bookedOn < nextMonthStart
    }
    val prevTransactions = transactions.filter {
        it.bookedOn >= prevMonthStart && it.bookedOn < selectedMonthStart
    }
    val cnyCurrent = currentTransactions.filter { it.currencyCode == "CNY" }
    val foreignCounts = currentTransactions
        .filter { it.currencyCode != "CNY" }
        .groupingBy { it.currencyCode }
        .eachCount()
    val spend = cnyCurrent
        .filter { it.kind == EntryKind.Expense || it.kind == EntryKind.Refund }
        .fold(0L) { total, item -> ExactMath.add(total, item.amountMinor) }
        .coerceAtLeast(0L)
    val prevSpend = prevTransactions
        .filter { it.currencyCode == "CNY" && (it.kind == EntryKind.Expense || it.kind == EntryKind.Refund) }
        .fold(0L) { total, item -> ExactMath.add(total, item.amountMinor) }
        .coerceAtLeast(0L)
    val income = cnyCurrent
        .filter { it.kind == EntryKind.Income }
        .fold(0L) { total, item -> ExactMath.add(total, item.amountMinor) }
    val balance = ExactMath.subtract(income, spend)
    val residualValue = assets.fold(0L) { total, item -> ExactMath.add(total, item.currentValueMinor) }
    val daysInSelectedMonth = (nextMonthStart.toEpochDays() - selectedMonthStart.toEpochDays()).toInt().coerceAtLeast(28)

    val latestRecordedDate = remember(transactions) { transactions.maxOfOrNull { it.bookedOn } }
    val latestRecordedOffset = latestRecordedDate?.let { latest ->
        (latest.year * 12 + latest.month.ordinal) - (asOf.year * 12 + asOf.month.ordinal)
    }
    val latestRecordedMonthLabel = latestRecordedDate?.let { "${it.year} 年 ${it.month.ordinal + 1} 月" }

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
                eyebrow = "零账户 · 零云端上传",
                title = "这个月过得怎么样",
                supporting = "看清本月净支出、预算节奏与手头物品残值，数据全程留在你的设备。",
                action = { LocalOnlyBadge() },
            )
        }

        if (transactions.isEmpty() && assets.isEmpty()) {
            item {
                FirstRunGuide(
                    onAddTransaction = onAddTransaction,
                    onOpenImport = onOpenImport,
                    onLoadDemoLedger = onLoadDemoLedger,
                )
            }
        } else {
            if (currentTransactions.isEmpty() && latestRecordedOffset != null && latestRecordedOffset != monthOffset && latestRecordedMonthLabel != null) {
                item {
                    SectionCard(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "$selectedMonthKey 暂无收支流水",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "账本共有 ${transactions.size} 笔记录，最近账单月为 $latestRecordedMonthLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(HengjiSpacing.sm))
                            FilledTonalButton(onClick = { monthOffset = latestRecordedOffset }) {
                                Text("看最近账单月")
                            }
                        }
                    }
                }
            }

            item {
                MonthlyCashflowSummary(
                    selectedMonthKey = selectedMonthKey,
                    isCurrentMonth = monthOffset == 0,
                    asOfDay = asOf.day,
                    daysInMonth = daysInSelectedMonth,
                    spendMinor = spend,
                    previousSpendMinor = prevSpend,
                    hasPreviousTransactions = prevTransactions.isNotEmpty(),
                    incomeMinor = income,
                    balanceMinor = balance,
                    foreignCounts = foreignCounts,
                    monthlyBudgetMinor = monthlyBudgetMinor,
                    residualValueMinor = residualValue.takeIf { assets.isNotEmpty() },
                    reduceMotion = reduceMotion,
                    onOpenAssets = onOpenAssets,
                    onPreviousMonth = { monthOffset -= 1 },
                    onNextMonth = { if (monthOffset < 0) monthOffset += 1 },
                    onResetCurrentMonth = { monthOffset = 0 },
                    onEditMonthlyBudget = onEditMonthlyBudget,
                )
            }

            item {
                BoxWithConstraints {
                    val wide = maxWidth >= 820.dp
                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
                            verticalAlignment = Alignment.Top,
                        ) {
                            SpendingComposition(
                                transactions = cnyCurrent,
                                selectedMonthKey = selectedMonthKey,
                                reduceMotion = reduceMotion,
                                onSelectCategory = onSelectCategory,
                                modifier = Modifier.weight(1.12f),
                            )
                            InsightPreview(insights.firstOrNull(), onOpenInsights, modifier = Modifier.weight(0.88f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
                            SpendingComposition(
                                transactions = cnyCurrent,
                                selectedMonthKey = selectedMonthKey,
                                reduceMotion = reduceMotion,
                                onSelectCategory = onSelectCategory,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            InsightPreview(insights.firstOrNull(), onOpenInsights, Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("最近记的账", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "$selectedMonthKey 发生的收支与来源",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = onOpenLedger) { Text("查看全部") }
                        }
                        Spacer(Modifier.height(HengjiSpacing.xs))
                        if (currentTransactions.isEmpty() && transactions.isEmpty()) {
                            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                                Text(
                                    "这个月还没有记账记录",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (currentTransactions.isEmpty()) {
                            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                                Text(
                                    "当月暂无流水，以下展示账本最新记录",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(HengjiSpacing.xs))
                            transactions.take(4).forEachIndexed { index, transaction ->
                                if (index > 0) HengjiListDivider()
                                OverviewTransactionRow(
                                    transaction = transaction,
                                    onClick = { onEditTransaction(transaction.id) },
                                )
                            }
                        } else {
                            currentTransactions.take(4).forEachIndexed { index, transaction ->
                                if (index > 0) HengjiListDivider()
                                OverviewTransactionRow(
                                    transaction = transaction,
                                    onClick = { onEditTransaction(transaction.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

private fun shiftOverviewMonth(monthStart: LocalDate, delta: Int): LocalDate {
    val zeroBased = monthStart.year * 12 + monthStart.month.ordinal + delta
    val year = zeroBased.floorDiv(12)
    val month = zeroBased.mod(12) + 1
    return LocalDate(year, month, 1)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCashflowSummary(
    selectedMonthKey: String,
    isCurrentMonth: Boolean,
    asOfDay: Int,
    daysInMonth: Int,
    spendMinor: Long,
    previousSpendMinor: Long,
    hasPreviousTransactions: Boolean,
    incomeMinor: Long,
    balanceMinor: Long,
    foreignCounts: Map<String, Int>,
    monthlyBudgetMinor: Long?,
    residualValueMinor: Long?,
    reduceMotion: Boolean,
    onOpenAssets: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetCurrentMonth: () -> Unit,
    onEditMonthlyBudget: () -> Unit,
) {
    val tokens = HengjiTokens.colors
    val momDelta = ExactMath.subtract(spendMinor, previousSpendMinor)
    val momLabel = when {
        !hasPreviousTransactions -> "上月无对比记录"
        momDelta > 0 -> "较上月 +${formatMoney(momDelta)}"
        momDelta < 0 -> "较上月 ${formatMoney(momDelta)}"
        else -> "与上月持平"
    }
    HengjiHeroCard(
        modifier = Modifier.fillMaxWidth(),
        accentStripeColor = tokens.jade,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stackedHeader = maxWidth < 500.dp
                val momPositive = hasPreviousTransactions && momDelta > 0L
                val momContainer = when {
                    !hasPreviousTransactions -> tokens.elevatedSurface
                    momPositive -> tokens.expenseTint
                    momDelta < 0L -> tokens.incomeTint
                    else -> tokens.elevatedSurface
                }
                val momInk = when {
                    !hasPreviousTransactions -> MaterialTheme.colorScheme.onSurfaceVariant
                    momPositive -> tokens.expenseInk
                    momDelta < 0L -> tokens.incomeInk
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                if (stackedHeader) {
                    Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (isCurrentMonth) "本月概览" else "$selectedMonthKey 概览",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            StatusPill(
                                text = momLabel,
                                containerColor = momContainer,
                                contentColor = momInk,
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(onClick = onPreviousMonth) { Text("上月") }
                            if (!isCurrentMonth) {
                                TextButton(onClick = onNextMonth) { Text("下月") }
                                TextButton(onClick = onResetCurrentMonth) { Text("本月") }
                            }
                            TextButton(onClick = onEditMonthlyBudget) {
                                Text(if (monthlyBudgetMinor == null) "设置预算" else "修改预算")
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                        ) {
                            Text(
                                if (isCurrentMonth) "本月概览" else "$selectedMonthKey 概览",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            StatusPill(
                                text = momLabel,
                                containerColor = momContainer,
                                contentColor = momInk,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onPreviousMonth) { Text("上月") }
                            if (!isCurrentMonth) {
                                TextButton(onClick = onNextMonth) { Text("下月") }
                                TextButton(onClick = onResetCurrentMonth) { Text("本月") }
                            }
                            TextButton(onClick = onEditMonthlyBudget) {
                                Text(if (monthlyBudgetMinor == null) "设置预算" else "修改预算")
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 620.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "支出",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                formatMoney(spendMinor),
                                style = MaterialTheme.typography.displaySmall.tabular(),
                                color = tokens.expenseInk,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "退款已从支出中扣除",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                        ) {
                            SummaryValue("收入", formatMoney(incomeMinor), tokens.incomeInk, Modifier.weight(1f), compact = true)
                            SummaryValue(
                                "结余",
                                formatMoney(balanceMinor, showSign = true),
                                if (balanceMinor >= 0) tokens.jade else tokens.expenseInk,
                                Modifier.weight(1f),
                                compact = true,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1.25f).padding(vertical = HengjiSpacing.xxs),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "支出",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                formatMoney(spendMinor),
                                style = MaterialTheme.typography.displaySmall.tabular(),
                                color = tokens.expenseInk,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "退款已从支出中扣除",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SummaryValue("收入", formatMoney(incomeMinor), tokens.incomeInk, Modifier.weight(1f))
                        SummaryValue(
                            "结余",
                            formatMoney(balanceMinor, showSign = true),
                            if (balanceMinor >= 0) tokens.jade else tokens.expenseInk,
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            if (foreignCounts.isNotEmpty()) {
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text(
                        "另含外币记账：" + foreignCounts.entries.joinToString("、") { (code, count) ->
                            "$code $count 笔"
                        } + "（不与人民币混算）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = tokens.hairline)

            if (monthlyBudgetMinor == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "设置月预算", onClick = onEditMonthlyBudget),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "设置月预算后，这里会显示可用额度与时间节奏刻度。",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(HengjiSpacing.sm))
                    FilledTonalButton(onClick = onEditMonthlyBudget) { Text("设置月预算") }
                }
            } else {
                val remaining = ExactMath.subtract(monthlyBudgetMinor, spendMinor)
                val usedPercent = ExactMath.multiplyDivideRounded(
                    value = spendMinor,
                    multiplier = 100L,
                    divisor = monthlyBudgetMinor,
                    rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
                ).coerceAtLeast(0L)
                val progressFraction = if (spendMinor <= 0L) {
                    0f
                } else {
                    ExactMath.multiplyDivideRounded(
                        value = spendMinor,
                        multiplier = 1_000L,
                        divisor = monthlyBudgetMinor,
                        rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
                    ).coerceIn(0L, 1_000L) / 1000f
                }
                val elapsedFraction = ExactMath.multiplyDivideRounded(
                    value = asOfDay.toLong().coerceIn(1L, daysInMonth.toLong()),
                    multiplier = 1_000L,
                    divisor = daysInMonth.toLong(),
                    rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
                ).coerceIn(0L, 1_000L) / 1000f
                val isOverBudget = remaining < 0L
                val isWarning = !isOverBudget && usedPercent >= 75L

                Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "月预算 ${formatMoney(monthlyBudgetMinor)}",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                        )
                        StatusPill(
                            text = "已用 $usedPercent%",
                            containerColor = when {
                                isOverBudget -> tokens.expenseTint
                                isWarning -> tokens.warningTint
                                else -> tokens.jadeTint
                            },
                            contentColor = when {
                                isOverBudget -> tokens.expenseInk
                                isWarning -> tokens.warningInk
                                else -> tokens.jade
                            },
                        )
                    }
                    BudgetPaceGauge(
                        usedFraction = progressFraction,
                        monthElapsedFraction = if (isCurrentMonth) elapsedFraction else null,
                        isOverBudget = isOverBudget,
                        isWarning = isWarning,
                        reduceMotion = reduceMotion,
                    )
                    val paceSummary = when {
                        isOverBudget -> "已超出 ${formatMoney(ExactMath.negate(remaining))}，建议先复核非必要支出。"
                        isCurrentMonth && progressFraction > elapsedFraction + 0.08f ->
                            "还可安排 ${formatMoney(remaining)}（支出节奏略快于本月时间进度）"
                        else -> "还可安排 ${formatMoney(remaining)}（消费节奏健康）"
                    }
                    Text(
                        paceSummary,
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = if (remaining >= 0) MaterialTheme.colorScheme.onSurfaceVariant else tokens.expenseInk,
                    )
                    if (isCurrentMonth && asOfDay > 0) {
                        val remainingDays = (daysInMonth - asOfDay + 1).coerceAtLeast(1)
                        val dailySafeAllowance = if (remaining > 0L) {
                            ExactMath.multiplyDivideRounded(
                                value = remaining,
                                multiplier = 1L,
                                divisor = remainingDays.toLong(),
                                rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
                            )
                        } else {
                            0L
                        }
                        val projectedEnd = ExactMath.multiplyDivideRounded(
                            value = spendMinor,
                            multiplier = daysInMonth.toLong(),
                            divisor = asOfDay.toLong(),
                            rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
                        )
                        HengjiInsetPanel(Modifier.fillMaxWidth()) {
                            Text(
                                "本月剩余 $remainingDays 天 · 日均还可安排 ${formatMoney(dailySafeAllowance)} · 按当前节奏预计月底 ${formatMoney(projectedEnd)}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            residualValueMinor?.let { value ->
                HorizontalDivider(color = tokens.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "查看我的物品", onClick = onOpenAssets),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = tokens.assetTint,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = tokens.assetInk,
                                )
                            }
                        }
                        Column {
                            Text("物品当前残值", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "基于明确标注的手工与示例报价",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        formatMoney(value),
                        style = MaterialTheme.typography.titleLarge.tabular(),
                        color = tokens.assetInk,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryValue(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    HengjiInsetPanel(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Column {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = (if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium).tabular(),
                color = valueColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FirstRunGuide(
    onAddTransaction: () -> Unit,
    onOpenImport: () -> Unit,
    onLoadDemoLedger: (() -> Unit)? = null,
) {
    SectionCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                Text("先记第一笔，就能开始", style = MaterialTheme.typography.titleLarge)
                Text(
                    "不用注册，也不用先设置。手动记一笔，或把旧账单导进来，恒迹就会开始整理。",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BoxWithConstraints {
                if (maxWidth >= 720.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xl),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1.25f),
                            verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
                        ) {
                            FirstRunSteps()
                        }
                        Column(
                            modifier = Modifier.weight(0.75f),
                            verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                        ) {
                            FirstRunActions(onAddTransaction, onOpenImport, onLoadDemoLedger)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
                        FirstRunSteps()
                        FirstRunActions(onAddTransaction, onOpenImport, onLoadDemoLedger)
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstRunSteps() {
    GuideStep("1", "记下或导入", "填金额和用途，也支持一句话预填或读取图片、PDF、长截图。")
    GuideStep("2", "核对后保存", "所有识别结果都先预览，确认后才进入账本。")
    GuideStep("3", "用得越久越懂你", "满三个月后给出首次个人分析，随时可以关闭。")
}

@Composable
private fun FirstRunActions(
    onAddTransaction: () -> Unit,
    onOpenImport: () -> Unit,
    onLoadDemoLedger: (() -> Unit)? = null,
) {
    Button(onClick = onAddTransaction, modifier = Modifier.fillMaxWidth()) { Text("记第一笔") }
    FilledTonalButton(onClick = onOpenImport, modifier = Modifier.fillMaxWidth()) { Text("导入旧账单") }
    onLoadDemoLedger?.let { loadDemo ->
        TextButton(onClick = loadDemo, modifier = Modifier.fillMaxWidth()) {
            Text("先加载演示数据逛逛")
        }
    }
    Text(
        "文件只在本机读取，确认后才入账。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GuideStep(number: String, title: String, body: String) {
    val tokens = HengjiTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = tokens.jadeTint,
            contentColor = tokens.jade,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(number, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.width(HengjiSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SpendingComposition(
    transactions: List<DemoTransaction>,
    selectedMonthKey: String,
    reduceMotion: Boolean,
    onSelectCategory: (category: String, monthKey: String) -> Unit,
    modifier: Modifier,
) {
    val tokens = HengjiTokens.colors
    val netRows = transactions.filter {
        it.currencyCode == "CNY" && (it.kind == EntryKind.Expense || it.kind == EntryKind.Refund)
    }
    val breakdown = netRows.groupBy { it.category }
        .mapValues { (_, items) ->
            items.fold(0L) { acc, item -> ExactMath.add(acc, item.amountMinor) }
        }
        .entries
        .filter { it.value > 0L }
        .sortedByDescending { it.value }
    val total = breakdown.fold(0L) { acc, entry -> ExactMath.add(acc, entry.value) }.coerceAtLeast(1L)
    val segments = breakdown.map { item ->
        val share = ExactMath.multiplyDivideRounded(
            value = item.value,
            multiplier = 100L,
            divisor = total,
            rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
        )
        val fraction = ExactMath.multiplyDivideRounded(
            value = item.value,
            multiplier = 1_000L,
            divisor = total,
            rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
        ).coerceIn(0L, 1_000L) / 1000f
        ChartSegment(
            label = item.key,
            amountMinor = item.value,
            formattedAmount = formatMoney(item.value),
            sharePercent = share,
            fraction = fraction,
            color = categoryAccentColor(item.key, tokens.isDark),
        )
    }

    SectionCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("支出占比", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "已扣减退款 · 点分类可看明细",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill("${breakdown.size} 类已确认", containerColor = tokens.jadeTint, contentColor = tokens.jade)
            }
            if (segments.isEmpty()) {
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text("当期还没有净支出", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val rowLayout = maxWidth >= 460.dp
                    if (rowLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryDonutChart(
                                segments = segments,
                                totalLabel = formatMoney(total),
                                totalSubLabel = "当期支出",
                                reduceMotion = reduceMotion,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                            ) {
                                segments.forEach { segment ->
                                    CategoryProgress(
                                        name = segment.label,
                                        amount = "${segment.formattedAmount} · ${segment.sharePercent}%",
                                        fraction = segment.fraction,
                                        modifier = Modifier.clickable(
                                            onClickLabel = "查看 ${segment.label} 账单",
                                            onClick = { onSelectCategory(segment.label, selectedMonthKey) },
                                        ),
                                        color = segment.color,
                                        reduceMotion = reduceMotion,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
                        ) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CategoryDonutChart(
                                    segments = segments,
                                    totalLabel = formatMoney(total),
                                    totalSubLabel = "当期支出",
                                    reduceMotion = reduceMotion,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                                segments.forEach { segment ->
                                    CategoryProgress(
                                        name = segment.label,
                                        amount = "${segment.formattedAmount} · ${segment.sharePercent}%",
                                        fraction = segment.fraction,
                                        modifier = Modifier.clickable(
                                            onClickLabel = "查看 ${segment.label} 账单",
                                            onClick = { onSelectCategory(segment.label, selectedMonthKey) },
                                        ),
                                        color = segment.color,
                                        reduceMotion = reduceMotion,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightPreview(
    insight: DemoInsight?,
    onOpenInsights: () -> Unit,
    modifier: Modifier,
) {
    val tokens = HengjiTokens.colors
    SectionCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = tokens.jade,
                    )
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("值得留意", style = MaterialTheme.typography.labelLarge, color = tokens.jade)
                }
                if (insight != null) {
                    StatusPill(
                        text = "置信度 ${insight.confidence}%",
                        containerColor = tokens.jadeTint,
                        contentColor = tokens.jade,
                    )
                }
            }
            if (insight == null) {
                Text("暂无需要处理的建议", style = MaterialTheme.typography.titleLarge)
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Text(
                        "继续记账或记录物品使用，三个月后这里会出现你的专属分析。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }
            Text(insight.title, style = MaterialTheme.typography.titleLarge)
            Text(
                insight.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("依据", style = MaterialTheme.typography.labelSmall, color = tokens.jade)
                    Text(
                        insight.evidence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { insight.confidence / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = tokens.jade,
                trackColor = tokens.insetWell,
            )
            Text(
                "预计可优化 ${formatMoney(insight.impactMinor)}",
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onOpenInsights, modifier = Modifier.fillMaxWidth()) {
                Text("查看依据与行动")
            }
        }
    }
}

@Composable
private fun OverviewTransactionRow(
    transaction: DemoTransaction,
    onClick: () -> Unit = {},
) {
    val tokens = HengjiTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "编辑这笔账", onClick = onClick)
            .padding(vertical = HengjiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryAvatar(category = transaction.category, size = 38.dp)
        Spacer(Modifier.width(HengjiSpacing.sm))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    transaction.merchant,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (transaction.currencyCode != "CNY") {
                    StatusPill(transaction.currencyCode)
                }
            }
            Text(
                buildString {
                    append("${transaction.category} · ${transaction.dateLabel}")
                    transaction.note?.let { append(" · $it") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(HengjiSpacing.md))
        Text(
            formatMoney(
                transaction.amountMinor,
                showSign = transaction.kind == EntryKind.Income,
                currencyCode = transaction.currencyCode,
            ),
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = when (transaction.kind) {
                EntryKind.Expense -> MaterialTheme.colorScheme.onSurface
                EntryKind.Income -> tokens.incomeInk
                EntryKind.Refund -> tokens.jade
            },
            textAlign = TextAlign.End,
        )
    }
}
