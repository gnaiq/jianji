package com.example.jianji.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal data class EntryPalette(val background: Color, val foreground: Color)

internal enum class EntryTone(
    private val lightBackground: Long,
    private val lightForeground: Long,
    private val darkBackground: Long,
    private val darkForeground: Long
) {
    Mint(0xffe3efe6, 0xff245a43, 0xff28483a, 0xffc1efd5),
    Blue(0xffe5edf8, 0xff2b5080, 0xff283d57, 0xffbdd7ff),
    Violet(0xffece9fa, 0xff523b83, 0xff403357, 0xffe2ccfc),
    Neutral(0xffe9eeeb, 0xff325749, 0xff323d37, 0xffd9e6dc),
    Warm(0xfff6ece4, 0xff844521, 0xff4f3529, 0xffffd8bf),
    Amber(0xfff5eddf, 0xff755323, 0xff453923, 0xffffdfaa),
    Rose(0xfff6e7ec, 0xff8c3d57, 0xff4e303c, 0xffffcada);

    fun palette(dark: Boolean): EntryPalette =
        if (dark) EntryPalette(Color(darkBackground), Color(darkForeground))
        else EntryPalette(Color(lightBackground), Color(lightForeground))
}

@Composable
internal fun EntryTone.palette(): EntryPalette =
    palette(MaterialTheme.colorScheme.surface.luminance() < .25f)

internal enum class EntryGlyph(val outline: String) {
    Calendar("M5 4h14a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2M7 2v4m10-4v4M3 9h18m-13 4h2m4 0h2m-8 4h2"),
    Down("m6 9 6 6 6-6"),
    Next("m9 6 6 6-6 6"),
    Check("m5 12 4 4L19 6"),
    Expense("M12 4v15m-5-5 5 5 5-5"),
    Income("M12 20V5m-5 5 5-5 5 5"),
    Transfer("M3 8h16m-4-4 4 4-4 4M21 16H5m4-4-4 4 4 4"),
    Grid("M4 4h6v6H4zm10 0h6v6h-6zM4 14h6v6H4zm10 0h6v6h-6z"),
    Calculator("M6 3h12a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2M8 7h8M8 12h1m6 0h1m-8 5h1m6 0h1"),
    Wallet("M20 8V6a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h13a2 2 0 0 0 2-2v-2m-3-8h5v8h-5a4 4 0 1 1 0-8m1 4h1"),
    Tag("M3 5v6l9 10 9-9-10-9H5zM7.8 8.2h.5"),
    Note("M5 3h10l4 4v14H5zm10 0v5h4m-10 5h6m-6 4h6"),
    Template("m13 2-8 12h6l-1 8 9-12h-6z"),
    Erase("M9 5h12v14H9l-7-7zm4 4 6 6m0-6-6 6"),
    Food("M4 3v5a3 3 0 0 0 6 0V3M7 3v18M18 3c-3 2-4 5-4 9h4m0-9v18"),
    Transit("M5 18h14a2 2 0 0 0 2-2v-3l-2-6a2 2 0 0 0-2-1H7a2 2 0 0 0-2 1l-2 6v3a2 2 0 0 0 2 2M6 18v3m12-3v3M3 13h18M7 15h1m8 0h1"),
    Shopping("M5 8h14l2 12H3zM9 9V6a3 3 0 0 1 6 0v3"),
    Home("m2 11 10-8 10 8m-3-2v12H5V9m5 12v-6h4v6"),
    Supplies("m6 9 4-6m8 6-4-6M3 9h18l-2 10H5zm6 4v3m6-3v3"),
    Fruit("M12 7c0-2 2-4 5-4m-5 5c-1-2-5-3-7-1-4 3-1 12 2 13 2 1 3-1 5-1s3 2 5 1c3-1 6-10 2-13-2-2-6-1-7 1z"),
    Light("M9 18h6m-5 3h4m-5-6v-1a6 6 0 1 1 6 0v1z"),
    Phone("M7 3h10v18H7zm4 15h2"),
    Salary("M8 6V4h8v2m-13 1h18v13H3zm0 6h18m-11 0v2h4v-2"),
    Gift("M3 8h18v5H3zm2 5v8h14v-8m-7-5v13m0-13H8a2.5 2.5 0 1 1 2-4zm0 0h4a2.5 2.5 0 1 0-2-4z"),
    Trend("M4 4v16h16M7 15l4-4 3 2 6-6m-4 0h4v4"),
    Health("M12 20 4 12a5 5 0 0 1 8-6 5 5 0 0 1 8 6z"),
    Book("M3 5h7a2 2 0 0 1 2 2v13a3 3 0 0 0-3-2H3zm18 0h-7a2 2 0 0 0-2 2v13a3 3 0 0 1 3-2h6z"),
    Folder("M3 6h7l2 3h9v11H3z")
}

@Composable
internal fun EntryIcon(
    glyph: EntryGlyph,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current
) {
    val outline = remember(glyph) { PathParser().parsePathString(glyph.outline).toPath() }
    Canvas(modifier.size(20.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(outline, color, style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun EntryBadge(
    glyph: EntryGlyph,
    tone: EntryTone,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = tone.palette()
    Surface(modifier.size(entryBadgeSize(compact)), shape = entryBadgeShape(compact), color = palette.background) {
        Box(contentAlignment = Alignment.Center) {
            EntryIcon(glyph, Modifier.size(if (compact) 16.dp else 20.dp), color = palette.foreground)
        }
    }
}

internal fun entryBadgeSize(compact: Boolean): Dp = if (compact) 22.dp else 32.dp

internal fun entryBadgeShape(compact: Boolean) = RoundedCornerShape(if (compact) 7.dp else 10.dp)

@Composable
internal fun EntryCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        color = color,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(12.dp), content = content)
    }
}
