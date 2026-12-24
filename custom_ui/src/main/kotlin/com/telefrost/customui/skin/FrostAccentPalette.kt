package com.telefrost.customui.skin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.telefrost.customui.config.SkinConfig

/**
 * Curated 7-color theme accents for FrostGram.
 * Switching any preset instantly updates the bottom dock, Tab 1 capsules,
 * all Tab 2/3/4 cards/buttons/badges, and native Telegram Theme.key_* accent colors.
 */
enum class FrostAccentPreset(
    val id: String,
    val labelZh: String,
    val primaryHex: String,
    val brightHex: String,
    val lightTextHex: String
) {
    BLUE("blue", "极光蓝", "#4A90E2", "#7DD3FC", "#2563EB"),
    CYAN("cyan", "冰霜青", "#06B6D4", "#67E8F9", "#0891B2"),
    PURPLE("purple", "暮光紫", "#8B5CF6", "#C4B5FD", "#7C3AED"),
    PINK("pink", "樱花粉", "#EC4899", "#F9A8D4", "#DB2777"),
    RED("red", "绯红", "#EF4444", "#FCA5A5", "#DC2626"),
    GREEN("green", "翡翠绿", "#10B981", "#6EE7B7", "#059669"),
    AMBER("amber", "琥珀金", "#F59E0B", "#FCD34D", "#D97706");

    companion object {
        fun fromHex(hex: String?): FrostAccentPreset {
            val clean = hex?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.primaryHex.equals(clean, ignoreCase = true) } ?: BLUE
        }
    }
}

/**
 * Resolved accent palette usable from both Compose UI and native Android Views.
 */
data class ResolvedFrostAccent(
    val preset: FrostAccentPreset,
    val primaryInt: Int,
    val brightInt: Int,
    val lightTextInt: Int,
    val onPrimaryInt: Int,
    val darkTheme: Boolean
) {
    val primary: Color get() = Color(primaryInt)
    val bright: Color get() = Color(brightInt)
    val lightText: Color get() = Color(lightTextInt)
    val onPrimary: Color get() = Color(onPrimaryInt)

    /** High-contrast foreground text/icon tint adapted for dark or light surfaces. */
    val foregroundTint: Color get() = if (darkTheme) bright else lightText

    /** Selected pill / chip background tint. */
    val selectedBg: Color get() = primary.copy(alpha = if (darkTheme) 0.38f else 0.16f)

    /** Soft badge / subtle highlight background tint. */
    val softContainer: Color get() = primary.copy(alpha = if (darkTheme) 0.24f else 0.12f)

    /** Subtle accent border tint. */
    val borderTint: Color get() = primary.copy(alpha = if (darkTheme) 0.68f else 0.45f)

    /** Solid button fill tuned for readability on dark frosted glass. */
    val buttonFill: Color get() = primary.copy(alpha = if (darkTheme) 0.78f else 0.92f)

    val foregroundTintInt: Int get() = if (darkTheme) brightInt else lightTextInt
}

/**
 * Pure-Kotlin accent color math (zero android.graphics.Color calls so JVM unit tests run natively).
 */
object FrostAccentPalette {

    const val DEFAULT_HEX: String = "#4A90E2"

    fun resolveInts(primaryHex: String?, darkTheme: Boolean): ResolvedFrostAccent {
        val preset = FrostAccentPreset.fromHex(primaryHex)
        val fallbackPrimary = parseColorSafe(preset.primaryHex, 0xFF4A90E2.toInt())
        val primaryInt = parseColorSafe(primaryHex, fallbackPrimary)
        val exactMatch = preset.primaryHex.equals(primaryHex?.trim(), ignoreCase = true)
        val brightInt = if (exactMatch) {
            parseColorSafe(preset.brightHex, lightenColor(primaryInt, 0.38f))
        } else {
            lightenColor(primaryInt, 0.38f)
        }
        val lightTextInt = if (exactMatch) {
            parseColorSafe(preset.lightTextHex, darkenColor(primaryInt, 0.16f))
        } else {
            darkenColor(primaryInt, 0.16f)
        }
        val onPrimaryInt = if (isBrightColor(primaryInt)) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
        return ResolvedFrostAccent(
            preset = preset,
            primaryInt = primaryInt,
            brightInt = brightInt,
            lightTextInt = lightTextInt,
            onPrimaryInt = onPrimaryInt,
            darkTheme = darkTheme
        )
    }

    fun parseColorSafe(hex: String?, fallbackInt: Int): Int {
        if (hex.isNullOrBlank()) return fallbackInt
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() } ?: fallbackInt
            8 -> clean.toLongOrNull(16)?.toInt() ?: fallbackInt
            else -> fallbackInt
        }
    }

    private fun red(c: Int): Int = (c shr 16) and 0xFF
    private fun green(c: Int): Int = (c shr 8) and 0xFF
    private fun blue(c: Int): Int = c and 0xFF
    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun lightenColor(color: Int, factor: Float): Int {
        val r = (red(color) + (255 - red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (green(color) + (255 - green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (blue(color) + (255 - blue(color)) * factor).toInt().coerceIn(0, 255)
        return argb(255, r, g, b)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val inv = (1f - factor).coerceIn(0f, 1f)
        val r = (red(color) * inv).toInt().coerceIn(0, 255)
        val g = (green(color) * inv).toInt().coerceIn(0, 255)
        val b = (blue(color) * inv).toInt().coerceIn(0, 255)
        return argb(255, r, g, b)
    }

    private fun isBrightColor(color: Int): Boolean {
        val lum = (0.299 * red(color) + 0.587 * green(color) + 0.114 * blue(color)) / 255.0
        return lum > 0.68
    }
}

@Composable
fun rememberFrostAccent(skin: SkinConfig, darkTheme: Boolean): ResolvedFrostAccent {
    return remember(skin.accent.primaryHex, darkTheme) {
        FrostAccentPalette.resolveInts(skin.accent.primaryHex, darkTheme)
    }
}
