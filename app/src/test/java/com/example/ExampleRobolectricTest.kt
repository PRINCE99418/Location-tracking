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
    fun `bundled registry json loads and validates all 19 seeded platform rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TraceNet", context.getString(R.string.app_name))

        val jsonText = context.assets.open("registry.json").bufferedReader().use { it.readText() }
        val summary = RegistryValidator.parseAndValidateArray(jsonText)
        assertEquals(19, summary.validRows.size)
        assertTrue("Expected zero invalid rows in bundled registry.json", summary.rejectedRows.isEmpty())
    }
}
