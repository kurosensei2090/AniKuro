package com.anikuro.app.data.local

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.anikuro.app.AiringNotificationReceiver
import com.anikuro.app.data.model.UserListEntry
import com.anikuro.app.data.model.WatchStatus

object AiringNotificationScheduler {
    private const val CHANNEL_ID = "anikuro_airing_channel"
    private const val PREFS_NAME = "anikuro_notif_prefs"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "New Episode Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies when new episodes of your watching anime air"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleUpcoming(context: Context, entries: List<UserListEntry>) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nowMs = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        entries.forEach { entry ->
            if (entry.status != WatchStatus.CURRENT && entry.status != WatchStatus.REPEATING) return@forEach
            val next = entry.media.nextAiringEpisode ?: return@forEach
            val airingMs = next.airingAt * 1000L
            val notifId = entry.media.id * 10000 + next.episode
            val key = "scheduled_${entry.media.id}_${next.episode}"

            if (airingMs > nowMs && airingMs - nowMs <= 7L * 24 * 3600 * 1000L) {
                if (!prefs.getBoolean(key, false)) {
                    val intent = Intent(context, AiringNotificationReceiver::class.java).apply {
                        putExtra("title", "New Episode Aired!")
                        putExtra("body", "${entry.media.title.preferred} • Episode ${next.episode} is now out!")
                        putExtra("id", notifId)
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        notifId,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    try {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
                        prefs.edit().putBoolean(key, true).apply()
                    } catch (_: SecurityException) {
                    }
                }
            }
        }
    }
}
