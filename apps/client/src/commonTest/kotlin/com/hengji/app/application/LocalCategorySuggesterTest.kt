package com.hengji.app.application

import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.EntryKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalCategorySuggesterTest {
    @Test
    fun historicalMerchantFrequencyOverridesDefaultKeywords() {
        val history = listOf(
            sample("1", "社区便利店", "居家", LocalDate(2026, 7, 1)),
            sample("2", "社区便利店", "餐饮", LocalDate(2026, 7, 5)),
            sample("3", "社区便利店", "餐饮", LocalDate(2026, 7, 10)),
        )

        assertEquals("餐饮", LocalCategorySuggester.suggest("社区便利店", history))
        val index = LocalCategorySuggester.buildIndex(history)
        assertEquals("餐饮", index.suggest("社区便利店"))
        assertEquals("餐饮", index.suggest("便利店"))
    }

    @Test
    fun keywordFallbackCoversExpandedLifestyleCategories() {
        assertEquals("餐饮", LocalCategorySuggester.suggest("瑞幸咖啡"))
        assertEquals("交通", LocalCategorySuggester.suggest("铁路12306"))
        assertEquals("医疗", LocalCategorySuggester.suggest("协和医院挂号"))
        assertEquals("学习", LocalCategorySuggester.suggest("三联书店图书"))
        assertEquals("服饰", LocalCategorySuggester.suggest("优衣库春装"))
        assertEquals("娱乐", LocalCategorySuggester.suggest("万达影院电影票"))
        assertEquals("数码", LocalCategorySuggester.suggest("Apple iCloud"))
        assertEquals("居家", LocalCategorySuggester.suggest("国家电网电费"))
        assertEquals("其他", LocalCategorySuggester.suggest("神秘未知小铺"))
    }

    private fun sample(id: String, merchant: String, category: String, date: LocalDate) = DemoTransaction(
        id = id,
        merchant = merchant,
        category = category,
        amountMinor = 1_500L,
        bookedOn = date,
        dateLabel = "7 月 ${date.day} 日",
        sourceLabel = "手动",
        kind = EntryKind.Expense,
    )
}
