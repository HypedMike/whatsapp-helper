package com.hypedmike.whatsapphelper.features.media_cleaner.data

/** What the AI thinks of a photo. The probabilities go from 0 to 100. */
data class PhotoScore(
    val coreMemory: Int,
    val importance: Int,
    val people: Int
)

/** Matches the photos whose values are all in the ranges, including both ends. */
data class PhotoFilter(
    val coreMemory: IntRange = 0..20,
    val importance: IntRange = 0..20,
    /** Ending at [MAX_PEOPLE] means any higher number too. */
    val people: IntRange = 0..MAX_PEOPLE
) {
    fun matches(score: PhotoScore): Boolean =
        score.coreMemory in coreMemory &&
            score.importance in importance &&
            score.people.coerceAtMost(MAX_PEOPLE) in people

    companion object {
        const val MAX_PEOPLE = 10
    }
}
