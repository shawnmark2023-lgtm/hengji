package com.hengji.app.application

import com.hengji.domain.TransactionKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickEntryTextParserTest {
    private val today = LocalDate(2026, 8, 10)

    @Test
    fun parsesChineseRelativeDateMerchantAmountAndAutoCategory() {
        val draft = QuickEntryTextParser.parse("昨天 瑞幸咖啡 19.9", today)

        assertEquals("瑞幸咖啡", draft?.merchant)
        assertEquals(1_990L, draft?.amountMinor)
        assertEquals(LocalDate(2026, 8, 9), draft?.bookedOn)
        assertEquals(TransactionKind.EXPENSE, draft?.kind)
        assertEquals("餐饮", draft?.categoryLabel)
    }

    @Test
    fun parsesDayBeforeYesterdayIncomeAndExplicitCategory() {
        val incomeDraft = QuickEntryTextParser.parse("前天 工资入账 +12000元", today)
        assertEquals(LocalDate(2026, 8, 8), incomeDraft?.bookedOn)
        assertEquals(1_200_000L, incomeDraft?.amountMinor)
        assertEquals(TransactionKind.INCOME, incomeDraft?.kind)

        val railDraft = QuickEntryTextParser.parse("2026-08-01 12306 58 #交通", today)
        assertEquals(LocalDate(2026, 8, 1), railDraft?.bookedOn)
        assertEquals("12306", railDraft?.merchant)
        assertEquals(5_800L, railDraft?.amountMinor)
        assertEquals("交通", railDraft?.categoryLabel)
    }

    @Test
    fun blankInputReturnsNullAndRefundKeywordSetsRefundKind() {
        assertNull(QuickEntryTextParser.parse("   ", today))
        val refund = QuickEntryTextParser.parse("退款 优衣库 ￥199.00", today)
        assertEquals(TransactionKind.REFUND, refund?.kind)
        assertEquals(19_900L, refund?.amountMinor)
        assertEquals("服饰", refund?.categoryLabel)

        val jpyDraft = QuickEntryTextParser.parse("东京地铁 320 #交通", today, currencyCode = "JPY")
        assertEquals(320L, jpyDraft?.amountMinor)
    }
}
