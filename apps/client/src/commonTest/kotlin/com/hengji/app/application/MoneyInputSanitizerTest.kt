package com.hengji.app.application

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyInputSanitizerTest {
    @Test
    fun normalizesFullWidthDigitsAndDecimalSeparator() {
        assertEquals("19.50", MoneyInputSanitizer.sanitize("１９。５０"))
        assertEquals("0.85", MoneyInputSanitizer.sanitize("．85"))
    }

    @Test
    fun stripsCurrencySymbolsCommasAndExtraDecimals() {
        assertEquals("1234.56", MoneyInputSanitizer.sanitize("¥ 1,234.5678"))
        assertEquals("500", MoneyInputSanitizer.sanitize("$ 00500"))
        assertEquals("12.34", MoneyInputSanitizer.sanitize("12.3.45"))
        assertEquals("", MoneyInputSanitizer.sanitize("abc¥,"))
        assertEquals("1500", MoneyInputSanitizer.sanitize("¥ 1,500.75", maxDecimals = 0))
    }
}
