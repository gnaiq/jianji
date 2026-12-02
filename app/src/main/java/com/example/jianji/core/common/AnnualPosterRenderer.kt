package com.example.jianji.core.common

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import java.math.BigDecimal
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

internal object AnnualPosterRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    fun render(content: AnnualPosterContent, preview: Boolean): Bitmap {
        val scale = if (preview) 1.5f else 3f
        val bitmap = Bitmap.createBitmap(
            if (preview) WIDTH / 2 else WIDTH,
            if (preview) HEIGHT / 2 else HEIGHT,
            Bitmap.Config.ARGB_8888
        )
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            Layout(canvas, content).draw()
            return bitmap
        } catch (e: Exception) {
            bitmap.recycle()
            throw e
        }
    }

    private class Layout(private val canvas: Canvas, private val content: AnnualPosterContent) {
        private val stats = content.stats
        private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val regular = Typeface.create("sans-serif", Typeface.NORMAL)
        private val bold = Typeface.create("sans-serif", Typeface.BOLD)
        private val dark = 0xff163c2d.toInt()
        private val muted = 0xff4a6155.toInt()
        private val panel = 0xfffbfdf9.toInt()
        private val line = 0xffdbe6de.toInt()
        private val accent = 0xff23664d.toInt()
        private val white = 0xfffbfef7.toInt()
        private val right = Paint.Align.RIGHT
        private val center = Paint.Align.CENTER

        fun draw() {
            paint.shader = LinearGradient(
                0f, 0f, 0f, 640f,
                intArrayOf(0xffd9ecdd.toInt(), 0xffeff5ec.toInt(), 0xffeaf1e8.toInt()),
                floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, 360f, 640f, paint)
            paint.shader = null

            card(18f, 18f, 22f, 22f, 7f, dark)
            text("简", 29f, 34f, 12f, white, true, center)
            text("简记", 47f, 34f, 12f, strong = true)
            text("全部账户", 342f, 34f, 11f, muted, align = right)
            text(content.title, 18f, 76f, 32f, strong = true, width = 324f)
            text(content.period, 18f, 96f, 11.5f, muted)

            totals()
            categoryMix()
            monthlyChart()
            highlights()
            text(content.footer, 342f, 628f, 10.5f, muted, align = right)
        }

        private fun totals() {
            paint.color = white
            paint.shader = LinearGradient(
                18f, 107f, 342f, 210f, 0xff163b30.toInt(), 0xff27654f.toInt(), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(18f, 107f, 342f, 210f, 19f, 19f, paint)
            paint.shader = null

            val outline = Path().apply { addRoundRect(18f, 107f, 342f, 210f, 19f, 19f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(outline)
            paint.color = 0x32e0f4c2
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            for (radius in listOf(35f, 51f, 67f, 83f)) canvas.drawCircle(337f, 110f, radius, paint)
            paint.style = Paint.Style.FILL
            canvas.restore()

            text("总支出", 32f, 128f, 12f, white, true)
            card(245f, 116f, 84f, 22f, 11f, 0xffe0f4c2.toInt())
            text(content.count, 287f, 131f, 10.5f, dark, true, center, 74f)
            text(content.amount(stats.expenseCents), 32f, 160f, 31f, white, true, width = 296f)

            card(28f, 170f, 148f, 31f, 9f, 0x24f5fff0)
            card(184f, 170f, 148f, 31f, 9f, 0x24f5fff0)
            text("收入", 38f, 190f, 10.5f, white)
            text(content.amount(stats.incomeCents), 165f, 190f, 12f, white, true, right, 100f)
            text("净收支", 194f, 190f, 10.5f, white)
            val netColour = if (!content.hideAmounts && stats.netCents < 0) 0xffffe1bb.toInt() else white
            text(content.amount(stats.netCents), 321f, 190f, 12f, netColour, true, right, 90f)
        }

        private fun categoryMix() {
            card(18f, 221f, 324f, 140f, 18f, panel)
            text("钱花在哪儿", 32f, 245f, 16f, strong = true)
            if (stats.expenseCents == 0L) {
                text("本期暂无支出", 32f, 285f, 12f, muted)
                return
            }

            text("占总支出", 328f, 245f, 10.5f, muted, align = right)
            val colours = intArrayOf(0xff2b7358.toInt(), 0xff79ad96.toInt(), 0xffd6b47a.toInt(), 0xffbfcfc6.toInt())
            val track = Path().apply { addRoundRect(32f, 255f, 328f, 262f, 3.5f, 3.5f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(track)
            var x = 32f
            stats.categories.forEachIndexed { index, category ->
                val width = (296.0 * category.cents / stats.expenseCents).toFloat()
                card(x, 255f, width, 7f, 0f, colours[index])
                x += width
            }
            canvas.restore()

            stats.categories.forEachIndexed { index, category ->
                val y = 282f + index * 21f
                card(32f, y - 7f, 7f, 7f, 3.5f, colours[index])
                paint.textSize = 11.5f
                paint.typeface = bold
                val name = TextUtils.ellipsize(category.name, paint, if (content.hideAmounts) 222f else 143f, TextUtils.TruncateAt.END)
                text(name.toString(), 45f, y, 11.5f, strong = true)
                if (!content.hideAmounts) {
                    text(content.amount(category.cents), 278f, y, 11.5f, strong = true, align = right, width = 83f)
                }
                text(content.shareOfExpense(category.cents), 328f, y, 11f, muted, true, right)
            }
        }

        private fun monthlyChart() {
            card(18f, 373f, 324f, 154f, 18f, panel)
            text("月度支出", 32f, 396f, 16f, strong = true)
            text(content.peakMonth(), 328f, 396f, 11f, accent, true, right, 178f)
            val left = if (content.hideAmounts) 35f else 76f
            val end = 327f
            val bottom = 490f
            val height = 75f
            val peak = stats.peakMonth
            val step = axisStep(peak?.second ?: 0)
            val limit = step * 3.0
            for (index in 0..3) {
                val y = bottom - height * index / 3
                paint.color = line
                paint.strokeWidth = 1f
                canvas.drawLine(left, y, end, y, paint)
                if (!content.hideAmounts && peak != null) {
                    text(tick(step * index), left - 6f, y + 3f, 10f, muted, align = right, width = 40f)
                }
            }
            val space = (end - left) / 12
            stats.monthlyExpense.forEachIndexed { i, cents ->
                val x = left + (i + .5f) * space
                val isPeak = i + 1 == peak?.first
                if (cents != null && cents > 0) {
                    val bar = (cents / limit * height).toFloat()
                    card(x - space * .29f, bottom - bar, space * .58f, bar, minOf(4f, bar / 2f),
                        if (isPeak) accent else 0xff93b6a4.toInt())
                }
                text((i + 1).toString(), x, 505f, 10f, if (cents == null) 0xff6b8174.toInt() else muted, isPeak, center)
            }
            if (stats.monthlyExpense.last() == null) text("未来月份留空", 32f, 519f, 9.5f, muted)
            if (content.hideAmounts && peak != null) text("相对支出", 328f, 519f, 9.5f, muted, align = right)
        }

        private fun highlights() {
            card(18f, 539f, 157f, 67f, 16f, 0xffe0ede3.toInt())
            card(185f, 539f, 157f, 67f, 16f, 0xfff4eddd.toInt())
            text("最高单日支出", 31f, 559f, 11f, strong = true)
            text(content.peakDay(), 31f, 582f, 14f, strong = true)
            if (!content.hideAmounts) stats.peakDay?.second?.let {
                text(content.amount(it), 161f, 598f, 11f, muted, true, right, 132f)
            }
            text("日均支出", 198f, 559f, 11f, strong = true)
            text(content.amount(stats.averageDailyExpenseCents), 198f, 583f, 17f, strong = true, width = 132f)
            text(content.dayCount, 198f, 599f, 9.5f, muted)
        }

        private fun axisStep(peak: Long): Long {
            val target = maxOf(1.0, peak.toDouble() * 1.1 / 3)
            val power = 10.0.pow(floor(log10(target)))
            val multiplier = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * power >= target }
            return ceil(multiplier * power).toLong()
        }

        private fun tick(cents: Long): String {
            val yuan = BigDecimal.valueOf(cents, 2)
            val (adjustment, unit) = when {
                cents >= 10_000_000_000L -> 8 to "亿"
                cents >= 1_000_000L -> 4 to "万"
                cents >= 100_000L -> 3 to "千"
                else -> 0 to ""
            }
            return "¥" + yuan.movePointLeft(adjustment).stripTrailingZeros().toPlainString() + unit
        }

        private fun card(x: Float, y: Float, width: Float, height: Float, radius: Float, colour: Int) {
            paint.color = colour
            canvas.drawRoundRect(x, y, x + width, y + height, radius, radius, paint)
        }

        private fun text(
            value: String,
            x: Float,
            y: Float,
            size: Float,
            colour: Int = dark,
            strong: Boolean = false,
            align: Paint.Align = Paint.Align.LEFT,
            width: Float = Float.POSITIVE_INFINITY
        ) {
            paint.textAlign = align
            paint.typeface = if (strong) bold else regular
            paint.color = colour
            paint.textSize = size
            val measured = paint.measureText(value)
            if (measured > width) paint.textSize = size * width / measured
            canvas.drawText(value, x, y, paint)
        }
    }
}
