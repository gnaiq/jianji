package com.example.jianji.ui.screens

import java.text.NumberFormat
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

internal data class StatisticsAxis(val step: Long) {
    val maximum: Long get() = step * INTERVALS
    val ticks: List<Long> get() = (INTERVALS downTo 0).map { step * it }

    fun proportion(cents: Long): Float = (cents.toDouble() / maximum).toFloat().coerceIn(0f, 1f)

    companion object {
        private const val INTERVALS = 3
        private val steps = listOf(1.0, 2.0, 2.5, 5.0, 10.0)

        fun forPeak(peak: Long): StatisticsAxis {
            val target = (peak.toDouble() * 1.1 / INTERVALS).coerceAtLeast(1.0)
            val magnitude = 10.0.pow(floor(log10(target)))
            val multiple = steps.firstOrNull { it * magnitude >= target } ?: 10.0
            return StatisticsAxis(ceil(multiple * magnitude).toLong().coerceAtMost(Long.MAX_VALUE / INTERVALS))
        }
    }
}

internal fun compactYuan(cents: Long, compactThousands: Boolean = false, maxFraction: Int = 1): String {
    val yuan = cents / 100.0
    val compact = NumberFormat.getNumberInstance().apply {
        isGroupingUsed = false
        maximumFractionDigits = maxFraction
    }
    return when {
        yuan >= 100_000_000 -> "${compact.format(yuan / 100_000_000)}亿"
        yuan >= 10_000 -> "${compact.format(yuan / 10_000)}万"
        compactThousands && yuan >= 1_000 -> "${compact.format(yuan / 1_000)}千"
        else -> NumberFormat.getNumberInstance().apply {
            isGroupingUsed = !compactThousands
            minimumFractionDigits = if (cents % 100 == 0L) 0 else 2
            maximumFractionDigits = 2
        }.format(yuan)
    }
}
