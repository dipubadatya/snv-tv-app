package com.snv.ottplayer.data.repository

import com.snv.ottplayer.data.filter.IndianChannelProcessor
import com.snv.ottplayer.data.local.CatchupRecordEntity
import com.snv.ottplayer.data.local.CategoryEntity
import com.snv.ottplayer.data.local.ChannelDao
import com.snv.ottplayer.data.local.ChannelEntity
import com.snv.ottplayer.data.local.EpgChannelAliasEntity
import com.snv.ottplayer.data.local.EpgDao
import com.snv.ottplayer.data.local.EpgProgramEntity
import com.snv.ottplayer.data.local.FavoriteEntity
import com.snv.ottplayer.data.local.ProviderDao
import com.snv.ottplayer.data.local.ProviderEntity
import com.snv.ottplayer.data.local.WatchHistoryEntity
import com.snv.ottplayer.data.local.WatchStateDao
import com.snv.ottplayer.data.parser.EpgChannelMatcher
import com.snv.ottplayer.data.parser.M3uParser
import com.snv.ottplayer.data.parser.XmltvEpgParser
import com.snv.ottplayer.data.remote.StalkerPortalClient
import com.snv.ottplayer.data.remote.XtreamApiClient
import com.snv.ottplayer.domain.model.CatchupRecord
import com.snv.ottplayer.domain.model.CatchupSpec
import com.snv.ottplayer.domain.model.CatchupType
import com.snv.ottplayer.domain.model.Category
import com.snv.ottplayer.domain.model.Channel
import com.snv.ottplayer.domain.model.DrmConfig
import com.snv.ottplayer.domain.model.DrmScheme
import com.snv.ottplayer.domain.model.EpgProgram
import com.snv.ottplayer.domain.model.ManagedPlaylistConstants
import com.snv.ottplayer.domain.model.ManagedPlaylistSpec
import com.snv.ottplayer.domain.model.ManagedSyncDiff
import com.snv.ottplayer.domain.model.MediaKind
import com.snv.ottplayer.domain.model.PlaylistProvider
import com.snv.ottplayer.domain.model.ProviderType
import com.snv.ottplayer.domain.model.StreamFormat
import com.snv.ottplayer.domain.model.WatchHistoryEntry
import com.snv.ottplayer.domain.repository.EpgRepository
import com.snv.ottplayer.domain.repository.PlaylistRepository
import com.snv.ottplayer.domain.repository.WatchStateRepository
import com.snv.ottplayer.player.network.NetworkClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class PlaylistRepositoryImpl(
    private val httpClient: OkHttpClient,
    private val providerDao: ProviderDao,
    private val channelDao: ChannelDao,
    private val networkClients: NetworkClients? = null,
) : PlaylistRepository {

    private val m3uParser = M3uParser { url, headers ->
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }
    }

    private val xtreamClient = XtreamApiClient(httpClient)
    private val stalkerClient = StalkerPortalClient(httpClient)

    override fun observeProviders(): Flow<List<PlaylistProvider>> =
        providerDao.observeAll().map { list ->
            list.map { it.toDomain() }.sortedWith(
                compareBy<PlaylistProvider>(
                    { if (it.isRemoteManaged()) 0 else 1 },
                    { it.managedOrderValue() ?: Long.MAX_VALUE },
                    { -it.createdAtMs },
                ),
            )
        }.flowOn(Dispatchers.Default)

    override fun observeCategories(providerId: String): Flow<List<Category>> =
        channelDao.observeCategories(providerId).map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun observeChannels(providerId: String, categoryId: String?): Flow<List<Channel>> =
        channelDao.observeChannels(providerId, categoryId).map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun observeAllChannels(): Flow<List<Channel>> =
        channelDao.observeAllChannels().map { list ->
            list.map { it.toDomain() }
                .distinctBy { it.streamUrl.substringBefore('|').trim().ifEmpty { it.id } }
        }.flowOn(Dispatchers.Default)

    override fun observeChannelCounts(): Flow<Map<String, Int>> =
        channelDao.observeChannelCountsByProvider().map { rows ->
            rows.associate { it.providerId to it.channelCount }
        }

    override fun searchChannels(query: String): Flow<List<Channel>> =
        channelDao.search(query).map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override suspend fun syncManagedProviders(
        specs: List<ManagedPlaylistSpec>,
        previouslyManagedIds: Set<String>,
    ): ManagedSyncDiff {
        val existing = providerDao.observeAll().first()

        val activeIds = specs.map { it.id }.toHashSet()
        val managedPoolIds = HashSet<String>(previouslyManagedIds).apply {
            existing.forEach { entity ->
                val dom = entity.toDomain()
                if (dom.isRemoteManaged()) {
                    add(entity.id)
                }
            }
        }

        // Remove playlists deleted from remote config or marked enabled=false
        val removedIds = LinkedHashSet<String>()
        existing.forEach { entity ->
            if (entity.id in managedPoolIds && entity.id !in activeIds) {
                channelDao.deleteChannelsForProvider(entity.id)
                channelDao.deleteCategoriesForProvider(entity.id)
                providerDao.delete(entity.id)
                removedIds.add(entity.id)
            }
        }

        val existingById = existing.associateBy { it.id }
        val urlChangedIds = LinkedHashSet<String>()
        val newlyAddedIds = LinkedHashSet<String>()
        val toUpsert = ArrayList<ProviderEntity>(specs.size)

        specs.forEach { spec ->
            val current = existingById[spec.id]
            val urlChanged = current != null && current.url != spec.url
            if (current == null) {
                newlyAddedIds.add(spec.id)
            } else if (urlChanged) {
                channelDao.deleteChannelsForProvider(spec.id)
                channelDao.deleteCategoriesForProvider(spec.id)
                urlChangedIds.add(spec.id)
            }

            val orderOffset = spec.order.toLong().coerceIn(0L, ManagedPlaylistConstants.ORDER_MAX_SPAN - 1L)
            val targetCreatedAt = ManagedPlaylistConstants.ORDER_BASE_MS + orderOffset
            val entity = ProviderEntity(
                id = spec.id,
                name = spec.name,
                type = ProviderType.M3U_URL.name,
                url = spec.url,
                username = null,
                password = null,
                macAddress = null,
                epgUrl = if (urlChanged) null else current?.epgUrl,
                apiUserAgent = current?.apiUserAgent,
                contentUserAgent = if (urlChanged) null else current?.contentUserAgent,
                allowNonIdrKeyframes = current?.allowNonIdrKeyframes ?: false,
                createdAtMs = targetCreatedAt,
            )
            if (current != entity) {
                toUpsert.add(entity)
            }
        }

        if (toUpsert.isNotEmpty()) {
            providerDao.upsertAll(toUpsert)
        }

        return ManagedSyncDiff(
            providersChanged = toUpsert.isNotEmpty() || removedIds.isNotEmpty(),
            urlChangedIds = urlChangedIds,
            newlyAddedIds = newlyAddedIds,
            removedIds = removedIds,
        )
    }

    override suspend fun syncProvider(provider: PlaylistProvider): Int {
        return when (provider.type) {
            ProviderType.M3U_TEXT -> {
                channelDao.observeChannels(provider.id, null).first().size
            }

            ProviderType.XTREAM_CODES -> {
                val user = provider.username?.takeIf { it.isNotBlank() } ?: return 0
                val pass = provider.password.orEmpty()
                runCatching { xtreamClient.authenticate(provider.url, user, pass) }.getOrNull()
                val liveCats = xtreamClient.getLiveCategories(provider.url, user, pass)
                val vodCats = runCatching { xtreamClient.getVodCategories(provider.url, user, pass) }
                    .getOrDefault(emptyList())
                val catMap = liveCats.associate { it.id to it.name } +
                    vodCats.associate { it.id.removePrefix("vod_") to it.name }
                val liveChannels = xtreamClient.getLiveStreams(provider.id, provider.url, user, pass, catMap)
                val vodChannels = runCatching {
                    xtreamClient.getVodStreams(provider.id, provider.url, user, pass, catMap)
                }.getOrDefault(emptyList())
                val processed = withContext(Dispatchers.Default) {
                    IndianChannelProcessor.processCatalog(
                        rawChannels = liveChannels + vodChannels,
                        networkClients = networkClients,
                        probeLinks = false,
                        strictIndianOnly = true,
                    )
                }
                val updated = provider.copy(
                    epgUrl = provider.epgUrl ?: xtreamClient.buildXmltvUrl(provider.url, user, pass),
                )
                saveProviderAndCatalog(updated, processed)
                processed.size
            }

            ProviderType.STALKER_PORTAL -> {
                val mac = provider.macAddress?.takeIf { it.isNotBlank() }
                    ?: stalkerClient.generateMagMac(provider.url)
                val session = stalkerClient.establishSession(provider.url, mac)
                stalkerSessions[provider.id] = session
                stalkerSessionTimestamps[provider.id] = System.currentTimeMillis()
                val rawCategories = stalkerClient.getGenres(session)
                val rawChannels = stalkerClient.getAllChannels(
                    providerId = provider.id,
                    session = session,
                    genreMap = rawCategories.associate { it.id to it.name },
                )
                val processed = withContext(Dispatchers.Default) {
                    IndianChannelProcessor.processCatalog(
                        rawChannels = rawChannels,
                        networkClients = networkClients,
                        probeLinks = false,
                        strictIndianOnly = true,
                    )
                }
                saveProviderAndCatalog(provider, processed)
                processed.size
            }

            ProviderType.M3U_URL -> {
                val rawText = fetchM3uBody(provider.url)
                val isManaged = provider.isRemoteManaged()
                val (parsed, processedChannels) = withContext(Dispatchers.Default) {
                    val p = m3uParser.parseRecursive(rawText, provider.id, sourceUrl = provider.url)
                    val proc = IndianChannelProcessor.processCatalog(
                        rawChannels = p.channels,
                        networkClients = networkClients,
                        probeLinks = !isManaged && networkClients != null && p.channels.size <= 250,
                        strictIndianOnly = !isManaged,
                    )
                    p to proc
                }
                val updated = provider.copy(
                    epgUrl = provider.epgUrl ?: parsed.epgUrls.firstOrNull(),
                    contentUserAgent = parsed.playlistUserAgent ?: provider.contentUserAgent,
                )
                saveProviderAndCatalog(updated, processedChannels)
                processedChannels.size
            }
        }
    }

    private suspend fun fetchM3uBody(url: String): String = withContext(Dispatchers.IO) {
        val isLocal = url.contains("://localhost", ignoreCase = true) ||
            url.contains("://127.0.0.1", ignoreCase = true)
        val client = if (isLocal) {
            httpClient.newBuilder()
                .connectTimeout(1_500L, TimeUnit.MILLISECONDS)
                .readTimeout(2_500L, TimeUnit.MILLISECONDS)
                .build()
        } else {
            httpClient
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 SNV-TV/1.0")
            .header("Accept", "*/*")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("M3U fetch failed: HTTP ${resp.code}")
            resp.body?.string() ?: throw IOException("Empty playlist body")
        }
    }

    override suspend fun addAndSyncM3uUrl(name: String, url: String, epgUrl: String?): PlaylistProvider {
        val existingByUrl = providerDao.observeAll().first().firstOrNull {
            !it.toDomain().isRemoteManaged() &&
                it.url.equals(url.trim(), ignoreCase = true) &&
                it.type == ProviderType.M3U_URL.name
        }
        val providerId = existingByUrl?.id ?: UUID.randomUUID().toString()
        val rawText = fetchM3uBody(url.trim())
        val parsed = m3uParser.parseRecursive(rawText, providerId, sourceUrl = url.trim())
        val processedChannels = IndianChannelProcessor.processCatalog(
            rawChannels = parsed.channels,
            networkClients = networkClients,
            probeLinks = networkClients != null && parsed.channels.size <= 250,
            strictIndianOnly = true,
        )
        val requestedName = name.trim()
        val provider = PlaylistProvider(
            id = providerId,
            name = requestedName.ifEmpty { existingByUrl?.name ?: "Custom M3U" },
            type = ProviderType.M3U_URL,
            url = url.trim(),
            epgUrl = epgUrl ?: parsed.epgUrls.firstOrNull() ?: existingByUrl?.epgUrl,
            contentUserAgent = parsed.playlistUserAgent ?: existingByUrl?.contentUserAgent,
            createdAtMs = existingByUrl?.createdAtMs ?: System.currentTimeMillis(),
        )
        saveProviderAndCatalog(provider, processedChannels)
        return provider
    }

    override suspend fun addAndSyncM3uText(name: String, rawText: String): PlaylistProvider {
        val providerId = UUID.randomUUID().toString()
        val parsed = m3uParser.parseRecursive(rawText, providerId)
        val processedChannels = IndianChannelProcessor.processCatalog(
            rawChannels = parsed.channels,
            networkClients = networkClients,
            probeLinks = networkClients != null,
            strictIndianOnly = true,
        )
        val provider = PlaylistProvider(
            id = providerId,
            name = name,
            type = ProviderType.M3U_TEXT,
            url = "local://m3u/$providerId",
            epgUrl = parsed.epgUrls.firstOrNull(),
            contentUserAgent = parsed.playlistUserAgent,
        )
        saveProviderAndCatalog(provider, processedChannels)
        return provider
    }

    override suspend fun addAndSyncXtream(
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        useHttpM3uPlus: Boolean,
    ): PlaylistProvider {
        val providerId = UUID.randomUUID().toString()
        val epgUrl = xtreamClient.buildXmltvUrl(serverUrl, username, password)
        val channels: List<Channel>
        val categories: List<Category>

        if (useHttpM3uPlus) {
            val m3uUrl = xtreamClient.buildM3uPlusUrl(serverUrl, username, password)
            val rawText = withContext(Dispatchers.IO) {
                val req = Request.Builder().url(m3uUrl).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Xtream M3U+ failed: HTTP ${resp.code}")
                    resp.body?.string() ?: ""
                }
            }
            val parsedChannels = m3uParser.parseRecursive(rawText, providerId, m3uUrl).channels
            channels = IndianChannelProcessor.processCatalog(
                rawChannels = parsedChannels,
                networkClients = networkClients,
                probeLinks = networkClients != null,
                strictIndianOnly = true,
            )
            categories = deriveCategories(channels)
        } else {
            xtreamClient.authenticate(serverUrl, username, password)
            val liveCats = xtreamClient.getLiveCategories(serverUrl, username, password)
            val vodCats = xtreamClient.getVodCategories(serverUrl, username, password)
            val catMap = liveCats.associate { it.id to it.name } +
                vodCats.associate { it.id.removePrefix("vod_") to it.name }
            val liveChannels = xtreamClient.getLiveStreams(providerId, serverUrl, username, password, catMap)
            val vodChannels = xtreamClient.getVodStreams(providerId, serverUrl, username, password, catMap)
            channels = IndianChannelProcessor.processCatalog(
                rawChannels = liveChannels + vodChannels,
                networkClients = networkClients,
                probeLinks = networkClients != null,
                strictIndianOnly = true,
            )
            categories = deriveCategories(channels)
        }

        val provider = PlaylistProvider(
            id = providerId,
            name = name,
            type = ProviderType.XTREAM_CODES,
            url = xtreamClient.normalizeServerBaseUrl(serverUrl),
            username = username,
            password = password,
            epgUrl = epgUrl,
            allowNonIdrKeyframes = true,
        )
        providerDao.upsert(provider.toEntity())
        channelDao.replaceProviderCatalog(
            providerId = providerId,
            categories = categories.map { it.toEntity(providerId) },
            channels = channels.map { it.toEntity() },
        )
        return provider
    }

    override suspend fun addAndSyncStalker(
        name: String,
        portalUrl: String,
        macAddress: String?,
    ): PlaylistProvider {
        val providerId = UUID.randomUUID().toString()
        val mac = macAddress?.takeIf { it.isNotBlank() } ?: stalkerClient.generateMagMac(portalUrl)
        val session = stalkerClient.establishSession(portalUrl, mac)
        val rawCategories = stalkerClient.getGenres(session)
        val rawChannels = stalkerClient.getAllChannels(
            providerId = providerId,
            session = session,
            genreMap = rawCategories.associate { it.id to it.name },
        )
        val channels = IndianChannelProcessor.processCatalog(
            rawChannels = rawChannels,
            networkClients = networkClients,
            probeLinks = false, // Stalker URLs require create_link per play
            strictIndianOnly = true,
        )
        val categories = deriveCategories(channels)
        val provider = PlaylistProvider(
            id = providerId,
            name = name,
            type = ProviderType.STALKER_PORTAL,
            url = session.normalizedBaseUrl,
            macAddress = mac,
        )
        providerDao.upsert(provider.toEntity())
        channelDao.replaceProviderCatalog(
            providerId = providerId,
            categories = categories.map { it.toEntity(providerId) },
            channels = channels.map { it.toEntity() },
        )
        return provider
    }

    private val stalkerSessions = java.util.concurrent.ConcurrentHashMap<String, com.snv.ottplayer.domain.model.StalkerSession>()
    private val stalkerSessionTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val streamRetrySyncCooldownMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private suspend fun getOrRefreshStalkerSession(
        provider: PlaylistProvider,
        forceRefresh: Boolean = false,
    ): com.snv.ottplayer.domain.model.StalkerSession {
        val mac = provider.macAddress ?: stalkerClient.generateMagMac(provider.url)
        val now = System.currentTimeMillis()
        val cached = stalkerSessions[provider.id]
        val ageMs = now - (stalkerSessionTimestamps[provider.id] ?: 0L)
        if (!forceRefresh && cached != null && ageMs < 10L * 60_000L) {
            return cached
        }
        return stalkerClient.establishSession(provider.url, mac).also { fresh ->
            stalkerSessions[provider.id] = fresh
            stalkerSessionTimestamps[provider.id] = now
        }
    }

    override suspend fun resolvePlayableChannel(
        channel: Channel,
        provider: PlaylistProvider?,
    ): Channel {
        if (provider?.type != ProviderType.STALKER_PORTAL) return channel
        val session = getOrRefreshStalkerSession(provider, forceRefresh = false)
        val resolvedUrl = runCatching {
            stalkerClient.createLink(session, channel.streamUrl)
        }.getOrElse {
            val freshSession = getOrRefreshStalkerSession(provider, forceRefresh = true)
            runCatching { stalkerClient.createLink(freshSession, channel.streamUrl) }
                .getOrDefault(channel.streamUrl)
        }
        return channel.copy(streamUrl = resolvedUrl)
    }

    override suspend fun refreshPlayableChannel(
        channel: Channel,
        provider: PlaylistProvider?,
    ): Channel {
        val targetProvider = provider ?: return channel
        if (targetProvider.type == ProviderType.STALKER_PORTAL) {
            val freshSession = runCatching {
                getOrRefreshStalkerSession(targetProvider, forceRefresh = true)
            }.getOrNull() ?: return channel
            val resolvedUrl = runCatching {
                stalkerClient.createLink(freshSession, channel.streamUrl)
            }.getOrDefault(channel.streamUrl)
            return channel.copy(streamUrl = resolvedUrl)
        }

        if (targetProvider.type == ProviderType.M3U_URL || targetProvider.type == ProviderType.XTREAM_CODES) {
            val now = System.currentTimeMillis()
            val lastAttempt = streamRetrySyncCooldownMs[targetProvider.id] ?: 0L
            if (now - lastAttempt >= 45_000L) {
                streamRetrySyncCooldownMs[targetProvider.id] = now
                runCatching { syncProvider(targetProvider) }
            }
            val refreshed = withContext(Dispatchers.IO) {
                val entities = channelDao.observeChannels(targetProvider.id, null).first()
                entities.firstOrNull { it.id == channel.id }
                    ?: channel.tvgId?.let { tid -> entities.firstOrNull { it.tvgId == tid } }
                    ?: entities.firstOrNull {
                        it.name.equals(channel.name, ignoreCase = true) && it.kind == channel.kind.name
                    }
            }
            if (refreshed != null) {
                return refreshed.toDomain()
            }
        }
        return channel
    }

    override suspend fun updateCustomProvider(
        providerId: String,
        name: String,
        url: String?,
        epgUrl: String?,
        username: String?,
        password: String?,
        macAddress: String?,
    ): PlaylistProvider? {
        val existing = providerDao.observeAll().first()
            .firstOrNull { it.id == providerId }
            ?.toDomain()
            ?: return null
        // Protect default/remote-config playlists from any user edits or renames
        if (existing.isRemoteManaged()) return null

        val cleanName = name.trim().ifEmpty { existing.name }
        val updated: PlaylistProvider
        val sourceChanged: Boolean

        when (existing.type) {
            ProviderType.M3U_TEXT -> {
                updated = existing.copy(name = cleanName)
                sourceChanged = false
            }

            ProviderType.M3U_URL -> {
                val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: existing.url
                val cleanEpg = if (epgUrl != null) epgUrl.trim().ifEmpty { null } else existing.epgUrl
                sourceChanged = !cleanUrl.equals(existing.url, ignoreCase = false) ||
                    cleanEpg != existing.epgUrl
                updated = existing.copy(
                    name = cleanName,
                    url = cleanUrl,
                    epgUrl = cleanEpg,
                    contentUserAgent = if (cleanUrl != existing.url) null else existing.contentUserAgent,
                )
            }

            ProviderType.XTREAM_CODES -> {
                val rawUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: existing.url
                val cleanUrl = xtreamClient.normalizeServerBaseUrl(rawUrl)
                val cleanUser = username?.trim()?.takeIf { it.isNotEmpty() } ?: existing.username.orEmpty()
                val cleanPass = password?.trim() ?: existing.password.orEmpty()
                sourceChanged = cleanUrl != existing.url ||
                    cleanUser != existing.username.orEmpty() ||
                    cleanPass != existing.password.orEmpty()
                updated = existing.copy(
                    name = cleanName,
                    url = cleanUrl,
                    username = cleanUser,
                    password = cleanPass,
                    epgUrl = if (cleanUser.isNotBlank()) {
                        xtreamClient.buildXmltvUrl(cleanUrl, cleanUser, cleanPass)
                    } else {
                        existing.epgUrl
                    },
                )
            }

            ProviderType.STALKER_PORTAL -> {
                val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: existing.url
                val cleanMac = if (macAddress != null) {
                    macAddress.trim().ifEmpty { null }
                } else {
                    existing.macAddress
                }
                sourceChanged = cleanUrl != existing.url || cleanMac != existing.macAddress
                updated = existing.copy(
                    name = cleanName,
                    url = cleanUrl,
                    macAddress = cleanMac,
                )
            }
        }

        if (!sourceChanged) {
            providerDao.upsert(updated.toEntity())
            return updated
        }

        stalkerSessions.remove(providerId)
        stalkerSessionTimestamps.remove(providerId)
        streamRetrySyncCooldownMs.remove(providerId)
        providerDao.upsert(updated.toEntity())
        syncProvider(updated)
        return providerDao.observeAll().first().firstOrNull { it.id == providerId }?.toDomain() ?: updated
    }

    override suspend fun deleteProvider(providerId: String) {
        val target = providerDao.observeAll().first().firstOrNull { it.id == providerId }?.toDomain()
        if (target?.isRemoteManaged() == true) return
        stalkerSessions.remove(providerId)
        stalkerSessionTimestamps.remove(providerId)
        streamRetrySyncCooldownMs.remove(providerId)
        channelDao.deleteChannelsForProvider(providerId)
        channelDao.deleteCategoriesForProvider(providerId)
        providerDao.delete(providerId)
    }

    private suspend fun saveProviderAndCatalog(provider: PlaylistProvider, channels: List<Channel>) {
        val categories = deriveCategories(channels)
        val newProviderEntity = provider.toEntity()
        val newCategoryEntities = categories.map { it.toEntity(provider.id) }
        val newChannelEntities = channels.map { it.toEntity() }

        val existingProvider = providerDao.observeAll().first().firstOrNull { it.id == provider.id }
        if (existingProvider != newProviderEntity) {
            providerDao.upsert(newProviderEntity)
        }

        val existingCategories = channelDao.observeCategories(provider.id).first()
        val existingChannels = channelDao.observeChannels(provider.id, null).first()
        val unchanged = withContext(Dispatchers.Default) {
            existingCategories == newCategoryEntities &&
                existingChannels.size == newChannelEntities.size &&
                existingChannels.toHashSet() == newChannelEntities.toHashSet()
        }
        if (!unchanged) {
            channelDao.replaceProviderCatalog(
                providerId = provider.id,
                categories = newCategoryEntities,
                channels = newChannelEntities,
            )
        }
    }

    private fun deriveCategories(channels: List<Channel>): List<Category> {
        val genreOrder = IndianChannelProcessor.CANONICAL_GENRES
        return channels
            .map { (it.categoryId ?: it.categoryName.lowercase()) to it.categoryName }
            .distinctBy { it.first }
            .sortedBy { (_, name) ->
                val idx = genreOrder.indexOf(name)
                if (idx >= 0) idx else genreOrder.size
            }
            .mapIndexed { idx, (id, name) -> Category(id = id, name = name, sortOrder = idx) }
    }
}

class EpgRepositoryImpl(
    private val httpClient: OkHttpClient,
    private val epgDao: EpgDao,
) : EpgRepository {

    private val parser = XmltvEpgParser()

    override fun observeNowNext(channelId: String, nowMs: Long): Flow<List<EpgProgram>> =
        epgDao.observeNowNext(channelId, nowMs).map { list -> list.map { it.toDomain() } }

    override fun observeProgramsForChannel(channelId: String, fromMs: Long, toMs: Long): Flow<List<EpgProgram>> =
        epgDao.observeRange(channelId, fromMs, toMs).map { list -> list.map { it.toDomain() } }

    override fun observeProgramsInWindow(fromMs: Long, toMs: Long): Flow<List<EpgProgram>> =
        epgDao.observeWindow(fromMs, toMs).map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun observeChannelAliases(): Flow<Map<String, String>> =
        epgDao.observeAliases().map { list -> list.associate { it.normalizedKey to it.epgChannelId } }
            .flowOn(Dispatchers.Default)

    override suspend fun importIndianEpgWithFallback(preferredUrl: String?): Int {
        val candidates = buildList {
            preferredUrl?.takeIf { it.isNotBlank() }?.let(::add)
            EpgChannelMatcher.DEFAULT_EPG_SOURCES.forEach { if (it !in this) add(it) }
            val extraJio = "https://sflex.fun/content-jiotvplus.media.jio/metadata/v2/livechannels/epg.xml.gz"
            if (extraJio !in this) add(extraJio)
        }
        var totalImported = 0
        var sourcesSucceeded = 0
        for (url in candidates) {
            val count = runCatching { importXmltvFromUrl(url) }.getOrDefault(0)
            if (count > 0) {
                totalImported += count
                sourcesSucceeded++
                // Load at most 2 complementary guides if the first feed has partial Indian coverage (< 12k programs)
                if (totalImported >= 12_000 || sourcesSucceeded >= 2) {
                    return totalImported
                }
            }
        }
        return totalImported
    }

    override suspend fun importXmltvFromUrl(url: String, customHeaders: Map<String, String>): Int =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 SNV-TV/1.0")
                .header("Accept-Encoding", "gzip, deflate")
                .apply {
                    customHeaders.forEach { (k, v) -> header(k, v) }
                }.get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("EPG HTTP ${resp.code} for $url")
                val bodyStream = resp.body?.byteStream() ?: throw IOException("Empty EPG response")
                val now = System.currentTimeMillis()
                val parsed = withContext(Dispatchers.Default) {
                    parser.parse(bodyStream, nowMs = now)
                }
                persistParsedEpg(parsed.channels, parsed.programs, now)
            }
        }

    override suspend fun importXmltvStream(rawBytes: ByteArray): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val parsed = parser.parse(ByteArrayInputStream(rawBytes), nowMs = now)
        persistParsedEpg(parsed.channels, parsed.programs, now)
    }

    override suspend fun pruneExpired(cutoffMs: Long) {
        epgDao.pruneExpired(cutoffMs)
    }

    private suspend fun persistParsedEpg(
        channels: List<com.snv.ottplayer.domain.model.EpgChannelInfo>,
        programs: List<EpgProgram>,
        nowMs: Long,
    ): Int {
        val minKeep = nowMs - (2L * 3_600_000L)
        val maxKeep = nowMs + (36L * 3_600_000L)
        val activePrograms = programs.filter { it.endTimeMs > minKeep && it.startTimeMs <= maxKeep }

        val aliases = ArrayList<EpgChannelAliasEntity>(channels.size * 3)
        for (ch in channels) {
            val idLower = ch.id.trim().lowercase()
            if (idLower.isNotEmpty()) aliases.add(EpgChannelAliasEntity(idLower, ch.id))
            val idExact = EpgChannelMatcher.normalizeExact(ch.id)
            if (idExact.isNotEmpty()) aliases.add(EpgChannelAliasEntity(idExact, ch.id))
            for (dn in ch.displayNames) {
                val dnLower = dn.trim().lowercase()
                if (dnLower.isNotEmpty()) aliases.add(EpgChannelAliasEntity(dnLower, ch.id))
                val dnExact = EpgChannelMatcher.normalizeExact(dn)
                if (dnExact.isNotEmpty()) aliases.add(EpgChannelAliasEntity(dnExact, ch.id))
                val dnCompact = EpgChannelMatcher.normalizeCompact(dn)
                if (dnCompact.isNotEmpty()) aliases.add(EpgChannelAliasEntity(dnCompact, ch.id))
            }
        }
        aliases.distinctBy { it.normalizedKey }.chunked(500).forEach { chunk ->
            epgDao.upsertAliases(chunk)
        }
        epgDao.pruneExpired(minKeep)
        insertChunked(activePrograms)
        return activePrograms.size
    }

    private suspend fun insertChunked(programs: List<EpgProgram>) {
        programs.chunked(500).forEach { chunk ->
            epgDao.upsertAll(chunk.map { it.toEntity() })
        }
    }
}

class WatchStateRepositoryImpl(
    private val watchStateDao: WatchStateDao,
) : WatchStateRepository {

    override fun observeFavoriteChannelIds(): Flow<Set<String>> =
        watchStateDao.observeFavoriteIds().map { it.toSet() }

    override fun observeWatchHistory(): Flow<List<WatchHistoryEntry>> =
        watchStateDao.observeHistory().map { list -> list.map { it.toDomain() } }

    override fun observeCatchupRecords(channelId: String): Flow<List<CatchupRecord>> =
        watchStateDao.observeCatchup(channelId).map { list -> list.map { it.toDomain() } }

    override suspend fun toggleFavorite(channelId: String, providerId: String) {
        if (watchStateDao.isFavorite(channelId)) {
            watchStateDao.removeFavorite(channelId)
        } else {
            watchStateDao.addFavorite(
                FavoriteEntity(
                    channelId = channelId,
                    providerId = providerId,
                    addedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun recordWatchProgress(entry: WatchHistoryEntry) {
        watchStateDao.upsertHistory(entry.toEntity())
    }

    override suspend fun saveCatchupRecord(record: CatchupRecord) {
        watchStateDao.upsertCatchup(record.toEntity())
    }
}

private fun PlaylistProvider.toEntity() = ProviderEntity(
    id = id,
    name = name,
    type = type.name,
    url = url,
    username = username,
    password = password,
    macAddress = macAddress,
    epgUrl = epgUrl,
    apiUserAgent = apiUserAgent,
    contentUserAgent = contentUserAgent,
    allowNonIdrKeyframes = allowNonIdrKeyframes,
    createdAtMs = createdAtMs,
)

private fun ProviderEntity.toDomain() = PlaylistProvider(
    id = id,
    name = name,
    type = ProviderType.valueOf(type),
    url = url,
    username = username,
    password = password,
    macAddress = macAddress,
    epgUrl = epgUrl,
    apiUserAgent = apiUserAgent,
    contentUserAgent = contentUserAgent,
    allowNonIdrKeyframes = allowNonIdrKeyframes,
    createdAtMs = createdAtMs,
)

private fun Category.toEntity(providerId: String) = CategoryEntity(
    id = id,
    providerId = providerId,
    name = name,
    kind = kind.name,
    sortOrder = sortOrder,
)

private fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    kind = MediaKind.valueOf(kind),
    sortOrder = sortOrder,
)

private fun Channel.toEntity() = ChannelEntity(
    id = id,
    providerId = providerId,
    name = name,
    streamUrl = streamUrl,
    kind = kind.name,
    categoryId = categoryId,
    categoryName = categoryName,
    language = language,
    genre = genre,
    isHd = isHd,
    tvgId = tvgId,
    tvgName = tvgName,
    tvgShiftHours = tvgShiftHours,
    logoUrl = logoUrl,
    number = number,
    userAgent = userAgent,
    referer = referer,
    origin = origin,
    subtitleUrl = subtitleUrl,
    headersJson = JSONObject(httpHeaders).toString(),
    kodiPropsJson = JSONObject(kodiProps).toString(),
    drmScheme = drmConfig?.scheme?.name,
    drmLicenseKey = drmConfig?.licenseUrlOrKey,
    drmMultiSession = drmConfig?.multiSession ?: false,
    drmForceL3 = drmConfig?.forceWidevineL3 ?: false,
    streamFormat = streamFormat.name,
    catchupType = catchup.type.name,
    catchupDays = catchup.days,
    catchupSource = catchup.sourceTemplate,
    tunnelingOverride = tunnelingOverride,
    softAudioOverride = softAudioOverride,
    isAdult = isAdult,
)

private fun ChannelEntity.toDomain(): Channel {
    val drm = drmScheme?.let { scheme ->
        drmLicenseKey?.let { key ->
            DrmConfig(
                scheme = DrmScheme.valueOf(scheme),
                licenseUrlOrKey = key,
                multiSession = drmMultiSession,
                forceWidevineL3 = drmForceL3,
            )
        }
    }
    return IndianChannelProcessor.normalizeCachedChannel(
        Channel(
            id = id,
            providerId = providerId,
            name = name,
            streamUrl = streamUrl,
            kind = MediaKind.valueOf(kind),
            categoryId = categoryId,
            categoryName = categoryName,
            language = language,
            genre = genre,
            isHd = isHd,
            tvgId = tvgId,
            tvgName = tvgName,
            tvgShiftHours = tvgShiftHours,
            logoUrl = logoUrl,
            number = number,
            userAgent = userAgent,
            referer = referer,
            origin = origin,
            subtitleUrl = subtitleUrl,
            httpHeaders = jsonToMap(headersJson),
            kodiProps = jsonToMap(kodiPropsJson),
            drmConfig = drm,
            streamFormat = StreamFormat.valueOf(streamFormat),
            catchup = CatchupSpec(
                type = CatchupType.valueOf(catchupType),
                days = catchupDays,
                sourceTemplate = catchupSource,
            ),
            tunnelingOverride = tunnelingOverride,
            softAudioOverride = softAudioOverride,
            isAdult = isAdult,
        ),
    )
}

private fun EpgProgram.toEntity() = EpgProgramEntity(
    channelId = channelId,
    title = title,
    subTitle = subTitle,
    description = description,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    categoriesCsv = categories.joinToString("|"),
    iconUrl = iconUrl,
    year = year,
    rating = rating,
    starRating = starRating,
    episodeNum = episodeNum,
    catchupId = catchupId,
)

private fun EpgProgramEntity.toDomain() = EpgProgram(
    channelId = channelId,
    title = title,
    subTitle = subTitle,
    description = description,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    categories = categoriesCsv.split('|').filter { it.isNotBlank() },
    iconUrl = iconUrl,
    year = year,
    rating = rating,
    starRating = starRating,
    episodeNum = episodeNum,
    catchupId = catchupId,
)

private fun WatchHistoryEntry.toEntity() = WatchHistoryEntity(
    channelId = channelId,
    providerId = providerId,
    channelName = channelName,
    streamUrl = streamUrl,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAtMs = watchedAtMs,
)

private fun WatchHistoryEntity.toDomain() = WatchHistoryEntry(
    channelId = channelId,
    providerId = providerId,
    channelName = channelName,
    streamUrl = streamUrl,
    positionMs = positionMs,
    durationMs = durationMs,
    watchedAtMs = watchedAtMs,
)

private fun CatchupRecord.toEntity() = CatchupRecordEntity(
    id = id,
    channelId = channelId,
    programTitle = programTitle,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    catchupUrl = catchupUrl,
)

private fun CatchupRecordEntity.toDomain() = CatchupRecord(
    id = id,
    channelId = channelId,
    programTitle = programTitle,
    startTimeMs = startTimeMs,
    endTimeMs = endTimeMs,
    catchupUrl = catchupUrl,
)

private fun jsonToMap(raw: String): Map<String, String> {
    if (raw.isBlank() || raw == "{}") return emptyMap()
    return runCatching {
        val obj = JSONObject(raw)
        buildMap {
            obj.keys().forEach { k -> put(k, obj.optString(k)) }
        }
    }.getOrDefault(emptyMap())
}
