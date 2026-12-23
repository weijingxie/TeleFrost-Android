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
 * Reusable Compose frosted-glass modifier backed by Haze (1.6.10) with:
 * - Automatic 3-tier degradation (TIER_REALTIME_GLASS -> TIER_STATIC_BLUR -> TIER_SOLID)
 * - True AMOLED Pure Black support (AppearancePreset.PURE_BLACK_AMOLED)
 * - Luminous translucent dark frosted glass (never muddy solid black!)
 * - Optional 1dp specular highlight inner stroke driven by borderHighlightEnabled
 */
@Composable
fun Modifier.frostGlassSurface(
    hazeState: HazeState?,
    shape: Shape = RoundedCornerShape(18.dp),
    isNavigationChrome: Boolean = false,
    skin: SkinConfig? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme())
): Modifier {
    val liveSkin by CustomHookBootstrap.skinConfig.collectAsState()
    val effectiveSkin = skin ?: liveSkin
    val isPureBlack = effectiveSkin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED
    val tier = if (isPureBlack) {
        PerformanceTier.TIER_SOLID
    } else {
        ContrastGuard.resolveEffectiveTier(
            requestedTier = effectiveSkin.performanceTier,
            glassEnabled = effectiveSkin.glass.enabled,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    val baseColor = if (darkTheme) Color(0xFF122033) else Color.White
    val surfaceAlpha = if (isNavigationChrome) {
        (effectiveSkin.glass.surfaceAlpha + 0.14f).coerceIn(0.32f, 0.88f)
    } else {
        effectiveSkin.glass.surfaceAlpha.coerceIn(0.15f, 0.85f)
    }
    val blurRadiusDp: Dp = if (isNavigationChrome) {
        effectiveSkin.glass.navBlurRadiusDp.dp
    } else {
        effectiveSkin.glass.cardBlurRadiusDp.dp
    }

    val showHighlightBorder = effectiveSkin.glass.borderHighlightEnabled &&
        effectiveSkin.glass.borderHighlightAlpha > 0.01f
    val borderAlpha = effectiveSkin.glass.borderHighlightAlpha.coerceIn(0f, 0.65f)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (darkTheme) borderAlpha * 0.90f else borderAlpha),
            Color.White.copy(alpha = borderAlpha * 0.25f)
        )
    )

    val clipped = this.clip(shape)
    return when (tier) {
        PerformanceTier.TIER_SOLID -> {
            if (isPureBlack) {
                clipped
                    .background(Color(0xFF0C1016))
                    .border(width = 1.dp, color = Color(0x1EFFFFFF), shape = shape)
            } else {
                clipped.background(if (darkTheme) Color(0xFF17212B) else Color.White)
            }
        }
        PerformanceTier.TIER_STATIC_BLUR -> {
            val base = clipped.background(baseColor.copy(alpha = surfaceAlpha))
            if (showHighlightBorder) base.border(width = 1.dp, brush = borderBrush, shape = shape) else base
        }
        PerformanceTier.TIER_REALTIME_GLASS -> {
            val styled = if (hazeState != null && blurRadiusDp > 0.dp) {
                clipped.hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = baseColor.copy(alpha = (surfaceAlpha * 0.48f).coerceIn(0.12f, 0.56f)),
                        tint = HazeTint(baseColor.copy(alpha = surfaceAlpha)),
                        blurRadius = blurRadiusDp
                    )
                )
            } else {
                clipped.background(baseColor.copy(alpha = surfaceAlpha))
            }
            if (showHighlightBorder) styled.border(width = 1.dp, brush = borderBrush, shape = shape) else styled
        }
    }
}

@Composable
fun FrostGlassCard(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    cornerRadius: Dp? = null,
    darkTheme: Boolean = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(isSystemInDarkTheme()),
    content: @Composable BoxScope.() -> Unit
) {
    val liveSkin by CustomHookBootstrap.skinConfig.collectAsState()
    val effectiveRadius = cornerRadius ?: liveSkin.layout.cardCornerRadiusDp.dp
    Box(
        modifier = modifier.frostGlassSurface(
            hazeState = hazeState,
            shape = RoundedCornerShape(effectiveRadius),
            isNavigationChrome = false,
            skin = liveSkin,
            darkTheme = darkTheme
        ),
        content = content
    )
}

@Composable
fun FrostGlassBar(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    shape: Shape = RoundedCornerShape(28.dp),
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
