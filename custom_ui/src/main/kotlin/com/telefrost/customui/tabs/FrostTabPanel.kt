package com.telefrost.customui.tabs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.skin.FrostGlassCard
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme

internal data class FrostAccentSwatch(val name: String, val hex: String, val color: Color)

internal val frostAccentSwatches: List<FrostAccentSwatch> = listOf(
    FrostAccentSwatch("冰青", "#38BDF8", Color(0xFF38BDF8)),
    FrostAccentSwatch("极光青", "#22D3EE", Color(0xFF22D3EE)),
    FrostAccentSwatch("蔚蓝", "#60A5FA", Color(0xFF60A5FA)),
    FrostAccentSwatch("星云紫", "#A78BFA", Color(0xFFA78BFA)),
    FrostAccentSwatch("薄荷绿", "#34D399", Color(0xFF34D399)),
    FrostAccentSwatch("青黛", "#0D9488", Color(0xFF0D9488)),
    FrostAccentSwatch("暖阳橙", "#FB923C", Color(0xFFFB923C))
)

@Composable
internal fun isFrostDark(): Boolean =
    runCatching { Theme.isCurrentThemeDark() }.getOrDefault(MaterialTheme.colorScheme.surface.luminance() < 0.5f)

/**
 * Prevents status-bar overlap inside both MainTabsActivity ViewPager tabs and standalone
 * ActionBarLayout fragments (where WindowInsets.statusBars can report 0 during transitions).
 */
@Composable
internal fun rememberFrostStatusBarTopPadding(): Dp {
    val density = LocalDensity.current
    val insetTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nativeTop = remember(density) {
        val px = runCatching { AndroidUtilities.statusBarHeight }.getOrDefault(0).coerceAtLeast(0)
        with(density) { px.toDp() }
    }
    return maxOf(insetTop, nativeTop)
}

@Composable
internal fun FrostTabPanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(15.dp),
    accentBorderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isFrostDark()
    // Keep the wallpaper softly visible while preserving crisp text contrast.
    FrostGlassCard(
        modifier = modifier.fillMaxWidth(),
        darkTheme = dark,
        minimumSurfaceAlpha = if (dark) 0.58f else 0.72f,
        accentBorderColor = accentBorderColor
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(padding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
internal fun FrostSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    padding: PaddingValues = PaddingValues(15.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val dark = isFrostDark()
    FrostTabPanel(modifier = modifier, padding = padding) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(primary.copy(alpha = if (dark) 0.20f else 0.14f))
                    .border(1.dp, primary.copy(alpha = 0.32f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailing?.invoke()
        }
        content()
    }
}

@Composable
internal fun FrostTabTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun FrostPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    count: Int? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val dark = isFrostDark()
    val bg by animateColorAsState(
        when {
            selected -> accentColor.copy(alpha = if (dark) 0.26f else 0.16f)
            dark -> Color.White.copy(alpha = 0.08f)
            else -> Color(0xFF0F172A).copy(alpha = 0.06f)
        },
        label = "chipBg"
    )
    val borderColor by animateColorAsState(
        when {
            selected -> accentColor.copy(alpha = if (dark) 0.72f else 0.56f)
            dark -> Color.White.copy(alpha = 0.14f)
            else -> Color(0xFF1E3A5F).copy(alpha = 0.12f)
        },
        label = "chipBorder"
    )
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        selected && dark -> Color.White
        selected -> accentColor
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) accentColor else textColor.copy(alpha = 0.8f),
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (count != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) accentColor.copy(alpha = if (dark) 0.36f else 0.22f)
                        else if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF0F172A).copy(alpha = 0.08f)
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected && dark) Color.White else textColor
                )
            }
        }
    }
}

@Composable
internal fun <T> FrostSegmentedControl(
    items: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    count: ((T) -> Int)? = null
) {
    val dark = isFrostDark()
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(if (dark) Color.Black.copy(alpha = 0.28f) else Color(0xFF0F172A).copy(alpha = 0.06f))
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFF1E3A5F).copy(alpha = 0.08f),
                RoundedCornerShape(15.dp)
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            val bg = if (isSelected) accent.copy(alpha = if (dark) 0.28f else 0.18f) else Color.Transparent
            val border = if (isSelected) accent.copy(alpha = 0.58f) else Color.Transparent
            val ink = when {
                isSelected && dark -> Color.White
                isSelected -> accent
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(12.dp))
                    .clickable { onSelect(item) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    label(item),
                    fontSize = 12.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                count?.let { fn ->
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isSelected) accent.copy(alpha = if (dark) 0.34f else 0.18f)
                                else if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFF0F172A).copy(alpha = 0.08f)
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            fn(item).toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ink
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FrostTagBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val dark = isFrostDark()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = if (dark) 0.24f else 0.14f))
            .border(0.8.dp, color.copy(alpha = if (dark) 0.50f else 0.36f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (dark) color.copy(alpha = 0.96f) else color
        )
    }
}

@Composable
internal fun FrostIconButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    enabled: Boolean = true
) {
    val dark = isFrostDark()
    val accent = MaterialTheme.colorScheme.primary
    val bg = when {
        !enabled -> if (dark) Color.White.copy(alpha = 0.05f) else Color(0xFF0F172A).copy(alpha = 0.04f)
        emphasized -> accent.copy(alpha = if (dark) 0.28f else 0.16f)
        dark -> Color.White.copy(alpha = 0.10f)
        else -> Color(0xFF0F172A).copy(alpha = 0.06f)
    }
    val border = when {
        !enabled -> Color.Transparent
        emphasized -> accent.copy(alpha = if (dark) 0.65f else 0.48f)
        dark -> Color.White.copy(alpha = 0.16f)
        else -> Color(0xFF1E3A5F).copy(alpha = 0.12f)
    }
    val ink = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        emphasized && dark -> Color.White
        emphasized -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (emphasized) accent else ink, modifier = Modifier.size(15.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

@Composable
internal fun FrostMonogramAvatar(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(
                Brush.linearGradient(
                    listOf(tint.copy(alpha = 0.34f), tint.copy(alpha = 0.16f))
                )
            )
            .border(1.dp, tint.copy(alpha = 0.42f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.50f))
    }
}

@Composable
internal fun FrostEmptyHero(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = isFrostDark()
    FrostTabPanel(modifier = modifier, padding = PaddingValues(horizontal = 20.dp, vertical = 22.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (dark) 0.18f else 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.size(2.dp))
                FrostIconButton(label = actionLabel, icon = icon, onClick = onAction, emphasized = true)
            }
        }
    }
}
