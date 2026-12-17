package com.snv.ottplayer.domain.model

data class EpgChannelInfo(
    val id: String,
    val displayNames: List<String> = emptyList(),
    val iconUrl: String? = null,
)

data class EpgProgram(
    val channelId: String,
    val title: String,
    val subTitle: String? = null,
    val description: String? = null,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val categories: List<String> = emptyList(),
    val iconUrl: String? = null,
    val year: Int? = null,
    val rating: String? = null,
    val starRating: String? = null,
    val episodeNum: String? = null,
    val actors: List<String> = emptyList(),
    val directors: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val catchupId: String? = null,
    val tmdbId: String? = null,
    val imdbId: String? = null,
) {
    val durationMs: Long get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)

    fun isLiveAt(nowMs: Long): Boolean = nowMs in startTimeMs until endTimeMs

    fun progressFraction(nowMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return ((nowMs - startTimeMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}
