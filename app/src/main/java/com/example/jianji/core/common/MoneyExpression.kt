package com.example.jianji.core.common

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

internal object MoneyExpression {
    const val MAX_CENTS = 9_999_999_999L
    private val tokenPattern = Regex("""\d+(?:\.\d*)?|\.\d+|[+*/-]""")

    fun evaluate(input: String): BigDecimal? {
        if (input.isBlank() || input.length > 128) return null
        val normalized = input.replace('×', '*').replace('÷', '/').replace('−', '-')
        val tokens = tokenPattern.findAll(normalized).map { it.value }.toList()
        if (tokens.joinToString("") != normalized.filterNot { it.isWhitespace() }) return null

        var index = 0
        fun number(): BigDecimal? {
            val sign = if (tokens.getOrNull(index) == "-") {
                index++
                -1
            } else {
                if (tokens.getOrNull(index) == "+") index++
                1
            }
            val value = tokens.getOrNull(index++)?.toBigDecimalOrNull() ?: return null
            return if (sign < 0) value.negate() else value
        }

        var term = number() ?: return null
        var total = BigDecimal.ZERO
        while (index < tokens.size) {
            val operator = tokens[index++]
            val value = number() ?: return null
            when (operator) {
                "+" -> {
                    total = total.add(term)
                    term = value
                }
                "-" -> {
                    total = total.add(term)
                    term = value.negate()
                }
                "*" -> term = term.multiply(value)
                "/" -> {
                    if (value.signum() == 0) return null
                    term = term.divide(value, MathContext.DECIMAL128)
                }
                else -> return null
            }
        }
        return total.add(term).setScale(2, RoundingMode.HALF_UP)
    }

    fun toCents(amount: BigDecimal): Long? {
        val rounded = amount.setScale(2, RoundingMode.HALF_UP)
        if (rounded < BigDecimal.valueOf(1, 2) || rounded > BigDecimal.valueOf(MAX_CENTS, 2)) return null
        return rounded.movePointRight(2).longValueExact()
    }

    fun formatCents(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()
}
