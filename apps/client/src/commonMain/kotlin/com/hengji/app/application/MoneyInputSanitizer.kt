package com.hengji.app.application

/**
 * Normalizes user-typed or pasted currency strings for Chinese IMEs and spreadsheets.
 * Keeps at most one decimal point and two decimal digits without modifying domain money math.
 */
object MoneyInputSanitizer {
    fun sanitize(raw: String, maxDecimals: Int = 2): String {
        if (raw.isEmpty()) return ""
        val allowedDecimals = maxDecimals.coerceIn(0, 4)
        val mapped = StringBuilder(raw.length)
        var seenDot = false
        var decimals = 0
        for (ch in raw) {
            val normalized = when (ch) {
                in '０'..'９' -> ('0'.code + (ch.code - '０'.code)).toChar()
                '．', '。' -> '.'
                else -> ch
            }
            if (normalized in '0'..'9') {
                if (seenDot) {
                    if (decimals < allowedDecimals) {
                        mapped.append(normalized)
                        decimals += 1
                    }
                } else {
                    mapped.append(normalized)
                }
            } else if (normalized == '.' && !seenDot) {
                if (allowedDecimals > 0) {
                    if (mapped.isEmpty()) {
                        mapped.append("0.")
                    } else {
                        mapped.append('.')
                    }
                }
                seenDot = true
            }
        }
        val result = mapped.toString()
        if (result.isEmpty()) return ""
        val dotIndex = result.indexOf('.')
        val integerPart = if (dotIndex >= 0) result.substring(0, dotIndex) else result
        val trimmedInt = integerPart.trimStart('0').ifEmpty { "0" }
        return if (dotIndex >= 0) {
            "$trimmedInt${result.substring(dotIndex)}"
        } else {
            trimmedInt
        }
    }
}
