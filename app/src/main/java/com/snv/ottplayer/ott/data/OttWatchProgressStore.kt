package com.snv.ottplayer.ott.data

import android.content.Context
import com.snv.ottplayer.ott.model.VodWatchProgressItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists VOD Continue Watching resume positions and My List (Watchlist) bookmarks
 * cleanly in SharedPreferences without disturbing Live TV Room tables.
 */
class OttWatchProgressStore(context: Context) {
    companion object {
        private const val PREFS_NAME = "snv_vod_watch_state_v1"
        private const val KEY_CONTINUE = "continue_watching_json"
        private const val KEY_SAVED_IDS = "watchlist_media_ids"
        private const val MAX_CONTINUE_ITEMS = 20
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _continueWatching = MutableStateFlow(loadContinueWatching())
    val continueWatching: StateFlow<List<VodWatchProgressItem>> = _continueWatching.asStateFlow()

    private val _savedIds = MutableStateFlow(loadSavedIds())
    val savedIds: StateFlow<Set<String>> = _savedIds.asStateFlow()

    fun saveProgress(item: VodWatchProgressItem) {
        if (item.mediaId.isBlank() || item.positionMs < 5_000L) return
        val completed = item.durationMs > 0L && (item.positionMs.toFloat() / item.durationMs.toFloat()) >= 0.96f
        val updated = _continueWatching.value
            .filterNot { it.mediaId == item.mediaId }
            .let { list ->
                if (completed) list else listOf(item) + list
            }
            .take(MAX_CONTINUE_ITEMS)
        _continueWatching.value = updated
        runCatching {
            prefs.edit().putString(KEY_CONTINUE, json.encodeToString(updated)).apply()
        }
    }

    fun getResumePositionMs(mediaId: String, episodeId: String?): Long {
        val entry = _continueWatching.value.firstOrNull { it.mediaId == mediaId } ?: return 0L
        if (episodeId != null && entry.episodeId != null && entry.episodeId != episodeId) return 0L
        return entry.positionMs
    }

    fun getProgressItem(mediaId: String, episodeId: String? = null): VodWatchProgressItem? {
        val entry = _continueWatching.value.firstOrNull { it.mediaId == mediaId } ?: return null
        if (episodeId != null && entry.episodeId != null && entry.episodeId != episodeId) return null
        return entry
    }

    fun toggleSaved(mediaId: String): Boolean {
        val current = _savedIds.value.toMutableSet()
        val nowSaved = if (mediaId in current) {
            current.remove(mediaId)
            false
        } else {
            current.add(mediaId)
            true
        }
        _savedIds.value = current
        prefs.edit().putStringSet(KEY_SAVED_IDS, current).apply()
        return nowSaved
    }

    private fun loadContinueWatching(): List<VodWatchProgressItem> {
        val raw = prefs.getString(KEY_CONTINUE, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<VodWatchProgressItem>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun loadSavedIds(): Set<String> {
        return prefs.getStringSet(KEY_SAVED_IDS, null)?.toSet().orEmpty()
    }
}
