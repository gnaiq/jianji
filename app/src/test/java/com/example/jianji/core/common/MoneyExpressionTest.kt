package com.example.jianji.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyExpressionTest {
    @Test
    fun roundsOnceAfterApplyingOperatorPrecedence() {
        assertEquals(700L, cents("1+2×3"))
        assertEquals(67L, cents("1÷3×2"))
        assertEquals(101L, cents("1.005"))
        assertEquals(100L, cents("2−1"))
    }

    @Test
    fun rejectsZeroCentsOutOfRangeAndMalformedInput() {
        assertNull(cents("0.001"))
        assertNull(cents("100000000"))
        assertNull(cents("1÷0"))
        assertNull(cents("1 2"))
    }

    private fun cents(input: String) = MoneyExpression.evaluate(input)?.let(MoneyExpression::toCents)
}
