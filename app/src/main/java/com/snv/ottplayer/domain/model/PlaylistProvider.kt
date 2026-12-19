package com.snv.ottplayer.domain.model

data class ManagedPlaylistSpec(
    val id: String,
    val name: String,
    val url: String,
    val order: Int,
    val isPremium: Boolean = false,
)

data class ManagedSyncDiff(
    val providersChanged: Boolean = false,
    val urlChangedIds: Set<String> = emptySet(),
    val newlyAddedIds: Set<String> = emptySet(),
    val removedIds: Set<String> = emptySet(),
)

object ManagedPlaylistConstants {
    const val ORDER_BASE_MS: Long = 1_700_000_000_000L
    const val ORDER_MAX_SPAN: Long = 1_000_000_000L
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
) {
    fun isRemoteManaged(): Boolean =
        createdAtMs in ManagedPlaylistConstants.ORDER_BASE_MS until
            (ManagedPlaylistConstants.ORDER_BASE_MS + ManagedPlaylistConstants.ORDER_MAX_SPAN)

    fun managedOrderValue(): Long? =
        if (isRemoteManaged()) createdAtMs - ManagedPlaylistConstants.ORDER_BASE_MS else null
}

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
