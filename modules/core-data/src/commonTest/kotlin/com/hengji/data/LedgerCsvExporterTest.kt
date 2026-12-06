package com.hengji.data

import com.hengji.domain.CategoryId
import com.hengji.domain.CurrencyCode
import com.hengji.domain.Merchant
import com.hengji.domain.Money
import com.hengji.domain.Transaction
import com.hengji.domain.TransactionId
import com.hengji.domain.TransactionKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LedgerCsvExporterTest {
    @Test
    fun preservesMinorUnitsAndNeutralizesSpreadsheetFormulaPrefixes() {
        val transaction = Transaction(
            id = TransactionId("csv-1"),
            kind = TransactionKind.EXPENSE,
            amount = Money(12_345, CurrencyCode.CNY),
            bookedOn = LocalDate(2026, 7, 15),
            categoryId = CategoryId("other"),
            merchant = Merchant("=HYPERLINK(\"https://invalid.example\")"),
        )
        val csv = LedgerCsvExporter.export(
            LedgerSnapshot(1, listOf(transaction), emptyList(), emptyList(), emptyList(), emptyList()),
        )

        assertTrue("\"12345\"" in csv)
        assertTrue("\"123.45\"" in csv)
        assertTrue("amountDisplay" in csv)
        assertTrue("\"'=HYPERLINK(\"\"https://invalid.example\"\")\"" in csv)
    }

    @Test
    fun exportsDeletionTombstoneAndClearsItAfterRestore() {
        val transaction = Transaction(
            id = TransactionId("csv-deleted"),
            kind = TransactionKind.EXPENSE,
            amount = Money(123, CurrencyCode.CNY),
            bookedOn = LocalDate(2026, 7, 25),
            categoryId = CategoryId("other"),
            deletedAtEpochMillis = 456,
        )
        val repository = InMemoryLedgerRepository(
            LedgerSnapshot(1, listOf(transaction), emptyList(), emptyList(), emptyList(), emptyList()),
        )

        assertTrue("\"456\"" in LedgerCsvExporter.export(repository.snapshot(includeDeleted = true)))
        assertTrue(repository.restoreTransaction(transaction.id, 456))
        val restoredCsv = LedgerCsvExporter.export(repository.snapshot(includeDeleted = true))
        assertFalse("\"456\"" in restoredCsv)
        assertTrue("\"csv-deleted\"" in restoredCsv)
    }

    @Test
    fun formatsZeroDecimalCurrenciesAndEscapesTabAndOriginalTransactionId() {
        val original = Transaction(
            id = TransactionId("csv-jpy-1"),
            kind = TransactionKind.EXPENSE,
            amount = Money(1_500, CurrencyCode("JPY")),
            bookedOn = LocalDate(2026, 7, 15),
            categoryId = CategoryId("dining"),
            merchant = Merchant("\t=CMD()"),
        )
        val refund = Transaction(
            id = TransactionId("csv-jpy-refund"),
            kind = TransactionKind.REFUND,
            amount = Money(500, CurrencyCode("JPY")),
            bookedOn = LocalDate(2026, 7, 16),
            categoryId = CategoryId("dining"),
            originalTransactionId = original.id,
        )
        val csv = LedgerCsvExporter.export(
            LedgerSnapshot(1, listOf(original, refund), emptyList(), emptyList(), emptyList(), emptyList()),
        )

        assertTrue("originalTransactionId" in csv.lines().first())
        assertTrue("\"1500\"" in csv)
        assertFalse("\"15.00\"" in csv)
        assertTrue("\"'\t=CMD()\"" in csv)
        assertTrue("\"csv-jpy-1\"" in csv)
    }
}
