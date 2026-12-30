package com.example.xcheckalarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "xcheck_alarm_channel"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_SNOOZE_SECONDS = "extra_snooze_seconds"

        @Volatile
        var currentRingtone: Ringtone? = null

        fun stopRingtone() {
            currentRingtone?.let {
                if (it.isPlaying) it.stop()
            }
            currentRingtone = null
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val snoozeSeconds = intent.getIntExtra(EXTRA_SNOOZE_SECONDS, 5)
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        createNotificationChannel(notificationManager)

        // 播放鬧鐘鈴聲
        stopRingtone()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        currentRingtone = RingtoneManager.getRingtone(context, alarmUri)?.apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isLooping = true
            }
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            play()
        }

        // ✕ 按鈕：重響
        val snoozeIntent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_SNOOZE
            putExtra(EXTRA_SNOOZE_SECONDS, snoozeSeconds)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            101,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // ✓ 按鈕：關閉
        val dismissIntent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_DISMISS
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            102,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("鬧鐘響起")
            .setContentText("按 ✕ 將於 $snoozeSeconds 秒後重響，按 ✓ 關閉")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(0, "✕ 重響", snoozePendingIntent)
            .addAction(0, "✓ 關閉", dismissPendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel(notificationManager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "鬧鐘提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "鬧鐘響起時的高優先級通知"
                enableVibration(true)
                setSound(null, null) // 由 Ringtone 控制循環播放與停止
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}