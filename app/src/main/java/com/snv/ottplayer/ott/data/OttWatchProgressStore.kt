package com.snv.ottplayer.ott.data

import android.content.Context
import com.snv.ottplayer.ott.dedup.DeduplicationMerger
import com.snv.ottplayer.ott.model.UnifiedMedia
import com.snv.ottplayer.ott.model.UserWatchlist
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists VOD Continue Watching resume positions (strictly capped at 10 newest items),
 * user-managed custom Watchlists (create, rename, delete, add/remove items),
 * and watched Completed status across SharedPreferences without touching Live TV Room tables.
 */
class OttWatchProgressStore(context: Context) {
    companion object {
        private const val PREFS_NAME = "snv_vod_watch_state_v1"
        private const val KEY_CONTINUE = "continue_watching_json"
        private const val KEY_SAVED_IDS = "watchlist_media_ids"
        private const val KEY_WATCHLISTS_JSON = "custom_watchlists_json"
        private const val KEY_COMPLETED_IDS = "completed_media_ids"
        private const val KEY_SAVED_MEDIA_SNAPSHOTS = "watchlist_media_snapshots_json"
        private const val KEY_PREFERRED_AUDIO_LANG = "preferred_audio_language"
        const val DEFAULT_WATCHLIST_ID = "default"
        const val DEFAULT_WATCHLIST_NAME = "My Watchlist"
        const val MAX_CONTINUE_ITEMS = 10
        const val COMPLETED_THRESHOLD_FRACTION = 0.90f

        private val SEASON_EP_SUFFIX_REGEX = Regex(""":(\d+):(\d+)$""")
        private val TMDB_EP_ID_REGEX = Regex("""_s(\d+)_e(\d+)$""", RegexOption.IGNORE_CASE)

        fun extractSeasonEpisode(episodeId: String?): Pair<Int, Int> {
            val clean = episodeId?.trim().orEmpty()
            if (clean.isEmpty()) return 0 to 0
            SEASON_EP_SUFFIX_REGEX.find(clean)?.let { m ->
                val s = m.groupValues[1].toIntOrNull() ?: 0
                val e = m.groupValues[2].toIntOrNull() ?: 0
                if (s > 0 && e > 0) return s to e
            }
            TMDB_EP_ID_REGEX.find(clean)?.let { m ->
                val s = m.groupValues[1].toIntOrNull() ?: 0
                val e = m.groupValues[2].toIntOrNull() ?: 0
                if (s > 0 && e > 0) return s to e
            }
            return 0 to 0
        }

        internal fun matchesEntryIdentity(
            entry: VodWatchProgressItem,
            mediaId: String,
            tmdbId: String? = null,
            imdbId: String? = null,
            title: String? = null,
            episodeId: String? = null,
            season: Int = 0,
            episode: Int = 0,
        ): Boolean {
            val reqTmdb = DeduplicationMerger.normalizeTmdbId(tmdbId)
            val reqImdb = DeduplicationMerger.normalizeImdbId(imdbId)
            val reqTitleNorm = title?.let { DeduplicationMerger.normalizeTitle(it) }?.takeIf { it.isNotEmpty() }

            val entryTmdb = DeduplicationMerger.normalizeTmdbId(entry.tmdbId)
            val entryImdb = DeduplicationMerger.normalizeImdbId(entry.imdbId)
            val entryTitleNorm = DeduplicationMerger.normalizeTitle(entry.title).takeIf { it.isNotEmpty() }

            val sameMedia = (reqTmdb != null && entryTmdb != null && reqTmdb == entryTmdb) ||
                (reqImdb != null && entryImdb != null && reqImdb == entryImdb) ||
                (mediaId.isNotBlank() && entry.mediaId == mediaId) ||
                (reqTitleNorm != null && entryTitleNorm != null && reqTitleNorm == entryTitleNorm && reqTmdb == null && entryTmdb == null)

            if (!sameMedia) return false

            val (parsedReqS, parsedReqE) = if (season > 0 && episode > 0) season to episode else extractSeasonEpisode(episodeId)
            val (parsedEntS, parsedEntE) = if (entry.season > 0 && entry.episode > 0) entry.season to entry.episode else extractSeasonEpisode(entry.episodeId)

            return when {
                parsedReqS > 0 && parsedReqE > 0 && parsedEntS > 0 && parsedEntE > 0 ->
                    parsedReqS == parsedEntS && parsedReqE == parsedEntE
                episodeId != null && entry.episodeId != null ->
                    entry.episodeId == episodeId
                episodeId == null && entry.episodeId == null ->
                    true
                else -> false
            }
        }

        internal fun applyProgressToQueue(
            current: List<VodWatchProgressItem>,
            item: VodWatchProgressItem,
        ): Pair<List<VodWatchProgressItem>, Boolean> {
            val (derivedS, derivedE) = if (item.season > 0 && item.episode > 0) {
                item.season to item.episode
            } else {
                extractSeasonEpisode(item.episodeId)
            }
            val normalizedItem = item.copy(
                season = derivedS,
                episode = derivedE,
                tmdbId = DeduplicationMerger.normalizeTmdbId(item.tmdbId) ?: item.tmdbId,
                imdbId = DeduplicationMerger.normalizeImdbId(item.imdbId) ?: item.imdbId,
            )
            val prevMatching = current.firstOrNull { existing ->
                val existingTmdb = DeduplicationMerger.normalizeTmdbId(existing.tmdbId)
                val newTmdb = DeduplicationMerger.normalizeTmdbId(normalizedItem.tmdbId)
                val existingImdb = DeduplicationMerger.normalizeImdbId(existing.imdbId)
                val newImdb = DeduplicationMerger.normalizeImdbId(normalizedItem.imdbId)
                existing.mediaId == normalizedItem.mediaId ||
                    (existingTmdb != null && newTmdb != null && existingTmdb == newTmdb) ||
                    (existingImdb != null && newImdb != null && existingImdb == newImdb)
            }
            val mergedPrefsItem = normalizedItem.copy(
                preferredAudioLanguage = normalizedItem.preferredAudioLanguage.ifBlank {
                    prevMatching?.preferredAudioLanguage.orEmpty()
                },
                preferredProviderHint = normalizedItem.preferredProviderHint.ifBlank {
                    prevMatching?.preferredProviderHint.orEmpty()
                },
            )
            val completed = mergedPrefsItem.durationMs > 0L &&
                (mergedPrefsItem.positionMs.toFloat() / mergedPrefsItem.durationMs.toFloat()) >= COMPLETED_THRESHOLD_FRACTION
            val updated = current
                .filterNot { existing -> existing === prevMatching }
                .let { list -> if (completed) list else listOf(mergedPrefsItem) + list }
                .take(MAX_CONTINUE_ITEMS)
            return updated to completed
        }
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _continueWatching = MutableStateFlow(loadContinueWatching())
    val continueWatching: StateFlow<List<VodWatchProgressItem>> = _continueWatching.asStateFlow()

    private val _watchlists = MutableStateFlow(loadWatchlists())
    val watchlists: StateFlow<List<UserWatchlist>> = _watchlists.asStateFlow()

    private val _savedIds = MutableStateFlow(computeSavedIdUnion(_watchlists.value))
    val savedIds: StateFlow<Set<String>> = _savedIds.asStateFlow()

    private val _completedIds = MutableStateFlow(loadCompletedIds())
    val completedIds: StateFlow<Set<String>> = _completedIds.asStateFlow()

    private val _savedMediaSnapshots = MutableStateFlow(loadSavedMediaSnapshots())
    val savedMediaSnapshots: StateFlow<Map<String, UnifiedMedia>> = _savedMediaSnapshots.asStateFlow()

    fun saveProgress(item: VodWatchProgressItem) {
        if (item.mediaId.isBlank() || item.positionMs < 5_000L) return
        val (updated, completed) = applyProgressToQueue(_continueWatching.value, item)
        if (completed) {
            markCompleted(item.mediaId)
        }
        _continueWatching.value = updated
        runCatching {
            prefs.edit().putString(KEY_CONTINUE, json.encodeToString(updated)).apply()
        }
    }

    fun removeFromContinueWatching(mediaId: String) {
        val updated = _continueWatching.value.filterNot { it.mediaId == mediaId }
        if (updated.size == _continueWatching.value.size) return
        _continueWatching.value = updated
        runCatching {
            prefs.edit().putString(KEY_CONTINUE, json.encodeToString(updated)).apply()
        }
    }

    fun getPreferredAudioLanguage(): String {
        return prefs.getString(KEY_PREFERRED_AUDIO_LANG, "Hindi")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Hindi"
    }

    fun setPreferredAudioLanguage(language: String) {
        val clean = language.trim()
        if (clean.isEmpty()) return
        prefs.edit().putString(KEY_PREFERRED_AUDIO_LANG, clean).apply()
    }

    fun getResumePositionMs(
        mediaId: String,
        episodeId: String? = null,
        tmdbId: String? = null,
        imdbId: String? = null,
        title: String? = null,
        season: Int = 0,
        episode: Int = 0,
    ): Long {
        return getProgressItem(
            mediaId = mediaId,
            episodeId = episodeId,
            tmdbId = tmdbId,
            imdbId = imdbId,
            title = title,
            season = season,
            episode = episode,
        )?.positionMs ?: 0L
    }

    fun getProgressItem(
        mediaId: String,
        episodeId: String? = null,
        tmdbId: String? = null,
        imdbId: String? = null,
        title: String? = null,
        season: Int = 0,
        episode: Int = 0,
    ): VodWatchProgressItem? {
        return _continueWatching.value.firstOrNull { entry ->
            matchesEntryIdentity(
                entry = entry,
                mediaId = mediaId,
                tmdbId = tmdbId,
                imdbId = imdbId,
                title = title,
                episodeId = episodeId,
                season = season,
                episode = episode,
            )
        }
    }

    fun markCompleted(mediaId: String) {
        if (mediaId.isBlank() || mediaId in _completedIds.value) return
        val next = _completedIds.value + mediaId
        _completedIds.value = next
        prefs.edit().putStringSet(KEY_COMPLETED_IDS, next).apply()
    }

    fun toggleCompleted(mediaId: String): Boolean {
        if (mediaId.isBlank()) return false
        val current = _completedIds.value.toMutableSet()
        val nowCompleted = if (mediaId in current) {
            current.remove(mediaId)
            false
        } else {
            current.add(mediaId)
            true
        }
        _completedIds.value = current
        prefs.edit().putStringSet(KEY_COMPLETED_IDS, current).apply()
        return nowCompleted
    }

    fun createWatchlist(name: String): UserWatchlist? {
        val clean = name.trim().take(40)
        if (clean.isBlank()) return null
        val created = UserWatchlist(
            id = "wl_${System.currentTimeMillis()}_${_watchlists.value.size + 1}",
            name = clean,
            mediaIds = emptyList(),
            createdAtMs = System.currentTimeMillis(),
        )
        val next = _watchlists.value + created
        persistWatchlists(next)
        return created
    }

    fun renameWatchlist(watchlistId: String, newName: String): Boolean {
        val clean = newName.trim().take(40)
        if (clean.isBlank()) return false
        var changed = false
        val next = _watchlists.value.map { wl ->
            if (wl.id == watchlistId && wl.name != clean) {
                changed = true
                wl.copy(name = clean)
            } else {
                wl
            }
        }
        if (changed) persistWatchlists(next)
        return changed
    }

    fun deleteWatchlist(watchlistId: String): Boolean {
        val existing = _watchlists.value
        val next = existing.filterNot { it.id == watchlistId }
        if (next.size == existing.size) return false
        persistWatchlists(next)
        pruneUnreferencedSnapshots(computeSavedIdUnion(next))
        return true
    }

    fun addToWatchlist(watchlistId: String, media: UnifiedMedia) {
        if (media.id.isBlank()) return
        ensureListExists(watchlistId)
        val next = _watchlists.value.map { wl ->
            if (wl.id == watchlistId) {
                val updatedIds = if (media.id in wl.mediaIds) wl.mediaIds else listOf(media.id) + wl.mediaIds
                wl.copy(mediaIds = updatedIds)
            } else {
                wl
            }
        }
        persistMediaSnapshot(media)
        persistWatchlists(next)
    }

    fun removeFromWatchlist(watchlistId: String, mediaId: String) {
        val next = _watchlists.value.map { wl ->
            if (wl.id == watchlistId) wl.copy(mediaIds = wl.mediaIds.filterNot { it == mediaId }) else wl
        }
        persistWatchlists(next)
        pruneUnreferencedSnapshots(computeSavedIdUnion(next))
    }

    fun toggleInWatchlist(watchlistId: String, media: UnifiedMedia): Boolean {
        val target = _watchlists.value.firstOrNull { it.id == watchlistId }
        val exists = target != null && media.id in target.mediaIds
        return if (exists) {
            removeFromWatchlist(watchlistId, media.id)
            false
        } else {
            addToWatchlist(watchlistId, media)
            true
        }
    }

    /**
     * Quick toggle preserved for callers/tests: toggles membership on default/first watchlist
     * (or removes from all lists if already saved across custom lists).
     */
    fun toggleSaved(mediaId: String, media: UnifiedMedia? = null): Boolean {
        if (mediaId.isBlank()) return false
        val currentlySaved = mediaId in _savedIds.value
        return if (currentlySaved) {
            val next = _watchlists.value.map { wl ->
                wl.copy(mediaIds = wl.mediaIds.filterNot { it == mediaId })
            }
            persistWatchlists(next)
            pruneUnreferencedSnapshots(computeSavedIdUnion(next))
            false
        } else {
            val targetId = _watchlists.value.firstOrNull()?.id ?: DEFAULT_WATCHLIST_ID
            ensureListExists(targetId)
            val next = _watchlists.value.map { wl ->
                if (wl.id == targetId) wl.copy(mediaIds = listOf(mediaId) + wl.mediaIds) else wl
            }
            if (media != null) persistMediaSnapshot(media)
            persistWatchlists(next)
            true
        }
    }

    private fun ensureListExists(watchlistId: String) {
        if (_watchlists.value.any { it.id == watchlistId }) return
        val name = if (watchlistId == DEFAULT_WATCHLIST_ID) DEFAULT_WATCHLIST_NAME else "My Watchlist"
        val created = UserWatchlist(
            id = watchlistId,
            name = name,
            mediaIds = emptyList(),
            createdAtMs = System.currentTimeMillis(),
        )
        persistWatchlists(_watchlists.value + created)
    }

    private fun persistWatchlists(next: List<UserWatchlist>) {
        _watchlists.value = next
        val union = computeSavedIdUnion(next)
        _savedIds.value = union
        runCatching {
            prefs.edit()
                .putString(KEY_WATCHLISTS_JSON, json.encodeToString(next))
                .putStringSet(KEY_SAVED_IDS, union)
                .apply()
        }
    }

    private fun persistMediaSnapshot(media: UnifiedMedia) {
        val compact = media.copy(episodes = mutableListOf())
        val updated = _savedMediaSnapshots.value.toMutableMap().apply {
            put(media.id, compact)
        }
        _savedMediaSnapshots.value = updated
        runCatching {
            prefs.edit().putString(KEY_SAVED_MEDIA_SNAPSHOTS, json.encodeToString(updated)).apply()
        }
    }

    private fun pruneUnreferencedSnapshots(activeIds: Set<String>) {
        val current = _savedMediaSnapshots.value
        val filtered = current.filterKeys { it in activeIds }
        if (filtered.size == current.size) return
        _savedMediaSnapshots.value = filtered
        runCatching {
            prefs.edit().putString(KEY_SAVED_MEDIA_SNAPSHOTS, json.encodeToString(filtered)).apply()
        }
    }

    private fun computeSavedIdUnion(lists: List<UserWatchlist>): Set<String> =
        lists.asSequence().flatMap { it.mediaIds.asSequence() }.toSet()

    private fun loadContinueWatching(): List<VodWatchProgressItem> {
        val raw = prefs.getString(KEY_CONTINUE, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<VodWatchProgressItem>>(raw).take(MAX_CONTINUE_ITEMS)
        }.getOrDefault(emptyList())
    }

    private fun loadWatchlists(): List<UserWatchlist> {
        val raw = prefs.getString(KEY_WATCHLISTS_JSON, null)
        if (!raw.isNullOrBlank()) {
            val decoded = runCatching {
                json.decodeFromString<List<UserWatchlist>>(raw)
            }.getOrNull()
            if (decoded != null) return decoded
        }
        // Migrate legacy flat saved IDs into default "My Watchlist" cleanly
        val legacyIds = prefs.getStringSet(KEY_SAVED_IDS, null)?.toList().orEmpty()
        return listOf(
            UserWatchlist(
                id = DEFAULT_WATCHLIST_ID,
                name = DEFAULT_WATCHLIST_NAME,
                mediaIds = legacyIds,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun loadCompletedIds(): Set<String> =
        prefs.getStringSet(KEY_COMPLETED_IDS, null)?.toSet().orEmpty()

    private fun loadSavedMediaSnapshots(): Map<String, UnifiedMedia> {
        val raw = prefs.getString(KEY_SAVED_MEDIA_SNAPSHOTS, null) ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, UnifiedMedia>>(raw)
        }.getOrDefault(emptyMap())
    }
}
