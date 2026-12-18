package net.tracenet.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lookups")
data class LookupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val e164: String,
    val countryIso: String,
    val carrier: String,
    val circle: String,
    val lineType: String,
    val ported: Boolean,
    val roaming: Boolean,
    val latitude: Double,
    val longitude: Double,
    val confidence: Float,
    val isExact: Boolean,
    val footprintScore: Int,
    val summaryName: String,
    val sourceLabel: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "number_cache", primaryKeys = ["target", "adapterId"])
data class NumberCacheEntity(
    val target: String,
    val adapterId: String,
    val platform: String,
    val status: String,
    val profileJson: String,
    val rawJson: String,
    val confidence: Float,
    val fetchedAt: Long,
    val ttlMinutes: Int
)

@Entity(tableName = "wa_profiles")
data class WaProfileEntity(
    @PrimaryKey val e164: String,
    val exists: Boolean,
    val displayName: String,
    val about: String,
    val photoUrl: String,
    val privacyRestricted: Boolean,
    val confidence: Float,
    val status: String,
    val fetchedAt: Long
)

@Entity(tableName = "footprints", primaryKeys = ["e164", "adapterId"])
data class FootprintEntity(
    val e164: String,
    val adapterId: String,
    val platform: String,
    val status: String,
    val displayValue: String,
    val username: String,
    val photoUrl: String,
    val city: String,
    val region: String,
    val confidence: Float,
    val sourceNotes: String,
    val rawJson: String,
    val fetchedAt: Long
)

@Entity(tableName = "trace_links")
data class TraceLinkEntity(
    @PrimaryKey val token: String,
    val targetE164: String,
    val shareUrl: String,
    val mode: String, // ONE_SHOT | LIVE
    val active: Boolean,
    val createdAt: Long,
    val expiresAt: Long,
    val lastPolledAt: Long
)

@Entity(tableName = "trace_results")
data class TraceResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val token: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val sourceMode: String, // GPS | IP_FALLBACK
    val ipAddress: String,
    val cityLabel: String,
    val capturedAt: Long
)

@Entity(tableName = "ip_intel")
data class IpIntelEntity(
    @PrimaryKey val ipAddress: String,
    val city: String,
    val region: String,
    val country: String,
    val asn: String,
    val org: String,
    val latitude: Double,
    val longitude: Double,
    val isHostingOrVpn: Boolean,
    val isCgnat: Boolean,
    val confidence: Float,
    val status: String,
    val source: String,
    val fetchedAt: Long
)

@Entity(tableName = "cnic_records")
data class CnicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cnicFormatted: String,
    val linkedNumber: String,
    val ownerName: String,
    val simSummary: String,
    val province: String,
    val genderHint: String,
    val source: String, // 668_SMS | CNIC_REVERSE | PORTAL
    val confidence: Float,
    val unverified: Boolean,
    val fetchedAt: Long
)

@Entity(tableName = "audit_logs")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: String, // INFO | WARN | ERR | OK
    val module: String,
    val target: String,
    val adapterId: String,
    val status: String,
    val message: String
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val defaultCacheTtlMin: Int = 360,
    val traceRetentionDays: Int = 90,
    val rawJsonRetentionDays: Int = 30,
    val defaultCountryCode: String = "+92",
    val disabledAdaptersCsv: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "registry_overrides")
data class RegistryOverrideEntity(
    @PrimaryKey val id: String,
    val rawRowJson: String,
    val enabledOverride: Boolean? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
