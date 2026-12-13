package com.lifeos.app

import kotlin.math.abs

/**
 * Rupee amounts as the design shows them: Indian digit grouping (₹1,23,456), paise only when
 * there are some (₹486 or ₹486.50). Long.MIN_VALUE is never produced by the ledger, which caps
 * every entry, but it is still handled without overflow.
 */
internal object Inr {
    fun format(paise: Long, sign: Sign = Sign.MINUS_ONLY): String {
        val negative = paise < 0
        val magnitude = if (paise == Long.MIN_VALUE) java.math.BigInteger.valueOf(paise).abs() else java.math.BigInteger.valueOf(abs(paise))
        val rupees = magnitude.divide(HUNDRED).toString()
        val rest = magnitude.mod(HUNDRED).toInt()
        val body = "₹" + group(rupees) + if (rest == 0) "" else "." + rest.toString().padStart(2, '0')
        return when {
            negative -> "−$body"
            sign == Sign.ALWAYS && paise > 0 -> "+$body"
            else -> body
        }
    }

    /** Whole rupees, for summaries where paise would only add noise ("₹38,640"). Rounds half up. */
    fun whole(paise: Long): String {
        val rounded = java.math.BigDecimal.valueOf(paise, 2).setScale(0, java.math.RoundingMode.HALF_UP).toBigInteger()
        val body = "₹" + group(rounded.abs().toString())
        return if (rounded.signum() < 0) "−$body" else body
    }

    /** 1234567 -> 12,34,567: the last three digits, then groups of two. */
    internal fun group(digits: String): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3)
        val tail = digits.takeLast(3)
        val parts = ArrayList<String>()
        var end = head.length
        while (end > 0) { parts.add(0, head.substring(maxOf(0, end - 2), end)); end -= 2 }
        return parts.joinToString(",") + "," + tail
    }

    enum class Sign { MINUS_ONLY, ALWAYS }

    private val HUNDRED = java.math.BigInteger.valueOf(100)
}
