package com.hengji.insights

import com.hengji.domain.CurrencyCode
import com.hengji.domain.ExactMath
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import kotlinx.datetime.LocalDate

enum class SubscriptionCadence(val minimumDays: Int, val maximumDays: Int) {
    WEEKLY(5, 9),
    MONTHLY(25, 35),
    QUARTERLY(80, 100),
    YEARLY(350, 380),
}

data class SubscriptionCandidate(
    val merchant: Merchant,
    val cadence: SubscriptionCadence,
    val typicalAmount: Money,
    val paymentCount: Int,
    val medianIntervalDays: Int,
    val nextExpectedOn: LocalDate,
    val confidence: RuleScore,
    val transactionIds: List<TransactionId>,
)

data class SubscriptionDetectorConfig(
    val minimumPayments: Int = 3,
    val amountToleranceBasisPoints: Long = 750,
) {
    init {
        require(minimumPayments >= 3) { "Subscription detection requires at least three payments" }
        require(amountToleranceBasisPoints in 0..5_000) { "Amount tolerance must be between 0% and 50%" }
    }
}

object SubscriptionDetector {
    fun detect(
        transactions: Iterable<Transaction>,
        currency: CurrencyCode,
        config: SubscriptionDetectorConfig = SubscriptionDetectorConfig(),
    ): List<SubscriptionCandidate> {
        val expenses = activeUnrefundedMerchantExpenses(transactions, currency)
        return detectActive(expenses, config)
    }

    internal fun detectActive(
        expenses: List<Transaction>,
        config: SubscriptionDetectorConfig = SubscriptionDetectorConfig(),
    ): List<SubscriptionCandidate> {
        return expenses.groupBy { it.merchant!!.normalizedName }.flatMap { (_, merchantRows) ->
            clusterByAmount(merchantRows, config.amountToleranceBasisPoints)
                .mapNotNull { cluster ->
                    candidateFor(cluster.sortedWith(compareBy<Transaction> { it.bookedOn }.thenBy { it.id.value }), config)
                }
        }.sortedWith(
            compareByDescending<SubscriptionCandidate> { it.confidence.basisPoints }
                .thenByDescending { it.typicalAmount.minorUnits }
                .thenBy { it.merchant.normalizedName }
                .thenBy { it.cadence.ordinal },
        )
    }

    private fun clusterByAmount(
        rows: List<Transaction>,
        amountToleranceBasisPoints: Long,
    ): List<List<Transaction>> {
        if (rows.isEmpty()) return emptyList()
        val sorted = rows.sortedBy { it.amount.minorUnits }
        val maxSpreadBasisPoints = (amountToleranceBasisPoints * 2).coerceAtMost(10_000L)
        val clusters = mutableListOf<MutableList<Transaction>>()
        sorted.forEach { row ->
            val current = clusters.lastOrNull()
            if (current == null) {
                clusters += mutableListOf(row)
            } else {
                val count = current.size
                val medianUnits = if (count % 2 == 1) {
                    current[count / 2].amount.minorUnits
                } else {
                    val lower = current[count / 2 - 1].amount.minorUnits
                    lower + (current[count / 2].amount.minorUnits - lower) / 2
                }
                val anchor = Money(medianUnits, row.amount.currency)
                if (
                    withinAmountTolerance(row.amount, anchor, amountToleranceBasisPoints) &&
                    withinAmountTolerance(row.amount, current[0].amount, maxSpreadBasisPoints)
                ) {
                    current += row
                } else {
                    clusters += mutableListOf(row)
                }
            }
        }
        return clusters
    }

    private fun candidateFor(
        rows: List<Transaction>,
        config: SubscriptionDetectorConfig,
    ): SubscriptionCandidate? {
        if (rows.size < config.minimumPayments) return null
        val medianAmount = SpendingMetrics.medianMoney(rows.map { it.amount })
        if (medianAmount.minorUnits <= 0) return null
        val stableAmountRows = rows.filter {
            withinAmountTolerance(it.amount, medianAmount, config.amountToleranceBasisPoints)
        }
        if (stableAmountRows.size < config.minimumPayments) return null

        val intervals = stableAmountRows.zipWithNext { first, second ->
            ExactMath.subtract(second.bookedOn.toEpochDays(), first.bookedOn.toEpochDays())
        }.filter { it > 0 }
        if (intervals.size < config.minimumPayments - 1) return null
        val medianInterval = medianLong(intervals).also {
            require(it <= Int.MAX_VALUE) { "Subscription interval exceeds supported day range" }
        }.toInt()
        val cadence = SubscriptionCadence.entries.firstOrNull {
            medianInterval in it.minimumDays..it.maximumDays
        } ?: return null
        val consistentIntervals = intervals.count { it in cadence.minimumDays..cadence.maximumDays }
        if (consistentIntervals * 4 < intervals.size * 3) return null

        val amountConsistency = stableAmountRows.size * 10_000 / rows.size
        val intervalConsistency = consistentIntervals * 10_000 / intervals.size
        val sampleBonus = ((stableAmountRows.size - config.minimumPayments) * 500).coerceAtMost(1_500)
        val confidence = (4_000 + amountConsistency / 4 + intervalConsistency / 4 + sampleBonus).coerceAtMost(10_000)
        val lastDate = stableAmountRows.last().bookedOn
        val nextEpochDay = ExactMath.add(lastDate.toEpochDays(), medianInterval.toLong())
        return SubscriptionCandidate(
            merchant = stableAmountRows.first().merchant!!,
            cadence = cadence,
            typicalAmount = medianAmount,
            paymentCount = stableAmountRows.size,
            medianIntervalDays = medianInterval,
            nextExpectedOn = LocalDate.fromEpochDays(nextEpochDay),
            confidence = RuleScore(confidence),
            transactionIds = stableAmountRows.map { it.id },
        )
    }

    private fun withinAmountTolerance(
        candidate: Money,
        reference: Money,
        toleranceBasisPoints: Long,
    ): Boolean {
        if (reference.minorUnits <= 0) return false
        val delta = if (candidate >= reference) candidate - reference else reference - candidate
        return SpendingMetrics.ratioOrZero(delta.minorUnits, reference.minorUnits) <= toleranceBasisPoints
    }

    private fun medianLong(values: List<Long>): Long {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            val lower = sorted[middle - 1]
            lower + (sorted[middle] - lower) / 2
        }
    }
}

data class DuplicateChargeCandidate(
    val merchant: Merchant,
    val amount: Money,
    val transactionIds: List<TransactionId>,
    val firstChargedOn: LocalDate,
    val lastChargedOn: LocalDate,
)

object DuplicateChargeDetector {
    fun detect(
        transactions: Iterable<Transaction>,
        currency: CurrencyCode,
        maximumDayGap: Int = 1,
        asOf: LocalDate? = null,
    ): List<DuplicateChargeCandidate> {
        require(maximumDayGap >= 0) { "Duplicate window cannot be negative" }
        val rows = activeUnrefundedMerchantExpenses(transactions, currency, asOf)
        return detectActive(rows, maximumDayGap)
    }

    internal fun detectActive(
        rows: List<Transaction>,
        maximumDayGap: Int = 1,
    ): List<DuplicateChargeCandidate> {
        require(maximumDayGap >= 0) { "Duplicate window cannot be negative" }
        data class Key(val merchant: String, val amount: Long)
        return rows.groupBy { Key(it.merchant!!.normalizedName, it.amount.minorUnits) }.flatMap { (_, matches) ->
            val sorted = matches.sortedWith(compareBy<Transaction> { it.bookedOn }.thenBy { it.id.value })
            val clusters = mutableListOf<MutableList<Transaction>>()
            sorted.forEach { transaction ->
                val cluster = clusters.lastOrNull()
                val anchor = cluster?.firstOrNull()
                if (anchor != null &&
                    transaction.bookedOn.toEpochDays() - anchor.bookedOn.toEpochDays() <= maximumDayGap.toLong()
                ) {
                    cluster.add(transaction)
                } else {
                    clusters.add(mutableListOf(transaction))
                }
            }
            clusters.filter { it.size >= 2 }.map { cluster ->
                DuplicateChargeCandidate(
                    merchant = cluster.first().merchant!!,
                    amount = cluster.first().amount,
                    transactionIds = cluster.map { it.id },
                    firstChargedOn = cluster.first().bookedOn,
                    lastChargedOn = cluster.last().bookedOn,
                )
            }
        }.sortedWith(
            compareByDescending<DuplicateChargeCandidate> { it.amount.minorUnits }
                .thenBy { it.merchant.normalizedName }
                .thenBy { it.firstChargedOn },
        )
    }
}

internal fun activeUnrefundedMerchantExpenses(
    transactions: Iterable<Transaction>,
    currency: CurrencyCode,
    asOf: LocalDate? = null,
): List<Transaction> {
    val activeTransactions = transactions.filter { !it.isDeleted && (asOf == null || it.bookedOn <= asOf) }
    val refundedIds = fullyRefundedExpenseIds(activeTransactions)
    val expenses = activeTransactions.filter {
        it.kind == TransactionKind.EXPENSE && it.merchant != null && it.id !in refundedIds
    }
    require(expenses.all { it.amount.currency == currency }) {
        "Detection cannot mix currencies"
    }
    return expenses
}

private data class OriginalRefundKey(
    val originalId: TransactionId,
    val currency: CurrencyCode,
)

internal fun fullyRefundedExpenseIds(transactions: List<Transaction>): Set<TransactionId> {
    val refundedByOriginal = mutableMapOf<OriginalRefundKey, Long>()
    transactions.forEach { transaction ->
        if (transaction.kind == TransactionKind.REFUND) {
            val originalId = transaction.originalTransactionId ?: return@forEach
            val key = OriginalRefundKey(originalId, transaction.amount.currency)
            refundedByOriginal[key] = ExactMath.add(
                refundedByOriginal[key] ?: 0L,
                transaction.amount.minorUnits,
            )
        }
    }
    if (refundedByOriginal.isEmpty()) return emptySet()
    return transactions.mapNotNullTo(mutableSetOf()) { transaction ->
        if (transaction.kind != TransactionKind.EXPENSE) {
            null
        } else {
            val refunded = refundedByOriginal[OriginalRefundKey(transaction.id, transaction.amount.currency)] ?: 0L
            transaction.id.takeIf { refunded > 0L && refunded >= transaction.amount.minorUnits }
        }
    }
}
