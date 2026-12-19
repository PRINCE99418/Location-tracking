package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import net.tracenet.app.registry.RegistryValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `bundled registry json loads and validates all 20 seeded platform rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TraceNet", context.getString(R.string.app_name))

        val jsonText = context.assets.open("registry.json").bufferedReader().use { it.readText() }
        val summary = RegistryValidator.parseAndValidateArray(jsonText)
        assertEquals(20, summary.validRows.size)
        assertTrue(
            "Expected keyless geoip_ipwhois adapter",
            summary.validRows.any { it.spec?.id == "geoip_ipwhois" && it.spec?.authType == net.tracenet.app.registry.AuthType.NONE }
        )
        assertTrue("Expected zero invalid rows in bundled registry.json", summary.rejectedRows.isEmpty())
    }

    @Test
    fun `whatsapp osint engine parses about photo business flag and json summaries`() {
        val aboutJson = """{"about":"Hey there! I am using WhatsApp."}"""
        assertEquals(
            "Hey there! I am using WhatsApp.",
            net.tracenet.app.domain.WhatsAppOsintEngine.extractAboutText(aboutJson)
        )
        assertEquals(
            "Custom bio",
            net.tracenet.app.domain.WhatsAppOsintEngine.extractAboutText("""{"bio":"Custom bio"}""")
        )
        assertEquals("", net.tracenet.app.domain.WhatsAppOsintEngine.extractAboutText("null"))

        val fakeB64 = "A".repeat(100)
        assertEquals(
            fakeB64,
            net.tracenet.app.domain.WhatsAppOsintEngine.extractBase64Photo("""{"data":"data:image/jpeg;base64,$fakeB64"}""")
        )
        assertEquals(
            "",
            net.tracenet.app.domain.WhatsAppOsintEngine.extractBase64Photo("""{"url":"https://example.com/${"x".repeat(90)}.jpg"}""")
        )

        assertEquals(
            true,
            net.tracenet.app.domain.WhatsAppOsintEngine.parseBusinessFlag("""{"isBusiness":true}""")
        )
        assertEquals(
            false,
            net.tracenet.app.domain.WhatsAppOsintEngine.parseBusinessFlag("""{"is_business":false}""")
        )
        assertEquals(
            null,
            net.tracenet.app.domain.WhatsAppOsintEngine.parseBusinessFlag("""{"status":"unknown"}""")
        )

        assertEquals(
            "2 record(s)",
            net.tracenet.app.domain.WhatsAppOsintEngine.summarizeJsonValue("""[{"id":1},{"id":2}]""")
        )
        assertTrue(
            net.tracenet.app.domain.WhatsAppOsintEngine.summarizeJsonValue("""{"lastSeen":"nobody","about":"contacts"}""")
                .contains("lastSeen: nobody")
        )
        assertEquals(
            "No public data",
            net.tracenet.app.domain.WhatsAppOsintEngine.summarizeJsonValue("{}")
        )
    }
}
