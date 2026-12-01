package com.example.jianji.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.ui.components.BentoSummary
import com.example.jianji.ui.components.formatCurrencyCents
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BentoLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun longAmountsRemainVisibleInNarrowDarkLayoutWithLargeText() {
        val expense = 9_876_543_210L
        val income = 1_234_567_890L
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.45f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.width(320.dp)) {
                        BentoSummary(expense, income, "本期支出")
                    }
                }
            }
        }
        compose.onNodeWithText(formatCurrencyCents(expense)).assertIsDisplayed()
        compose.onNodeWithText(formatCurrencyCents(income)).assertIsDisplayed()
        compose.onNodeWithText(formatCurrencyCents(income - expense)).assertIsDisplayed()
    }
}
