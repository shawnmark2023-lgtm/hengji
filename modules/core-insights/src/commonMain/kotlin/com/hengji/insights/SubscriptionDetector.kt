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
        val activeTransactions = transactions.filter { !it.isDeleted }
        val refundedIds = fullyRefundedExpenseIds(activeTransactions)
        val expenses = activeTransactions.filter {
            it.kind == TransactionKind.EXPENSE && it.merchant != null && it.id !in refundedIds
        }
        require(expenses.all { it.amount.currency == currency }) {
            "Subscription detection cannot mix currencies"
        }
        return expenses.groupBy { it.merchant!!.normalizedName }.flatMap { (_, merchantRows) ->
            clusterByAmount(merchantRows, config.amountToleranceBasisPoints)
                .mapNotNull { cluster -> candidateFor(cluster.sortedBy { it.bookedOn }, config) }
        }.sortedWith(compareByDescending<SubscriptionCandidate> { it.confidence.basisPoints }
            .thenByDescending { it.typicalAmount.minorUnits }
            .thenBy { it.merchant.normalizedName })
    }

    private fun clusterByAmount(
        rows: List<Transaction>,
        amountToleranceBasisPoints: Long,
    ): List<List<Transaction>> {
        if (rows.isEmpty()) return emptyList()
        val sorted = rows.sortedBy { it.amount.minorUnits }
        val clusters = mutableListOf<MutableList<Transaction>>()
        sorted.forEach { row ->
            val current = clusters.lastOrNull()
            if (current == null) {
                clusters += mutableListOf(row)
            } else {
                val anchor = SpendingMetrics.medianMoney(current.map { it.amount })
                if (withinAmountTolerance(row.amount, anchor, amountToleranceBasisPoints)) {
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
    ): List<DuplicateChargeCandidate> {
        require(maximumDayGap >= 0) { "Duplicate window cannot be negative" }
        val activeTransactions = transactions.filter { !it.isDeleted }
        val refundedIds = fullyRefundedExpenseIds(activeTransactions)
        val rows = activeTransactions.filter {
            it.kind == TransactionKind.EXPENSE && it.merchant != null && it.id !in refundedIds
        }
        require(rows.all { it.amount.currency == currency }) { "Duplicate detection cannot mix currencies" }
        data class Key(val merchant: String, val amount: Long)
        return rows.groupBy { Key(it.merchant!!.normalizedName, it.amount.minorUnits) }.flatMap { (_, matches) ->
            val sorted = matches.sortedBy { it.bookedOn }
            val clusters = mutableListOf<MutableList<Transaction>>()
            sorted.forEach { transaction ->
                val cluster = clusters.lastOrNull()
                val previous = cluster?.lastOrNull()
                if (previous != null &&
                    transaction.bookedOn.toEpochDays() - previous.bookedOn.toEpochDays() <= maximumDayGap.toLong()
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
        }.sortedWith(compareByDescending<DuplicateChargeCandidate> { it.amount.minorUnits }
            .thenBy { it.merchant.normalizedName })
    }
}

private fun fullyRefundedExpenseIds(transactions: List<Transaction>): Set<TransactionId> {
    val refundedByOriginal = mutableMapOf<TransactionId, Long>()
    transactions.forEach { transaction ->
        if (transaction.kind == TransactionKind.REFUND) {
            val originalId = transaction.originalTransactionId ?: return@forEach
            refundedByOriginal[originalId] = ExactMath.add(
                refundedByOriginal[originalId] ?: 0L,
                transaction.amount.minorUnits,
            )
        }
    }
    if (refundedByOriginal.isEmpty()) return emptySet()
    return transactions.mapNotNull { transaction ->
        if (transaction.kind != TransactionKind.EXPENSE) {
            null
        } else {
            val refunded = refundedByOriginal[transaction.id] ?: 0L
            transaction.id.takeIf { refunded >= transaction.amount.minorUnits }
        }
    }.toSet()
}
