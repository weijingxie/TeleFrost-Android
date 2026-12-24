package com.telefrost.customui.skin

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.rememberHazeState
import org.telegram.ui.ActionBar.Theme

@Composable
fun rememberFrostHazeState(): HazeState = rememberHazeState()

private fun presetBaseTint(preset: AppearancePreset, darkTheme: Boolean): Color {
    if (!darkTheme) {
        return when (preset) {
            AppearancePreset.MIST_DAY -> Color(0xFFF3FCFA)
            else -> Color(0xFFF6FAFF)
        }
    }
    return when (preset) {
        AppearancePreset.GLACIER_BLUE -> Color(0xFF0A2133)
        AppearancePreset.MIDNIGHT_VIOLET -> Color(0xFF151229)
        AppearancePreset.AMOLED -> Color.Black
        else -> Color(0xFF0D1726)
    }
}

/**
 * Reusable Compose frosted-glass modifier backed by Haze (1.6.10) with layered
 * vertical frost sheen, luminous specular top hairline border, and automatic
 * 3-tier degradation (TIER_REALTIME_GLASS -> TIER_STATIC_BLUR -> TIER_SOLID).
 */
@Composable
fun Modifier.frostGlassSurface(
    hazeState: HazeState?,
    shape: Shape? = null,
    isNavigationChrome: Boolean = false,
    skin: SkinConfig? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme()),
    minimumSurfaceAlpha: Float = 0f,
    accentBorderColor: Color? = null
): Modifier {
    val liveSkin by CustomHookBootstrap.skinConfig.collectAsState()
    val effectiveSkin = skin ?: liveSkin
    val tier = ContrastGuard.resolveEffectiveTier(
        requestedTier = effectiveSkin.performanceTier,
        glassEnabled = effectiveSkin.glass.enabled,
        sdkInt = Build.VERSION.SDK_INT
    )

    val baseColor = presetBaseTint(effectiveSkin.appearancePreset, darkTheme)
    val surfaceAlpha = if (isNavigationChrome) {
        (effectiveSkin.glass.surfaceAlpha + 0.14f).coerceIn(0.45f, 0.88f)
    } else {
        effectiveSkin.glass.surfaceAlpha.coerceIn(0.28f, 0.86f).coerceAtLeast(minimumSurfaceAlpha)
    }
    val blurRadiusDp: Dp = if (isNavigationChrome) {
        effectiveSkin.glass.navBlurRadiusDp.dp
    } else {
        effectiveSkin.glass.cardBlurRadiusDp.dp
    }
    val borderAlpha = effectiveSkin.glass.borderHighlightAlpha.coerceIn(0f, 0.65f)
    val borderBrush = if (accentBorderColor != null) {
        Brush.verticalGradient(
            colors = listOf(
                accentBorderColor.copy(alpha = (borderAlpha * 1.45f).coerceIn(0.28f, 0.85f)),
                accentBorderColor.copy(alpha = (borderAlpha * 0.55f).coerceIn(0.10f, 0.42f))
            )
        )
    } else if (darkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (borderAlpha * 0.88f).coerceAtMost(0.50f)),
                Color(0xFFB8E2FF).copy(alpha = (borderAlpha * 0.30f).coerceAtMost(0.22f)),
                Color.White.copy(alpha = (borderAlpha * 0.14f).coerceAtMost(0.14f))
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (borderAlpha * 1.35f).coerceAtMost(0.85f)),
                Color(0xFF1E3A5F).copy(alpha = (borderAlpha * 0.32f).coerceAtMost(0.24f))
            )
        )
    }

    val sheenBrush = if (darkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.085f),
                baseColor.copy(alpha = (surfaceAlpha * 0.90f).coerceIn(0.22f, 0.84f)),
                baseColor.copy(alpha = (surfaceAlpha * 1.04f).coerceIn(0.28f, 0.90f))
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (surfaceAlpha * 1.12f).coerceIn(0.50f, 0.94f)),
                baseColor.copy(alpha = (surfaceAlpha * 0.92f).coerceIn(0.42f, 0.86f))
            )
        )
    }

    val surfaceShape = shape ?: RoundedCornerShape(effectiveSkin.glass.cornerRadiusDp.dp)
    val clipped = this.clip(surfaceShape)
    val amoled = darkTheme && effectiveSkin.appearancePreset == AppearancePreset.AMOLED
    return when (tier) {
        PerformanceTier.TIER_SOLID -> {
            val solidBg = if (amoled) Color(0xFF0A0D12) else if (darkTheme) Color(0xFF141E2B) else Color.White
            val solidBorder = if (accentBorderColor != null) {
                accentBorderColor.copy(alpha = 0.55f)
            } else if (darkTheme) {
                Color.White.copy(alpha = 0.12f)
            } else {
                Color(0xFF1E3A5F).copy(alpha = 0.10f)
            }
            clipped
                .background(solidBg)
                .border(width = 1.dp, color = solidBorder, shape = surfaceShape)
        }
        PerformanceTier.TIER_STATIC_BLUR -> {
            clipped
                .background(sheenBrush)
                .then(
                    if (borderAlpha > 0f || accentBorderColor != null) {
                        Modifier.border(width = 1.dp, brush = borderBrush, shape = surfaceShape)
                    } else Modifier
                )
        }
        PerformanceTier.TIER_REALTIME_GLASS -> {
            val styled = if (hazeState != null) {
                clipped.hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = baseColor.copy(alpha = (surfaceAlpha * 0.50f).coerceIn(0.14f, 0.55f)),
                        tint = HazeTint(baseColor.copy(alpha = surfaceAlpha)),
                        blurRadius = blurRadiusDp
                    )
                )
            } else {
                clipped.background(sheenBrush)
            }
            if (borderAlpha > 0f || accentBorderColor != null) {
                styled.border(width = 1.dp, brush = borderBrush, shape = surfaceShape)
            } else styled
        }
    }
}

@Composable
fun FrostGlassCard(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    cornerRadius: Dp? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme()),
    minimumSurfaceAlpha: Float = 0f,
    accentBorderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.frostGlassSurface(
            hazeState = hazeState,
            shape = cornerRadius?.let { RoundedCornerShape(it) },
            isNavigationChrome = false,
            darkTheme = darkTheme,
            minimumSurfaceAlpha = minimumSurfaceAlpha,
            accentBorderColor = accentBorderColor
        ),
        content = content
    )
}

@Composable
fun FrostGlassBar(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    shape: Shape? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme()),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.frostGlassSurface(
            hazeState = hazeState,
            shape = shape,
            isNavigationChrome = true,
            darkTheme = darkTheme
        ),
        content = content
    )
}
