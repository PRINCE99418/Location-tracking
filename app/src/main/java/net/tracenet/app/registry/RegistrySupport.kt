package net.tracenet.app.registry

import com.example.BuildConfig
import net.tracenet.app.data.datastore.EncryptedSessionStore
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class SecretProvider @Inject constructor(
    private val sessionStore: EncryptedSessionStore
) {
    private fun isValidSecret(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val trimmed = value.trim()
        return trimmed != "UNCONFIGURED" && !trimmed.startsWith("MY_") && !trimmed.startsWith("REPLACE_")
    }

    suspend fun resolveKey(keyEnv: String): String {
        if (keyEnv.isBlank()) return ""
        val userKeys = sessionStore.getUserApiKeys()
        userKeys[keyEnv]?.takeIf { isValidSecret(it) }?.let { return it }

        // Check BuildConfig fields injected by Secrets Gradle Plugin (.env / AI Studio Secrets)
        runCatching {
            val field = BuildConfig::class.java.getField(keyEnv)
            val value = field.get(null) as? String
            if (isValidSecret(value)) return value!!
        }

        // Check process environment
        System.getenv(keyEnv)?.takeIf { isValidSecret(it) }?.let { return it }
        return ""
    }

    fun resolveKeySync(keyEnv: String): String {
        if (keyEnv.isBlank()) return ""
        runCatching {
            val field = BuildConfig::class.java.getField(keyEnv)
            val value = field.get(null) as? String
            if (isValidSecret(value)) return value!!
        }
        return System.getenv(keyEnv)?.takeIf { isValidSecret(it) } ?: ""
    }
}

@Singleton
class TokenBucketRateLimiter @Inject constructor() {
    private data class Bucket(
        var tokens: Double,
        var lastRefillMs: Long,
        var blockedUntilMs: Long = 0L
    )

    private val buckets = ConcurrentHashMap<String, Bucket>()

    @Synchronized
    fun tryAcquire(adapterId: String, ratePerMin: Int, nowMs: Long = System.currentTimeMillis()): AcquireResult {
        val capacity = ratePerMin.coerceAtLeast(1).toDouble()
        val bucket = buckets.getOrPut(adapterId) {
            Bucket(tokens = capacity, lastRefillMs = nowMs)
        }

        if (nowMs < bucket.blockedUntilMs) {
            return AcquireResult.Blocked(bucket.blockedUntilMs - nowMs)
        }

        val elapsedMin = (nowMs - bucket.lastRefillMs).coerceAtLeast(0L) / 60_000.0
        if (elapsedMin > 0.0) {
            bucket.tokens = min(capacity, bucket.tokens + elapsedMin * capacity)
            bucket.lastRefillMs = nowMs
        }

        return if (bucket.tokens >= 1.0) {
            bucket.tokens -= 1.0
            AcquireResult.Allowed
        } else {
            AcquireResult.RateLimited
        }
    }

    @Synchronized
    fun markRateLimited429(adapterId: String, backoffMs: Long = 60_000L, nowMs: Long = System.currentTimeMillis()) {
        val bucket = buckets.getOrPut(adapterId) {
            Bucket(tokens = 0.0, lastRefillMs = nowMs)
        }
        bucket.tokens = 0.0
        bucket.blockedUntilMs = nowMs + backoffMs
    }

    sealed interface AcquireResult {
        data object Allowed : AcquireResult
        data object RateLimited : AcquireResult
        data class Blocked(val retryAfterMs: Long) : AcquireResult
    }
}
