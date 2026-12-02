package com.example.jianji.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class LedgerColors(val income: Color, val expense: Color, val transfer: Color, val warning: Color)

private val LightLedger = LedgerColors(Color(0xFF176543), Color(0xFFAA2E32), Color(0xFF6241A4), Color(0xFF8A4D07))
private val DarkLedger = LedgerColors(Color(0xFF82DCAB), Color(0xFFFFA7A5), Color(0xFFCDB9FF), Color(0xFFFFBC73))
val LocalLedgerColors = staticCompositionLocalOf { LightLedger }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF99D2B8),
    onPrimary = Color(0xFF152C20),
    primaryContainer = Color(0xFF283E33),
    onPrimaryContainer = Color(0xFFBBE7D0),
    secondary = Color(0xFFCEBE9E),
    tertiary = Color(0xFFC8B6DA),
    secondaryContainer = Color(0xFF3B3429),
    onSecondaryContainer = Color(0xFFF3E4C8),
    tertiaryContainer = Color(0xFF363044),
    onTertiaryContainer = Color(0xFFE2D2F0),
    background = Color(0xFF151D19),
    onBackground = Color(0xFFEDF5EF),
    surface = Color(0xFF1E2923),
    onSurface = Color(0xFFEDF5EF),
    surfaceVariant = Color(0xFF2B4034),
    surfaceContainer = Color(0xFF28362E),
    onSurfaceVariant = Color(0xFFB8C9BE),
    outline = Color(0xFF8FABA0),
    outlineVariant = Color(0xFF36483D)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF28644E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0EFE5),
    onPrimaryContainer = Color(0xFF174332),
    secondary = Color(0xFF665537),
    tertiary = Color(0xFF635274),
    secondaryContainer = Color(0xFFF3ECDF),
    onSecondaryContainer = Color(0xFF463721),
    tertiaryContainer = Color(0xFFECE9F3),
    onTertiaryContainer = Color(0xFF524263),
    background = Color(0xFFF0F3EF),
    onBackground = Color(0xFF182820),
    surface = Color(0xFFFCFDFA),
    onSurface = Color(0xFF182820),
    surfaceVariant = Color(0xFFE3EFE7),
    surfaceContainer = Color(0xFFF0F5F1),
    onSurfaceVariant = Color(0xFF53645A),
    outline = Color(0xFF677E70),
    outlineVariant = Color(0xFFDCE5DC)
)

private val LedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun JianjiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view)?.isAppearanceLightStatusBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalLedgerColors provides if (darkTheme) DarkLedger else LightLedger) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = LedgerShapes,
            content = content
        )
    }
}