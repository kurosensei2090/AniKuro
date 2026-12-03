package com.anikuro.app.data.local

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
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
    private const val WORK_NAME = "anikuro_airing_check_work_v2"
    private const val TRACK_FUTURE_MS = 14L * 24 * 3600 * 1000L
    private const val TRACK_PAST_MS = 24L * 3600 * 1000L

    private fun notifIdFor(mediaId: Int, episode: Int): Int =
        ("${mediaId}_${episode}".hashCode() and 0x7FFFFFFF)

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

    private fun armAlarm(
        appContext: Context,
        alarmManager: AlarmManager?,
        mediaId: Int,
        title: String,
        episode: Int,
        airingMs: Long
    ) {
        if (alarmManager == null) return
        val notifKey = "notified_${mediaId}_${episode}"
        val notifId = notifIdFor(mediaId, episode)
        val intent = Intent(appContext, AiringNotificationReceiver::class.java).apply {
            putExtra("title", "New Episode Aired!")
            putExtra("body", "$title • Episode $episode is now out!")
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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
            }
        } catch (_: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, airingMs, pi)
            } catch (_: Exception) {
            }
        }
    }

    fun scheduleUpcoming(context: Context, entries: List<UserListEntry>) {
        ensureChannel(context)
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nowMs = System.currentTimeMillis()
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val trackedByKey = LinkedHashMap<String, JSONObject>()
        val existingRaw = prefs.getString(KEY_TRACKED_EPISODES, null)
        if (!existingRaw.isNullOrBlank()) {
            try {
                val arr = JSONArray(existingRaw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val airingMs = obj.optLong("airingAt", 0L) * 1000L
                    if (airingMs > 0L && nowMs - airingMs <= TRACK_PAST_MS) {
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

            if (airingMs - nowMs <= TRACK_FUTURE_MS && nowMs - airingMs <= TRACK_PAST_MS) {
                trackedByKey[trackKey] = JSONObject().apply {
                    put("mediaId", entry.media.id)
                    put("title", title)
                    put("episode", next.episode)
                    put("airingAt", next.airingAt)
                }
            }

            if (airingMs > nowMs && airingMs - nowMs <= TRACK_FUTURE_MS) {
                val notifKey = "notified_${entry.media.id}_${next.episode}"
                if (!prefs.getBoolean(notifKey, false)) {
                    armAlarm(appContext, alarmManager, entry.media.id, title, next.episode, airingMs)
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
     * Re-arms AlarmManager alarms from locally cached tracked episodes (works 100% offline,
     * e.g. after device reboot) and fires any notifications that became due while offline.
     */
    fun rescheduleFromCache(context: Context) {
        ensureChannel(context)
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TRACKED_EPISODES, null) ?: return
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nowMs = System.currentTimeMillis()

        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mediaId = obj.optInt("mediaId")
                val title = obj.optString("title")
                val episode = obj.optInt("episode")
                val airingMs = obj.optLong("airingAt", 0L) * 1000L
                val notifKey = "notified_${mediaId}_${episode}"
                if (airingMs > nowMs && airingMs - nowMs <= TRACK_FUTURE_MS && !prefs.getBoolean(notifKey, false)) {
                    armAlarm(appContext, alarmManager, mediaId, title, episode, airingMs)
                }
            }
        } catch (_: Exception) {
        }
        checkAndNotifyDueEpisodes(appContext)
    }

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
            val notifId = notifIdFor(item.media.id, item.episode)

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
            } else if (airingMs > nowMs && airingMs - nowMs <= TRACK_FUTURE_MS) {
                if (!prefs.getBoolean(notifKey, false)) {
                    armAlarm(appContext, alarmManager, item.media.id, title, item.episode, airingMs)
                }
            }
        }
    }

    fun checkAndNotifyDueEpisodes(context: Context) {
        ensureChannel(context)
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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

                if (airingMs <= 0L || nowMs - airingMs > TRACK_PAST_MS) {
                    continue
                }

                if (airingMs <= nowMs && !prefs.getBoolean(notifKey, false)) {
                    val notifId = notifIdFor(mediaId, episode)
                    AiringNotificationReceiver.showNotification(
                        appContext,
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
        // Use KEEP with v2 name so the 15-minute timer is never reset on app open.
        val request = PeriodicWorkRequestBuilder<AiringCheckWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isXiaomiOrPoco(): Boolean {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return brand.contains("xiaomi") || brand.contains("poco") || brand.contains("redmi")
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            } catch (_: Exception) {
            }
        }
        openAppDetailsSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
                openAppDetailsSettings(context)
            }
        }
    }

    fun openAutostartSettings(context: Context) {
        val candidates = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}
