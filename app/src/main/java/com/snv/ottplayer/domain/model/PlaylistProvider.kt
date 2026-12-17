
package com.snv.ottplayer.domain.model

data class BuiltInPlaylistSource(
    val id: String,
    val label: String,
    val name: String,
    val subtitle: String,
    val url: String,
)

object BuiltInPlaylistSources {
    private const val BASE_WORKER_URL = "https://snv-tv.dipubadatya113.workers.dev"

    val PLAYLIST_SOURCES: List<BuiltInPlaylistSource> = listOf(
        // --- Premium & Auto Token Sources ---
        BuiltInPlaylistSource(
            id = "s1",
            label = "S1",
            name = "Server 1 (Premium)",
            subtitle = "SNV-Prime+",
            url = "$BASE_WORKER_URL/?server=s1",
        ),
        BuiltInPlaylistSource(
            id = "s2",
            label = "S2",
            name = "Server 2 (Ultra)",
            subtitle = "SNV-Ultra",
            url = "$BASE_WORKER_URL/?server=s2",
        ),
        BuiltInPlaylistSource(
            id = "s3",
            label = "S3",
            name = "Server 3 (Auto)",
            subtitle = "Auto-Master",
            url = "$BASE_WORKER_URL/?server=s3",
        ),
        BuiltInPlaylistSource(
            id = "s4",
            label = "S4",
            name = "Server 4 (Jio Live)",
            subtitle = "Jio-Live",
            url = "$BASE_WORKER_URL/?server=s4",
        ),
        BuiltInPlaylistSource(
            id = "s5",
            label = "S5",
            name = "Server 5 (All-in-One)",
            subtitle = "AIO-Fast",
            url = "$BASE_WORKER_URL/?server=s5",
        ),
        BuiltInPlaylistSource(
            id = "s6",
            label = "S6",
            name = "Server 6 (Vzy Stream)",
            subtitle = "Vzy-HD",
            url = "$BASE_WORKER_URL/?server=s6",
        ),

        // --- Free Public Live Sources ---
        BuiltInPlaylistSource(
            id = "f1",
            label = "FREE 1",
            name = "Free TV",
            subtitle = "India FTA",
            url = "$BASE_WORKER_URL/?server=f1",
        ),
        BuiltInPlaylistSource(
            id = "f2",
            label = "FREE 2",
            name = "Free TV+",
            subtitle = "Hindi Live",
            url = "$BASE_WORKER_URL/?server=f2",
        ),
    )

    private val byId = PLAYLIST_SOURCES.associateBy { it.id.lowercase() }

    fun findById(id: String?): BuiltInPlaylistSource? = id?.let { byId[it.lowercase()] }

    fun isBuiltIn(id: String?): Boolean = id != null && byId.containsKey(id.lowercase())

    fun orderIndex(id: String): Int = PLAYLIST_SOURCES.indexOfFirst { it.id.equals(id, ignoreCase = true) }
        .let { if (it >= 0) it else Int.MAX_VALUE }
}

data class ProviderSyncStatus(
    val online: Boolean? = null,
    val channelCount: Int = 0,
    val isSyncing: Boolean = false,
)

enum class ProviderType {
    M3U_URL,
    M3U_TEXT,
    XTREAM_CODES,
    STALKER_PORTAL,
}

data class PlaylistProvider(
    val id: String,
    val name: String,
    val type: ProviderType,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null,
    val epgUrl: String? = null,
    val apiUserAgent: String? = null,
    val contentUserAgent: String? = null,
    val allowNonIdrKeyframes: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class FavoriteEntry(
    val channelId: String,
    val providerId: String,
    val addedAtMs: Long = System.currentTimeMillis(),
)

data class WatchHistoryEntry(
    val channelId: String,
    val providerId: String,
    val channelName: String,
    val streamUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAtMs: Long = System.currentTimeMillis(),
)

data class CatchupRecord(
    val id: String,
    val channelId: String,
    val programTitle: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val catchupUrl: String,
)