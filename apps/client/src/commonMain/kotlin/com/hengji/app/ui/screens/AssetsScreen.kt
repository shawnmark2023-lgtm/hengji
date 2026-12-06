package com.hengji.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hengji.app.application.MoneyInputSanitizer
import com.hengji.app.application.SaleTargetStatus
import com.hengji.app.model.DemoAsset
import com.hengji.app.model.currencyDisplayPrefix
import com.hengji.app.model.formatMinorUnitsInput
import com.hengji.app.model.formatMoney
import com.hengji.app.model.parseMoneyToMinor
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.tabular
import com.hengji.app.ui.components.CategoryAvatar
import com.hengji.app.ui.components.HengjiHeroCard
import com.hengji.app.ui.components.HengjiInsetPanel
import com.hengji.app.ui.components.MetricCard
import com.hengji.app.ui.components.ScreenHeader
import com.hengji.app.ui.components.SectionCard
import com.hengji.app.ui.components.StatusPill
import com.hengji.domain.AssetStatus
import com.hengji.domain.CurrencyCode
import com.hengji.domain.ExactMath
import com.hengji.domain.MoneyRounding

private enum class AssetSortMode(val label: String) {
    NetDailyCost("日均净成本"),
    CurrentValue("当前残值"),
    OwnedDays("持有天数"),
    CostPerUse("单次成本"),
}

@Composable
fun AssetsScreen(
    assets: List<DemoAsset>,
    onRecordUsage: (String) -> Unit,
    onAddManualQuote: (String) -> Unit,
    onSaleTargetChange: (assetId: String, targetPriceMinor: Long?) -> Unit,
    onAddAsset: () -> Unit = {},
    onEditAsset: (String) -> Unit = {},
    onAddMaintenanceCost: (String) -> Unit = {},
    focusedAssetId: String? = null,
    focusNonce: Int = 0,
) {
    var selectedAssetId by remember { mutableStateOf<String?>(null) }
    var editingSaleTargetAsset by remember { mutableStateOf<DemoAsset?>(null) }
    var statusFilter by remember { mutableStateOf<AssetStatus?>(null) }
    var sortMode by remember { mutableStateOf(AssetSortMode.NetDailyCost) }
    var query by remember { mutableStateOf("") }
    val tokens = HengjiTokens.colors

    LaunchedEffect(focusNonce) {
        if (focusNonce > 0 && focusedAssetId != null) {
            selectedAssetId = focusedAssetId
        }
    }

    val selectedAsset = remember(assets, selectedAssetId) {
        selectedAssetId?.let { id -> assets.firstOrNull { it.id == id } }
    }
    val filteredAssets = remember(assets, statusFilter, sortMode, query) {
        val base = assets.filter { asset ->
            (statusFilter == null || asset.status == statusFilter) &&
                (query.isBlank() || asset.name.contains(query, ignoreCase = true) ||
                    asset.variant.contains(query, ignoreCase = true) ||
                    asset.categoryLabel.contains(query, ignoreCase = true))
        }
        when (sortMode) {
            AssetSortMode.NetDailyCost -> base.sortedByDescending { it.netDailyCostMinor }
            AssetSortMode.CurrentValue -> base.sortedByDescending { it.currentValueMinor }
            AssetSortMode.OwnedDays -> base.sortedByDescending { it.ownedDays }
            AssetSortMode.CostPerUse -> base.sortedByDescending { it.costPerUseMinor }
        }
    }
    val totalCost = assets.fold(0L) { acc, item -> ExactMath.add(acc, item.totalCostMinor) }
    val currentValue = assets.fold(0L) { acc, item -> ExactMath.add(acc, item.currentValueMinor) }
    val nearWarrantyCount = assets.count { it.warrantyDaysRemaining != null && it.warrantyDaysRemaining in 0..30 }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val sidePadding = if (maxWidth < 420.dp) HengjiSpacing.md else HengjiSpacing.lg
    LazyVerticalGrid(
        columns = GridCells.Adaptive(260.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = sidePadding,
            top = HengjiSpacing.lg,
            end = sidePadding,
            bottom = 112.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
        verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ScreenHeader(
                eyebrow = "${assets.size} 件物品记录",
                title = "物品",
                supporting = "从购买价格走到真实使用成本，再看清当下残值与保修周期。",
                action = {
                    FilledTonalButton(onClick = onAddAsset) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(HengjiSpacing.xs))
                        Text("新增物品")
                    }
                },
            )
        }
        if (assets.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = HengjiSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                    ) {
                        Text("还没有物品", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "添加经常使用的手机、电脑或家电，就能看到每天真实花了多少。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onAddAsset) { Text("添加第一件物品") }
                    }
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                HengjiHeroCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentStripeColor = tokens.assetInk,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("耐用品资产组合", style = MaterialTheme.typography.labelLarge, color = tokens.assetInk)
                            Text(
                                "${assets.count { it.status == AssetStatus.ACTIVE }} 件在用 · 总残值 ${formatMoney(currentValue)}",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                            )
                        }
                        if (nearWarrantyCount > 0) {
                            StatusPill(
                                text = "$nearWarrantyCount 件 30 天内到期",
                                containerColor = tokens.warningTint,
                                contentColor = tokens.warningInk,
                            )
                        }
                    }
                }
            }
            item {
                MetricCard(
                    label = "累计投入",
                    value = formatMoney(totalCost),
                    supporting = "购买价 + 维护费用",
                    modifier = Modifier.fillMaxWidth(),
                    accent = tokens.jade,
                )
            }
            item {
                MetricCard(
                    label = "当前估值",
                    value = formatMoney(currentValue),
                    supporting = "手工与示例报价中位数",
                    modifier = Modifier.fillMaxWidth(),
                    accent = tokens.assetInk,
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = HengjiSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column {
                            Text("我的物品", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "示例报价仅做展示标注 · 点选卡片查看明细与添加手工报价",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (assets.size >= 4) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            label = { Text("搜索物品名称或分类") },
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
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                    ) {
                        listOf(
                            null to "全部状态",
                            AssetStatus.ACTIVE to "在用",
                            AssetStatus.STORED to "闲置",
                            AssetStatus.SOLD to "已转手",
                        ).forEach { (status, label) ->
                            FilterChip(
                                selected = statusFilter == status,
                                onClick = { statusFilter = status },
                                label = { Text(label) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
                    ) {
                        AssetSortMode.entries.forEach { mode ->
                            FilterChip(
                                selected = sortMode == mode,
                                onClick = { sortMode = mode },
                                label = { Text("排序：${mode.label}") },
                            )
                        }
                    }
                }
            }
            items(filteredAssets, key = { it.id }) { asset ->
                AssetCard(asset = asset, onClick = { selectedAssetId = asset.id })
            }
        }
    }
    }

    selectedAsset?.let { asset ->
        AssetDetailDialog(
            asset = asset,
            onRecordUsage = { onRecordUsage(asset.id) },
            onAddManualQuote = {
                selectedAssetId = null
                onAddManualQuote(asset.id)
            },
            onEditSaleTarget = {
                selectedAssetId = null
                editingSaleTargetAsset = asset
            },
            onEditAsset = {
                selectedAssetId = null
                onEditAsset(asset.id)
            },
            onAddMaintenanceCost = {
                selectedAssetId = null
                onAddMaintenanceCost(asset.id)
            },
            onDismiss = { selectedAssetId = null },
        )
    }
    editingSaleTargetAsset?.let { asset ->
        SaleTargetDialog(
            asset = asset,
            onDismiss = { editingSaleTargetAsset = null },
            onSave = { targetPriceMinor ->
                onSaleTargetChange(asset.id, targetPriceMinor)
                editingSaleTargetAsset = null
            },
        )
    }
}

@Composable
private fun AssetCard(
    asset: DemoAsset,
    onClick: () -> Unit,
) {
    val tokens = HengjiTokens.colors
    val retentionFraction = if (asset.totalCostMinor <= 0L) {
        0f
    } else {
        ExactMath.multiplyDivideRounded(
            value = asset.currentValueMinor,
            multiplier = 1_000L,
            divisor = asset.totalCostMinor,
            rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
        ).coerceIn(0L, 1_000L) / 1000f
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = tokens.cardSurface),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, tokens.hairline),
    ) {
        Column(
            modifier = Modifier.padding(HengjiSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryAvatar(category = asset.categoryLabel, size = 38.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            asset.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${asset.categoryLabel} · ${asset.variant}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(HengjiSpacing.xs))
                StatusPill(
                    text = assetStatusLabel(asset.status),
                    containerColor = if (asset.status == AssetStatus.ACTIVE) tokens.jadeTint else tokens.elevatedSurface,
                    contentColor = if (asset.status == AssetStatus.ACTIVE) tokens.jade else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HengjiInsetPanel(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("净日均成本", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${asset.formatMoney(asset.netDailyCostMinor)} / 天",
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = tokens.jade,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("单次成本", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${asset.formatMoney(asset.costPerUseMinor)} / 次",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "总投入 ${asset.formatMoney(asset.totalCostMinor)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "残值 ${asset.formatMoney(asset.currentValueMinor)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = tokens.assetInk,
                    fontWeight = FontWeight.Medium,
                )
            }
            LinearProgressIndicator(
                progress = { retentionFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = tokens.assetInk,
                trackColor = tokens.insetWell,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "持有 ${asset.ownedDays} 天 · 使用 ${asset.usageCount} 次",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val badge = warrantyLabel(asset.warrantyDaysRemaining)
                if (badge != null) {
                    val urgent = (asset.warrantyDaysRemaining ?: 0) in 0..30
                    StatusPill(
                        text = badge,
                        containerColor = if (urgent) tokens.warningTint else tokens.elevatedSurface,
                        contentColor = if (urgent) tokens.warningInk else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    StatusPill(saleTargetStatusLabel(asset.saleTarget.status))
                }
            }
        }
    }
}

@Composable
private fun AssetDetailDialog(
    asset: DemoAsset,
    onRecordUsage: () -> Unit,
    onAddManualQuote: () -> Unit,
    onEditSaleTarget: () -> Unit,
    onEditAsset: () -> Unit,
    onAddMaintenanceCost: () -> Unit,
    onDismiss: () -> Unit,
) {
    var usageRecorded by remember(asset.id) { mutableStateOf(false) }
    val tokens = HengjiTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.cardSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
            ) {
                CategoryAvatar(category = asset.categoryLabel, size = 36.dp)
                Column {
                    Text(asset.name)
                    Text(
                        "${asset.variant} · ${assetStatusLabel(asset.status)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
            ) {
                HengjiInsetPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.sm)) {
                        DetailMetric(
                            "总拥有成本",
                            asset.formatMoney(asset.totalCostMinor),
                            "购买与 ${asset.maintenanceCount} 笔维护共 ${asset.formatMoney(asset.maintenanceTotalMinor)}",
                        )
                        HorizontalDivider(color = tokens.hairline)
                        DetailMetric("日均拥有成本", asset.formatMoney(asset.dailyCostMinor), "已拥有 ${asset.ownedDays} 天")
                        HorizontalDivider(color = tokens.hairline)
                        DetailMetric("净日均成本", asset.formatMoney(asset.netDailyCostMinor), "扣除当前残值")
                        HorizontalDivider(color = tokens.hairline)
                        DetailMetric("单次使用成本", asset.formatMoney(asset.costPerUseMinor), "记录 ${asset.usageCount} 次使用")
                        warrantyLabel(asset.warrantyDaysRemaining)?.let { warrantyText ->
                            HorizontalDivider(color = tokens.hairline)
                            DetailMetric("保修状态", warrantyText, "截止 ${asset.warrantyEndsOn ?: ""}")
                        }
                    }
                }
                if (asset.maintenanceItems.isNotEmpty()) {
                    HengjiInsetPanel(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("维护与配件明细", style = MaterialTheme.typography.labelLarge)
                            asset.maintenanceItems.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${item.occurredOn} · ${item.description ?: "维护/配件"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        formatMoney(item.amountMinor, currencyCode = item.currencyCode),
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                    )
                                }
                            }
                        }
                    }
                }
                Text("二手市场比价", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${asset.formatMoney(asset.marketLowMinor)} – ${asset.formatMoney(asset.marketHighMinor)}",
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = tokens.assetInk,
                )
                LinearProgressIndicator(
                    progress = { asset.marketConfidence / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = tokens.assetInk,
                    trackColor = tokens.insetWell,
                )
                Text(
                    "置信度 ${asset.marketConfidence}% · ${asset.quoteUpdatedLabel}。此价格不是实时行情。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (asset.marketMedianMinor == null) {
                        "已有 ${asset.quoteCount} 条报价；样本或置信度不足，仅展示区间，不把单点当作市场价。"
                    } else {
                        "已有 ${asset.quoteCount} 条报价；可呈现中位数 ${asset.formatMoney(asset.marketMedianMinor)}。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = tokens.hairline)
                SaleTargetSection(asset = asset, onEdit = onEditSaleTarget)
                FilledTonalButton(
                    onClick = onAddManualQuote,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("添加手工二手报价")
                }
                OutlinedButton(
                    onClick = onAddMaintenanceCost,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("记录维护/配件费")
                }
                OutlinedButton(
                    onClick = onEditAsset,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("编辑物品与保修")
                }
                Button(
                    onClick = {
                        onRecordUsage()
                        usageRecorded = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !usageRecorded,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text(if (usageRecorded) "已记录本次使用" else "记录一次使用")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

private fun assetStatusLabel(status: AssetStatus): String = when (status) {
    AssetStatus.ACTIVE -> "使用中"
    AssetStatus.STORED -> "闲置中"
    AssetStatus.SOLD -> "已出售"
    AssetStatus.DISPOSED -> "已处置"
}

private fun warrantyLabel(daysRemaining: Int?): String? = when {
    daysRemaining == null -> null
    daysRemaining >= 0 -> "保修剩 $daysRemaining 天"
    else -> "已过保"
}

@Composable
private fun SaleTargetSection(
    asset: DemoAsset,
    onEdit: () -> Unit,
) {
    val projection = asset.saleTarget
    val tokens = HengjiTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("出售目标", style = MaterialTheme.typography.titleMedium)
        StatusPill(
            text = saleTargetStatusLabel(projection.status),
            containerColor = if (projection.status == SaleTargetStatus.REACHED) {
                tokens.jadeTint
            } else {
                tokens.elevatedSurface
            },
            contentColor = if (projection.status == SaleTargetStatus.REACHED) {
                tokens.jade
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
    Text(
        projection.targetPriceMinor?.let { "目标价 ${asset.formatMoney(it)}" } ?: "未设置出售目标价",
        style = MaterialTheme.typography.titleSmall.tabular(),
    )
    Text(
        saleTargetSupportingText(asset),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        "仅在你打开恒迹时根据本机报价更新；不会发送系统通知，也不会在后台联网。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FilledTonalButton(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (projection.status == SaleTargetStatus.NOT_SET) "设置出售目标价" else "修改出售目标价")
    }
}

@Composable
private fun SaleTargetDialog(
    asset: DemoAsset,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit,
) {
    val scale = remember(asset.currencyCode) {
        if (asset.currencyCode.length == 3 && asset.currencyCode.all { it in 'A'..'Z' }) {
            CurrencyCode(asset.currencyCode).minorUnitScale()
        } else {
            2
        }
    }
    var amount by remember(asset.id, asset.currencyCode) {
        mutableStateOf(
            asset.saleTarget.targetPriceMinor?.let { formatMinorUnitsInput(it, asset.currencyCode) }.orEmpty(),
        )
    }
    val targetMinor = parseMoneyToMinor(amount, asset.currencyCode)
    val invalid = amount.isNotEmpty() && (targetMinor == null || targetMinor <= 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HengjiTokens.colors.cardSurface,
        title = { Text(if (asset.saleTarget.targetPriceMinor == null) "设置出售目标价" else "修改出售目标价") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md)) {
                Text(
                    "目标价使用物品的购买币种 ${asset.currencyCode}，金额会按最小货币单位精确保存。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = MoneyInputSanitizer.sanitize(it, maxDecimals = scale) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("出售目标价") },
                    prefix = { Text(currencyDisplayPrefix(asset.currencyCode)) },
                    singleLine = true,
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    supportingText = {
                        Text(
                            when {
                                invalid && targetMinor == null ->
                                    if (scale == 0) "请输入整数金额" else "请输入最多 $scale 位小数"
                                invalid -> "目标价必须大于 0"
                                else -> "示例报价不会触发“已达到”状态"
                            },
                        )
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(targetMinor) },
                enabled = targetMinor != null && targetMinor > 0,
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (asset.saleTarget.targetPriceMinor != null) {
                    TextButton(onClick = { onSave(null) }) { Text("清除目标价") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun saleTargetStatusLabel(status: SaleTargetStatus): String = when (status) {
    SaleTargetStatus.NOT_SET -> "未设置"
    SaleTargetStatus.WAITING -> "等待达到"
    SaleTargetStatus.REACHED -> "已达到"
    SaleTargetStatus.INSUFFICIENT_SAMPLE -> "样本不足"
    SaleTargetStatus.STALE_QUOTES -> "报价过期"
    SaleTargetStatus.DEMO_ONLY -> "仅示例不可触发"
}

private fun saleTargetSupportingText(asset: DemoAsset): String {
    val target = asset.saleTarget
    return when (target.status) {
        SaleTargetStatus.NOT_SET -> "设置后可在应用内查看可信二手报价是否达到预期。"
        SaleTargetStatus.WAITING -> "可信非示例报价中位数 ${
            target.observedMedianMinor?.let(asset::formatMoney) ?: "暂不可用"
        }，尚未达到目标。${staleQuoteSuffix(target.rejectedStaleQuoteCount)}"
        SaleTargetStatus.REACHED -> "可信非示例报价中位数 ${
            target.observedMedianMinor?.let(asset::formatMoney) ?: "暂不可用"
        }，已经达到目标。${staleQuoteSuffix(target.rejectedStaleQuoteCount)}"
        SaleTargetStatus.INSUFFICIENT_SAMPLE -> "非示例报价样本或置信度不足，暂不判断是否达到目标。"
        SaleTargetStatus.STALE_QUOTES -> "现有非示例报价均已超过 90 天，需要补充较新的报价。"
        SaleTargetStatus.DEMO_ONLY -> "当前只有明确标注的示例报价；示例数据不会触发目标价。"
    }
}

private fun staleQuoteSuffix(count: Int): String =
    if (count > 0) " 已忽略 $count 条超过 90 天的报价。" else ""

private fun DemoAsset.formatMoney(minorUnits: Long): String =
    formatMoney(minorUnits = minorUnits, currencyCode = currencyCode)

@Composable
private fun DetailMetric(label: String, value: String, supporting: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Bold)
    }
}
