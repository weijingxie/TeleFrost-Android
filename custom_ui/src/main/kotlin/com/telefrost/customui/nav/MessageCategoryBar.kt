package com.telefrost.customui.nav

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.skin.ContrastGuard
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ChatObject
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.Theme

internal enum class MessageCategory(val title: String) {
    ALL("全部"), DIRECT("私信"), GROUP("群组"), CHANNEL("频道"), BOT("机器人"), SAVED("收藏");

    fun includes(dialog: TLRPC.Dialog, controller: MessagesController): Boolean {
        if (this == ALL) return true
        val id = dialog.id
        if (DialogObject.isEncryptedDialog(id)) return this == DIRECT
        if (DialogObject.isUserDialog(id)) {
            val user = controller.getUser(id) ?: return false
            return if (user.bot) this == BOT else this == DIRECT
        }
        if (DialogObject.isChatDialog(id)) {
            val chat = controller.getChat(-id) ?: return false
            return if (ChatObject.isChannelAndNotMegaGroup(chat)) this == CHANNEL else this == GROUP
        }
        return false
    }
}

internal class MessageCategoryBar(
    context: Context,
    selected: Int,
    private val actions: CustomHookBridge.CategoryActions
) : LinearLayout(context) {
    private val chips = LinearLayout(context)
    private var active = selected

    init {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }
        addView(scroller, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        chips.gravity = Gravity.CENTER_VERTICAL
        for (category in MessageCategory.entries) {
            val chip = button(category.title)
            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, dp(34f)).apply {
                marginEnd = dp(4f)
            }
            chips.addView(chip, lp)
            chip.setOnClickListener {
                if (category == MessageCategory.SAVED) {
                    actions.openSaved()
                } else {
                    actions.select(category.ordinal)
                }
            }
        }
        val switcher = button("账号")
        switcher.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(34f)).apply {
            marginStart = dp(4f)
        }
        switcher.contentDescription = "切换账号"
        switcher.setOnClickListener { actions.switchAccount(it) }
        addView(switcher)
        updateColors()
    }

    fun updateSelection(selected: Int) {
        active = selected
        updateColors()
    }

    private fun button(title: String) = TextView(context).apply {
        text = title
        gravity = Gravity.CENTER
        textSize = 13.5f
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setPadding(dp(11f), 0, dp(11f), 0)
        isFocusable = true
    }

    private fun updateColors() {
        val dark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val skin = runCatching { CustomHookBootstrap.currentSkinConfig() }.getOrNull()
        val accentColor = runCatching {
            Color.parseColor(skin?.accent?.primaryHex ?: "#38BDF8")
        }.getOrDefault(Color.parseColor("#38BDF8"))

        val barColor = if (dark) {
            ContrastGuard.withAlpha(0xFF0D1726.toInt(), 0.72f)
        } else {
            ContrastGuard.withAlpha(0xFFF6FAFF.toInt(), 0.78f)
        }
        background = GradientDrawable().apply {
            setColor(barColor)
            setStroke(
                dp(0.8f),
                if (dark) Color.parseColor("#22FFFFFF") else Color.parseColor("#181E3A5F")
            )
        }

        val foreground = if (dark) Color.parseColor("#E2E8F0") else Color.parseColor("#1E293B")
        val activeText = if (dark) Color.WHITE else accentColor
        val selectedBg = ContrastGuard.withAlpha(accentColor, if (dark) 0.28f else 0.16f)
        val selectedBorder = ContrastGuard.withAlpha(accentColor, if (dark) 0.65f else 0.45f)

        (getChildAt(1) as? TextView)?.apply {
            setTextColor(accentColor)
            background = GradientDrawable().apply {
                cornerRadius = dp(17f).toFloat()
                setColor(ContrastGuard.withAlpha(accentColor, if (dark) 0.14f else 0.10f))
                setStroke(dp(1f), ContrastGuard.withAlpha(accentColor, if (dark) 0.38f else 0.28f))
            }
        }
        for (i in 0 until chips.childCount) {
            val chip = chips.getChildAt(i) as TextView
            chip.isSelected = i == active
            chip.setTextColor(if (chip.isSelected) activeText else foreground)
            chip.background = if (chip.isSelected) {
                GradientDrawable().apply {
                    cornerRadius = dp(17f).toFloat()
                    setColor(selectedBg)
                    setStroke(dp(1f), selectedBorder)
                }
            } else null
        }
    }
}
