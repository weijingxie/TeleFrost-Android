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
import androidx.compose.ui.platform.LocalContext
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.skin.ContrastGuard

private val DefaultFrostBlue = Color(0xFF4A90E2)

private fun parseHexOrDefault(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Throwable) {
        fallback
    }
}

/**
 * Material 3 Compose theme wired directly to live TeleFrost SkinConfig tokens
 * (Material You dynamic color toggle + custom primary accent hex).
 */
@Composable
fun FrostComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val skin by CustomHookBootstrap.skinConfig.collectAsState()
    val context = LocalContext.current
    val accentColor = parseHexOrDefault(skin.accent.primaryHex, DefaultFrostBlue)

    val colorScheme = when {
        skin.accent.useDynamicMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) {
                dynamicDarkColorScheme(context).copy(background = Color.Transparent)
            } else {
                dynamicLightColorScheme(context).copy(background = Color.Transparent)
            }
        }
        darkTheme -> darkColorScheme(
            primary = accentColor,
            onPrimary = Color(0xFF0A1D33),
            surface = Color(0xFF141B24),
            background = Color.Transparent
        )
        else -> lightColorScheme(
            primary = accentColor,
            onPrimary = Color.White,
            surface = Color(0xFFF6F9FC),
            background = Color.Transparent
        )
    }

    val primaryInk = Color(if (darkTheme) ContrastGuard.DARK_INK_PRIMARY else ContrastGuard.LIGHT_INK_PRIMARY)
    val secondaryInk = Color(if (darkTheme) ContrastGuard.DARK_INK_SECONDARY else ContrastGuard.LIGHT_INK_SECONDARY)
    MaterialTheme(colorScheme = colorScheme.copy(onSurface = primaryInk, onSurfaceVariant = secondaryInk)) {
        // Compose tabs sit over a native wallpaper and have no outer Material Surface.
        CompositionLocalProvider(LocalContentColor provides primaryInk, content = content)
    }
}
