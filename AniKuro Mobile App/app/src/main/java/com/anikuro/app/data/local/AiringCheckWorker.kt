package com.anikuro.app.data.local

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.anikuro.app.data.model.MediaType
import com.anikuro.app.data.remote.AniListApi

/**
 * Periodic background worker that notifies for locally cached due episodes (works offline)
 * and refreshes upcoming airing times from AniList when network is available.
 */
class AiringCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        AiringNotificationScheduler.rescheduleFromCache(applicationContext)

        val prefs = PreferencesManager(applicationContext)
        val token = prefs.getToken()
        val cachedUser = prefs.getCachedUser()
        if (!token.isNullOrBlank() && cachedUser != null) {
            try {
                val anime = AniListApi.fetchUserMediaList(cachedUser.id, MediaType.ANIME, token)
                AiringNotificationScheduler.scheduleUpcoming(applicationContext, anime)
                val nowSec = System.currentTimeMillis() / 1000L
                val schedule = AniListApi.fetchAiringSchedule(
                    startSeconds = nowSec - (12 * 3600L),
                    endSeconds = nowSec + (24 * 3600L),
                    allowAdult = cachedUser.displayAdultContent
                )
                AiringNotificationScheduler.processAiringSchedule(applicationContext, schedule, anime)
            } catch (_: Exception) {
                // Offline or transient network error: cached checks already ran above.
            }
        }
        return Result.success()
    }
}
