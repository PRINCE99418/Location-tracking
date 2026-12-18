package net.tracenet.app.registry

import org.json.JSONArray
import org.json.JSONObject

data class RowValidationResult(
    val spec: ApiSpec?,
    val rawJson: String,
    val failingField: String? = null,
    val errorMessage: String? = null
) {
    val isValid: Boolean get() = spec != null && failingField == null
}

data class PasteValidationSummary(
    val validRows: List<RowValidationResult>,
    val rejectedRows: List<Pair<Int, String>>
)

object RegistryValidator {
    private val snakeCaseRegex = Regex("^[a-z0-9_]+$")
    private val validPlatforms = setOf(
        "whatsapp", "telegram", "instagram", "facebook", "snapchat", "signal",
        "viber", "line", "wechat", "google", "truecaller", "linkedin", "upi",
        "easypaisa", "jazzcash", "cnic_reverse", "carrier_hlr", "geoip",
        "tower", "custom"
    )
    private val validAuthTypes = setOf("none", "header", "query", "bearer")
    private val validMethods = setOf("GET", "POST")

    fun validateJsonObject(obj: JSONObject, seenIds: MutableSet<String>): RowValidationResult {
        val raw = obj.toString(2)
        val id = obj.optString("id", "").trim()
        if (id.isEmpty() || !snakeCaseRegex.matches(id)) {
            return RowValidationResult(null, raw, "id", "id must be non-empty snake_case")
        }
        if (!seenIds.add(id)) {
            return RowValidationResult(null, raw, "id", "duplicate id '$id'")
        }

        val platformStr = obj.optString("platform", "").trim().lowercase()
        if (platformStr !in validPlatforms) {
            return RowValidationResult(null, raw, "platform", "unsupported platform '$platformStr'")
        }
        val platform = PlatformType.entries.first {
            it.name.equals(platformStr, ignoreCase = true)
        }

        val baseUrl = obj.optString("base_url", "").trim()
        if (!baseUrl.startsWith("https://", ignoreCase = true) || baseUrl.length <= 8) {
            return RowValidationResult(null, raw, "base_url", "base_url must be https://")
        }

        val methodStr = obj.optString("method", "GET").trim().uppercase()
        if (methodStr !in validMethods) {
            return RowValidationResult(null, raw, "method", "method must be GET or POST")
        }
        val method = HttpMethod.valueOf(methodStr)

        val pathTemplate = obj.optString("path_template", "").trim()
        if (pathTemplate.isEmpty()) {
            return RowValidationResult(null, raw, "path_template", "path_template cannot be blank")
        }

        val authStr = obj.optString("auth_type", "header").trim().lowercase()
        if (authStr !in validAuthTypes) {
            return RowValidationResult(null, raw, "auth_type", "auth_type must be none|header|query|bearer")
        }
        val authType = AuthType.entries.first { it.name.equals(authStr, ignoreCase = true) }

        val confidenceRaw = obj.optDouble("confidence", Double.NaN)
        if (confidenceRaw.isNaN() || confidenceRaw < 0.0 || confidenceRaw > 1.0) {
            return RowValidationResult(null, raw, "confidence", "confidence must be in 0..1")
        }

        val ratePerMin = obj.optInt("rate_per_min", -1)
        if (ratePerMin <= 0) {
            return RowValidationResult(null, raw, "rate_per_min", "rate_per_min must be > 0")
        }

        val cacheTtlMin = obj.optInt("cache_ttl_min", -1)
        if (cacheTtlMin < 0) {
            return RowValidationResult(null, raw, "cache_ttl_min", "cache_ttl_min must be >= 0")
        }

        val headersObj = obj.optJSONObject("headers") ?: JSONObject()
        val headers = buildMap {
            val keys = headersObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, headersObj.optString(k, ""))
            }
        }

        val mapObj = obj.optJSONObject("jsonpath_map") ?: JSONObject()
        val jsonpathMap = buildMap {
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, mapObj.optString(k, ""))
            }
        }

        val bodyTemplate = if (obj.isNull("body_template")) null else obj.optString("body_template", null)
        val keyEnv = obj.optString("key_env", "").trim()
        val enabled = obj.optBoolean("enabled", true)
        val notes = obj.optString("notes", "")

        val spec = ApiSpec(
            id = id,
            platform = platform,
            baseUrl = baseUrl.trimEnd('/'),
            method = method,
            pathTemplate = pathTemplate,
            headers = headers,
            bodyTemplate = bodyTemplate,
            authType = authType,
            keyEnv = keyEnv,
            jsonpathMap = jsonpathMap,
            confidence = confidenceRaw.toFloat(),
            ratePerMin = ratePerMin,
            cacheTtlMin = cacheTtlMin,
            enabled = enabled,
            notes = notes
        )
        return RowValidationResult(spec, raw, null, null)
    }

    fun parseAndValidateArray(
        jsonArrayText: String,
        existingIds: Set<String> = emptySet()
    ): PasteValidationSummary {
        val trimmed = jsonArrayText.trim()
        val array = runCatching { JSONArray(trimmed) }.getOrElse {
            // Also accept single JSON object wrapped as 1-element array
            val single = runCatching { JSONObject(trimmed) }.getOrNull()
            if (single != null) {
                JSONArray().put(single)
            } else {
                return PasteValidationSummary(
                    validRows = emptyList(),
                    rejectedRows = listOf(0 to "JSON syntax error: ${it.message}")
                )
            }
        }

        val valid = mutableListOf<RowValidationResult>()
        val rejected = mutableListOf<Pair<Int, String>>()
        val seenIds = existingIds.toMutableSet()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            if (obj == null) {
                rejected += i to "row[$i] is not a JSON object"
                continue
            }
            val result = validateJsonObject(obj, seenIds)
            if (result.isValid) {
                valid += result
            } else {
                rejected += i to "${result.failingField}: ${result.errorMessage}"
            }
        }
        return PasteValidationSummary(valid, rejected)
    }
}
