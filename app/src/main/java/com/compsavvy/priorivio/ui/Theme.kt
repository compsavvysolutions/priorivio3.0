package com.compsavvy.priorivio.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF101D36)
val Cyan = Color(0xFF20C6E8)
val Emerald = Color(0xFF42DE9D)
val PremiumWhite = Color(0xFFF8FAFC)

val PriorityColors = listOf(Color(0xFFE5484D), Color(0xFFF59E0B), Cyan, Emerald, Color(0xFF94A3B8))
fun priorityColor(p: Int) = PriorityColors[(p - 1).coerceIn(0, 4)]

private val Dark = darkColorScheme(
    primary = Cyan, onPrimary = Navy, secondary = Emerald, onSecondary = Navy,
    background = Navy, onBackground = PremiumWhite,
    surface = Color(0xFF16284A), onSurface = PremiumWhite,
    surfaceVariant = Color(0xFF1D3358), onSurfaceVariant = Color(0xFFC3CEDF),
    primaryContainer = Color(0xFF0E5368), onPrimaryContainer = PremiumWhite,
    error = Color(0xFFFF8A8A),
)
private val Light = lightColorScheme(
    primary = Color(0xFF007C95), onPrimary = Color.White, secondary = Color(0xFF0F8F61), onSecondary = Color.White,
    background = PremiumWhite, onBackground = Navy,
    surface = Color.White, onSurface = Navy,
    surfaceVariant = Color(0xFFE6EDF6), onSurfaceVariant = Color(0xFF41506B),
    primaryContainer = Color(0xFFCFF3FA), onPrimaryContainer = Navy,
)

@Composable
fun PriorivioTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "DARK" -> true; "LIGHT" -> false; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
