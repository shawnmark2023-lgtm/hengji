package com.hengji.insights

import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetectionTest {
    private val cny = CurrencyCode.CNY
    private val merchant = Merchant("Video Plus", "video-plus")

    @Test
    fun `stable monthly charges form an explainable subscription candidate`() {
        val candidate = SubscriptionDetector.detect(
            listOf(
                tx("s1", 1_000, LocalDate(2026, 1, 1)),
                tx("s2", 1_020, LocalDate(2026, 1, 31)),
                tx("s3", 990, LocalDate(2026, 3, 2)),
                tx("s4", 1_000, LocalDate(2026, 4, 1)),
            ),
            cny,
        ).single()

        assertEquals(SubscriptionCadence.MONTHLY, candidate.cadence)
        assertEquals(1_000, candidate.typicalAmount.minorUnits)
        assertEquals(30, candidate.medianIntervalDays)
        assertEquals(LocalDate(2026, 5, 1), candidate.nextExpectedOn)
        assertTrue(candidate.confidence.basisPoints >= 8_000)
    }

    @Test
    fun `irregular charges are not called subscriptions`() {
        val candidates = SubscriptionDetector.detect(
            listOf(
                tx("s1", 1_000, LocalDate(2026, 1, 1)),
                tx("s2", 1_000, LocalDate(2026, 1, 4)),
                tx("s3", 1_000, LocalDate(2026, 2, 20)),
            ),
            cny,
        )
        assertTrue(candidates.isEmpty())
    }

    @Test
    fun `nearby identical charges are grouped as a duplicate candidate`() {
        val duplicate = DuplicateChargeDetector.detect(
            listOf(
                tx("d1", 2_500, LocalDate(2026, 5, 1)),
                tx("d2", 2_500, LocalDate(2026, 5, 2)),
                tx("different", 2_600, LocalDate(2026, 5, 2)),
            ),
            cny,
        ).single()
        assertEquals(listOf(TransactionId("d1"), TransactionId("d2")), duplicate.transactionIds)
    }

    @Test
    fun `subscription detector isolates recurring tier even when merchant has large one-off purchases`() {
        val mixed = listOf(
            tx("sub-1", 1_500, LocalDate(2026, 1, 10)),
            tx("sub-2", 1_500, LocalDate(2026, 2, 10)),
            tx("sub-3", 1_500, LocalDate(2026, 3, 10)),
            tx("sub-4", 1_500, LocalDate(2026, 4, 10)),
            tx("hardware-1", 50_000, LocalDate(2026, 2, 18)),
            tx("hardware-2", 68_000, LocalDate(2026, 3, 22)),
        )
        val candidate = SubscriptionDetector.detect(mixed, cny).single()

        assertEquals(SubscriptionCadence.MONTHLY, candidate.cadence)
        assertEquals(1_500L, candidate.typicalAmount.minorUnits)
        assertEquals(4, candidate.paymentCount)
    }

    @Test
    fun `quarterly charges form a quarterly subscription candidate`() {
        val candidate = SubscriptionDetector.detect(
            listOf(
                tx("q1", 4_500, LocalDate(2025, 7, 1)),
                tx("q2", 4_500, LocalDate(2025, 9, 29)),
                tx("q3", 4_500, LocalDate(2025, 12, 28)),
                tx("q4", 4_500, LocalDate(2026, 3, 28)),
            ),
            cny,
        ).single()

        assertEquals(SubscriptionCadence.QUARTERLY, candidate.cadence)
        assertEquals(90, candidate.medianIntervalDays)
        assertEquals(LocalDate(2026, 6, 26), candidate.nextExpectedOn)
    }

    @Test
    fun `fully refunded expenses are excluded from duplicate and subscription detection`() {
        val transactions = listOf(
            tx("dup-1", 3_000, LocalDate(2026, 5, 1)),
            tx("dup-2", 3_000, LocalDate(2026, 5, 1)),
            refund("ref-dup-2", 3_000, LocalDate(2026, 5, 2), TransactionId("dup-2")),
            tx("sub-1", 1_800, LocalDate(2026, 1, 1)),
            tx("sub-2", 1_800, LocalDate(2026, 2, 1)),
            tx("sub-3", 1_800, LocalDate(2026, 3, 3)),
            refund("ref-sub-2", 1_800, LocalDate(2026, 2, 2), TransactionId("sub-2")),
        )

        assertTrue(DuplicateChargeDetector.detect(transactions, cny).isEmpty())
        assertTrue(SubscriptionDetector.detect(transactions, cny).isEmpty())
    }

    @Test
    fun `zero-amount expenses are not falsely excluded as refunded and duplicate window anchors to start`() {
        val zeroCharges = listOf(
            tx("z1", 0, LocalDate(2026, 5, 1)),
            tx("z2", 0, LocalDate(2026, 5, 1)),
        )
        assertEquals(1, DuplicateChargeDetector.detect(zeroCharges, cny).size)

        val chainedDays = listOf(
            tx("c1", 2_000, LocalDate(2026, 5, 1)),
            tx("c2", 2_000, LocalDate(2026, 5, 2)),
            tx("c3", 2_000, LocalDate(2026, 5, 3)),
        )
        val duplicates = DuplicateChargeDetector.detect(chainedDays, cny, maximumDayGap = 1, asOf = LocalDate(2026, 5, 3))
        assertEquals(listOf(TransactionId("c1"), TransactionId("c2")), duplicates.single().transactionIds)

        val driftedAmounts = listOf(
            tx("a1", 1_000, LocalDate(2026, 1, 1)),
            tx("a2", 1_070, LocalDate(2026, 2, 1)),
            tx("a3", 1_140, LocalDate(2026, 3, 1)),
            tx("a4", 1_215, LocalDate(2026, 4, 1)),
        )
        assertTrue(SubscriptionDetector.detect(driftedAmounts, cny).isEmpty())
    }

    private fun tx(id: String, amount: Long, date: LocalDate) = Transaction(
        id = TransactionId(id),
        kind = TransactionKind.EXPENSE,
        amount = Money(amount, cny),
        bookedOn = date,
        categoryId = CategoryId("subscription"),
        merchant = merchant,
    )

    private fun refund(id: String, amount: Long, date: LocalDate, originalId: TransactionId) = Transaction(
        id = TransactionId(id),
        kind = TransactionKind.REFUND,
        amount = Money(amount, cny),
        bookedOn = date,
        categoryId = CategoryId("subscription"),
        merchant = merchant,
        originalTransactionId = originalId,
    )
}
