package io.github.zxinpro.botqq.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.zxinpro.botqq.runtime.BotRuntime

/** 通知栏按钮：标为已读。 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val convId = intent.getStringExtra("convId") ?: return
        if (intent.action == ACTION_MARK_READ) {
            BotRuntime.markRead(convId)
        }
    }

    companion object {
        const val ACTION_MARK_READ = "io.github.zxinpro.botqq.ACTION_MARK_READ"
    }
}
