package com.hengji.app.application

import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.HengjiCategories
import com.hengji.app.model.parseMoneyToMinor
import com.hengji.domain.TransactionKind
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

data class QuickEntryDraft(
    val merchant: String,
    val amountMinor: Long?,
    val bookedOn: LocalDate,
    val kind: TransactionKind,
    val categoryLabel: String,
)

/**
 * Deterministic single-line natural-language parser for quick prefill (never auto-saves).
 * Supports inputs such as "昨天 瑞幸咖啡 19.9", "收入 工资 12000", or "前天 地铁 4.5 交通".
 */
object QuickEntryTextParser {
    private val fullDateRegex = Regex("""(?<![0-9])(20[0-9]{2})[-/.年](0?[1-9]|1[0-2])[-/.月](0?[1-9]|[12][0-9]|3[01])日?(?![0-9])""")
    private val monthDayRegex = Regex("""(?<![0-9])(0?[1-9]|1[0-2])[-/.月](0?[1-9]|[12][0-9]|3[01])日?(?![0-9])""")
    private val amountRegex = Regex("""([+-]?\s*(?:[¥￥]\s*)?[0-9]{1,10}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?\s*元?)(?![0-9.])""")
    private val refundKeywordRegex = Regex("""(?:退款|退回|退费)""")
    private val incomeKeywordRegex = Regex("""(?:收入|工资|入账|报销|收款|奖金|分红|兼职)""")
    private val explicitCategoryRegex = Regex("""(?:#|分类[:：]?)\s*(${HengjiCategories.labels.joinToString("|")})""")
    private val bareCategoryRegex = Regex("""(?:^|\s)(${HengjiCategories.labels.filter { it != "其他" }.joinToString("|")})(?=\s|$)""")

    fun parse(
        input: String,
        asOf: LocalDate,
        history: List<DemoTransaction> = emptyList(),
        categoryIndex: LocalCategorySuggester.MerchantCategoryIndex? = null,
        currencyCode: String = "CNY",
    ): QuickEntryDraft? {
        val raw = input.trim()
        if (raw.isEmpty()) return null

        var working = raw
        var bookedOn = asOf

        fullDateRegex.find(working)?.let { match ->
            val parsed = runCatching {
                LocalDate(
                    match.groupValues[1].toInt(),
                    match.groupValues[2].toInt(),
                    match.groupValues[3].toInt(),
                )
            }.getOrNull()
            if (parsed != null && parsed <= asOf) {
                bookedOn = parsed
                working = working.removeRange(match.range)
            }
        } ?: monthDayRegex.find(working)?.let { match ->
            val month = match.groupValues[1].toInt()
            val day = match.groupValues[2].toInt()
            val candidate = runCatching { LocalDate(asOf.year, month, day) }.getOrNull()
            if (candidate != null && candidate <= asOf) {
                bookedOn = candidate
                working = working.removeRange(match.range)
            }
        } ?: when {
            working.contains("前天") -> {
                bookedOn = asOf.minus(DatePeriod(days = 2))
                working = working.replace("前天", " ")
            }
            working.contains("昨天") -> {
                bookedOn = asOf.minus(DatePeriod(days = 1))
                working = working.replace("昨天", " ")
            }
            working.contains("今天") -> {
                bookedOn = asOf
                working = working.replace("今天", " ")
            }
            else -> Unit
        }

        val explicitCategory = explicitCategoryRegex.find(working)?.let { match ->
            working = working.removeRange(match.range)
            match.groupValues[1]
        } ?: bareCategoryRegex.find(working)?.let { match ->
            working = working.removeRange(match.range)
            match.groupValues[1]
        }

        val amountHits = amountRegex.findAll(working).toList()
        var amountMinor: Long? = null
        var hadExplicitPlus = false
        for (hit in amountHits.asReversed()) {
            val token = hit.groupValues[1].trim()
            if (token.startsWith("+")) hadExplicitPlus = true
            val cleanNumber = token
                .removePrefix("+")
                .removePrefix("-")
                .trim()
                .removePrefix("¥")
                .removePrefix("￥")
                .removeSuffix("元")
                .trim()
            val parsed = parseMoneyToMinor(cleanNumber, currencyCode)
            if (parsed != null && parsed > 0L) {
                amountMinor = parsed
                working = working.removeRange(hit.range)
                break
            }
        }

        val kind = when {
            refundKeywordRegex.containsMatchIn(raw) -> TransactionKind.REFUND
            hadExplicitPlus || incomeKeywordRegex.containsMatchIn(raw) -> TransactionKind.INCOME
            else -> TransactionKind.EXPENSE
        }

        working = working
            .replace(Regex("""^(?:支出|消费|收入|退款)\s*"""), "")
            .replace(Regex("""\s+(?:支出|消费|收入|退款)$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ':', '：', '-', '，', ',')

        val merchant = working.ifBlank {
            when (kind) {
                TransactionKind.INCOME -> if (incomeKeywordRegex.containsMatchIn(raw)) {
                    incomeKeywordRegex.find(raw)?.value ?: "日常收入"
                } else {
                    "收入记录"
                }
                TransactionKind.REFUND -> "退款记录"
                TransactionKind.EXPENSE -> explicitCategory ?: "快速记账"
            }
        }.take(80)

        val category = explicitCategory
            ?: categoryIndex?.suggest(merchant)
            ?: LocalCategorySuggester.suggest(merchant, history)
        return QuickEntryDraft(
            merchant = merchant,
            amountMinor = amountMinor,
            bookedOn = bookedOn,
            kind = kind,
            categoryLabel = category,
        )
    }
}
