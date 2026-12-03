package com.anikuro.app.data.local

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.anikuro.app.AiringNotificationReceiver
import com.anikuro.app.data.model.AiringScheduleItem
import com.anikuro.app.data.model.UserListEntry
import com.anikuro.app.data.model.WatchStatus
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AiringNotificationScheduler {
    private const val CHANNEL_ID = "anikuro_airing_channel"
    private const val PREFS_NAME = "anikuro_notif_prefs"
    private const val KEY_TRACKED_EPISODES = "tracked_episodes_json"
    private const val WORK_NAME = "anikuro_airing_check_work"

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
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun scheduleUpcoming(context: Context, entries: List<UserListEntry>) {
        ensureChannel(context)
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nowMs = System.currentTimeMillis()
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Merge newly fetched watching/rewatching episodes with still-relevant tracked ones
        // so an episode that just aired before sync is still caught if not yet notified.
        val trackedByKey = LinkedHashMap<String, JSONObject>()
        val existingRaw = prefs.getString(KEY_TRACKED_EPISODES, null)
        if (!existingRaw.isNullOrBlank()) {
            try {
                val arr = JSONArray(existingRaw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val airingMs = obj.optLong("airingAt", 0L) * 1000L
                    if (airingMs > 0L && nowMs - airingMs <= 24L * 3600 * 1000L) {
                        val key = "${obj.optInt("mediaId")}_${obj.optInt("episode")}"
                        trackedByKey[key] = obj
                    }
                }
            } catch (_: Exception) {
            }
        }

        entries.forEach { entry ->
            if (entry.status != WatchStatus.CURRENT && entry.status != WatchStatus.REPEATING) return@forEach
            val next = entry.media.nextAiringEpisode ?: return@forEach
            val airingMs = next.airingAt * 1000L
            val title = entry.media.title.preferred
            val trackKey = "${entry.media.id}_${next.episode}"

            if (airingMs - nowMs <= 7L * 24 * 3600 * 1000L && nowMs - airingMs <= 24L * 3600 * 1000L) {
                trackedByKey[trackKey] = JSONObject().apply {
                    put("mediaId", entry.media.id)
                    put("title", title)
                    put("episode", next.episode)
                    put("airingAt", next.airingAt)
                }
            }

            if (alarmManager != null && airingMs > nowMs && airingMs - nowMs <= 7L * 24 * 3600 * 1000L) {
                val notifKey = "notified_${entry.media.id}_${next.episode}"
                if (!prefs.getBoolean(notifKey, false)) {
                    val notifId = entry.media.id * 10000 + next.episode
                    val intent = Intent(appContext, AiringNotificationReceiver::class.java).apply {
                        putExtra("title", "New Episode Aired!")
                        putExtra("body", "$title • Episode ${next.episode} is now out!")
                        putExtra("id", notifId)
                        putExtra("notif_key", notifKey)
                    }
                    val pi = PendingIntent.getBroadcast(
                        appContext,
                        notifId,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
                        } else {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
                        }
                    } catch (_: SecurityException) {
                    }
                }
            }
        }

        val outArray = JSONArray()
        trackedByKey.values.forEach { outArray.put(it) }
        prefs.edit().putString(KEY_TRACKED_EPISODES, outArray.toString()).apply()

        checkAndNotifyDueEpisodes(appContext)
        ensureBackgroundWorker(appContext)
    }

    /**
     * Cross-references the airing schedule (including the last 12 hours of aired episodes)
     * against the user's Watching/Rewatching anime so episodes that aired before the app
     * was opened or synced are still notified immediately.
     */
    fun processAiringSchedule(
        context: Context,
        schedule: List<AiringScheduleItem>,
        entries: List<UserListEntry>
    ) {
        if (schedule.isEmpty() || entries.isEmpty()) return
        ensureChannel(context)
        val appContext = context.applicationContext
        val watchedIds = entries
            .asSequence()
            .filter { it.status == WatchStatus.CURRENT || it.status == WatchStatus.REPEATING }
            .map { it.media.id }
            .toHashSet()
        if (watchedIds.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

        schedule.forEach { item ->
            if (item.media.id !in watchedIds) return@forEach
            val airingMs = item.airingAt * 1000L
            val title = item.media.title.preferred
            val notifKey = "notified_${item.media.id}_${item.episode}"
            val notifId = item.media.id * 10000 + item.episode

            if (airingMs <= nowMs && nowMs - airingMs <= 12L * 3600 * 1000L) {
                if (!prefs.getBoolean(notifKey, false)) {
                    AiringNotificationReceiver.showNotification(
                        appContext,
                        "New Episode Aired!",
                        "$title • Episode ${item.episode} is now out!",
                        notifId,
                        notifKey
                    )
                }
            } else if (alarmManager != null && airingMs > nowMs && airingMs - nowMs <= 7L * 24 * 3600 * 1000L) {
                if (!prefs.getBoolean(notifKey, false)) {
                    val intent = Intent(appContext, AiringNotificationReceiver::class.java).apply {
                        putExtra("title", "New Episode Aired!")
                        putExtra("body", "$title • Episode ${item.episode} is now out!")
                        putExtra("id", notifId)
                        putExtra("notif_key", notifKey)
                    }
                    val pi = PendingIntent.getBroadcast(
                        appContext,
                        notifId,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
                        } else {
                            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
                        }
                    } catch (_: SecurityException) {
                    }
                }
            }
        }
    }

    fun checkAndNotifyDueEpisodes(context: Context) {
        ensureChannel(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TRACKED_EPISODES, null) ?: return
        val nowMs = System.currentTimeMillis()
        val kept = JSONArray()

        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mediaId = obj.optInt("mediaId")
                val title = obj.optString("title")
                val episode = obj.optInt("episode")
                val airingAt = obj.optLong("airingAt", 0L)
                val airingMs = airingAt * 1000L
                val notifKey = "notified_${mediaId}_${episode}"

                if (airingMs <= 0L || nowMs - airingMs > 24L * 3600 * 1000L) {
                    continue
                }

                if (airingMs <= nowMs && !prefs.getBoolean(notifKey, false)) {
                    val notifId = mediaId * 10000 + episode
                    AiringNotificationReceiver.showNotification(
                        context,
                        "New Episode Aired!",
                        "$title • Episode $episode is now out!",
                        notifId,
                        notifKey
                    )
                }

                if (!prefs.getBoolean(notifKey, false) || airingMs > nowMs) {
                    kept.put(obj)
                }
            }
            prefs.edit().putString(KEY_TRACKED_EPISODES, kept.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun ensureBackgroundWorker(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AiringCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
