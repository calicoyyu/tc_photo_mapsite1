package com.example.xcheckalarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast

class AlarmActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SNOOZE = "com.example.xcheckalarm.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.example.xcheckalarm.ACTION_DISMISS"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // 先停止鈴聲並取消當前通知
        AlarmReceiver.stopRingtone()
        notificationManager.cancel(AlarmReceiver.NOTIFICATION_ID)

        when (intent.action) {
            ACTION_SNOOZE -> {
                val snoozeSeconds = intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_SECONDS, 5)
                val triggerAtMillis = System.currentTimeMillis() + snoozeSeconds * 1000L

                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val nextIntent = Intent(context, AlarmReceiver::class.java).apply {
                    putExtra(AlarmReceiver.EXTRA_SNOOZE_SECONDS, snoozeSeconds)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    0,
                    nextIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }

                Toast.makeText(context, "將於 $snoozeSeconds 秒後重響", Toast.LENGTH_SHORT).show()
            }

            ACTION_DISMISS -> {
                Toast.makeText(context, "鬧鐘已關閉", Toast.LENGTH_SHORT).show()
            }
        }
    }
}