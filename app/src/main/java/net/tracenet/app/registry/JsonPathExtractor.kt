package net.tracenet.app.registry

import org.json.JSONArray
import org.json.JSONObject

object JsonPathExtractor {

    fun mapToCommonProfile(
        rawJson: String,
        jsonpathMap: Map<String, String>,
        defaultConfidence: Float,
        sourceId: String
    ): CommonProfile {
        val root: Any? = runCatching {
            val trimmed = rawJson.trim()
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> null
            }
        }.getOrNull()

        if (root == null) {
            return CommonProfile(confidence = 0f, source = sourceId)
        }

        var name = ""
        var username = ""
        var photoUrl = ""
        var city = ""
        var region = ""
        var cnic = ""
        var registered: Boolean? = null
        val extra = mutableMapOf<String, String>()

        jsonpathMap.forEach { (field, path) ->
            val extracted = extractValue(root, path)
            if (extracted != null) {
                val str = extracted.toString().trim()
                if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) {
                    when (field) {
                        "name" -> name = str
                        "username" -> username = str
                        "photo_url" -> photoUrl = str
                        "city" -> city = str
                        "region" -> region = str
                        "cnic" -> cnic = str
                        "registered" -> registered = parseBooleanFlexible(extracted)
                        else -> {
                            val cleanKey = field.removePrefix("extra.")
                            extra[cleanKey] = str
                        }
                    }
                }
            }
        }

        val hasAnyData = name.isNotBlank() || username.isNotBlank() ||
            city.isNotBlank() || region.isNotBlank() || cnic.isNotBlank() ||
            registered == true || extra.isNotEmpty()

        return CommonProfile(
            name = name,
            username = username,
            photoUrl = photoUrl,
            city = city,
            region = region,
            cnic = cnic,
            registered = registered,
            extra = extra,
            confidence = if (hasAnyData) defaultConfidence else 0f,
            source = sourceId,
            fetchedAt = System.currentTimeMillis()
        )
    }

    fun extractValue(root: Any?, path: String): Any? {
        if (root == null || path.isBlank()) return null
        val normalized = path.trim().removePrefix("$").removePrefix(".")
        if (normalized.isEmpty()) return root

        val tokens = tokenizePath(normalized)
        var current: Any? = root
        for (token in tokens) {
            current = when (token) {
                is PathToken.Key -> {
                    (current as? JSONObject)?.opt(token.name)
                }
                is PathToken.Index -> {
                    (current as? JSONArray)?.opt(token.idx)
                }
            }
            if (current == null || current == JSONObject.NULL) return null
        }
        return current
    }

    private sealed interface PathToken {
        data class Key(val name: String) : PathToken
        data class Index(val idx: Int) : PathToken
    }

    private fun tokenizePath(path: String): List<PathToken> {
        val result = mutableListOf<PathToken>()
        val segmentRegex = Regex("""([^\.\[\]]+)|\[(\d+)\]""")
        segmentRegex.findAll(path).forEach { match ->
            val keyGroup = match.groups[1]?.value
            val idxGroup = match.groups[2]?.value
            if (!keyGroup.isNullOrEmpty()) {
                result += PathToken.Key(keyGroup)
            } else if (!idxGroup.isNullOrEmpty()) {
                idxGroup.toIntOrNull()?.let { result += PathToken.Index(it) }
            }
        }
        return result
    }

    private fun parseBooleanFlexible(value: Any): Boolean? {
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> when (value.trim().lowercase()) {
                "true", "1", "yes", "found", "active", "valid" -> true
                "false", "0", "no", "not_found", "inactive", "invalid" -> false
                else -> null
            }
            else -> null
        }
    }
}
