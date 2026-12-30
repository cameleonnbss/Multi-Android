package com.cameleonnbss.multiandroid.hub

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Single brand palette of Multi-Android: one accent color, dark navy surfaces. */
object Brand {
    val Bg = Color(0xFF070B18)
    val Surface = Color(0xFF0B1022)
    val Card = Color(0xFF121A30)
    val Border = Color(0xFF1E2A4A)
    val Text = Color(0xFFE8EEF9)
    val Muted = Color(0xFF9AA8C7)
    val Accent = Color(0xFF818CF8)
    val AccentSoft = Color(0xFFA5B4FC)
    val Cyan = Color(0xFF22D3EE)
    val Fuchsia = Color(0xFFE879F9)
    val Ok = Color(0xFF4ADE80)
    val May = Color(0xFFFBBF24)
    val No = Color(0xFFF87171)

    fun darkScheme() = darkColorScheme(
        primary = Accent,
        onPrimary = Color(0xFF0B1024),
        primaryContainer = Color(0xFF232A5C),
        onPrimaryContainer = Color(0xFFDDE1FF),
        secondary = AccentSoft,
        onSecondary = Color(0xFF0B1024),
        secondaryContainer = Color(0xFF1C2448),
        onSecondaryContainer = Color(0xFFDDE1FF),
        tertiary = Cyan,
        onTertiary = Color(0xFF062028),
        background = Bg,
        onBackground = Text,
        surface = Bg,
        onSurface = Text,
        surfaceVariant = Card,
        onSurfaceVariant = Muted,
        outline = Border,
        outlineVariant = Border,
        error = No,
        onError = Color(0xFF2A0A0A),
        errorContainer = Color(0xFF3A1418),
        onErrorContainer = Color(0xFFFFD7D7),
    )

    fun lightScheme() = lightColorScheme(
        primary = Color(0xFF4F5BD5),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDDE1FF),
        onPrimaryContainer = Color(0xFF141A4A),
        secondary = Color(0xFF5B63B8),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE2E4FF),
        onSecondaryContainer = Color(0xFF181C3A),
        tertiary = Color(0xFF0E7C8C),
        onTertiary = Color.White,
        background = Color(0xFFF6F7FD),
        onBackground = Color(0xFF11162A),
        surface = Color(0xFFF6F7FD),
        onSurface = Color(0xFF11162A),
        surfaceVariant = Color(0xFFE8EBF7),
        onSurfaceVariant = Color(0xFF4A5375),
        outline = Color(0xFFC3C9E0),
        outlineVariant = Color(0xFFD9DEEE),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
    )
}
