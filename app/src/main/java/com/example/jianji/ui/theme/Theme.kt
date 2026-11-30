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
    primary = IndigoDark,
    onPrimary = Color(0xFF22245E),
    primaryContainer = Color(0xFF343669),
    onPrimaryContainer = Color(0xFFE3E4FF),
    secondary = TealDark,
    tertiary = VioletDark,
    background = Color(0xFF151622),
    onBackground = Color(0xFFF1F1FA),
    surface = Color(0xFF1E2030),
    onSurface = Color(0xFFF1F1FA),
    surfaceVariant = Color(0xFF2D3043),
    onSurfaceVariant = Color(0xFFCDCEE0),
    outline = Color(0xFF9396AD),
    outlineVariant = Color(0xFF454860)
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E8FF),
    onPrimaryContainer = Color(0xFF25265B),
    secondary = TealLight,
    tertiary = VioletLight,
    background = Color(0xFFF7F8FC),
    onBackground = Color(0xFF171A2C),
    surface = Color.White,
    onSurface = Color(0xFF171A2C),
    surfaceVariant = Color(0xFFEFF0F8),
    onSurfaceVariant = Color(0xFF51566E),
    outline = Color(0xFF777D96),
    outlineVariant = Color(0xFFD9DCEB)
)

private val LedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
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