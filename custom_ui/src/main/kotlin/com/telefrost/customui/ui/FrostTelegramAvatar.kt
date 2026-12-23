package com.telefrost.customui.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.tgnet.TLObject
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView

/**
 * Renders the authentic Telegram user/bot/group/channel avatar via official BackupImageView + AvatarDrawable.
 * Automatically displays profile photos (including Telegram service 777000 icon) when present,
 * and falls back to Telegram's official colorful initials avatar when no photo is set.
 */
@Composable
fun FrostTelegramAvatar(
    account: Int,
    entityId: Long,
    isUser: Boolean,
    fallbackTitle: String,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    val sizeDpValue = size.value
    AndroidView(
        modifier = modifier.size(size),
        factory = { ctx ->
            BackupImageView(ctx).apply {
                setRoundRadius(AndroidUtilities.dp(sizeDpValue / 2f))
                getImageReceiver().setCurrentAccount(account)
            }
        },
        update = { view ->
            val desiredRadius = AndroidUtilities.dp(sizeDpValue / 2f)
            view.setRoundRadius(desiredRadius)
            view.getImageReceiver().setCurrentAccount(account)

            val bindKey = "${account}_${isUser}_${entityId}_${fallbackTitle.hashCode()}"
            if (view.tag == bindKey) return@AndroidView
            view.tag = bindKey

            runCatching {
                val mc = AccountInstance.getInstance(account).messagesController
                val tlObj: TLObject? = if (isUser) {
                    mc.getUser(entityId)
                } else {
                    mc.getChat(if (entityId < 0L) -entityId else entityId)
                }
                val avatarDrawable = AvatarDrawable()
                if (tlObj != null) {
                    avatarDrawable.setInfo(account, tlObj)
                    view.setForUserOrChat(tlObj, avatarDrawable)
                } else {
                    avatarDrawable.setInfo(entityId, fallbackTitle.ifBlank { "?" }, null)
                    view.setImageDrawable(avatarDrawable)
                }
            }
        }
    )
}
