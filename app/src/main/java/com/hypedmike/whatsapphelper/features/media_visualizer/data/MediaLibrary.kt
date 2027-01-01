package com.hypedmike.whatsapphelper.features.media_visualizer.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class MediaType {
    AUDIO, IMAGE, VIDEO;

    companion object {
        /** Returns null for files that are not audio, images or videos. */
        fun of(mimeType: String?, fileName: String): MediaType? = when {
            mimeType == null -> fromExtension(fileName)
            mimeType.startsWith("audio/") -> AUDIO
            mimeType.startsWith("image/") -> IMAGE
            mimeType.startsWith("video/") -> VIDEO
            else -> fromExtension(fileName)
        }

        // WhatsApp voice notes (.opus) are not reported as audio on every device.
        private fun fromExtension(fileName: String): MediaType? =
            when (fileName.substringAfterLast('.', "").lowercase()) {
                "opus", "ogg" -> AUDIO
                else -> null
            }
    }
}

data class MediaFile(
    val documentId: String,
    val name: String,
    val type: MediaType,
    val lastModified: Instant,
    /** In bytes. */
    val size: Long = 0
)

data class MediaDay(val date: LocalDate, val files: List<MediaFile>)

/** The files of one type from one day. */
data class MediaFolder(val type: MediaType, val date: LocalDate, val fileCount: Int)

/** Files grouped by type, then by day. Newest days first, and newest files first within a day. */
class MediaLibrary(
    val allFiles: List<MediaFile>,
    private val zone: ZoneId = ZoneId.systemDefault()
) {
    private val daysByType: Map<MediaType, List<MediaDay>> = allFiles
        .groupBy { it.type }
        .mapValues { (_, filesOfType) ->
            filesOfType
                .sortedByDescending { it.lastModified }
                .groupBy { it.lastModified.atZone(zone).toLocalDate() }
                .map { (date, filesOfDay) -> MediaDay(date, filesOfDay) }
        }

    private val fileSet by lazy { allFiles.toHashSet() }

    fun days(type: MediaType): List<MediaDay> = daysByType[type].orEmpty()

    fun files(type: MediaType, date: LocalDate): List<MediaFile> =
        days(type).firstOrNull { it.date == date }?.files.orEmpty()

    fun count(type: MediaType): Int = days(type).sumOf { it.files.size }

    /** The files from the last [RECENT_DAYS] days, counting [today]. */
    fun recentFiles(today: LocalDate = LocalDate.now(zone)): List<MediaFile> {
        val firstDay = today.minusDays(RECENT_DAYS - 1)
        return allFiles.filter { it.lastModified.atZone(zone).toLocalDate() >= firstDay }
    }

    /** The folders with files from the last [RECENT_DAYS] days, by day, newest first. */
    fun recentFolders(today: LocalDate = LocalDate.now(zone)): Map<LocalDate, List<MediaFolder>> {
        val firstDay = today.minusDays(RECENT_DAYS - 1)
        return MediaType.entries
            .flatMap { type ->
                days(type)
                    .takeWhile { it.date >= firstDay }
                    .map { MediaFolder(type, it.date, it.files.size) }
            }
            .sortedByDescending { it.date }
            .groupBy { it.date }
    }

    /** False if one of [files] is new or was changed. */
    fun containsAll(files: List<MediaFile>): Boolean = fileSet.containsAll(files)

    /** Adds [newFiles], replacing the files that are already here. */
    fun plus(newFiles: List<MediaFile>): MediaLibrary =
        MediaLibrary((allFiles + newFiles).associateBy { it.documentId }.values.toList(), zone)

    private companion object {
        const val RECENT_DAYS = 7L
    }
}
