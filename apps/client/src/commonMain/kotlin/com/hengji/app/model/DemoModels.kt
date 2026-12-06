package com.hengji.app.model

import com.hengji.app.application.SaleTargetProjection
import com.hengji.app.application.SaleTargetStatus
import com.hengji.domain.AssetStatus
import com.hengji.domain.CurrencyCode
import com.hengji.insights.InsightFeedback
import com.hengji.insights.InsightLearningStage
import com.hengji.insights.PersonalInsightGenerationResult
import com.hengji.insights.PersonalInsightModelAnswer
import com.hengji.insights.PreparedPersonalInsightModelRequest
import com.hengji.insights.InsightType
import com.hengji.data.PersonalAnalysisRecord
import kotlinx.datetime.LocalDate

enum class EntryKind {
    Expense,
    Income,
    Refund,
}

data class DemoTransaction(
    val id: String,
    val merchant: String,
    val category: String,
    val amountMinor: Long,
    val bookedOn: LocalDate,
    val dateLabel: String,
    val sourceLabel: String,
    val kind: EntryKind = EntryKind.Expense,
    val inCurrentPeriod: Boolean = true,
    val note: String? = null,
    val currencyCode: String = "CNY",
    val originalTransactionId: String? = null,
) {
    val monthKey: String
        get() = "${bookedOn.year} 年 ${bookedOn.month.ordinal + 1} 月"
}

object HengjiCategories {
    val entries: List<Pair<String, String>> = listOf(
        "dining" to "餐饮",
        "transport" to "交通",
        "home" to "居家",
        "digital" to "数码",
        "clothing" to "服饰",
        "medical" to "医疗",
        "entertainment" to "娱乐",
        "education" to "学习",
        "other" to "其他",
    )

    val labels: List<String> = entries.map { it.second }

    private val idByLabel: Map<String, String> = entries.associate { (id, label) -> label to id }
    private val labelById: Map<String, String> = entries.toMap()

    fun idForLabel(label: String): String = idByLabel[label] ?: "other"

    fun labelForId(id: String): String = labelById[id] ?: "其他"
}

data class DemoMaintenanceItem(
    val id: String,
    val occurredOn: LocalDate,
    val amountMinor: Long,
    val currencyCode: String,
    val description: String? = null,
)

data class DemoAsset(
    val id: String,
    val name: String,
    val variant: String,
    val ownedDays: Int,
    val usageCount: Int,
    val totalCostMinor: Long,
    val currentValueMinor: Long,
    val marketLowMinor: Long,
    val marketHighMinor: Long,
    val marketMedianMinor: Long? = null,
    val quoteCount: Int = 0,
    val marketConfidence: Int,
    val quoteUpdatedLabel: String,
    val currencyCode: String = "CNY",
    val saleTarget: SaleTargetProjection = SaleTargetProjection(
        status = SaleTargetStatus.NOT_SET,
        targetPriceMinor = null,
    ),
    val dailyCostMinor: Long = totalCostMinor / ownedDays.coerceAtLeast(1),
    val netDailyCostMinor: Long = (totalCostMinor - currentValueMinor) / ownedDays.coerceAtLeast(1),
    val costPerUseMinor: Long = (totalCostMinor - currentValueMinor) / usageCount.coerceAtLeast(1),
    val categoryLabel: String = "数码",
    val status: AssetStatus = AssetStatus.ACTIVE,
    val purchasedOn: LocalDate? = null,
    val warrantyEndsOn: LocalDate? = null,
    val warrantyDaysRemaining: Int? = null,
    val maintenanceTotalMinor: Long = 0L,
    val maintenanceCount: Int = 0,
    val maintenanceItems: List<DemoMaintenanceItem> = emptyList(),
) {
    init {
        require(ownedDays >= 0)
        require(usageCount >= 0)
        require(quoteCount >= 0)
        require(marketConfidence in 0..100)
    }
}

enum class InsightPriority {
    High,
    Medium,
    Low,
}

data class DemoInsight(
    val deduplicationKey: String,
    val type: InsightType,
    val title: String,
    val summary: String,
    val evidence: String,
    val action: String,
    val impactMinor: Long,
    val confidence: Int,
    val priority: InsightPriority,
    val feedback: InsightFeedback = InsightFeedback.NEW,
    val personalizationReason: String? = null,
    val modelDisclosure: String? = null,
    val actionCode: String = "",
    val actionTargetId: String? = null,
)

data class DetectedSubscriptionItem(
    val merchantName: String,
    val cadenceLabel: String,
    val typicalAmountMinor: Long,
    val monthlyEquivalentMinor: Long,
    val annualEquivalentMinor: Long,
    val paymentCount: Int,
    val nextExpectedLabel: String,
    val currencyCode: String = "CNY",
)

data class MonthlyCashflowPoint(
    val monthLabel: String,
    val spendMinor: Long,
    val incomeMinor: Long,
)

data class TopMerchantSpend(
    val merchantName: String,
    val netSpendMinor: Long,
    val transactionCount: Int,
)

data class LocalFinanceSnapshot(
    val activeCnyTransactionCount: Int,
    val currentMonthSpendMinor: Long,
    val currentMonthIncomeMinor: Long,
    val savingsRateBasisPoints: Long?,
    val dailyAverageSpendMinor: Long,
    val sixMonthTrend: List<MonthlyCashflowPoint>,
    val topMerchants: List<TopMerchantSpend>,
    val foreignCurrencyCounts: Map<String, Int>,
    val referencePeriodLabel: String? = null,
)

data class PersonalInsightFeed(
    val items: List<DemoInsight>,
    val learningStage: InsightLearningStage,
    val learningPercent: Int,
    val observedTransactionCount: Int,
    val observedDays: Int,
    val feedbackCount: Int,
    val observedExpenseMonthCount: Int = 0,
    val firstAnalysisEligible: Boolean = false,
    val daysUntilFirstAnalysis: Int = 90,
    val detectedSubscriptions: List<DetectedSubscriptionItem> = emptyList(),
    val localFinanceSnapshot: LocalFinanceSnapshot? = null,
) {
    init {
        require(learningPercent in 0..100)
        require(observedTransactionCount >= 0 && observedDays >= 0 && feedbackCount >= 0)
        require(observedExpenseMonthCount >= 0 && daysUntilFirstAnalysis >= 0)
    }
}

data class PersonalInsightComputation(
    val feed: PersonalInsightFeed,
    val modelRequest: PreparedPersonalInsightModelRequest?,
)

fun PersonalInsightFeed.withModelResult(
    result: PersonalInsightGenerationResult.Generated?,
): PersonalInsightFeed {
    if (result == null) return this
    return copy(
        items = items.map { insight ->
            if (insight.deduplicationKey != result.localDeduplicationKey) {
                insight
            } else {
                insight.copy(
                    title = result.answer.headline.trim(),
                    summary = result.answer.summary.trim(),
                    action = result.answer.actionLabel.trim(),
                    modelDisclosure = result.providerDisclosure,
                )
            }
        },
    )
}

fun PersonalAnalysisRecord.toGeneratedModelResult(): PersonalInsightGenerationResult.Generated =
    PersonalInsightGenerationResult.Generated(
        localDeduplicationKey = localDeduplicationKey,
        answer = PersonalInsightModelAnswer(
            candidateKey = "saved-local-analysis",
            headline = headline,
            summary = summary,
            evidenceCodes = evidenceCodes,
            actionLabel = actionLabel,
        ),
        providerDisclosure = "由恒迹内置本机模型生成；数据未离开设备，金额与依据以账本计算为准。",
    )

fun PersonalInsightGenerationResult.Generated.toPersonalAnalysisRecord(
    createdAtEpochMillis: Long,
): PersonalAnalysisRecord = PersonalAnalysisRecord(
    createdAtEpochMillis = createdAtEpochMillis,
    localDeduplicationKey = localDeduplicationKey,
    headline = answer.headline.trim(),
    summary = answer.summary.trim(),
    actionLabel = answer.actionLabel.trim(),
    evidenceCodes = answer.evidenceCodes,
)

private val demoAsOf = LocalDate(2026, 7, 15)
val sampleTransactions: List<DemoTransaction> = DomainDemoData.transactions(DomainDemoData.initialSnapshot, demoAsOf)
val sampleAssets: List<DemoAsset> = DomainDemoData.assets(DomainDemoData.initialSnapshot, demoAsOf)
val sampleInsights: List<DemoInsight> = DomainDemoData.insights(
    snapshot = DomainDemoData.initialSnapshot,
    asOf = demoAsOf,
    nowEpochMillis = 0,
)

private val MONEY_INPUT_REGEX = Regex("^-?\\d+(?:\\.(\\d+))?$")

private fun minorUnitScaleFor(currencyCode: String): Int =
    if (currencyCode.length == 3 && currencyCode.all { it in 'A'..'Z' }) {
        CurrencyCode(currencyCode).minorUnitScale()
    } else {
        2
    }

private fun powerOfTen(scale: Int): Long {
    var factor = 1L
    repeat(scale) { factor *= 10L }
    return factor
}

fun formatMoney(
    minorUnits: Long,
    showSign: Boolean = false,
    currencyCode: String = "CNY",
): String {
    val scale = minorUnitScaleFor(currencyCode)
    val factor = powerOfTen(scale)
    val negative = minorUnits < 0
    val absWhole = if (negative) -(minorUnits / factor) else minorUnits / factor
    val absFrac = kotlin.math.abs(minorUnits % factor)
    val whole = absWhole.toString()
    val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
    val prefix = when {
        negative -> "−"
        showSign && minorUnits > 0 -> "+"
        else -> ""
    }
    return if (scale == 0) {
        "$prefix${currencyDisplayPrefix(currencyCode)}$grouped"
    } else {
        val frac = absFrac.toString().padStart(scale, '0')
        "$prefix${currencyDisplayPrefix(currencyCode)}$grouped.$frac"
    }
}

internal fun formatMinorUnitsInput(
    minorUnits: Long,
    currencyCode: String = "CNY",
): String {
    val scale = minorUnitScaleFor(currencyCode)
    val factor = powerOfTen(scale)
    val negative = minorUnits < 0
    val absWhole = if (negative) -(minorUnits / factor) else minorUnits / factor
    val absFrac = kotlin.math.abs(minorUnits % factor)
    val sign = if (negative) "-" else ""
    return if (scale == 0) {
        "$sign$absWhole"
    } else {
        "$sign$absWhole.${absFrac.toString().padStart(scale, '0')}"
    }
}

fun currencyDisplayPrefix(currencyCode: String): String = when (currencyCode) {
    "CNY" -> "¥"
    "USD" -> "$"
    "EUR" -> "€"
    "GBP" -> "£"
    "JPY" -> "¥"
    else -> "$currencyCode "
}

fun parseMoneyToMinor(input: String, currencyCode: String = "CNY"): Long? {
    val normalized = input.trim().replace(",", "").removePrefix("¥")
    val match = MONEY_INPUT_REGEX.matchEntire(normalized) ?: return null
    val scale = minorUnitScaleFor(currencyCode)
    val fraction = match.groupValues[1]
    if (fraction.length > scale) return null
    val factor = powerOfTen(scale)
    val negative = normalized.startsWith('-')
    val unsigned = normalized.removePrefix("-")
    val parts = unsigned.split('.', limit = 2)
    val whole = parts[0].toLongOrNull() ?: return null
    val cents = if (scale == 0) {
        0L
    } else {
        parts.getOrElse(1) { "" }.padEnd(scale, '0').toLongOrNull() ?: return null
    }
    if (whole > (Long.MAX_VALUE - cents) / factor) return null
    val minor = whole * factor + cents
    return if (negative) -minor else minor
}
