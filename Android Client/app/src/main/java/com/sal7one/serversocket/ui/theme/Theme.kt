package com.sal7one.serversocket.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF112C38)
val Mint = Color(0xFFDFF6ED)

private val light = lightColorScheme(
    primary = Color(0xFF00796B),
    onPrimary = Color.White,
    background = Color(0xFFF4F8F7),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    onSurfaceVariant = Color(0xFF496268),
    outline = Color(0xFF748789),
)

private val dark = darkColorScheme(
    primary = Color(0xFF72E2C6),
    onPrimary = Ink,
    background = Color(0xFF081A23),
    onBackground = Mint,
    surface = Ink,
    onSurface = Mint,
    onSurfaceVariant = Color(0xFFB1C9C7),
    outline = Color(0xFF799794),
)

@Composable
fun ServerSocketTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
