package com.anikuro.app.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val isUpdateAvailable: Boolean
)

object AppUpdater {
    private const val RELEASES_API =
        "https://api.github.com/repos/kurosensei2090/AniKuro/releases?per_page=10"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getCurrentVersionInfo(context: Context): Pair<String, Long> {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionName = info.versionName ?: "1.0.0"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            versionName to versionCode
        } catch (_: Exception) {
            "1.0.0" to 1L
        }
    }

    suspend fun checkForUpdates(context: Context): AppReleaseInfo = withContext(Dispatchers.IO) {
        val (currentVersion, currentBuild) = getCurrentVersionInfo(context)
        val request = Request.Builder()
            .url(RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AniKuro-Android/$currentVersion")
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 404) {
                return@withContext AppReleaseInfo(
                    tagName = "v$currentVersion",
                    title = "v$currentVersion",
                    changelog = "",
                    apkDownloadUrl = null,
                    htmlUrl = "https://github.com/kurosensei2090/AniKuro/releases",
                    isUpdateAvailable = false
                )
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("Could not check for updates (HTTP ${response.code})")
            }

            val arr = JSONArray(response.body?.string().orEmpty())
            var bestRelease: AppReleaseInfo? = null

            for (i in 0 until arr.length()) {
                val json = arr.optJSONObject(i) ?: continue
                if (json.optBoolean("draft", false)) continue

                val tagName = json.optString("tag_name", "").trim()
                val title = json.optString("name", tagName).ifBlank { tagName }
                val body = json.optString("body", "").trim()
                val htmlUrl = json.optString("html_url", "https://github.com/kurosensei2090/AniKuro/releases")

                var apkUrl: String? = null
                var apkName = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val asset = assets.optJSONObject(j) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkName = name
                            apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }

                val remoteBuild = Regex("(?:build\\s*[#_-]?|\\bb)(\\d+)", RegexOption.IGNORE_CASE)
                    .find("$tagName\n$title\n$apkName\n$body")
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toLongOrNull()

                val isNewer = (remoteBuild != null && remoteBuild > currentBuild) ||
                    compareVersions(tagName, currentVersion) > 0

                if (isNewer) {
                    bestRelease = AppReleaseInfo(
                        tagName = tagName.ifBlank { "Latest" },
                        title = title,
                        changelog = body.ifBlank { "Bug fixes and improvements." },
                        apkDownloadUrl = apkUrl,
                        htmlUrl = htmlUrl,
                        isUpdateAvailable = true
                    )
                    break
                }
            }

            bestRelease ?: AppReleaseInfo(
                tagName = "v$currentVersion",
                title = "v$currentVersion",
                changelog = "",
                apkDownloadUrl = null,
                htmlUrl = "https://github.com/kurosensei2090/AniKuro/releases",
                isUpdateAvailable = false
            )
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        tagName: String,
        onProgress: (Int) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            withContext(Dispatchers.Main) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
            }
            throw IllegalStateException("Please allow 'Install unknown apps' for AniKuro, then tap Update again.")
        }

        val apkFile = withContext(Dispatchers.IO) {
            val dir = context.externalCacheDir ?: context.cacheDir
            val safeName = "AniKuro-${tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk"
            val outFile = File(dir, safeName)
            if (outFile.exists()) outFile.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "AniKuro-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("Empty APK download")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(8192)
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            // Verify ZIP/APK magic header (PK)
            FileInputStream(outFile).use { fis ->
                val magic = ByteArray(2)
                if (fis.read(magic) != 2 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
                    outFile.delete()
                    throw IllegalStateException("Downloaded file is not a valid APK package.")
                }
            }
            outFile
        }

        withContext(Dispatchers.Main) {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }
    }

    private fun compareVersions(remoteRaw: String, localRaw: String): Int {
        val remoteParts = remoteRaw.removePrefix("v").removePrefix("V")
            .split(".", "-", "+")
            .mapNotNull { it.toIntOrNull() }
        val localParts = localRaw.removePrefix("v").removePrefix("V")
            .split(".", "-", "+")
            .mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
