package com.snv.ottplayer.domain.repository

import com.snv.ottplayer.domain.model.CatchupRecord
import com.snv.ottplayer.domain.model.Category
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.ManagedPlaylistSpec
import com.snv.ottplayer.domain.model.ManagedSyncDiff
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.WatchHistoryEntry
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun observeProviders(): Flow<List<PlaylistProvider>>
    fun observeCategories(providerId: String): Flow<List<Category>>
    fun observeChannels(providerId: String, categoryId: String? = null): Flow<List<Channel>>
    fun observeAllChannels(): Flow<List<Channel>>
    fun observeChannelCounts(): Flow<Map<String, Int>>
    fun searchChannels(query: String): Flow<List<Channel>>
    suspend fun syncManagedProviders(
        specs: List<ManagedPlaylistSpec>,
        previouslyManagedIds: Set<String> = emptySet(),
    ): ManagedSyncDiff
    suspend fun syncProvider(provider: PlaylistProvider): Int
    suspend fun addAndSyncM3uUrl(name: String, url: String, epgUrl: String? = null): PlaylistProvider
    suspend fun addAndSyncM3uText(name: String, rawText: String): PlaylistProvider
    suspend fun addAndSyncXtream(
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        useHttpM3uPlus: Boolean = false,
    ): PlaylistProvider

    suspend fun addAndSyncStalker(
        name: String,
        portalUrl: String,
        macAddress: String? = null,
    ): PlaylistProvider

    suspend fun resolvePlayableChannel(channel: Channel, provider: PlaylistProvider?): Channel

    /** Force-refreshes any expired token/session or playlist URL during silent stream recovery. */
    suspend fun refreshPlayableChannel(channel: Channel, provider: PlaylistProvider?): Channel

    /**
     * Updates a user-created playlist (rename, URL, EPG, credentials).
     * Returns `null` if the provider does not exist or is a protected remote-managed default server.
     */
    suspend fun updateCustomProvider(
        providerId: String,
        name: String,
        url: String? = null,
        epgUrl: String? = null,
        username: String? = null,
        password: String? = null,
        macAddress: String? = null,
    ): PlaylistProvider?

    suspend fun deleteProvider(providerId: String)
}

interface EpgRepository {
    fun observeNowNext(channelId: String, nowMs: Long): Flow<List<EpgProgram>>
    fun observeProgramsForChannel(channelId: String, fromMs: Long, toMs: Long): Flow<List<EpgProgram>>
    fun observeProgramsInWindow(fromMs: Long, toMs: Long): Flow<List<EpgProgram>>
    fun observeChannelAliases(): Flow<Map<String, String>>
    suspend fun importXmltvFromUrl(url: String, customHeaders: Map<String, String> = emptyMap()): Int
    suspend fun importIndianEpgWithFallback(preferredUrl: String? = null): Int
    suspend fun importXmltvStream(rawBytes: ByteArray): Int
    suspend fun pruneExpired(cutoffMs: Long)
}

interface WatchStateRepository {
    fun observeFavoriteChannelIds(): Flow<Set<String>>
    fun observeWatchHistory(): Flow<List<WatchHistoryEntry>>
    fun observeCatchupRecords(channelId: String): Flow<List<CatchupRecord>>
    suspend fun toggleFavorite(channelId: String, providerId: String)
    suspend fun recordWatchProgress(entry: WatchHistoryEntry)
    suspend fun saveCatchupRecord(record: CatchupRecord)
}
