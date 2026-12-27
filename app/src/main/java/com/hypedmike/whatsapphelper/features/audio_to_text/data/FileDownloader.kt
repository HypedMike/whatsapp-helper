package com.hypedmike.whatsapphelper.features.audio_to_text.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val TIMEOUT_MS = 30_000
private const val PROGRESS_STEP = 1024 * 1024

/**
 * Downloads [url] to [target], which only appears once it is complete and matches [sha256].
 * Until then the data is kept in a ".part" file, and downloading again continues from its end.
 * Calls [onProgress] with the number of bytes downloaded so far. Blocks the current thread.
 */
internal suspend fun downloadFile(
    url: String,
    target: File,
    size: Long,
    sha256: String,
    onProgress: suspend (Long) -> Unit
) {
    val part = File(target.path + ".part")
    val directory = target.absoluteFile.parentFile!!
    if (!directory.isDirectory && !directory.mkdirs()) {
        throw IOException("Could not create $directory")
    }

    if (part.length() > size) part.delete()
    if (part.length() < size) fetch(url, part, onProgress)

    if (part.length() < size) throw IOException("The download of $url was interrupted")
    if (part.length() > size || sha256Of(part) != sha256) {
        // Continuing from wrong data would never work.
        part.delete()
        throw IOException("The file downloaded from $url is not the expected one")
    }
    if (!part.renameTo(target)) throw IOException("Could not save $target")
}

private suspend fun fetch(url: String, part: File, onProgress: suspend (Long) -> Unit) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        // Otherwise the response may be compressed, and the positions wouldn't match the file.
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (part.length() > 0) connection.setRequestProperty("Range", "bytes=${part.length()}-")

        val status = connection.responseCode
        val isContinued = status == HttpURLConnection.HTTP_PARTIAL
        if (!isContinued && status != HttpURLConnection.HTTP_OK) {
            throw IOException("Could not download $url: HTTP $status")
        }

        FileOutputStream(part, isContinued).use { output ->
            connection.inputStream.use { input ->
                var downloaded = if (isContinued) part.length() else 0L
                var reported = downloaded
                if (isContinued) onProgress(downloaded)
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    downloaded += count
                    if (downloaded - reported >= PROGRESS_STEP) {
                        onProgress(downloaded)
                        reported = downloaded
                    }
                }
            }
        }
    } finally {
        connection.disconnect()
    }
}

private suspend fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().toHexString()
}
