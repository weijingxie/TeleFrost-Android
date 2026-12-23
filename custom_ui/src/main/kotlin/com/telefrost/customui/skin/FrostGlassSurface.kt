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

/**
 * Reusable Compose frosted-glass modifier backed by Haze (1.6.10) with automatic
 * 3-tier degradation (TIER_REALTIME_GLASS -> TIER_STATIC_BLUR -> TIER_SOLID) and
 * a 1dp specular highlight inner stroke.
 */
@Composable
fun Modifier.frostGlassSurface(
    hazeState: HazeState?,
    shape: Shape? = null,
    isNavigationChrome: Boolean = false,
    skin: SkinConfig? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme()),
    minimumSurfaceAlpha: Float = 0f
): Modifier {
    val liveSkin by CustomHookBootstrap.skinConfig.collectAsState()
    val effectiveSkin = skin ?: liveSkin
    val tier = ContrastGuard.resolveEffectiveTier(
        requestedTier = effectiveSkin.performanceTier,
        glassEnabled = effectiveSkin.glass.enabled,
        sdkInt = Build.VERSION.SDK_INT
    )

    val baseColor = if (darkTheme) Color(0xFF0E1621) else Color.White
    val surfaceAlpha = if (isNavigationChrome) {
        (effectiveSkin.glass.surfaceAlpha + 0.14f).coerceIn(0.45f, 0.88f)
    } else {
        effectiveSkin.glass.surfaceAlpha.coerceIn(0.28f, 0.82f).coerceAtLeast(minimumSurfaceAlpha)
    }
    val blurRadiusDp: Dp = if (isNavigationChrome) {
        effectiveSkin.glass.navBlurRadiusDp.dp
    } else {
        effectiveSkin.glass.cardBlurRadiusDp.dp
    }
    val borderAlpha = effectiveSkin.glass.borderHighlightAlpha.coerceIn(0f, 0.65f)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (darkTheme) borderAlpha * 0.7f else borderAlpha),
            Color.White.copy(alpha = borderAlpha * 0.2f)
        )
    )

    val surfaceShape = shape ?: RoundedCornerShape(effectiveSkin.glass.cornerRadiusDp.dp)
    val clipped = this.clip(surfaceShape)
    val amoled = darkTheme && effectiveSkin.appearancePreset == AppearancePreset.AMOLED
    return when (tier) {
        PerformanceTier.TIER_SOLID -> {
            clipped.background(if (amoled) Color.Black else if (darkTheme) Color(0xFF17212B) else Color.White)
        }
        PerformanceTier.TIER_STATIC_BLUR -> {
            clipped
                .background(baseColor.copy(alpha = surfaceAlpha))
                .border(width = 1.dp, brush = borderBrush, shape = surfaceShape)
        }
        PerformanceTier.TIER_REALTIME_GLASS -> {
            val styled = if (hazeState != null) {
                clipped.hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = baseColor.copy(alpha = (surfaceAlpha * 0.55f).coerceIn(0.15f, 0.6f)),
                        tint = HazeTint(baseColor.copy(alpha = surfaceAlpha)),
                        blurRadius = blurRadiusDp
                    )
                )
            } else {
                clipped.background(baseColor.copy(alpha = surfaceAlpha))
            }
            styled.border(width = 1.dp, brush = borderBrush, shape = surfaceShape)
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
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.frostGlassSurface(
            hazeState = hazeState,
            shape = cornerRadius?.let { RoundedCornerShape(it) },
            isNavigationChrome = false,
            darkTheme = darkTheme,
            minimumSurfaceAlpha = minimumSurfaceAlpha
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
