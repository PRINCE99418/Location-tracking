package net.tracenet.app.data.datastore

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.tracenet.app.data.crypto.PiiKeyManager
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.traceSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tracenet_encrypted_prefs"
)

@Singleton
class EncryptedSessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: PiiKeyManager
) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val WRAPPED_DB_KEY = stringPreferencesKey("wrapped_db_key")
        val SESSION_TOKEN_ENC = stringPreferencesKey("session_token_enc")
        val CONSENT_ACCEPTED = booleanPreferencesKey("consent_accepted")
        val ACTIVE_PLAN = stringPreferencesKey("active_plan")
        val QUOTA_USED = intPreferencesKey("quota_used")
        val QUOTA_DATE_DAY = longPreferencesKey("quota_date_day")
        val SIGNALING_URL = stringPreferencesKey("signaling_url")
        val TRACE_BASE_URL = stringPreferencesKey("trace_base_url")
        val USER_API_KEYS_ENC = stringPreferencesKey("user_api_keys_enc")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    fun getOrCreateDbPassphrase(): ByteArray = runBlocking {
        val prefs = context.traceSessionDataStore.data.first()
        val existing = prefs[Keys.WRAPPED_DB_KEY]
        if (!existing.isNullOrBlank()) {
            val decoded = keyManager.decrypt(existing)
            if (decoded.isNotBlank()) {
                return@runBlocking Base64.decode(decoded, Base64.NO_WRAP)
            }
        }
        val fresh = keyManager.generateRandomPassphraseBytes(32)
        val b64 = Base64.encodeToString(fresh, Base64.NO_WRAP)
        val wrapped = keyManager.encrypt(b64)
        context.traceSessionDataStore.edit { it[Keys.WRAPPED_DB_KEY] = wrapped }
        fresh
    }

    suspend fun getOrCreateSessionToken(): String {
        val prefs = context.traceSessionDataStore.data.first()
        val enc = prefs[Keys.SESSION_TOKEN_ENC]
        if (!enc.isNullOrBlank()) {
            val dec = keyManager.decrypt(enc)
            if (dec.isNotBlank()) return dec
        }
        val fresh = "tn_" + UUID.randomUUID().toString().replace("-", "")
        context.traceSessionDataStore.edit {
            it[Keys.SESSION_TOKEN_ENC] = keyManager.encrypt(fresh)
        }
        return fresh
    }

    val consentAccepted: Flow<Boolean> = context.traceSessionDataStore.data.map {
        it[Keys.CONSENT_ACCEPTED] ?: false
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        context.traceSessionDataStore.edit { it[Keys.CONSENT_ACCEPTED] = accepted }
    }

    val activePlan: Flow<String> = context.traceSessionDataStore.data.map {
        it[Keys.ACTIVE_PLAN] ?: "FREE"
    }

    suspend fun setActivePlan(plan: String) {
        context.traceSessionDataStore.edit { it[Keys.ACTIVE_PLAN] = plan }
    }

    val quotaUsed: Flow<Int> = context.traceSessionDataStore.data.map { prefs ->
        val today = System.currentTimeMillis() / 86_400_000L
        if ((prefs[Keys.QUOTA_DATE_DAY] ?: 0L) == today) prefs[Keys.QUOTA_USED] ?: 0 else 0
    }

    suspend fun incrementQuota() {
        val today = System.currentTimeMillis() / 86_400_000L
        context.traceSessionDataStore.edit { prefs ->
            val current = if ((prefs[Keys.QUOTA_DATE_DAY] ?: 0L) == today) {
                prefs[Keys.QUOTA_USED] ?: 0
            } else {
                0
            }
            prefs[Keys.QUOTA_DATE_DAY] = today
            prefs[Keys.QUOTA_USED] = current + 1
        }
    }

    val signalingUrl: Flow<String> = context.traceSessionDataStore.data.map {
        it[Keys.SIGNALING_URL] ?: "wss://echo.websocket.events"
    }

    suspend fun setSignalingUrl(url: String) {
        context.traceSessionDataStore.edit { it[Keys.SIGNALING_URL] = url.trim() }
    }

    val traceBaseUrl: Flow<String> = context.traceSessionDataStore.data.map {
        it[Keys.TRACE_BASE_URL] ?: "https://tracenet.local/t/"
    }

    suspend fun setTraceBaseUrl(url: String) {
        context.traceSessionDataStore.edit { it[Keys.TRACE_BASE_URL] = url.trim() }
    }

    suspend fun getUserApiKeys(): Map<String, String> {
        val enc = context.traceSessionDataStore.data.first()[Keys.USER_API_KEYS_ENC] ?: return emptyMap()
        val dec = keyManager.decrypt(enc)
        if (dec.isBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(dec) }.getOrDefault(emptyMap())
    }

    suspend fun saveUserApiKey(envName: String, secretValue: String) {
        val current = getUserApiKeys().toMutableMap()
        if (secretValue.isBlank()) current.remove(envName) else current[envName] = secretValue.trim()
        val encoded = keyManager.encrypt(json.encodeToString(current))
        context.traceSessionDataStore.edit { it[Keys.USER_API_KEYS_ENC] = encoded }
    }

    val themeMode: Flow<String> = context.traceSessionDataStore.data.map {
        it[Keys.THEME_MODE] ?: "DYNAMIC_AUTO"
    }

    suspend fun setThemeMode(modeKey: String) {
        context.traceSessionDataStore.edit { it[Keys.THEME_MODE] = modeKey }
    }
}
