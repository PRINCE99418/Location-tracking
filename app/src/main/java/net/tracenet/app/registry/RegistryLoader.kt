package net.tracenet.app.registry

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.tracenet.app.data.db.RegistryOverrideEntity
import net.tracenet.app.data.repo.SettingsRepository
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RegistryLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val secretProvider: SecretProvider
) {
    private val _rows = MutableStateFlow<List<RegistryRowState>>(emptyList())
    val rows: StateFlow<List<RegistryRowState>> = _rows.asStateFlow()

    fun getRows(): List<RegistryRowState> = _rows.value

    suspend fun reload(): List<RegistryRowState> {
        val baseObjects = loadBundledAssets()
        val overrides = settingsRepository.getOverrides().associateBy { it.id }

        val mergedJsonById = linkedMapOf<String, JSONObject>()
        baseObjects.forEach { obj ->
            val id = obj.optString("id", "").trim()
            if (id.isNotEmpty()) mergedJsonById[id] = obj
        }

        overrides.forEach { (id, override) ->
            val parsedOverride = runCatching { JSONObject(override.rawRowJson) }.getOrNull()
            if (parsedOverride != null) {
                if (override.enabledOverride != null) {
                    parsedOverride.put("enabled", override.enabledOverride)
                }
                mergedJsonById[id] = parsedOverride
            } else if (mergedJsonById.containsKey(id) && override.enabledOverride != null) {
                mergedJsonById[id]?.put("enabled", override.enabledOverride)
            }
        }

        val seenIds = mutableSetOf<String>()
        val resultRows = mutableListOf<RegistryRowState>()

        mergedJsonById.forEach { (keyId, obj) ->
            val validation = RegistryValidator.validateJsonObject(obj, seenIds)
            if (!validation.isValid || validation.spec == null) {
                resultRows += RegistryRowState(
                    id = keyId,
                    platformName = obj.optString("platform", "custom"),
                    spec = null,
                    rawJson = validation.rawJson,
                    status = RegistryRowStatus.INVALID,
                    errorDetail = "${validation.failingField}: ${validation.errorMessage}",
                    notes = obj.optString("notes", "")
                )
            } else {
                val spec = validation.spec
                val resolvedKey = secretProvider.resolveKey(spec.keyEnv)
                val status = when {
                    !spec.enabled -> RegistryRowStatus.DISABLED
                    spec.authType != AuthType.NONE && (spec.keyEnv.isBlank() || resolvedKey.isBlank()) ->
                        RegistryRowStatus.NO_KEY
                    else -> RegistryRowStatus.READY
                }
                resultRows += RegistryRowState(
                    id = spec.id,
                    platformName = spec.platform.name.lowercase(),
                    spec = spec,
                    rawJson = validation.rawJson,
                    status = status,
                    notes = spec.notes
                )
            }
        }

        _rows.value = resultRows
        return resultRows
    }

    suspend fun toggleRowEnabled(id: String, enabled: Boolean): List<RegistryRowState> {
        val current = _rows.value.firstOrNull { it.id == id } ?: return _rows.value
        val obj = runCatching { JSONObject(current.rawJson) }.getOrDefault(JSONObject())
        obj.put("enabled", enabled)
        settingsRepository.saveOverride(
            RegistryOverrideEntity(
                id = id,
                rawRowJson = obj.toString(2),
                enabledOverride = enabled
            )
        )
        return reload()
    }

    suspend fun pasteAndMergeRows(jsonText: String): PasteValidationSummary {
        val summary = RegistryValidator.parseAndValidateArray(jsonText, existingIds = emptySet())
        if (summary.validRows.isNotEmpty()) {
            val entities = summary.validRows.mapNotNull { row ->
                row.spec?.let { spec ->
                    RegistryOverrideEntity(
                        id = spec.id,
                        rawRowJson = row.rawJson,
                        enabledOverride = spec.enabled
                    )
                }
            }
            settingsRepository.saveOverrides(entities)
            reload()
        }
        return summary
    }

    suspend fun exportCurrentRegistryJson(): String {
        val arr = JSONArray()
        _rows.value.forEach { row ->
            runCatching { JSONObject(row.rawJson) }.getOrNull()?.let { arr.put(it) }
        }
        return arr.toString(2)
    }

    private fun loadBundledAssets(): List<JSONObject> {
        return runCatching {
            val text = context.assets.open("registry.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }
}
