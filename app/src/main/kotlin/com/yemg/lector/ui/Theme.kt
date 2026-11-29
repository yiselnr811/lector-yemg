package com.yemg.lector.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Violet = Color(0xFF7C4DFF)
val Pink = Color(0xFFFF2D95)
val Orange = Color(0xFFFF9100)
val Cyan = Color(0xFF00E5FF)
val Blue = Color(0xFF2979FF)
val Ink = Color(0xFF0B0820)

val BrandGradient = Brush.linearGradient(listOf(Violet, Pink, Orange))
val ScanGradient = Brush.linearGradient(listOf(Violet, Pink))
val CoolGradient = Brush.linearGradient(listOf(Blue, Violet))

private val Dark = darkColorScheme(
    primary = Violet, onPrimary = Color.White,
    secondary = Pink, onSecondary = Color.White,
    tertiary = Cyan, onTertiary = Ink,
    background = Ink, onBackground = Color(0xFFF3F0FF),
    surface = Color(0xFF16123A), onSurface = Color(0xFFF3F0FF),
    surfaceVariant = Color(0xFF221C52), onSurfaceVariant = Color(0xFFD0C8F5),
    primaryContainer = Color(0xFF3B2A8F), onPrimaryContainer = Color.White
)
private val Light = lightColorScheme(
    primary = Color(0xFF6200EA), onPrimary = Color.White,
    secondary = Color(0xFFD5006D), onSecondary = Color.White,
    tertiary = Color(0xFF00B8D4),
    background = Color(0xFFFAF7FF), surface = Color.White,
    surfaceVariant = Color(0xFFEDE7FF)
)

@Composable
fun LectorTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
