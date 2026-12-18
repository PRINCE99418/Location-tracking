package net.tracenet.app.registry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlatformType {
    @SerialName("whatsapp") WHATSAPP,
    @SerialName("telegram") TELEGRAM,
    @SerialName("instagram") INSTAGRAM,
    @SerialName("facebook") FACEBOOK,
    @SerialName("snapchat") SNAPCHAT,
    @SerialName("signal") SIGNAL,
    @SerialName("viber") VIBER,
    @SerialName("line") LINE,
    @SerialName("wechat") WECHAT,
    @SerialName("google") GOOGLE,
    @SerialName("truecaller") TRUECALLER,
    @SerialName("linkedin") LINKEDIN,
    @SerialName("upi") UPI,
    @SerialName("easypaisa") EASYPAISA,
    @SerialName("jazzcash") JAZZCASH,
    @SerialName("cnic_reverse") CNIC_REVERSE,
    @SerialName("carrier_hlr") CARRIER_HLR,
    @SerialName("geoip") GEOIP,
    @SerialName("tower") TOWER,
    @SerialName("custom") CUSTOM;

    val isFootprintPlatform: Boolean
        get() = this in setOf(
            WHATSAPP, TELEGRAM, INSTAGRAM, FACEBOOK, SNAPCHAT, SIGNAL,
            VIBER, LINE, WECHAT, GOOGLE, TRUECALLER, LINKEDIN,
            UPI, EASYPAISA, JAZZCASH
        )
}

@Serializable
enum class HttpMethod {
    GET, POST
}

@Serializable
enum class AuthType {
    @SerialName("none") NONE,
    @SerialName("header") HEADER,
    @SerialName("query") QUERY,
    @SerialName("bearer") BEARER
}

@Serializable
data class ApiSpec(
    val id: String,
    val platform: PlatformType,
    @SerialName("base_url") val baseUrl: String,
    val method: HttpMethod = HttpMethod.GET,
    @SerialName("path_template") val pathTemplate: String,
    val headers: Map<String, String> = emptyMap(),
    @SerialName("body_template") val bodyTemplate: String? = null,
    @SerialName("auth_type") val authType: AuthType = AuthType.HEADER,
    @SerialName("key_env") val keyEnv: String = "",
    @SerialName("jsonpath_map") val jsonpathMap: Map<String, String> = emptyMap(),
    val confidence: Float = 0.5f,
    @SerialName("rate_per_min") val ratePerMin: Int = 10,
    @SerialName("cache_ttl_min") val cacheTtlMin: Int = 360,
    val enabled: Boolean = true,
    val notes: String = ""
)

enum class RegistryRowStatus {
    READY, NO_KEY, DISABLED, INVALID
}

data class RegistryRowState(
    val id: String,
    val platformName: String,
    val spec: ApiSpec?,
    val rawJson: String,
    val status: RegistryRowStatus,
    val errorDetail: String? = null,
    val notes: String = ""
)

data class CommonProfile(
    val name: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val city: String = "",
    val region: String = "",
    val cnic: String = "",
    val registered: Boolean? = null,
    val extra: Map<String, String> = emptyMap(),
    val confidence: Float = 0f,
    val source: String = "",
    val fetchedAt: Long = System.currentTimeMillis()
)

enum class AdapterStatus {
    FOUND,
    NOT_FOUND,
    BLOCKED,
    NO_KEY,
    LIMIT,
    TIMEOUT,
    DISABLED,
    INVALID
}

data class AdapterOutcome(
    val adapterId: String,
    val platform: PlatformType,
    val status: AdapterStatus,
    val profile: CommonProfile? = null,
    val rawJson: String = "",
    val fromCache: Boolean = false,
    val errorMessage: String? = null
)
