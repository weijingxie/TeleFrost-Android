package com.telefrost.customui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.skin.ContrastGuard

private val DefaultFrostCyan = Color(0xFF38BDF8)

internal fun parseFrostAccentOrDefault(hex: String, fallback: Color = DefaultFrostCyan): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Throwable) {
        fallback
    }
}

/**
 * Material 3 Compose theme wired directly to live TeleFrost SkinConfig tokens
 * with crisp ice-cyan frosted palettes replacing muddy default Material You surfaces.
 */
@Composable
fun FrostComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val skin by CustomHookBootstrap.skinConfig.collectAsState()
    val context = LocalContext.current
    val rawAccent = parseFrostAccentOrDefault(skin.accent.primaryHex, DefaultFrostCyan)
    val primaryInk = Color(if (darkTheme) ContrastGuard.DARK_INK_PRIMARY else ContrastGuard.LIGHT_INK_PRIMARY)
    val secondaryInk = Color(if (darkTheme) ContrastGuard.DARK_INK_SECONDARY else ContrastGuard.LIGHT_INK_SECONDARY)

    val colorScheme = when {
        skin.accent.useDynamicMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val base = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            base.copy(
                background = Color.Transparent,
                onSurface = primaryInk,
                onSurfaceVariant = secondaryInk
            )
        }
        darkTheme -> {
            val onAccent = if (rawAccent.luminance() > 0.45f) Color(0xFF061A2B) else Color.White
            darkColorScheme(
                primary = rawAccent,
                onPrimary = onAccent,
                primaryContainer = rawAccent.copy(alpha = 0.24f),
                onPrimaryContainer = lerp(rawAccent, Color.White, 0.72f),
                secondary = lerp(rawAccent, Color(0xFF93C5FD), 0.35f),
                onSecondary = onAccent,
                secondaryContainer = rawAccent.copy(alpha = 0.20f),
                onSecondaryContainer = lerp(rawAccent, Color.White, 0.80f),
                tertiary = Color(0xFF7DD3FC),
                surface = Color(0xFF0D1726),
                surfaceVariant = Color(0xFF1A293D),
                onSurface = primaryInk,
                onSurfaceVariant = secondaryInk,
                outline = Color(0x3DFFFFFF),
                outlineVariant = Color(0x22FFFFFF),
                background = Color.Transparent
            )
        }
        else -> {
            val crispAccent = lerp(rawAccent, Color(0xFF0B3A63), 0.16f)
            lightColorScheme(
                primary = crispAccent,
                onPrimary = Color.White,
                primaryContainer = rawAccent.copy(alpha = 0.16f),
                onPrimaryContainer = Color(0xFF0B2942),
                secondary = lerp(crispAccent, Color(0xFF0D9488), 0.20f),
                onSecondary = Color.White,
                secondaryContainer = rawAccent.copy(alpha = 0.14f),
                onSecondaryContainer = Color(0xFF0E3252),
                tertiary = Color(0xFF0284C7),
                surface = Color(0xFFF3F8FD),
                surfaceVariant = Color(0xFFE3EEF8),
                onSurface = primaryInk,
                onSurfaceVariant = secondaryInk,
                outline = Color(0x301E3A5F),
                outlineVariant = Color(0x1C1E3A5F),
                background = Color.Transparent
            )
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        // Compose tabs sit over a native wallpaper and have no outer Material Surface.
        CompositionLocalProvider(LocalContentColor provides primaryInk, content = content)
    }
}
