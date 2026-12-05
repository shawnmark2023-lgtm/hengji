package com.hengji.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.EntryKind
import com.hengji.app.model.formatMoney
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.tabular
import com.hengji.app.ui.components.CategoryAvatar
import com.hengji.app.ui.components.HengjiInsetPanel
import com.hengji.app.ui.components.HengjiListDivider
import com.hengji.app.ui.components.ScreenHeader
import com.hengji.app.ui.components.SectionCard
import com.hengji.app.ui.components.StatusPill
import com.hengji.domain.ExactMath

private enum class LedgerSortMode(val label: String) {
    ByDate("按日期"),
    ByAmount("按金额"),
}

@Composable
fun LedgerScreen(
    transactions: List<DemoTransaction>,
    onAddTransaction: () -> Unit,
    onEditTransaction: (String) -> Unit = {},
    onDeleteTransaction: (String) -> Unit = {},
    onCreateLinkedRefund: (DemoTransaction) -> Unit = {},
    onOpenImport: () -> Unit = {},
    initialCategoryFilter: String? = null,
    initialSearchQuery: String? = null,
    initialMonthFilter: String? = null,
    filterNonce: Int = 0,
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("全部") }
    var selectedKind by remember { mutableStateOf<EntryKind?>(null) }
    var selectedMonth by remember { mutableStateOf("全部月份") }
    var sortMode by remember { mutableStateOf(LedgerSortMode.ByDate) }

    LaunchedEffect(filterNonce) {
        if (filterNonce > 0) {
            selectedCategory = initialCategoryFilter ?: "全部"
            query = initialSearchQuery.orEmpty()
            selectedMonth = initialMonthFilter ?: "全部月份"
            selectedKind = null
        }
    }

    val categories = remember(transactions) {
        listOf("全部") + transactions.map { it.category }.distinct().sorted()
    }
    val months = remember(transactions) {
        listOf("全部月份") + transactions
            .sortedByDescending { it.bookedOn }
            .map { it.monthKey }
            .distinct()
    }
    val filtered = remember(transactions, selectedCategory, selectedKind, selectedMonth, query) {
        transactions.filter { transaction ->
            (selectedCategory == "全部" || transaction.category == selectedCategory) &&
                (selectedKind == null || transaction.kind == selectedKind) &&
                (selectedMonth == "全部月份" || transaction.monthKey == selectedMonth) &&
                (query.isBlank() || transaction.merchant.contains(query, ignoreCase = true) ||
                    transaction.category.contains(query, ignoreCase = true) ||
                    transaction.sourceLabel.contains(query, ignoreCase = true) ||
                    transaction.note.orEmpty().contains(query, ignoreCase = true))
        }
    }
    val (netSpend, income, balance, foreignCounts, topCategorySummary) = remember(filtered) {
        val cnyFiltered = filtered.filter { it.currencyCode == "CNY" }
        val foreign = filtered
            .filter { it.currencyCode != "CNY" }
            .groupingBy { it.currencyCode }
            .eachCount()
        val net = cnyFiltered
            .filter { it.kind == EntryKind.Expense || it.kind == EntryKind.Refund }
            .fold(0L) { total, item -> ExactMath.add(total, item.amountMinor) }
        val inc = cnyFiltered
            .filter { it.kind == EntryKind.Income }
            .fold(0L) { total, item -> ExactMath.add(total, item.amountMinor) }
        val bal = ExactMath.subtract(inc, net)
        val topCat = if (filtered.size >= 2 && net > 0L) {
            cnyFiltered
                .filter { it.kind == EntryKind.Expense || it.kind == EntryKind.Refund }
                .groupBy { it.category }
                .mapValues { (_, rows) -> rows.fold(0L) { acc, item -> ExactMath.add(acc, item.amountMinor) } }
                .entries
                .maxByOrNull { it.value }
                ?.takeIf { it.value > 0L }
                ?.let { top ->
                    val share = com.hengji.domain.ExactMath.multiplyDivideRounded(
                        value = top.value,
                        multiplier = 100L,
                        divisor = net,
                        rounding = com.hengji.domain.MoneyRounding.HALF_AWAY_FROM_ZERO,
                    )
                    "最高：${top.key} $share%"
                }
        } else {
            null
        }
        LedgerDerivedMetrics(net, inc, bal, foreign, topCat)
    }
    val hasActiveFilters = query.isNotBlank() ||
        selectedCategory != "全部" ||
        selectedKind != null ||
        selectedMonth != "全部月份"
    val sorted = remember(filtered, sortMode) {
        when (sortMode) {
            LedgerSortMode.ByDate -> filtered.sortedByDescending { it.bookedOn }
            LedgerSortMode.ByAmount -> filtered.sortedByDescending { kotlin.math.abs(it.amountMinor) }
        }
    }
    val sortedAmountChunks = remember(sorted, sortMode) {
        if (sortMode == LedgerSortMode.ByAmount) sorted.chunked(30) else emptyList()
    }
    val grouped = remember(sorted, sortMode) {
        if (sortMode == LedgerSortMode.ByDate) sorted.groupBy { it.bookedOn } else emptyMap()
    }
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
                eyebrow = "本机账本 · ${transactions.size} 笔记录",
                title = "账单",
                supporting = "搜索、核对和修正每笔收支；导入记录始终保留来源。",
                action = {
                    FilledTonalButton(onClick = onAddTransaction) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(HengjiSpacing.xs))
                        Text("新增")
                    }
                },
            )
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        label = { Text("搜索商户、用途或分类") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "清空搜索")
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                    ) {
                        listOf(
                            null to "全部收支",
                            EntryKind.Expense to "支出",
                            EntryKind.Income to "收入",
                            EntryKind.Refund to "退款",
                        ).forEach { item ->
                            FilterChip(
                                selected = selectedKind == item.first,
                                onClick = { selectedKind = item.first },
                                label = { Text(item.second) },
                            )
                        }
                        LedgerSortMode.entries.forEach { mode ->
                            FilterChip(
                                selected = sortMode == mode,
                                onClick = { sortMode = mode },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    if (months.size > 2 || selectedMonth != "全部月份") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                        ) {
                            months.forEach { month ->
                                FilterChip(
                                    selected = selectedMonth == month,
                                    onClick = { selectedMonth = month },
                                    label = { Text(month) },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                    ) {
                        categories.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category) },
                            )
                        }
                    }
                    HengjiInsetPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        contentPadding = PaddingValues(horizontal = HengjiSpacing.sm, vertical = HengjiSpacing.xs),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            LedgerSummary(
                                filteredCount = filtered.size,
                                netSpend = netSpend,
                                income = income,
                                balance = balance,
                                topCategorySummary = topCategorySummary,
                                hasActiveFilters = hasActiveFilters,
                                onResetFilters = {
                                    query = ""
                                    selectedCategory = "全部"
                                    selectedKind = null
                                    selectedMonth = "全部月份"
                                },
                            )
                            if (foreignCounts.isNotEmpty()) {
                                Text(
                                    "另含 " + foreignCounts.entries.joinToString("、") { (code, count) ->
                                        "$code $count 笔"
                                    } + "（外币不自动折算合并）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    val isEmptyLedger = transactions.isEmpty() && query.isBlank() &&
                        selectedCategory == "全部" && selectedKind == null
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (isEmptyLedger) "还没有账单" else "没有找到这笔账",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(HengjiSpacing.xs))
                        Text(
                            if (isEmptyLedger) "手动记一笔，或导入已经有的账单。" else "调整收支类型、分类或搜索词后重试。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isEmptyLedger) {
                            Spacer(Modifier.height(HengjiSpacing.md))
                            FilledTonalButton(onClick = onAddTransaction) { Text("记第一笔") }
                            TextButton(onClick = onOpenImport) { Text("导入旧账单") }
                        }
                    }
                }
            }
        } else if (sortMode == LedgerSortMode.ByAmount) {
            items(
                items = sortedAmountChunks,
                key = { chunk -> "amount-chunk-${chunk.first().id}" },
            ) { chunk ->
                SectionCard(Modifier.fillMaxWidth()) {
                    Column {
                        chunk.forEachIndexed { index, transaction ->
                            if (index > 0) HengjiListDivider()
                            LedgerRow(
                                transaction = transaction,
                                showDate = true,
                                onEdit = { onEditTransaction(transaction.id) },
                                onCreateLinkedRefund = { onCreateLinkedRefund(transaction) },
                                onDelete = { onDeleteTransaction(transaction.id) },
                            )
                        }
                    }
                }
            }
        } else {
            grouped.forEach { (date, dateTransactions) ->
                item(key = "header-$date") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = HengjiSpacing.xxs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            dateTransactions.first().dateLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusPill("${dateTransactions.size} 笔")
                    }
                }
                item(key = "rows-$date") {
                    SectionCard(Modifier.fillMaxWidth()) {
                        Column {
                            dateTransactions.forEachIndexed { index, transaction ->
                                if (index > 0) HengjiListDivider()
                                LedgerRow(
                                    transaction = transaction,
                                    showDate = false,
                                    onEdit = { onEditTransaction(transaction.id) },
                                    onCreateLinkedRefund = { onCreateLinkedRefund(transaction) },
                                    onDelete = { onDeleteTransaction(transaction.id) },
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

private data class LedgerDerivedMetrics(
    val netSpend: Long,
    val income: Long,
    val balance: Long,
    val foreignCounts: Map<String, Int>,
    val topCategorySummary: String?,
)

@Composable
private fun LedgerSummary(
    filteredCount: Int,
    netSpend: Long,
    income: Long,
    balance: Long,
    topCategorySummary: String? = null,
    hasActiveFilters: Boolean = false,
    onResetFilters: () -> Unit = {},
) {
    val tokens = HengjiTokens.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 520.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "筛选结果 $filteredCount 笔 · 净支出 ${formatMoney(netSpend)}",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        modifier = Modifier.weight(1f),
                    )
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = onResetFilters,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("重置筛选", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "收入 ${formatMoney(income)} · 结余 ${formatMoney(balance, showSign = true)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    topCategorySummary?.let { StatusPill(it) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                ) {
                    Text(
                        "筛选结果 $filteredCount 笔 · 净支出 ${formatMoney(netSpend)}",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                    )
                    topCategorySummary?.let { StatusPill(it) }
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = onResetFilters,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("重置筛选", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text(
                    "收入 ${formatMoney(income)} · 结余 ${formatMoney(balance, showSign = true)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = if (balance >= 0) tokens.jade else tokens.expenseInk,
                )
            }
        }
    }
}

@Composable
private fun LedgerRow(
    transaction: DemoTransaction,
    showDate: Boolean = false,
    onEdit: () -> Unit,
    onCreateLinkedRefund: () -> Unit = {},
    onDelete: () -> Unit,
) {
    val tokens = HengjiTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = "编辑这笔账",
                onClick = onEdit,
            )
            .padding(vertical = HengjiSpacing.xs),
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
                    text = transaction.merchant,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (transaction.kind != EntryKind.Expense) {
                    StatusPill(
                        text = if (transaction.kind == EntryKind.Refund) "退款" else "收入",
                        containerColor = tokens.jadeTint,
                        contentColor = tokens.jade,
                    )
                }
                if (transaction.currencyCode != "CNY") {
                    StatusPill(transaction.currencyCode)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(if (showDate) "${transaction.category} · ${transaction.dateLabel}" else transaction.category)
                    append(" · ${transaction.sourceLabel}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            transaction.note?.let { note ->
                Text(
                    "备注：$note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(HengjiSpacing.sm))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatMoney(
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
            )
            if (transaction.kind == EntryKind.Expense) {
                TextButton(
                    onClick = onCreateLinkedRefund,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text("记退款", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = "删除 ${transaction.merchant} 账单",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
