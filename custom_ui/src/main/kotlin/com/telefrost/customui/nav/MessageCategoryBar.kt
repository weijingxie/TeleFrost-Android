package com.telefrost.customui.nav

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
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
        setPadding(dp(6f), 0, dp(6f), 0)
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }
        addView(scroller, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        chips.gravity = Gravity.CENTER_VERTICAL
        for (category in MessageCategory.entries) {
            val chip = button(category.title)
            chips.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, dp(40f)))
            chip.setOnClickListener {
                if (category == MessageCategory.SAVED) {
                    actions.openSaved()
                } else {
                    actions.select(category.ordinal)
                }
            }
        }
        val switcher = button("账号")
        switcher.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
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
        textSize = 14f
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setPadding(dp(10f), 0, dp(10f), 0)
        isFocusable = true
        setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText))
    }

    private fun updateColors() {
        val dark = Theme.isCurrentThemeDark()
        val foreground = if (dark) 0xFFF5F9FF.toInt() else 0xFF152537.toInt()
        val accent = if (dark) 0xFFC5E8FF.toInt() else 0xFF17446A.toInt()
        val selectedFill = if (dark) 0xFF233E5A.toInt() else 0xFFD9EAF8.toInt()
        setBackgroundColor(if (dark) 0xFF111C2D.toInt() else 0xFFF7FAFD.toInt())
        getChildAt(1)?.let { (it as TextView).setTextColor(accent) }
        for (i in 0 until chips.childCount) {
            val chip = chips.getChildAt(i) as TextView
            chip.isSelected = i == active
            chip.setTextColor(if (chip.isSelected) accent else foreground)
            chip.background = if (chip.isSelected) Theme.createRoundRectDrawable(dp(14f), selectedFill) else null
        }
    }
}
