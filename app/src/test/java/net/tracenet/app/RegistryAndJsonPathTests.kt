package net.tracenet.app

import net.tracenet.app.registry.AuthType
import net.tracenet.app.registry.HttpMethod
import net.tracenet.app.registry.JsonPathExtractor
import net.tracenet.app.registry.PlatformType
import net.tracenet.app.registry.RegistryValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RegistryAndJsonPathTests {

    @Test
    fun `registry validator accepts valid rows and skips only invalid pasted rows`() {
        val pasteJson = """
            [
              {
                "id": "custom_hlr_1",
                "platform": "carrier_hlr",
                "base_url": "https://api.valid.example",
                "method": "GET",
                "path_template": "/hlr/{e164}",
                "headers": {"Accept": "application/json"},
                "body_template": null,
                "auth_type": "header",
                "key_env": "HLR_KEY",
                "jsonpath_map": {"name": "$.carrier"},
                "confidence": 0.85,
                "rate_per_min": 20,
                "cache_ttl_min": 120,
                "enabled": true,
                "notes": "Valid row"
              },
              {
                "id": "bad_http_row",
                "platform": "geoip",
                "base_url": "http://insecure.example",
                "method": "GET",
                "path_template": "/ip/{ip}",
                "auth_type": "none",
                "confidence": 0.5,
                "rate_per_min": 10,
                "cache_ttl_min": 60,
                "enabled": true
              }
            ]
        """.trimIndent()

        val summary = RegistryValidator.parseAndValidateArray(pasteJson)
        assertEquals(1, summary.validRows.size)
        assertEquals("custom_hlr_1", summary.validRows.first().spec?.id)
        assertEquals(PlatformType.CARRIER_HLR, summary.validRows.first().spec?.platform)
        assertEquals(HttpMethod.GET, summary.validRows.first().spec?.method)
        assertEquals(AuthType.HEADER, summary.validRows.first().spec?.authType)

        assertEquals(1, summary.rejectedRows.size)
        assertTrue(summary.rejectedRows.first().second.contains("base_url"))
    }

    @Test
    fun `jsonpath extractor maps nested objects arrays and booleans to CommonProfile`() {
        val payload = """
            {
              "found": true,
              "data": [
                {
                  "name": "Zainab Tariq",
                  "addresses": [{"city": "Lahore", "countryCode": "PK"}],
                  "spamInfo": {"spamScore": 2}
                }
              ]
            }
        """.trimIndent()

        val map = mapOf(
            "registered" to "$.found",
            "name" to "$.data[0].name",
            "city" to "$.data[0].addresses[0].city",
            "region" to "$.data[0].addresses[0].countryCode",
            "extra.spam_score" to "$.data[0].spamInfo.spamScore"
        )

        val profile = JsonPathExtractor.mapToCommonProfile(
            rawJson = payload,
            jsonpathMap = map,
            defaultConfidence = 0.85f,
            sourceId = "truecaller_test"
        )

        assertEquals(true, profile.registered)
        assertEquals("Zainab Tariq", profile.name)
        assertEquals("Lahore", profile.city)
        assertEquals("PK", profile.region)
        assertEquals("2", profile.extra["spam_score"])
        assertEquals(0.85f, profile.confidence, 0.001f)
        assertFalse(profile.source.isBlank())
    }
}
