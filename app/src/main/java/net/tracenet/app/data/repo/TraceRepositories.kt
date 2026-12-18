package net.tracenet.app.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.tracenet.app.data.db.CnicDao
import net.tracenet.app.data.db.CnicEntity
import net.tracenet.app.data.db.FootprintDao
import net.tracenet.app.data.db.FootprintEntity
import net.tracenet.app.data.db.IpIntelDao
import net.tracenet.app.data.db.IpIntelEntity
import net.tracenet.app.data.db.LogDao
import net.tracenet.app.data.db.LogEntity
import net.tracenet.app.data.db.LookupDao
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.db.NumberCacheDao
import net.tracenet.app.data.db.NumberCacheEntity
import net.tracenet.app.data.db.RegistryOverrideDao
import net.tracenet.app.data.db.RegistryOverrideEntity
import net.tracenet.app.data.db.SettingsDao
import net.tracenet.app.data.db.SettingsEntity
import net.tracenet.app.data.db.TraceDao
import net.tracenet.app.data.db.TraceLinkEntity
import net.tracenet.app.data.db.TraceResultEntity
import net.tracenet.app.data.db.WaProfileDao
import net.tracenet.app.data.db.WaProfileEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditLogRepository @Inject constructor(
    private val logDao: LogDao
) {
    val recentLogs: Flow<List<LogEntity>> = logDao.observeRecent()

    suspend fun log(
        level: String,
        module: String,
        target: String,
        adapterId: String,
        status: String,
        message: String
    ) {
        logDao.insert(
            LogEntity(
                timestamp = System.currentTimeMillis(),
                level = level,
                module = module,
                target = target,
                adapterId = adapterId,
                status = status,
                message = message
            )
        )
    }

    suspend fun exportPlainText(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val entries = logDao.getAllChronological()
        val sb = StringBuilder()
        sb.appendLine("TRACENET AUDIT LOG EXPORT // IMMUTABLE LOCAL BUFFER")
        sb.appendLine("ENTRIES: ${entries.size}")
        sb.appendLine("============================================================")
        entries.forEach { e ->
            val ts = formatter.format(Date(e.timestamp))
            sb.appendLine("[$ts] [${e.level}] [${e.module}] adapter=${e.adapterId} status=${e.status} target=${e.target} :: ${e.message}")
        }
        return sb.toString()
    }
}

@Singleton
class LookupRepository @Inject constructor(
    private val lookupDao: LookupDao,
    private val cacheDao: NumberCacheDao,
    private val waProfileDao: WaProfileDao,
    private val footprintDao: FootprintDao
) {
    val history: Flow<List<LookupEntity>> = lookupDao.observeAll()
    val latestLookup: Flow<LookupEntity?> = lookupDao.observeLatest()

    suspend fun getLatestForNumber(e164: String): LookupEntity? = lookupDao.getLatestForNumber(e164)
    suspend fun saveLookup(entity: LookupEntity): Long = lookupDao.insert(entity)
    suspend fun deleteLookup(id: Long) = lookupDao.deleteById(id)

    suspend fun getCache(target: String, adapterId: String): NumberCacheEntity? =
        cacheDao.get(target, adapterId)

    suspend fun saveCache(entity: NumberCacheEntity) = cacheDao.upsert(entity)
    suspend fun purgeExpiredRawJson(retentionDays: Int): Int {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        return cacheDao.purgeOldRawJson(cutoff)
    }

    fun observeWaProfile(e164: String): Flow<WaProfileEntity?> = waProfileDao.observe(e164)
    suspend fun getWaProfile(e164: String): WaProfileEntity? = waProfileDao.get(e164)
    suspend fun saveWaProfile(profile: WaProfileEntity) = waProfileDao.upsert(profile)

    fun observeFootprint(e164: String): Flow<List<FootprintEntity>> = footprintDao.observeForNumber(e164)
    suspend fun getFootprint(e164: String): List<FootprintEntity> = footprintDao.getForNumber(e164)
    suspend fun saveFootprint(items: List<FootprintEntity>) = footprintDao.upsertAll(items)
}

@Singleton
class TraceRepository @Inject constructor(
    private val traceDao: TraceDao
) {
    val links: Flow<List<TraceLinkEntity>> = traceDao.observeLinks()
    val latestResult: Flow<TraceResultEntity?> = traceDao.observeLatestResult()

    fun observeResultsForToken(token: String): Flow<List<TraceResultEntity>> =
        traceDao.observeResultsForToken(token)

    suspend fun getActiveLinks(): List<TraceLinkEntity> = traceDao.getActiveLinks()
    suspend fun saveLink(link: TraceLinkEntity) = traceDao.upsertLink(link)
    suspend fun deactivateLink(token: String) = traceDao.deactivateLink(token)
    suspend fun markPolled(token: String, ts: Long) = traceDao.markPolled(token, ts)
    suspend fun saveResult(result: TraceResultEntity) = traceDao.insertResult(result)

    suspend fun purgeExpiredTraces(retentionDays: Int): Int {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        val r = traceDao.purgeOldResults(cutoff)
        val l = traceDao.purgeOldLinks(cutoff)
        return r + l
    }
}

@Singleton
class IpAndCnicRepository @Inject constructor(
    private val ipIntelDao: IpIntelDao,
    private val cnicDao: CnicDao
) {
    val ipHistory: Flow<List<IpIntelEntity>> = ipIntelDao.observeAll()
    val cnicHistory: Flow<List<CnicEntity>> = cnicDao.observeAll()

    suspend fun getIp(ip: String): IpIntelEntity? = ipIntelDao.get(ip)
    suspend fun saveIp(entity: IpIntelEntity) = ipIntelDao.upsert(entity)
    suspend fun saveCnic(entity: CnicEntity) = cnicDao.insert(entity)
}

@Singleton
class SettingsRepository @Inject constructor(
    private val settingsDao: SettingsDao,
    private val overrideDao: RegistryOverrideDao
) {
    val settings: Flow<SettingsEntity> = settingsDao.observe().map { it ?: SettingsEntity() }
    val overrides: Flow<List<RegistryOverrideEntity>> = overrideDao.observeAll()

    suspend fun getSettings(): SettingsEntity = settingsDao.get() ?: SettingsEntity().also {
        settingsDao.upsert(it)
    }

    suspend fun saveSettings(entity: SettingsEntity) = settingsDao.upsert(entity)
    suspend fun getOverrides(): List<RegistryOverrideEntity> = overrideDao.getAll()
    suspend fun saveOverride(entity: RegistryOverrideEntity) = overrideDao.upsert(entity)
    suspend fun saveOverrides(entities: List<RegistryOverrideEntity>) = overrideDao.upsertAll(entities)
}
