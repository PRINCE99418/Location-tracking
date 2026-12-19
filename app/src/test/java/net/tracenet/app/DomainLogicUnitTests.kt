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

    @Test
    fun `ioc toolkit defangs extracts hashes and generates safe portal links`() {
        val rawUrl = "https://example.com/path"
        val defanged = net.tracenet.app.domain.IocToolkit.defang(rawUrl)
        assertEquals("hxxps[://]example[.]com/path", defanged)
        assertEquals(rawUrl, net.tracenet.app.domain.IocToolkit.refang(defanged))

        val hashes = net.tracenet.app.domain.IocToolkit.computeHashes("tracenet")
        assertEquals(32, hashes.md5.length)
        assertEquals(40, hashes.sha1.length)
        assertEquals(64, hashes.sha256.length)
        assertEquals(128, hashes.sha512.length)
        assertEquals("SHA-256", net.tracenet.app.domain.IocToolkit.detectIndicatorType(hashes.sha256))
        assertEquals("CVE", net.tracenet.app.domain.IocToolkit.detectIndicatorType("CVE-2024-3094"))
        assertEquals("IPV4", net.tracenet.app.domain.IocToolkit.detectIndicatorType("1[.]1[.]1[.]1"))

        val logSample = "Alert from 8[.]8[.]8[.]8 to admin@example.org citing CVE-2024-12345 and ${hashes.md5} plus https://mal.example/a"
        val extracted = net.tracenet.app.domain.IocToolkit.extractIocs(logSample)
        assertTrue(extracted.ipv4s.contains("8.8.8.8"))
        assertTrue(extracted.emails.contains("admin@example.org"))
        assertTrue(extracted.cves.contains("CVE-2024-12345"))
        assertTrue(extracted.hashes.contains(hashes.md5))
        assertTrue(extracted.urls.contains("https://mal.example/a"))

        val portals = net.tracenet.app.domain.IocToolkit.portalLinksFor("1.1.1.1")
        assertTrue(portals.all { it.second.startsWith("https://") })
        assertTrue(portals.any { it.first == "SHODAN" })
    }

    @Test
    fun `security header grader scores A through F and reverses valid ipv4 for ptr`() {
        val fullHeaders = mapOf(
            "Strict-Transport-Security" to "max-age=31536000",
            "Content-Security-Policy" to "default-src 'self'",
            "X-Frame-Options" to "DENY",
            "X-Content-Type-Options" to "nosniff",
            "Referrer-Policy" to "no-referrer",
            "Permissions-Policy" to "geolocation=()"
        )
        val gradeA = net.tracenet.app.domain.SecurityHeaderGrader.evaluate(fullHeaders)
        assertEquals("A", gradeA.grade)
        assertEquals(100, gradeA.score)
        assertTrue(gradeA.missing.isEmpty())

        val partial = net.tracenet.app.domain.SecurityHeaderGrader.evaluate(
            mapOf(
                "strict-transport-security" to "max-age=300",
                "x-frame-options" to "SAMEORIGIN",
                "x-content-type-options" to "nosniff",
                "referrer-policy" to "strict-origin"
            )
        )
        assertEquals("C", partial.grade)
        assertEquals(2, partial.missing.size)

        val gradeF = net.tracenet.app.domain.SecurityHeaderGrader.evaluate(emptyMap())
        assertEquals("F", gradeF.grade)
        assertEquals(0, gradeF.score)

        assertEquals("8.8.8.8.in-addr.arpa", net.tracenet.app.domain.SecurityHeaderGrader.reverseIpv4ForPtr("8.8.8.8"))
        assertEquals("1.0.168.192.in-addr.arpa", net.tracenet.app.domain.SecurityHeaderGrader.reverseIpv4ForPtr("192.168.0.1"))
        assertEquals(null, net.tracenet.app.domain.SecurityHeaderGrader.reverseIpv4ForPtr("999.1.1.1"))
        assertEquals(null, net.tracenet.app.domain.SecurityHeaderGrader.reverseIpv4ForPtr("example.com"))
    }

    @Test
    fun `lookalike engine generates homoglyph omission swap hyphen and tld variants`() {
        val engine = net.tracenet.app.domain.LookalikeDomainEngine(okhttp3.OkHttpClient())
        val variants = engine.generateVariants("https://www.github.com/login", limit = 16)
        assertTrue(variants.isNotEmpty())
        assertTrue(variants.none { it.domain == "github.com" })
        val techniques = variants.map { it.technique }.toSet()
        assertTrue(techniques.contains("HOMOGLYPH"))
        assertTrue(techniques.contains("OMISSION"))
        assertTrue(techniques.contains("SWAP"))
        assertTrue(techniques.contains("TLD_SWAP"))
        assertTrue(variants.any { it.domain == "g1thub.com" })
        assertTrue(variants.any { it.domain == "github.net" })

        assertTrue(engine.generateVariants("not a domain").isEmpty())
        assertTrue(engine.generateVariants("").isEmpty())
    }

    @Test
    fun `whatsapp osint report formatter renders key target and endpoint details`() {
        val report = net.tracenet.app.domain.WhatsAppOsintReport(
            e164 = "+923001234567",
            e164NoPlus = "923001234567",
            countryName = "Pakistan",
            countryIso = "PK",
            approxCarrier = "JAZZ (MOBILINK)",
            approxCircle = "NATIONAL",
            waMeUrl = "https://wa.me/923001234567",
            waWebUrl = "https://api.whatsapp.com/send?phone=923001234567",
            apiMode = "LIVE_RAPIDAPI",
            aboutText = "Available",
            isBusiness = true,
            linkedDevicesInfo = "2 record(s)",
            privacyInfo = "lastSeen: contacts",
            endpoints = listOf(
                net.tracenet.app.domain.WaEndpointResult("about", "About / Status (/about)", "FOUND", "Available")
            )
        )
        val text = report.formatReport()
        assertTrue(text.contains("TRACENET WHATSAPP-OSINT REPORT"))
        assertTrue(text.contains("+923001234567"))
        assertTrue(text.contains("https://wa.me/923001234567"))
        assertTrue(text.contains("ABOUT     : Available"))
        assertTrue(text.contains("BUSINESS  : YES"))
        assertTrue(text.contains("[FOUND] About / Status (/about): Available"))
    }
}
