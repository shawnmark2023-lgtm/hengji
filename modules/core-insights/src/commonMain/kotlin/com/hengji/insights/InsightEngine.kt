package com.hengji.insights

import com.hengji.domain.Asset
import com.hengji.domain.AssetId
import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.DateRange
import com.hengji.domain.MaintenanceCost
import com.hengji.domain.MarketEstimate
import com.hengji.domain.MarketQuote
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionKind
import com.hengji.domain.UsageEvent
import kotlinx.datetime.LocalDate

data class InsightRuleConfig(
    val categoryConcentrationBasisPoints: Long = 3_500,
    val merchantConcentrationBasisPoints: Long = 3_000,
    val budgetPaceBasisPoints: Long = 12_000,
    val trendIncreaseBasisPoints: Long = 2_000,
    val optimizationTargetBasisPoints: Long = 1_000,
    val largeExpenseMultipleBasisPoints: Long = 30_000,
) {
    init {
        require(categoryConcentrationBasisPoints in 0..10_000)
        require(merchantConcentrationBasisPoints in 0..10_000)
        require(budgetPaceBasisPoints >= 10_000)
        require(trendIncreaseBasisPoints >= 0)
        require(optimizationTargetBasisPoints in 0..10_000)
        require(largeExpenseMultipleBasisPoints >= 10_000)
    }
}

data class InsightSnapshot(
    val asOf: LocalDate,
    val currency: CurrencyCode,
    val currentPeriod: DateRange,
    val previousPeriod: DateRange,
    val transactions: List<Transaction>,
    val budgets: List<Budget> = emptyList(),
    val assets: List<Asset> = emptyList(),
    val maintenanceCosts: List<MaintenanceCost> = emptyList(),
    val usageEvents: List<UsageEvent> = emptyList(),
    val marketEstimates: Map<AssetId, MarketEstimate> = emptyMap(),
    val marketQuotes: List<MarketQuote> = emptyList(),
)

class InsightEngine(
    private val config: InsightRuleConfig = InsightRuleConfig(),
    private val assetConfig: AssetOpportunityConfig = AssetOpportunityConfig(),
) {
    fun generate(
        snapshot: InsightSnapshot,
        preferences: InsightPreferences = InsightPreferences(),
        nowEpochMillis: Long = 0L,
    ): List<Insight> {
        require(snapshot.currentPeriod.days > 0 && snapshot.previousPeriod.days > 0) {
            "Insight periods cannot be empty"
        }
        val index = buildLedgerIndex(snapshot)
        val insights = buildList {
            addCategoryInsights(snapshot, index.currentPeriodSpending)
            addTrendInsight(snapshot, index.currentPeriodSpending, index.previousPeriodSpending)
            addBudgetInsights(snapshot, index.currentPeriodSpending, index.previousPeriodSpending)
            addMerchantInsights(snapshot, index.currentPeriodSpending)
            addLargeExpenseInsights(snapshot, index.currentPeriodExpenses)
            addDuplicateInsights(index.activeUnrefundedMerchantExpenses, snapshot.currency)
            addSubscriptionInsights(index.activeUnrefundedMerchantExpenses, snapshot.currency)
            addAll(
                PriceTargetAnalyzer.analyze(
                    assets = snapshot.assets,
                    quotes = snapshot.marketQuotes,
                    asOf = snapshot.asOf,
                ),
            )
            addAll(
                AssetOpportunityAnalyzer.analyze(
                    assets = snapshot.assets,
                    maintenanceCosts = snapshot.maintenanceCosts,
                    usageEvents = snapshot.usageEvents,
                    asOf = snapshot.asOf,
                    marketEstimates = snapshot.marketEstimates,
                    config = assetConfig,
                ),
            )
        }
        return InsightRanker.rank(insights, preferences, nowEpochMillis)
    }

    private class IndexedLedger(
        val currentPeriodSpending: List<Transaction>,
        val previousPeriodSpending: List<Transaction>,
        val currentPeriodExpenses: List<Transaction>,
        val activeUnrefundedMerchantExpenses: List<Transaction>,
    )

    private fun buildLedgerIndex(snapshot: InsightSnapshot): IndexedLedger {
        val activeTransactions = ArrayList<Transaction>(snapshot.transactions.size)
        val currentSpending = ArrayList<Transaction>()
        val previousSpending = ArrayList<Transaction>()
        val currentExpenses = ArrayList<Transaction>()
        for (tx in snapshot.transactions) {
            if (tx.isDeleted) continue
            activeTransactions.add(tx)
            if (tx.kind != TransactionKind.INCOME) {
                val inCurrent = tx.bookedOn in snapshot.currentPeriod
                val inPrevious = tx.bookedOn in snapshot.previousPeriod
                if (inCurrent || inPrevious) {
                    require(tx.amount.currency == snapshot.currency) {
                        "Spending metrics cannot mix currencies; convert before analysis"
                    }
                    if (inCurrent) {
                        currentSpending.add(tx)
                        if (tx.kind == TransactionKind.EXPENSE) {
                            currentExpenses.add(tx)
                        }
                    }
                    if (inPrevious) {
                        previousSpending.add(tx)
                    }
                }
            }
        }
        val refundedIds = fullyRefundedExpenseIds(activeTransactions)
        val unrefundedMerchantExpenses = ArrayList<Transaction>()
        for (tx in activeTransactions) {
            if (tx.kind == TransactionKind.EXPENSE && tx.merchant != null && tx.id !in refundedIds) {
                require(tx.amount.currency == snapshot.currency) {
                    "Detection cannot mix currencies"
                }
                unrefundedMerchantExpenses.add(tx)
            }
        }
        return IndexedLedger(
            currentPeriodSpending = currentSpending,
            previousPeriodSpending = previousSpending,
            currentPeriodExpenses = currentExpenses,
            activeUnrefundedMerchantExpenses = unrefundedMerchantExpenses,
        )
    }

    private fun MutableList<Insight>.addCategoryInsights(
        snapshot: InsightSnapshot,
        currentPeriodSpending: List<Transaction>,
    ) {
        val breakdown = SpendingMetrics.categoryBreakdownFromSpending(
            currentPeriodSpending,
            snapshot.currentPeriod,
            snapshot.currency,
        )
        val activeCategoryCount = breakdown.categories.count { it.netSpend.minorUnits > 0 }
        val effectiveThreshold = if (activeCategoryCount >= 5) {
            minOf(config.categoryConcentrationBasisPoints, 2_600L)
        } else {
            config.categoryConcentrationBasisPoints
        }
        breakdown.categories.filter {
            it.netSpend.minorUnits > 0 && (it.shareBasisPoints ?: Long.MIN_VALUE) >= effectiveThreshold
        }.forEach { category ->
            val impact = category.netSpend.multiplyAndDivide(config.optimizationTargetBasisPoints, 10_000)
            add(
                Insight(
                    id = "category-concentration:${category.categoryId.value}:${snapshot.currentPeriod.startInclusive}",
                    deduplicationKey = "category:${category.categoryId.value}:concentration",
                    type = InsightType.CATEGORY_CONCENTRATION,
                    title = "Review ${category.categoryId.value} spending",
                    summary = "This category represents a large share of net spending in the current period.",
                    evidence = listOf(
                        InsightEvidence(
                            code = "category.share",
                            observed = EvidenceValue.BasisPoints(category.shareBasisPoints ?: 0),
                            threshold = EvidenceValue.BasisPoints(effectiveThreshold),
                            relatedIds = listOf(category.categoryId.value),
                        ),
                        InsightEvidence("category.net_spend", EvidenceValue.Amount(category.netSpend)),
                    ),
                    estimatedImpact = impact,
                    impact = RuleScore((category.shareBasisPoints ?: 0).coerceIn(0L, 10_000L).toInt()),
                    confidence = RuleScore(9_500),
                    actionability = RuleScore(7_500),
                    action = InsightAction("transactions.filter_category", "Review category transactions", category.categoryId.value),
                ),
            )
        }
    }

    private fun MutableList<Insight>.addTrendInsight(
        snapshot: InsightSnapshot,
        currentPeriodSpending: List<Transaction>,
        previousPeriodSpending: List<Transaction>,
    ) {
        val trend = SpendingMetrics.compareSpendingPeriods(
            currentRows = currentPeriodSpending,
            previousRows = previousPeriodSpending,
            currentPeriod = snapshot.currentPeriod,
            previousPeriod = snapshot.previousPeriod,
            currency = snapshot.currency,
        )
        val change = trend.changeBasisPoints ?: return
        if (change < config.trendIncreaseBasisPoints || trend.delta.minorUnits <= 0) return
        add(
            Insight(
                id = "spending-trend:${snapshot.currentPeriod.startInclusive}",
                deduplicationKey = "spending:trend-increase",
                type = InsightType.SPENDING_TREND,
                title = "Spending increased from the previous period",
                summary = "Net expenses are above the comparison period after refunds are applied to their booking dates.",
                evidence = listOf(
                    InsightEvidence(
                        "spending.change",
                        EvidenceValue.BasisPoints(change),
                        EvidenceValue.BasisPoints(config.trendIncreaseBasisPoints),
                    ),
                    InsightEvidence("spending.delta", EvidenceValue.Amount(trend.delta)),
                    InsightEvidence("spending.previous", EvidenceValue.Amount(trend.previousNetSpend)),
                ),
                estimatedImpact = trend.delta,
                impact = RuleScore(change.coerceIn(0L, 10_000L).toInt()),
                confidence = RuleScore(9_500),
                actionability = RuleScore(6_500),
                action = InsightAction("analytics.compare_periods", "Compare changed categories"),
            ),
        )
    }

    private fun MutableList<Insight>.addBudgetInsights(
        snapshot: InsightSnapshot,
        currentPeriodSpending: List<Transaction>,
        previousPeriodSpending: List<Transaction>,
    ) {
        snapshot.budgets.forEach { budget ->
            require(budget.amount.currency == snapshot.currency) { "Budgets must use snapshot currency" }
            val burn = when (budget.period) {
                snapshot.currentPeriod ->
                    SpendingMetrics.budgetBurnFromPeriodSpending(budget, currentPeriodSpending, snapshot.asOf)
                snapshot.previousPeriod ->
                    SpendingMetrics.budgetBurnFromPeriodSpending(budget, previousPeriodSpending, snapshot.asOf)
                else -> SpendingMetrics.budgetBurn(budget, snapshot.transactions, snapshot.asOf)
            }
            val pace = burn.paceBasisPoints ?: return@forEach
            val projected = burn.projectedPeriodSpend ?: return@forEach
            if (pace < config.budgetPaceBasisPoints || projected <= budget.amount) return@forEach
            val overrun = projected - budget.amount
            add(
                Insight(
                    id = "budget-pace:${budget.id}:${snapshot.asOf}",
                    deduplicationKey = "budget:${budget.id}:pace",
                    type = InsightType.BUDGET_PACE,
                    title = "${budget.id} budget is burning quickly",
                    summary = "Current pace projects spending above the configured period budget.",
                    evidence = listOf(
                        InsightEvidence(
                            "budget.pace",
                            EvidenceValue.BasisPoints(pace),
                            EvidenceValue.BasisPoints(config.budgetPaceBasisPoints),
                            listOf(budget.id),
                        ),
                        InsightEvidence("budget.projected", EvidenceValue.Amount(projected)),
                        InsightEvidence("budget.limit", EvidenceValue.Amount(budget.amount)),
                    ),
                    estimatedImpact = overrun,
                    impact = RuleScore((pace - 10_000L).coerceIn(1_000L, 10_000L).toInt()),
                    confidence = RuleScore(if (burn.elapsedDays * 4 >= burn.totalDays) 9_000 else 7_000),
                    actionability = RuleScore(9_000),
                    action = InsightAction("budget.review", "Review remaining budget", budget.id),
                ),
            )
        }
    }

    private fun MutableList<Insight>.addMerchantInsights(
        snapshot: InsightSnapshot,
        currentPeriodSpending: List<Transaction>,
    ) {
        val merchants = SpendingMetrics.merchantConcentrationFromSpending(
            currentPeriodSpending,
            snapshot.currency,
        )
        for (merchant in merchants) {
            if (merchant.netSpend.minorUnits <= 0) continue
            val share = merchant.shareBasisPoints ?: continue
            val highFrequency = merchant.transactionCount >= 8 && share >= 400L
            if (share < config.merchantConcentrationBasisPoints && !highFrequency) continue
            val effectiveThreshold = if (share >= config.merchantConcentrationBasisPoints) {
                config.merchantConcentrationBasisPoints
            } else {
                400L
            }
            val frequencyScore = merchant.transactionCount.toLong() * 350L
            add(
                Insight(
                    id = "merchant-concentration:${merchant.merchant.normalizedName}:${snapshot.currentPeriod.startInclusive}",
                    deduplicationKey = "merchant:${merchant.merchant.normalizedName}:concentration",
                    type = InsightType.MERCHANT_CONCENTRATION,
                    title = "Spending is concentrated at ${merchant.merchant.displayName}",
                    summary = "One merchant accounts for a high share or repeat frequency of merchant-tagged net spending.",
                    evidence = listOf(
                        InsightEvidence(
                            "merchant.share",
                            EvidenceValue.BasisPoints(share),
                            EvidenceValue.BasisPoints(effectiveThreshold),
                        ),
                        InsightEvidence("merchant.net_spend", EvidenceValue.Amount(merchant.netSpend)),
                        InsightEvidence("merchant.transactions", EvidenceValue.Count(merchant.transactionCount.toLong())),
                    ),
                    estimatedImpact = merchant.netSpend.multiplyAndDivide(config.optimizationTargetBasisPoints, 10_000),
                    impact = RuleScore(maxOf(share, frequencyScore).coerceIn(1_500L, 10_000L).toInt()),
                    confidence = RuleScore(if (share >= config.merchantConcentrationBasisPoints) 9_000 else 8_500),
                    actionability = RuleScore(7_500),
                    action = InsightAction("transactions.filter_merchant", "Review merchant transactions", merchant.merchant.normalizedName),
                ),
            )
        }
    }

    private fun MutableList<Insight>.addLargeExpenseInsights(
        snapshot: InsightSnapshot,
        currentPeriodExpenses: List<Transaction>,
    ) {
        SpendingMetrics.largeExpensesFromExpenses(
            currentPeriodExpenses,
            config.largeExpenseMultipleBasisPoints,
        ).take(3).forEach { anomaly ->
            add(
                Insight(
                    id = "large-expense:${anomaly.transaction.id.value}",
                    deduplicationKey = "transaction:${anomaly.transaction.id.value}:large",
                    type = InsightType.LARGE_EXPENSE,
                    title = "Large expense detected",
                    summary = "This expense is materially higher than the period's median expense.",
                    evidence = listOf(
                        InsightEvidence(
                            "expense.multiple",
                            EvidenceValue.BasisPoints(anomaly.multipleBasisPoints ?: 0),
                            EvidenceValue.BasisPoints(config.largeExpenseMultipleBasisPoints),
                            listOf(anomaly.transaction.id.value),
                        ),
                        InsightEvidence("expense.amount", EvidenceValue.Amount(anomaly.transaction.amount)),
                        InsightEvidence("expense.median", EvidenceValue.Amount(anomaly.medianExpense)),
                    ),
                    estimatedImpact = null,
                    impact = RuleScore(((anomaly.multipleBasisPoints ?: 10_000L) / 3L).coerceIn(2_000L, 10_000L).toInt()),
                    confidence = RuleScore(9_500),
                    actionability = RuleScore(5_500),
                    action = InsightAction("transaction.review", "Verify and categorize expense", anomaly.transaction.id.value),
                ),
            )
        }
    }

    private fun MutableList<Insight>.addDuplicateInsights(
        activeExpenses: List<Transaction>,
        currency: CurrencyCode,
    ) {
        require(activeExpenses.all { it.amount.currency == currency })
        DuplicateChargeDetector.detectActive(activeExpenses).forEach { candidate ->
            add(
                Insight(
                    id = "duplicate:${candidate.transactionIds.joinToString("+") { it.value }}",
                    deduplicationKey = "duplicate:${candidate.transactionIds.joinToString("+") { it.value }}",
                    type = InsightType.POSSIBLE_DUPLICATE,
                    title = "Possible duplicate charge from ${candidate.merchant.displayName}",
                    summary = "The same merchant and amount were recorded within the duplicate-charge window.",
                    evidence = listOf(
                        InsightEvidence(
                            "duplicate.count",
                            EvidenceValue.Count(candidate.transactionIds.size.toLong()),
                            EvidenceValue.Count(2),
                            candidate.transactionIds.map { it.value },
                        ),
                        InsightEvidence("duplicate.amount", EvidenceValue.Amount(candidate.amount)),
                    ),
                    estimatedImpact = candidate.amount,
                    impact = RuleScore(8_000),
                    confidence = RuleScore(7_000),
                    actionability = RuleScore(9_500),
                    action = InsightAction("transactions.compare", "Compare possible duplicate charges"),
                ),
            )
        }
    }

    private fun MutableList<Insight>.addSubscriptionInsights(
        activeExpenses: List<Transaction>,
        currency: CurrencyCode,
    ) {
        require(activeExpenses.all { it.amount.currency == currency })
        SubscriptionDetector.detectActive(activeExpenses).forEach { candidate ->
            val target = candidate.merchant.normalizedName
            val cadenceKey = candidate.cadence.name.lowercase()
            val tierAmount = candidate.typicalAmount.minorUnits
            add(
                Insight(
                    id = "subscription:$target:$cadenceKey:$tierAmount",
                    deduplicationKey = "merchant:$target:subscription:$cadenceKey:$tierAmount",
                    type = InsightType.POSSIBLE_SUBSCRIPTION,
                    title = "Possible ${candidate.cadence.name.lowercase()} subscription",
                    summary = "Similar charges recur at a stable interval; confirm before treating them as a subscription.",
                    evidence = listOf(
                        InsightEvidence(
                            "subscription.payment_count",
                            EvidenceValue.Count(candidate.paymentCount.toLong()),
                            EvidenceValue.Count(3),
                            candidate.transactionIds.map { it.value },
                        ),
                        InsightEvidence("subscription.interval", EvidenceValue.Days(candidate.medianIntervalDays)),
                        InsightEvidence("subscription.typical_amount", EvidenceValue.Amount(candidate.typicalAmount)),
                    ),
                    estimatedImpact = candidate.typicalAmount,
                    impact = RuleScore(6_000),
                    confidence = candidate.confidence,
                    actionability = RuleScore(9_000),
                    action = InsightAction("subscription.confirm", "Confirm or dismiss subscription", target),
                ),
            )
        }
    }
}
