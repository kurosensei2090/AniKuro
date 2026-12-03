package com.anikuro.app.data.local

import android.content.Context
import com.anikuro.app.data.model.AppSettings
import com.anikuro.app.data.model.AppThemeMode
import com.anikuro.app.data.model.AppThemeStyle
import com.anikuro.app.data.model.UserProfile
import com.anikuro.app.data.model.UserStats
import org.json.JSONObject

class PreferencesManager(context: Context) {
    private val prefs = context.getSharedPreferences("anikuro_native_prefs", Context.MODE_PRIVATE)

    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveToken(token: String?) {
        prefs.edit().apply {
            if (token.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, token)
        }.apply()
    }

    fun getSettings(): AppSettings {
        val modeName = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        val mode = AppThemeMode.entries.firstOrNull { it.name == modeName } ?: AppThemeMode.SYSTEM
        val styleName = prefs.getString(KEY_THEME_STYLE, AppThemeStyle.DYNAMIC.name)
        val style = AppThemeStyle.entries.firstOrNull { it.name == styleName } ?: AppThemeStyle.DYNAMIC
        val pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false)
        val appLock = prefs.getBoolean(KEY_APP_LOCK, false)
        return AppSettings(
            themeMode = mode,
            themeStyle = style,
            pureBlackDarkMode = pureBlack,
            appLockEnabled = appLock
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_THEME_STYLE, settings.themeStyle.name)
            .putBoolean(KEY_PURE_BLACK, settings.pureBlackDarkMode)
            .putBoolean(KEY_APP_LOCK, settings.appLockEnabled)
            .apply()
    }

    fun getCachedUser(): UserProfile? {
        val raw = prefs.getString(KEY_USER, null) ?: return null
        return try {
            val o = JSONObject(raw)
            UserProfile(
                id = o.optInt("id"),
                name = o.optString("name"),
                avatarUrl = o.optString("avatarUrl").takeIf { it.isNotBlank() },
                bannerUrl = o.optString("bannerUrl").takeIf { it.isNotBlank() },
                about = o.optString("about").takeIf { it.isNotBlank() },
                displayAdultContent = o.optBoolean("displayAdultContent", false),
                stats = UserStats(
                    animeCount = o.optInt("animeCount", 0),
                    episodesWatched = o.optInt("episodesWatched", 0),
                    minutesWatched = o.optInt("minutesWatched", 0),
                    animeMeanScore = o.optDouble("animeMeanScore", 0.0),
                    mangaCount = o.optInt("mangaCount", 0),
                    chaptersRead = o.optInt("chaptersRead", 0),
                    mangaMeanScore = o.optDouble("mangaMeanScore", 0.0)
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedUser(user: UserProfile?) {
        if (user == null) {
            prefs.edit().remove(KEY_USER).apply()
            return
        }
        val o = JSONObject().apply {
            put("id", user.id)
            put("name", user.name)
            put("avatarUrl", user.avatarUrl.orEmpty())
            put("bannerUrl", user.bannerUrl.orEmpty())
            put("about", user.about.orEmpty())
            put("displayAdultContent", user.displayAdultContent)
            put("animeCount", user.stats.animeCount)
            put("episodesWatched", user.stats.episodesWatched)
            put("minutesWatched", user.stats.minutesWatched)
            put("animeMeanScore", user.stats.animeMeanScore)
            put("mangaCount", user.stats.mangaCount)
            put("chaptersRead", user.stats.chaptersRead)
            put("mangaMeanScore", user.stats.mangaMeanScore)
        }
        prefs.edit().putString(KEY_USER, o.toString()).apply()
    }

    companion object {
        private const val KEY_TOKEN = "anilist_token"
        private const val KEY_USER = "anilist_user_json"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_THEME_STYLE = "theme_style"
        private const val KEY_PURE_BLACK = "pure_black_dark_mode"
        private const val KEY_APP_LOCK = "app_lock_enabled"
    }
}
