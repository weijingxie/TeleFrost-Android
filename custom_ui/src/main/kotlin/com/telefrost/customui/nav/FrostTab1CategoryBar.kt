package com.telefrost.customui.nav

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.skin.ContrastGuard
import com.telefrost.customui.skin.FrostAccentPalette
import com.telefrost.customui.skin.LayoutDensityPolicy
import org.telegram.ui.ActionBar.Theme

data class CloudFolderChip(
    val filterId: Int,
    val title: String,
    val unreadCount: Int = 0
)

/**
 * Translucent frosted horizontal capsule bar mounted directly beneath DialogsActivity's search bar.
 * Displays the 6 built-in Tab 1 categories (全部 / 私信 / 群组 / 频道 / 机器人 / 收藏) followed by
 * any existing official Telegram Cloud Folders, plus a one-tap "进入已保存消息" shortcut card when
 * 「收藏」 is active.
 */
class FrostTab1CategoryBar(
    context: Context,
    private val onSelect: (Tab1Selection) -> Unit,
    private val onOpenSavedMessages: () -> Unit
) : LinearLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()

    private val scrollView: HorizontalScrollView
    private val chipsRow: LinearLayout
    private val savedShortcutCard: LinearLayout
    private val savedTitleView: TextView
    private val savedActionView: TextView

    private var currentSelection: Tab1Selection = Tab1Selection.BuiltIn(Tab1Category.ALL)
    private var currentFolders: List<CloudFolderChip> = emptyList()
    private var currentUnreadByCategory: Map<Tab1Category, Int> = emptyMap()
    private var currentSearchProgress: Float = 0f

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        setPadding(0, dpInt(4f), 0, dpInt(2f))

        chipsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpInt(12f), 0, dpInt(12f), 0)
        }

        scrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(
                chipsRow,
                LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpInt(36f))
            )
        }
        addView(scrollView, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpInt(38f)))

        // One-tap Saved Messages shortcut card (visible exclusively when 「收藏」 is selected)
        savedTitleView = TextView(context).apply {
            text = "★ 已保存消息 · 个人收藏空间"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        savedActionView = TextView(context).apply {
            text = "立即进入 →"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        savedShortcutCard = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpInt(14f), dpInt(8f), dpInt(14f), dpInt(8f))
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            setOnClickListener { onOpenSavedMessages() }
            addView(
                savedTitleView,
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(savedActionView)
        }
        addView(
            savedShortcutCard,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpInt(40f)).apply {
                setMargins(dpInt(12f), dpInt(6f), dpInt(12f), dpInt(2f))
            }
        )

        renderAll()
    }

    fun updateState(
        selection: Tab1Selection,
        cloudFolders: List<CloudFolderChip>,
        unreadByCategory: Map<Tab1Category, Int> = currentUnreadByCategory
    ) {
        val foldersChanged = cloudFolders != currentFolders
        val selChanged = selection != currentSelection
        val unreadChanged = unreadByCategory != currentUnreadByCategory
        currentSelection = selection
        currentFolders = cloudFolders
        currentUnreadByCategory = unreadByCategory
        if (foldersChanged || selChanged || unreadChanged) {
            renderAll()
        }
    }

    fun refreshTheme() {
        renderAll()
    }

    fun getReservedHeightPx(): Int {
        val baseDp = 46f
        val extraSavedDp = if (isSavedSelected()) 48f else 0f
        return dpInt(baseDp + extraSavedDp)
    }

    fun syncVerticalOffset(searchField: View?, actionBar: View?) {
        val targetY = if (searchField != null && searchField.height > 0) {
            searchField.bottom.toFloat() + searchField.translationY + dp(2f)
        } else {
            (actionBar?.bottom ?: 0).toFloat() + dp(2f)
        }
        if (translationY != targetY) {
            translationY = targetY
        }
    }

    fun applySearchProgress(progress: Float) {
        currentSearchProgress = progress.coerceIn(0f, 1f)
        val newAlpha = (1f - currentSearchProgress * 2.2f).coerceIn(0f, 1f)
        alpha = newAlpha
        visibility = if (newAlpha <= 0.02f) View.GONE else View.VISIBLE
    }

    private fun isSavedSelected(): Boolean {
        val sel = currentSelection
        return sel is Tab1Selection.BuiltIn && sel.category == Tab1Category.SAVED
    }

    private fun renderAll() {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val accent = resolveAccentColor()

        chipsRow.removeAllViews()

        // 1) Fixed 6 built-in categories
        for (cat in Tab1Category.entries) {
            val sel = Tab1Selection.BuiltIn(cat)
            val unread = currentUnreadByCategory[cat] ?: 0
            val label = if (unread > 0 && cat != Tab1Category.ALL) {
                "${cat.labelZh} ${if (unread > 99) "99+" else unread}"
            } else {
                cat.labelZh
            }
            chipsRow.addView(createChipView(label, sel == currentSelection, isDark, accent) {
                onSelect(sel)
            })
        }

        // 2) Auto-appended official Telegram Cloud Folders
        for (folder in currentFolders) {
            val sel = Tab1Selection.CloudFolder(folder.filterId, folder.title)
            val isSelected = currentSelection is Tab1Selection.CloudFolder &&
                (currentSelection as Tab1Selection.CloudFolder).filterId == folder.filterId
            val label = if (folder.unreadCount > 0) {
                "${folder.title} ${if (folder.unreadCount > 99) "99+" else folder.unreadCount}"
            } else {
                folder.title
            }
            chipsRow.addView(createChipView(label, isSelected, isDark, accent) {
                onSelect(sel)
            })
        }

        // 3) Saved shortcut banner styling & visibility
        val showSavedCard = isSavedSelected()
        savedShortcutCard.visibility = if (showSavedCard) View.VISIBLE else View.GONE
        if (showSavedCard) {
            savedShortcutCard.background = GradientDrawable().apply {
                cornerRadius = dp(14f)
                setColor(
                    if (isDark) ContrastGuard.withAlpha(Color.parseColor("#132234"), 0.78f)
                    else ContrastGuard.withAlpha(Color.WHITE, 0.86f)
                )
                setStroke(
                    dpInt(1f),
                    if (isDark) ContrastGuard.withAlpha(Color.WHITE, 0.20f)
                    else ContrastGuard.withAlpha(accent, 0.30f)
                )
            }
            savedTitleView.setTextColor(if (isDark) Color.WHITE else Color.parseColor("#0F172A"))
            val resolved = FrostAccentPalette.resolveInts(CustomHookBootstrap.currentSkinConfig().accent.primaryHex, isDark)
            savedActionView.setTextColor(resolved.foregroundTintInt)
        }
    }

    private fun createChipView(
        label: String,
        selected: Boolean,
        isDark: Boolean,
        accent: Int,
        onClick: () -> Unit
    ): TextView {
        val skin = CustomHookBootstrap.currentSkinConfig()
        val isPureBlack = skin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED
        val chipAlpha = skin.glass.surfaceAlpha.coerceIn(0.20f, 0.82f)
        val chipHeightDp = LayoutDensityPolicy.categoryChipHeightDp(skin.layout.listDensity)
        val chipRadiusDp = skin.layout.cardCornerRadiusDp.coerceIn(6, 20).toFloat()
        val showStroke = skin.glass.borderHighlightEnabled && !isPureBlack

        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (chipHeightDp < 31f) 12.2f else 13f)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setPadding(dpInt(if (chipHeightDp < 31f) 11f else 13f), dpInt(4f), dpInt(if (chipHeightDp < 31f) 11f else 13f), dpInt(4f))
            setTextColor(
                when {
                    selected && isDark -> Color.WHITE
                    selected && !isDark -> accent
                    isDark -> Color.parseColor("#D5E2F0")
                    else -> Color.parseColor("#334155")
                }
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(chipRadiusDp)
                setColor(
                    when {
                        selected && isDark -> ContrastGuard.withAlpha(accent, 0.36f)
                        selected && !isDark -> ContrastGuard.withAlpha(accent, 0.16f)
                        isPureBlack -> Color.parseColor("#FF0E131B")
                        isDark -> ContrastGuard.withAlpha(Color.parseColor("#132235"), (chipAlpha + 0.08f).coerceIn(0.28f, 0.78f))
                        else -> ContrastGuard.withAlpha(Color.WHITE, (chipAlpha + 0.18f).coerceIn(0.45f, 0.88f))
                    }
                )
                if (selected || showStroke || isPureBlack) {
                    setStroke(
                        dpInt(1f),
                        when {
                            selected -> ContrastGuard.withAlpha(accent, if (isDark) 0.78f else 0.55f)
                            isPureBlack -> Color.parseColor("#24FFFFFF")
                            isDark -> ContrastGuard.withAlpha(Color.WHITE, skin.glass.borderHighlightAlpha.coerceIn(0.12f, 0.45f))
                            else -> ContrastGuard.withAlpha(Color.parseColor("#1E3A5F"), 0.14f)
                        }
                    )
                }
            }
            layoutParams = LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dpInt(chipHeightDp)
            ).apply {
                marginEnd = dpInt(if (chipHeightDp < 31f) 6f else 7f)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun resolveAccentColor(): Int {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        return FrostAccentPalette.resolveInts(CustomHookBootstrap.currentSkinConfig().accent.primaryHex, isDark).primaryInt
    }
}
