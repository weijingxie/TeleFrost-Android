package com.telefrost.customui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DefaultFrostBlue = Color(0xFF4A90E2)

private val FrostLightColorScheme = lightColorScheme(
    primary = DefaultFrostBlue,
    onPrimary = Color.White,
    surface = Color(0xFFF6F9FC),
    background = Color.Transparent
)

private val FrostDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7BB4F7),
    onPrimary = Color(0xFF0A1D33),
    surface = Color(0xFF141B24),
    background = Color.Transparent
)

/**
 * Base Material 3 Compose theme for :custom_ui screens.
 * Stage 2 will connect this directly to live SkinConfig accent & glass tokens.
 */
@Composable
fun FrostComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FrostDarkColorScheme
        else -> FrostLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
