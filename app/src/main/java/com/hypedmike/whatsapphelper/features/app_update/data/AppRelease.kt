package com.hypedmike.whatsapphelper.features.app_update.data

import org.json.JSONObject

/** A published version of the app. [version] looks like "1.0.14". */
data class AppRelease(
    val version: String,
    val apkUrl: String,
    val apkSize: Long,
    val apkSha256: String
)

/** Reads GitHub's description of a release. Returns null if it has no APK that can be checked. */
fun parseRelease(json: JSONObject): AppRelease? {
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length())
        .map(assets::getJSONObject)
        .firstOrNull { it.getString("name").endsWith(".apk") }
        ?: return null
    val digest = apk.optString("digest")
    if (!digest.startsWith(SHA256_PREFIX)) return null
    return AppRelease(
        version = json.getString("tag_name").removePrefix("v"),
        apkUrl = apk.getString("browser_download_url"),
        apkSize = apk.getLong("size"),
        apkSha256 = digest.removePrefix(SHA256_PREFIX)
    )
}

/** Compares versions number by number, so 1.0.10 is newer than 1.0.9. */
fun isNewerVersion(candidate: String, current: String): Boolean {
    val new = candidate.toVersionNumbers() ?: return false
    val old = current.toVersionNumbers() ?: return false
    for (index in 0 until maxOf(new.size, old.size)) {
        val difference = new.getOrElse(index) { 0 }.compareTo(old.getOrElse(index) { 0 })
        if (difference != 0) return difference > 0
    }
    return false
}

/** Null if it isn't made of numbers only. */
private fun String.toVersionNumbers(): List<Int>? =
    split('.').map { it.toIntOrNull() ?: return null }

private const val SHA256_PREFIX = "sha256:"
