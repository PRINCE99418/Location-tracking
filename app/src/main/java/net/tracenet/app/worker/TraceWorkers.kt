package net.tracenet.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.LookupRepository
import net.tracenet.app.data.repo.SettingsRepository
import net.tracenet.app.data.repo.TraceRepository
import net.tracenet.app.registry.AdapterStatus
import net.tracenet.app.registry.GenericHttpAdapter
import net.tracenet.app.registry.RegistryLoader
import net.tracenet.app.registry.RegistryRowStatus
import java.util.concurrent.TimeUnit

@HiltWorker
class RetentionPurgeWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val settingsRepository: SettingsRepository,
    private val lookupRepository: LookupRepository,
    private val traceRepository: TraceRepository,
    private val auditLogRepository: AuditLogRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val settings = settingsRepository.getSettings()
            val purgedTraces = traceRepository.purgeExpiredTraces(settings.traceRetentionDays)
            val purgedRaw = lookupRepository.purgeExpiredRawJson(settings.rawJsonRetentionDays)
            auditLogRepository.log(
                level = "OK",
                module = "RETENTION",
                target = "LOCAL_DB",
                adapterId = "retention_worker",
                status = "READY",
                message = "Purged $purgedTraces trace records (>${settings.traceRetentionDays}d) and $purgedRaw raw JSON payloads (>${settings.rawJsonRetentionDays}d). Audit logs preserved."
            )
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

@HiltWorker
class RegistryHealthWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val registryLoader: RegistryLoader,
    private val auditLogRepository: AuditLogRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val rows = registryLoader.reload()
        val ready = rows.count { it.status == RegistryRowStatus.READY }
        val noKey = rows.count { it.status == RegistryRowStatus.NO_KEY }
        val invalid = rows.count { it.status == RegistryRowStatus.INVALID }
        auditLogRepository.log(
            level = if (invalid > 0) "WARN" else "INFO",
            module = "REGISTRY",
            target = "registry.json",
            adapterId = "health_worker",
            status = if (ready > 0) "READY" else "NO_KEY",
            message = "Registry health: total=${rows.size}, ready=$ready, no_key=$noKey, invalid=$invalid"
        )
        return Result.success()
    }
}

@HiltWorker
class TracePollWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val traceRepository: TraceRepository,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter,
    private val auditLogRepository: AuditLogRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        val activeLinks = traceRepository.getActiveLinks()
        if (activeLinks.isEmpty()) return Result.success()

        val towerRow = registryLoader.getRows().firstOrNull {
            it.spec?.platform == net.tracenet.app.registry.PlatformType.TOWER && it.status == RegistryRowStatus.READY
        }

        for (link in activeLinks) {
            if (now >= link.expiresAt) {
                traceRepository.deactivateLink(link.token)
                auditLogRepository.log(
                    level = "INFO",
                    module = "TRACE_POLL",
                    target = link.token,
                    adapterId = "trace_worker",
                    status = "DISABLED",
                    message = "Live trace window capped (30m) — deactivated"
                )
                continue
            }
            if (towerRow?.spec != null) {
                val outcome = httpAdapter.execute(
                    spec = towerRow.spec,
                    vars = mapOf("token" to link.token, "e164" to link.targetE164)
                )
                if (outcome.status == AdapterStatus.FOUND && outcome.profile != null) {
                    val lat = outcome.profile.extra["lat"]?.toDoubleOrNull()
                    val lon = outcome.profile.extra["lon"]?.toDoubleOrNull()
                    val acc = outcome.profile.extra["accuracy"]?.toDoubleOrNull() ?: 50.0
                    if (lat != null && lon != null) {
                        traceRepository.saveResult(
                            net.tracenet.app.data.db.TraceResultEntity(
                                token = link.token,
                                latitude = lat,
                                longitude = lon,
                                accuracyMeters = acc,
                                sourceMode = "REMOTE_BEACON",
                                ipAddress = outcome.profile.extra["ip"] ?: "",
                                cityLabel = outcome.profile.city.ifBlank { "REMOTE_FIX" },
                                capturedAt = now
                            )
                        )
                    }
                }
            }
            traceRepository.markPolled(link.token, now)
        }
        return Result.success()
    }
}

@HiltWorker
class CacheRefreshWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val lookupRepository: LookupRepository,
    private val registryLoader: RegistryLoader,
    private val httpAdapter: GenericHttpAdapter
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val hlrSpec = registryLoader.getRows().firstOrNull {
            it.spec?.platform == net.tracenet.app.registry.PlatformType.CARRIER_HLR && it.status == RegistryRowStatus.READY
        }?.spec ?: return Result.success()

        val recent = lookupRepository.getLatestForNumber("")
        if (recent != null) {
            httpAdapter.execute(hlrSpec, mapOf("e164" to recent.e164), forceRefresh = true)
        }
        return Result.success()
    }
}

object TraceWorkScheduler {
    fun schedulePeriodicMaintenance(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            "tracenet_retention_purge",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RetentionPurgeWorker>(24, TimeUnit.HOURS).build()
        )
        wm.enqueueUniquePeriodicWork(
            "tracenet_registry_health",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RegistryHealthWorker>(12, TimeUnit.HOURS).build()
        )
        wm.enqueueUniquePeriodicWork(
            "tracenet_cache_refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CacheRefreshWorker>(6, TimeUnit.HOURS).build()
        )
    }

    fun triggerTracePollNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "tracenet_trace_poll_once",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TracePollWorker>().build()
        )
    }
}
