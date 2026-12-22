package com.telefrost.customui.translate

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.telegram.messenger.MessageObject
import org.telegram.tgnet.tl.TL_keyboard
import org.telegram.ui.ActionBar.Theme

data class BotMirrorButtonEntry(
    val messageObject: MessageObject,
    val button: TL_keyboard.KeyboardButtonProto,
    val row: Int,
    val col: Int,
    val originalText: String,
    val translatedText: String?
)

/**
 * Frosted bottom mirror sheet for narrow or foreign-language Bot Inline Keyboard buttons.
 * Displays full Chinese translations paired with original button captions; tapping any row
 * directly executes the native Telegram Bot button callback.
 */
object FrostBotMirrorSheet {

    fun show(
        activity: Activity,
        entries: List<BotMirrorButtonEntry>,
        onTriggerButton: (BotMirrorButtonEntry) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val density = activity.resources.displayMetrics.density
        fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()
        fun dp(v: Float): Float = v * density

        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val primaryText = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val accentText = if (isDark) Color.parseColor("#7DD3FC") else Color.parseColor("#1D4ED8")
        val sheetBg = GradientDrawable().apply {
            setColor(if (isDark) Color.parseColor("#F2101B29") else Color.parseColor("#F5F9FF"))
            cornerRadii = floatArrayOf(dp(22f), dp(22f), dp(22f), dp(22f), 0f, 0f, 0f, 0f)
            setStroke(dpInt(1f), if (isDark) Color.parseColor("#2EFFFFFF") else Color.parseColor("#221E3A5F"))
        }

        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetBg
            setPadding(dpInt(18f), dpInt(14f), dpInt(18f), dpInt(24f))
        }

        // Top drag handle pill
        val handle = LinearLayout(activity).apply {
            background = GradientDrawable().apply {
                setColor(if (isDark) Color.parseColor("#44FFFFFF") else Color.parseColor("#330F172A"))
                cornerRadius = dp(3f)
            }
        }
        root.addView(
            handle,
            LinearLayout.LayoutParams(dpInt(40f), dpInt(4f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dpInt(12f)
            }
        )

        val titleTv = TextView(activity).apply {
            text = "Bot 中文镜像菜单 (${entries.size})"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primaryText)
        }
        val subtitleTv = TextView(activity).apply {
            text = "点击任意中文条目将直接触发对应的原版 Bot 按钮动作"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(secondaryText)
            setPadding(0, dpInt(3f), 0, dpInt(12f))
        }
        root.addView(titleTv)
        root.addView(subtitleTv)

        val scrollView = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
        }
        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (entries.isEmpty()) {
            val emptyTv = TextView(activity).apply {
                text = "当前对话可见消息中暂无可镜像的 Bot 内联键盘按钮。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(secondaryText)
                setPadding(dpInt(6f), dpInt(18f), dpInt(6f), dpInt(18f))
            }
            listContainer.addView(emptyTv)
        } else {
            val rowBgColor = if (isDark) Color.parseColor("#1AFFFFFF") else Color.parseColor("#0F1E3A5F")
            for (entry in entries) {
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpInt(14f), dpInt(12f), dpInt(14f), dpInt(12f))
                    background = GradientDrawable().apply {
                        setColor(rowBgColor)
                        cornerRadius = dp(14f)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onTriggerButton(entry)
                    }
                }

                val textCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                }
                val zhText = entry.translatedText?.takeIf { it.isNotBlank() } ?: entry.originalText
                val mainTv = TextView(activity).apply {
                    text = zhText
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primaryText)
                }
                textCol.addView(mainTv)

                if (!zhText.equals(entry.originalText, ignoreCase = true)) {
                    val origTv = TextView(activity).apply {
                        text = entry.originalText
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTextColor(secondaryText)
                        setPadding(0, dpInt(2f), 0, 0)
                    }
                    textCol.addView(origTv)
                }

                card.addView(
                    textCol,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )

                val actionTv = TextView(activity).apply {
                    text = "点击 →"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(accentText)
                    setPadding(dpInt(10f), 0, 0, 0)
                }
                card.addView(actionTv)

                listContainer.addView(
                    card,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dpInt(8f)
                    }
                )
            }
        }

        scrollView.addView(listContainer)
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                val maxH = (activity.resources.displayMetrics.heightPixels * 0.58f).toInt()
                if (entries.size > 6) height = maxH
            }
        )

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }
}
