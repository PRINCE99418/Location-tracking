package net.tracenet.app

import net.tracenet.app.data.db.FootprintEntity
import net.tracenet.app.domain.CnicValidator
import net.tracenet.app.domain.FootprintScorer
import net.tracenet.app.domain.PhoneNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicUnitTests {

    @Test
    fun `cnic validator accepts valid hyphenated and unhyphenated cnics`() {
        val res1 = CnicValidator.validate("35202-1234567-1")
        assertTrue(res1.isValid)
        assertEquals("3520212345671", res1.digitsOnly)
        assertEquals("PUNJAB", res1.province)
        assertEquals("MALE (ODD)", res1.genderHint)

        val res2 = CnicValidator.validate("4210198765432")
        assertTrue(res2.isValid)
        assertEquals("42101-9876543-2", res2.formatted)
        assertEquals("SINDH", res2.province)
        assertEquals("FEMALE (EVEN)", res2.genderHint)
    }

    @Test
    fun `cnic validator rejects invalid length province or degenerate blocks`() {
        assertFalse(CnicValidator.validate("12345").isValid)
        assertFalse(CnicValidator.validate("95202-1234567-1").isValid) // invalid province 9
        assertFalse(CnicValidator.validate("35202-123456-11").isValid) // bad hyphen position
        assertFalse(CnicValidator.validate("11111-1111111-1").isValid) // degenerate
        assertFalse(CnicValidator.validate("00000-1234567-1").isValid) // zero authority block
    }

    @Test
    fun `phone normalizer converts local trunk and raw digits to e164`() {
        val pkLocal = PhoneNormalizer.normalize("0300-1234567", "+92").getOrThrow()
        assertEquals("+923001234567", pkLocal.e164)
        assertEquals("923001234567", pkLocal.e164NoPlus)
        assertEquals("PK", pkLocal.countryIso)
        assertEquals("JAZZ (MOBILINK)", pkLocal.approxCarrier)

        val intl = PhoneNormalizer.normalize("00447911123456", "+92").getOrThrow()
        assertEquals("+447911123456", intl.e164)
        assertEquals("GB", intl.countryIso)

        val invalid = PhoneNormalizer.normalize("abc12", "+92")
        assertTrue(invalid.isFailure)
        assertFalse(PhoneNormalizer.isValidE164("+01234567"))
    }

    @Test
    fun `footprint scorer computes score from platforms found confidence and name consistency`() {
        val consistentItems = listOf(
            FootprintEntity("+923001234567", "a1", "whatsapp", "FOUND", "Ali Khan", "", "", "", "", 0.9f, "", "", 0L),
            FootprintEntity("+923001234567", "a2", "truecaller", "FOUND", "Ali Khan", "", "", "", "", 0.9f, "", "", 0L),
            FootprintEntity("+923001234567", "a3", "easypaisa", "FOUND", "Ali Khan", "", "", "", "", 0.9f, "", "", 0L),
            FootprintEntity("+923001234567", "a4", "telegram", "NOT_FOUND", "", "", "", "", "", 0f, "", "", 0L)
        )
        val highScore = FootprintScorer.compute(consistentItems)
        assertEquals(3, highScore.foundCount)
        assertEquals(1.0f, highScore.nameConsistency, 0.001f)
        assertEquals(45, highScore.score)

        val emptyScore = FootprintScorer.compute(emptyList())
        assertEquals(0, emptyScore.score)
    }

    @Test
    fun `risk analyzer flags voip hosting and unverified links and formats dossier`() {
        val highRiskLookup = net.tracenet.app.data.db.LookupEntity(
            e164 = "+14155550199",
            countryIso = "US",
            carrier = "VOIP GATEWAY",
            circle = "NORTH AMERICA",
            lineType = "VOIP",
            ported = true,
            roaming = true,
            latitude = 37.77,
            longitude = -122.41,
            confidence = 0.5f,
            isExact = false,
            footprintScore = 10,
            summaryName = "",
            sourceLabel = "HLR"
        )
        val ipIntel = net.tracenet.app.data.db.IpIntelEntity(
            ipAddress = "45.33.32.156",
            city = "Fremont",
            region = "CA",
            country = "US",
            asn = "AS63949",
            org = "Akamai Linode Hosting",
            latitude = 37.5,
            longitude = -121.9,
            isHostingOrVpn = true,
            isCgnat = false,
            confidence = 0.85f,
            status = "FOUND",
            source = "geoip_ipwhois",
            fetchedAt = 0L
        )
        val risk = net.tracenet.app.domain.RiskAnalyzer.evaluate(highRiskLookup, emptyList(), ipIntel)
        assertTrue(risk.score >= 75)
        assertEquals(net.tracenet.app.domain.RiskLevel.HIGH, risk.level)

        val dossier = net.tracenet.app.domain.DossierFormatter.formatPhoneDossier(highRiskLookup, null, risk)
        assertTrue(dossier.contains("+14155550199"))
        assertTrue(dossier.contains("RISK INDEX"))
        val qr = net.tracenet.app.domain.DossierFormatter.formatCompactQrPayload(highRiskLookup, risk)
        assertTrue(qr.startsWith("TRACENET|+14155550199|"))
    }
}
