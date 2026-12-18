package net.tracenet.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LookupDao {
    @Query("SELECT * FROM lookups ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<LookupEntity>>

    @Query("SELECT * FROM lookups WHERE e164 = :e164 ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestForNumber(e164: String): LookupEntity?

    @Query("SELECT * FROM lookups ORDER BY createdAt DESC LIMIT 1")
    fun observeLatest(): Flow<LookupEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LookupEntity): Long

    @Query("DELETE FROM lookups WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface NumberCacheDao {
    @Query("SELECT * FROM number_cache WHERE target = :target AND adapterId = :adapterId LIMIT 1")
    suspend fun get(target: String, adapterId: String): NumberCacheEntity?

    @Query("SELECT * FROM number_cache WHERE target = :target")
    suspend fun getForTarget(target: String): List<NumberCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NumberCacheEntity)

    @Query("UPDATE number_cache SET rawJson = '' WHERE fetchedAt < :cutoffMs AND rawJson != ''")
    suspend fun purgeOldRawJson(cutoffMs: Long): Int
}

@Dao
interface WaProfileDao {
    @Query("SELECT * FROM wa_profiles WHERE e164 = :e164 LIMIT 1")
    fun observe(e164: String): Flow<WaProfileEntity?>

    @Query("SELECT * FROM wa_profiles WHERE e164 = :e164 LIMIT 1")
    suspend fun get(e164: String): WaProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WaProfileEntity)
}

@Dao
interface FootprintDao {
    @Query("SELECT * FROM footprints WHERE e164 = :e164 ORDER BY confidence DESC, platform ASC")
    fun observeForNumber(e164: String): Flow<List<FootprintEntity>>

    @Query("SELECT * FROM footprints WHERE e164 = :e164")
    suspend fun getForNumber(e164: String): List<FootprintEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FootprintEntity>)
}

@Dao
interface TraceDao {
    @Query("SELECT * FROM trace_links ORDER BY createdAt DESC")
    fun observeLinks(): Flow<List<TraceLinkEntity>>

    @Query("SELECT * FROM trace_links WHERE active = 1")
    suspend fun getActiveLinks(): List<TraceLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: TraceLinkEntity)

    @Query("UPDATE trace_links SET active = 0 WHERE token = :token")
    suspend fun deactivateLink(token: String)

    @Query("UPDATE trace_links SET lastPolledAt = :ts WHERE token = :token")
    suspend fun markPolled(token: String, ts: Long)

    @Query("SELECT * FROM trace_results WHERE token = :token ORDER BY capturedAt DESC")
    fun observeResultsForToken(token: String): Flow<List<TraceResultEntity>>

    @Query("SELECT * FROM trace_results ORDER BY capturedAt DESC LIMIT 1")
    fun observeLatestResult(): Flow<TraceResultEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResult(result: TraceResultEntity)

    @Query("DELETE FROM trace_results WHERE capturedAt < :cutoffMs")
    suspend fun purgeOldResults(cutoffMs: Long): Int

    @Query("DELETE FROM trace_links WHERE createdAt < :cutoffMs AND active = 0")
    suspend fun purgeOldLinks(cutoffMs: Long): Int
}

@Dao
interface IpIntelDao {
    @Query("SELECT * FROM ip_intel ORDER BY fetchedAt DESC")
    fun observeAll(): Flow<List<IpIntelEntity>>

    @Query("SELECT * FROM ip_intel WHERE ipAddress = :ip LIMIT 1")
    suspend fun get(ip: String): IpIntelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IpIntelEntity)
}

@Dao
interface CnicDao {
    @Query("SELECT * FROM cnic_records ORDER BY fetchedAt DESC")
    fun observeAll(): Flow<List<CnicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CnicEntity)
}

@Dao
interface LogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC, id DESC LIMIT 1000")
    fun observeRecent(): Flow<List<LogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp ASC, id ASC")
    suspend fun getAllChronological(): List<LogEntity>

    @Insert
    suspend fun insert(entry: LogEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: SettingsEntity)
}

@Dao
interface RegistryOverrideDao {
    @Query("SELECT * FROM registry_overrides ORDER BY id ASC")
    fun observeAll(): Flow<List<RegistryOverrideEntity>>

    @Query("SELECT * FROM registry_overrides")
    suspend fun getAll(): List<RegistryOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RegistryOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RegistryOverrideEntity>)

    @Query("DELETE FROM registry_overrides")
    suspend fun clearAll()
}
