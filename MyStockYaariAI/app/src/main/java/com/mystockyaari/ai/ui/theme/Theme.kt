package com.mystockyaari.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BullGreen = Color(0xFF16A34A)
val BearRed = Color(0xFFDC2626)
val WaitAmber = Color(0xFFD97706)
val NeutralSlate = Color(0xFF64748B)
val CardSurface = Color(0xFF111827)
val AppBg = Color(0xFF0B0F19)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    background = AppBg,
    surface = CardSurface,
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A)
)

@Composable
fun MyStockYaariTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content
    )
}
