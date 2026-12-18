package net.tracenet.app.registry

import net.tracenet.app.data.db.NumberCacheEntity
import net.tracenet.app.data.repo.AuditLogRepository
import net.tracenet.app.data.repo.LookupRepository
import net.tracenet.app.network.NetworkMonitor
import net.tracenet.app.network.TraceHttpApi
import net.tracenet.app.network.TraceNetworkFactory
import java.net.SocketTimeoutException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GenericHttpAdapter @Inject constructor(
    private val api: TraceHttpApi,
    private val secretProvider: SecretProvider,
    private val rateLimiter: TokenBucketRateLimiter,
    private val lookupRepository: LookupRepository,
    private val auditLogRepository: AuditLogRepository,
    private val networkMonitor: NetworkMonitor
) {
    suspend fun execute(
        spec: ApiSpec,
        vars: Map<String, String>,
        forceRefresh: Boolean = false
    ): AdapterOutcome {
        val target = vars["e164"] ?: vars["ip"] ?: vars["cnic"] ?: vars["token"] ?: "unknown"
        return runCatching {
            if (!spec.enabled) {
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = AdapterStatus.DISABLED,
                    errorMessage = "Adapter disabled"
                )
            }

            val secretKey = secretProvider.resolveKey(spec.keyEnv)
            if (spec.authType != AuthType.NONE && (spec.keyEnv.isBlank() || secretKey.isBlank())) {
                auditLogRepository.log(
                    level = "INFO",
                    module = spec.platform.name,
                    target = target,
                    adapterId = spec.id,
                    status = "NO_KEY",
                    message = "Skipped: key_env '${spec.keyEnv.ifBlank { "<blank>" }}' not configured"
                )
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = AdapterStatus.NO_KEY
                )
            }

            // Cache check
            val now = System.currentTimeMillis()
            val cached = lookupRepository.getCache(target, spec.id)
            val cacheAgeMin = cached?.let { (now - it.fetchedAt) / 60_000L } ?: Long.MAX_VALUE
            val isOffline = !networkMonitor.isOnline()
            if (cached != null && (!forceRefresh && (cacheAgeMin < spec.cacheTtlMin || isOffline))) {
                val mapped = JsonPathExtractor.mapToCommonProfile(
                    rawJson = cached.rawJson,
                    jsonpathMap = spec.jsonpathMap,
                    defaultConfidence = spec.confidence,
                    sourceId = spec.id
                )
                val status = if (cached.status == "FOUND") AdapterStatus.FOUND else AdapterStatus.NOT_FOUND
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = status,
                    profile = mapped,
                    rawJson = cached.rawJson,
                    fromCache = true
                )
            }

            if (isOffline) {
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = AdapterStatus.NOT_FOUND,
                    errorMessage = "Offline and no cached entry"
                )
            }

            // Token bucket rate limiter
            when (val gate = rateLimiter.tryAcquire(spec.id, spec.ratePerMin, now)) {
                is TokenBucketRateLimiter.AcquireResult.Blocked -> {
                    auditLogRepository.log(
                        level = "WARN",
                        module = spec.platform.name,
                        target = target,
                        adapterId = spec.id,
                        status = "BLOCKED",
                        message = "Rate-limit backoff active (${gate.retryAfterMs / 1000}s remaining)"
                    )
                    return@runCatching AdapterOutcome(
                        adapterId = spec.id,
                        platform = spec.platform,
                        status = AdapterStatus.BLOCKED,
                        errorMessage = "Backoff active"
                    )
                }
                TokenBucketRateLimiter.AcquireResult.RateLimited -> {
                    auditLogRepository.log(
                        level = "WARN",
                        module = spec.platform.name,
                        target = target,
                        adapterId = spec.id,
                        status = "LIMIT",
                        message = "Local token bucket exhausted (${spec.ratePerMin}/min)"
                    )
                    return@runCatching AdapterOutcome(
                        adapterId = spec.id,
                        platform = spec.platform,
                        status = AdapterStatus.LIMIT,
                        errorMessage = "Rate limit reached"
                    )
                }
                TokenBucketRateLimiter.AcquireResult.Allowed -> Unit
            }

            val fullUrl = buildUrl(spec, vars, secretKey)
            val headers = buildHeaders(spec, secretKey)
            val response = when (spec.method) {
                HttpMethod.GET -> api.get(fullUrl, headers)
                HttpMethod.POST -> {
                    val bodyStr = applyTemplate(spec.bodyTemplate ?: "{}", vars, secretKey, urlEncode = false)
                    api.post(fullUrl, headers, TraceNetworkFactory.jsonBody(bodyStr))
                }
            }

            if (response.code() == 429) {
                rateLimiter.markRateLimited429(spec.id)
                auditLogRepository.log(
                    level = "WARN",
                    module = spec.platform.name,
                    target = target,
                    adapterId = spec.id,
                    status = "BLOCKED",
                    message = "HTTP 429 Too Many Requests — per-row backoff applied"
                )
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = AdapterStatus.BLOCKED,
                    errorMessage = "HTTP 429"
                )
            }

            val rawBody = response.body()?.string().orEmpty()
            if (!response.isSuccessful) {
                auditLogRepository.log(
                    level = "ERR",
                    module = spec.platform.name,
                    target = target,
                    adapterId = spec.id,
                    status = "NOT_FOUND",
                    message = "HTTP ${response.code()} from ${spec.id}"
                )
                return@runCatching AdapterOutcome(
                    adapterId = spec.id,
                    platform = spec.platform,
                    status = AdapterStatus.NOT_FOUND,
                    errorMessage = "HTTP ${response.code()}"
                )
            }

            val profile = JsonPathExtractor.mapToCommonProfile(
                rawJson = rawBody,
                jsonpathMap = spec.jsonpathMap,
                defaultConfidence = spec.confidence,
                sourceId = spec.id
            )
            val found = profile.registered == true ||
                profile.name.isNotBlank() ||
                profile.username.isNotBlank() ||
                profile.cnic.isNotBlank() ||
                profile.city.isNotBlank() ||
                profile.extra.isNotEmpty()
            val status = if (found) AdapterStatus.FOUND else AdapterStatus.NOT_FOUND

            lookupRepository.saveCache(
                NumberCacheEntity(
                    target = target,
                    adapterId = spec.id,
                    platform = spec.platform.name.lowercase(),
                    status = status.name,
                    profileJson = profile.name,
                    rawJson = rawBody,
                    confidence = profile.confidence,
                    fetchedAt = now,
                    ttlMinutes = spec.cacheTtlMin
                )
            )
            auditLogRepository.log(
                level = if (found) "OK" else "INFO",
                module = spec.platform.name,
                target = target,
                adapterId = spec.id,
                status = status.name,
                message = "Completed HTTP ${response.code()} confidence=${profile.confidence}"
            )
            AdapterOutcome(
                adapterId = spec.id,
                platform = spec.platform,
                status = status,
                profile = profile,
                rawJson = rawBody
            )
        }.getOrElse { err ->
            val isTimeout = err is SocketTimeoutException
            val status = if (isTimeout) AdapterStatus.TIMEOUT else AdapterStatus.NOT_FOUND
            auditLogRepository.log(
                level = "ERR",
                module = spec.platform.name,
                target = target,
                adapterId = spec.id,
                status = status.name,
                message = err.message ?: "Adapter execution failure"
            )
            AdapterOutcome(
                adapterId = spec.id,
                platform = spec.platform,
                status = status,
                errorMessage = err.message
            )
        }
    }

    private fun buildUrl(spec: ApiSpec, vars: Map<String, String>, key: String): String {
        val path = applyTemplate(spec.pathTemplate, vars, key, urlEncode = true)
        val joined = if (path.startsWith("/")) "${spec.baseUrl}$path" else "${spec.baseUrl}/$path"
        return if (spec.authType == AuthType.QUERY && key.isNotBlank()) {
            val sep = if ("?" in joined) "&" else "?"
            "$joined${sep}api_key=${URLEncoder.encode(key, "UTF-8")}"
        } else {
            joined
        }
    }

    private fun buildHeaders(spec: ApiSpec, key: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        spec.headers.forEach { (k, v) ->
            out[k] = v.replace("{key}", key).replace("{secret}", key)
        }
        when (spec.authType) {
            AuthType.BEARER -> if (key.isNotBlank()) out["Authorization"] = "Bearer $key"
            AuthType.HEADER -> if (key.isNotBlank() && !out.values.any { it == key }) {
                out.putIfAbsent("X-Api-Key", key)
            }
            AuthType.NONE, AuthType.QUERY -> Unit
        }
        return out
    }

    private fun applyTemplate(
        template: String,
        vars: Map<String, String>,
        key: String,
        urlEncode: Boolean
    ): String {
        var out = template
        val allVars = vars + mapOf("key" to key, "secret" to key)
        allVars.forEach { (k, v) ->
            val replacement = if (urlEncode) URLEncoder.encode(v, "UTF-8") else v
            out = out.replace("{$k}", replacement)
        }
        return out
    }
}
