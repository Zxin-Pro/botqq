package io.github.zxinpro.botqq.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.zxinpro.botqq.runtime.BotRuntime

/** 通知栏按钮：标为已读 / 直接回复。 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val convId = intent.getStringExtra("convId") ?: return
        when (intent.action) {
            ACTION_MARK_READ -> BotRuntime.markRead(convId)
            ACTION_REPLY -> {
                val txt = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(BotRuntime.KEY_REPLY_TEXT)?.toString()
                if (!txt.isNullOrBlank()) {
                    BotRuntime.sendMessageFromNotification(convId, txt)
                    BotRuntime.markRead(convId)
                }
            }
        }
    }

    companion object {
        const val ACTION_MARK_READ = "io.github.zxinpro.botqq.ACTION_MARK_READ"
        const val ACTION_REPLY = "io.github.zxinpro.botqq.ACTION_REPLY"
    }
}
