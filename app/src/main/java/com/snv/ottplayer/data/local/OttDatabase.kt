package com.snv.ottplayer.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val url: String,
    val username: String?,
    val password: String?,
    val macAddress: String?,
    val epgUrl: String?,
    val apiUserAgent: String?,
    val contentUserAgent: String?,
    val allowNonIdrKeyframes: Boolean,
    val createdAtMs: Long,
)

@Entity(
    tableName = "categories",
    primaryKeys = ["providerId", "id"],
)
data class CategoryEntity(
    val id: String,
    val providerId: String,
    val name: String,
    val kind: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["providerId", "categoryId"]),
        Index(value = ["tvgId"]),
    ],
)
data class ChannelEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val name: String,
    val streamUrl: String,
    val kind: String,
    val categoryId: String?,
    val categoryName: String,
    val language: String,
    val genre: String,
    val isHd: Boolean,
    val tvgId: String?,
    val tvgName: String?,
    val tvgShiftHours: Double,
    val logoUrl: String?,
    val number: Int?,
    val userAgent: String?,
    val referer: String?,
    val origin: String?,
    val subtitleUrl: String?,
    val headersJson: String,
    val kodiPropsJson: String,
    val drmScheme: String?,
    val drmLicenseKey: String?,
    val drmMultiSession: Boolean,
    val drmForceL3: Boolean,
    val streamFormat: String,
    val catchupType: String,
    val catchupDays: Int,
    val catchupSource: String?,
    val tunnelingOverride: Boolean?,
    val softAudioOverride: Boolean?,
    val isAdult: Boolean,
)

@Entity(
    tableName = "epg_programs",
    primaryKeys = ["channelId", "startTimeMs"],
    indices = [Index(value = ["channelId", "endTimeMs"]), Index(value = ["startTimeMs", "endTimeMs"])],
)
data class EpgProgramEntity(
    val channelId: String,
    val title: String,
    val subTitle: String?,
    val description: String?,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val categoriesCsv: String,
    val iconUrl: String?,
    val year: Int?,
    val rating: String?,
    val starRating: String?,
    val episodeNum: String?,
    val catchupId: String?,
)

@Entity(
    tableName = "epg_channel_aliases",
    primaryKeys = ["normalizedKey"],
)
data class EpgChannelAliasEntity(
    val normalizedKey: String,
    val epgChannelId: String,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val channelId: String,
    val providerId: String,
    val addedAtMs: Long,
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val channelId: String,
    val providerId: String,
    val channelName: String,
    val streamUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAtMs: Long,
)

@Entity(tableName = "catchup_records")
data class CatchupRecordEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val programTitle: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val catchupUrl: String,
)

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(provider: ProviderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(providers: List<ProviderEntity>)

    @Query("DELETE FROM providers WHERE id = :providerId")
    suspend fun delete(providerId: String)
}

data class ProviderChannelCount(
    val providerId: String,
    val channelCount: Int,
)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM categories WHERE providerId = :providerId ORDER BY sortOrder ASC")
    fun observeCategories(providerId: String): Flow<List<CategoryEntity>>

    @Query(
        "SELECT * FROM channels WHERE providerId = :providerId " +
            "AND (:categoryId IS NULL OR categoryId = :categoryId) " +
            "ORDER BY number IS NULL, number ASC, name ASC",
    )
    fun observeChannels(providerId: String, categoryId: String?): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels ORDER BY number IS NULL, number ASC, name ASC")
    fun observeAllChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT providerId, COUNT(*) AS channelCount FROM channels GROUP BY providerId")
    fun observeChannelCountsByProvider(): Flow<List<ProviderChannelCount>>

    @Query("SELECT * FROM channels WHERE name LIKE '%' || :query || '%' ORDER BY name ASC LIMIT 200")
    fun search(query: String): Flow<List<ChannelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Query("DELETE FROM categories WHERE providerId = :providerId")
    suspend fun deleteCategoriesForProvider(providerId: String)

    @Query("DELETE FROM channels WHERE providerId = :providerId")
    suspend fun deleteChannelsForProvider(providerId: String)

    @Transaction
    suspend fun replaceProviderCatalog(
        providerId: String,
        categories: List<CategoryEntity>,
        channels: List<ChannelEntity>,
    ) {
        deleteChannelsForProvider(providerId)
        deleteCategoriesForProvider(providerId)
        insertCategories(categories)
        insertChannels(channels)
    }
}

@Dao
interface EpgDao {
    @Query(
        "SELECT * FROM epg_programs WHERE channelId = :channelId AND endTimeMs > :nowMs " +
            "ORDER BY startTimeMs ASC LIMIT 2",
    )
    fun observeNowNext(channelId: String, nowMs: Long): Flow<List<EpgProgramEntity>>

    @Query(
        "SELECT * FROM epg_programs WHERE channelId = :channelId AND endTimeMs >= :fromMs AND startTimeMs <= :toMs " +
            "ORDER BY startTimeMs ASC",
    )
    fun observeRange(channelId: String, fromMs: Long, toMs: Long): Flow<List<EpgProgramEntity>>

    @Query(
        "SELECT * FROM epg_programs WHERE endTimeMs > :fromMs AND startTimeMs <= :toMs " +
            "ORDER BY startTimeMs ASC LIMIT 25000",
    )
    fun observeWindow(fromMs: Long, toMs: Long): Flow<List<EpgProgramEntity>>

    @Query("SELECT * FROM epg_channel_aliases")
    fun observeAliases(): Flow<List<EpgChannelAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAliases(aliases: List<EpgChannelAliasEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE endTimeMs < :cutoffMs")
    suspend fun pruneExpired(cutoffMs: Long)
}

@Dao
interface WatchStateDao {
    @Query("SELECT channelId FROM favorites ORDER BY addedAtMs DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE channelId = :channelId)")
    suspend fun isFavorite(channelId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entry: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE channelId = :channelId")
    suspend fun removeFavorite(channelId: String)

    @Query("SELECT * FROM watch_history ORDER BY watchedAtMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<WatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: WatchHistoryEntity)

    @Query("SELECT * FROM catchup_records WHERE channelId = :channelId ORDER BY startTimeMs DESC")
    fun observeCatchup(channelId: String): Flow<List<CatchupRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatchup(record: CatchupRecordEntity)
}

@Database(
    entities = [
        ProviderEntity::class,
        CategoryEntity::class,
        ChannelEntity::class,
        EpgProgramEntity::class,
        EpgChannelAliasEntity::class,
        FavoriteEntity::class,
        WatchHistoryEntity::class,
        CatchupRecordEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class OttDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao
    abstract fun channelDao(): ChannelDao
    abstract fun epgDao(): EpgDao
    abstract fun watchStateDao(): WatchStateDao
}
