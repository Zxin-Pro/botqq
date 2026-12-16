package io.github.zxinpro.botqq.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import io.github.zxinpro.botqq.MainActivity
import io.github.zxinpro.botqq.R
import io.github.zxinpro.botqq.runtime.BotRuntime

/** 前台服务：让进程常驻，保持 QQ 官方机器人 WebSocket 连接。 */
class BotService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        BotRuntime.init(applicationContext)
        ensureChannel()
        startForeground(NOTIFY_ID, buildNotification())
        BotRuntime.ensureStarted()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        BotRuntime.init(applicationContext)
        BotRuntime.ensureStarted()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                android.app.NotificationChannel(
                    CHANNEL_ID, "后台连接", NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bot)
            .setContentTitle("BotQQ")
            .setContentText("正在保持与 QQ 机器人的连接")
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "botqq_service"
        const val NOTIFY_ID = 1001

        fun start(context: Context) {
            val i = Intent(context, BotService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BotService::class.java))
        }
    }
}
