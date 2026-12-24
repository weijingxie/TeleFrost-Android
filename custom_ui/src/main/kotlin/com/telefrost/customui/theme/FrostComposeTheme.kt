package com.telefrost.customui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.skin.rememberFrostAccent

/**
 * Material 3 Compose theme wired directly to FrostGram's 7-color accent palette.
 * Material You override defaults to OFF so selected Blue/Cyan/Purple/Pink/Red/Green/Amber
 * accents always stay crisp and unified across Android 12+ devices.
 */
@Composable
fun FrostComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val skin by CustomHookBootstrap.skinConfig.collectAsState()
    val context = LocalContext.current
    val resolvedAccent = rememberFrostAccent(skin, darkTheme)

    val colorScheme = when {
        skin.accent.useDynamicMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) {
                dynamicDarkColorScheme(context).copy(background = Color.Transparent)
            } else {
                dynamicLightColorScheme(context).copy(background = Color.Transparent)
            }
        }
        darkTheme -> darkColorScheme(
            primary = resolvedAccent.primary,
            onPrimary = resolvedAccent.onPrimary,
            secondary = resolvedAccent.bright,
            surface = Color(0xFF141B24),
            background = Color.Transparent
        )
        else -> lightColorScheme(
            primary = resolvedAccent.primary,
            onPrimary = resolvedAccent.onPrimary,
            secondary = resolvedAccent.lightText,
            surface = Color(0xFFF6F9FC),
            background = Color.Transparent
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
