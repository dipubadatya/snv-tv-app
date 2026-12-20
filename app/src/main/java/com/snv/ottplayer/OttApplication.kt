package com.snv.ottplayer

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.room.Room
import com.snv.ottplayer.data.local.OttDatabase
import com.snv.ottplayer.data.repository.EpgRepositoryImpl
import com.snv.ottplayer.data.repository.PlaylistRepositoryImpl
import com.snv.ottplayer.data.repository.WatchStateRepositoryImpl
import com.snv.ottplayer.domain.repository.EpgRepository
import com.snv.ottplayer.domain.repository.PlaylistRepository
import com.snv.ottplayer.domain.repository.WatchStateRepository
import com.snv.ottplayer.ott.data.OttCatalogRepository
import com.snv.ottplayer.ott.data.OttWatchProgressStore
import com.snv.ottplayer.ott.resolver.SourceResolver
import com.snv.ottplayer.player.engine.OttPlayerController
import com.snv.ottplayer.player.network.NetworkClients
import com.snv.ottplayer.presentation.components.ChannelLogoCache
import okhttp3.OkHttpClient

class AppContainer(app: Application) {
    val networkClients: NetworkClients = NetworkClients()

    val baseHttpClient: OkHttpClient by lazy {
        networkClients.buildBaseClient()
    }

    val database: OttDatabase by lazy {
        Room.databaseBuilder(app, OttDatabase::class.java, "snv_ott_player.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepositoryImpl(
            httpClient = baseHttpClient,
            providerDao = database.providerDao(),
            channelDao = database.channelDao(),
            networkClients = networkClients,
        )
    }

    val epgRepository: EpgRepository by lazy {
        EpgRepositoryImpl(
            httpClient = baseHttpClient,
            epgDao = database.epgDao(),
        )
    }

    val watchStateRepository: WatchStateRepository by lazy {
        WatchStateRepositoryImpl(database.watchStateDao())
    }

    val ottCatalogRepository: OttCatalogRepository by lazy {
        OttCatalogRepository(
            context = app,
            httpClient = baseHttpClient,
        )
    }

    val ottSourceResolver: SourceResolver by lazy {
        SourceResolver(httpClient = baseHttpClient)
    }

    val ottWatchProgressStore: OttWatchProgressStore by lazy {
        OttWatchProgressStore(app)
    }

    fun createPlayerController(app: Application): OttPlayerController {
        return OttPlayerController(app, networkClients)
    }
}

class OttApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.networkClients.cookieManager
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                ChannelLogoCache.trim(aggressive = true)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                ChannelLogoCache.trim(aggressive = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ChannelLogoCache.trim(aggressive = true)
    }
}
