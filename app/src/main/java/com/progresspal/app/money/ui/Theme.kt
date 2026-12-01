package com.progresspal.app.money.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Green = Color(0xFF4CAF50)
val IncomeBlue = Color(0xFF4A9FD8)
val ExpenseRed = Color(0xFFE35D5D)
val Muted = Color(0xFF9E9E9E)
val CardBg = Color(0xFF1F1F22)
val Divider = Color(0xFF2C2C30)

val ChartColors = listOf(
    Color(0xFF2F4B63), Color(0xFF5BC0A0), Color(0xFF4DA3E0), Color(0xFFE8C14A),
    Color(0xFFE0573E), Color(0xFF9C6ADE), Color(0xFFF08A5D), Color(0xFF7DCE82),
    Color(0xFFB0BEC5), Color(0xFFD96C9A),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Green,
            onPrimary = Color.White,
            secondary = IncomeBlue,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color(0xFF121214),
            onSurface = Color.White,
            surfaceVariant = CardBg,
            onSurfaceVariant = Color(0xFFBDBDBD),
            surfaceContainer = Color(0xFF1C1C1E),
            surfaceContainerHigh = Color(0xFF26262A),
            surfaceContainerHighest = Color(0xFF2E2E33),
            error = ExpenseRed,
        ),
        content = content
    )
}
