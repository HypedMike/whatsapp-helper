package com.hypedmike.whatsapphelper.features.app_update.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.core.content.FileProvider
import com.hypedmike.whatsapphelper.features.audio_to_text.data.downloadFile
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Finds and downloads newer versions of this app from its GitHub releases. */
class AppUpdater(private val context: Context) {
    private val folder = File(context.cacheDir, "updates")

    /** Returns the latest release if it is newer than this app, or null. */
    suspend fun findUpdate(): AppRelease? = withContext(Dispatchers.IO) {
        // Debug builds are signed with another key, so a release can't be installed over them.
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            return@withContext null
        }
        val current = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        val update = latestRelease()?.takeIf { isNewerVersion(it.version, current.orEmpty()) }
        // Keeps a download of this update that was interrupted, but not those of older ones.
        folder.listFiles().orEmpty()
            .filter { update == null || !it.name.startsWith(apkOf(update).name) }
            .forEach { it.delete() }
        update
    }

    /** Calls [onProgress] with a number from 0 to 1. Continues an interrupted download. */
    suspend fun download(release: AppRelease, onProgress: suspend (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val apk = apkOf(release)
            if (!apk.isFile) {
                downloadFile(release.apkUrl, apk, release.apkSize, release.apkSha256) {
                    onProgress(it.toFloat() / release.apkSize)
                }
            }
            apk
        }

    /**
     * Opens Android's installer, which asks the user to confirm and, the first time, to allow
     * installing apps from here. It only accepts an update signed with the same key as this app.
     */
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun apkOf(release: AppRelease) = File(folder, "dead-utils-${release.version}.apk")

    private fun latestRelease(): AppRelease? {
        val connection = URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("GitHub: HTTP $status")
            val answer = connection.inputStream.use { it.readBytes().decodeToString() }
            return parseRelease(JSONObject(answer))
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/HypedMike/whatsapp-helper/releases/latest"
        const val TIMEOUT_MS = 15_000
    }
}
