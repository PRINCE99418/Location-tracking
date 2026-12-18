package net.tracenet.app.domain

data class CountryDialOption(
    val iso: String,
    val name: String,
    val dialCode: String,
    val centerLat: Double,
    val centerLon: Double
)

data class NormalizedPhone(
    val e164: String,
    val e164NoPlus: String,
    val countryIso: String,
    val countryName: String,
    val approxCarrier: String,
    val approxCircle: String,
    val approxLat: Double,
    val approxLon: Double
)

object PhoneNormalizer {

    val supportedCountries = listOf(
        CountryDialOption("PK", "PAKISTAN", "+92", 30.3753, 69.3451),
        CountryDialOption("IN", "INDIA", "+91", 20.5937, 78.9629),
        CountryDialOption("US", "USA / CA", "+1", 39.8283, -98.5795),
        CountryDialOption("GB", "UK", "+44", 55.3781, -3.4360),
        CountryDialOption("AE", "UAE", "+971", 23.4241, 53.8478),
        CountryDialOption("SA", "SAUDI", "+966", 23.8859, 45.0792),
        CountryDialOption("BD", "BANGLADESH", "+880", 23.6850, 90.3563),
        CountryDialOption("DE", "GERMANY", "+49", 51.1657, 10.4515),
        CountryDialOption("SG", "SINGAPORE", "+65", 1.3521, 103.8198)
    )

    private val e164Regex = Regex("^\\+[1-9][0-9]{6,14}$")

    fun normalize(rawInput: String, defaultCountryCode: String = "+92"): Result<NormalizedPhone> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty phone number"))
        }

        val cleaned = buildString {
            trimmed.forEachIndexed { idx, ch ->
                when {
                    ch == '+' && idx == 0 -> append(ch)
                    ch.isDigit() -> append(ch)
                }
            }
        }

        val candidate = when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("00") && cleaned.length > 4 -> "+" + cleaned.drop(2)
            cleaned.startsWith("0") && cleaned.length > 4 -> {
                val dial = defaultCountryCode.trim().let { if (it.startsWith("+")) it else "+$it" }
                dial + cleaned.drop(1)
            }
            else -> {
                val dial = defaultCountryCode.trim().let { if (it.startsWith("+")) it else "+$it" }
                dial + cleaned
            }
        }

        if (!e164Regex.matches(candidate)) {
            return Result.failure(IllegalArgumentException("Malformed E.164 number: $candidate"))
        }

        val meta = inferApproxMeta(candidate)
        return Result.success(
            NormalizedPhone(
                e164 = candidate,
                e164NoPlus = candidate.removePrefix("+"),
                countryIso = meta.iso,
                countryName = meta.countryName,
                approxCarrier = meta.carrier,
                approxCircle = meta.circle,
                approxLat = meta.lat,
                approxLon = meta.lon
            )
        )
    }

    fun isValidE164(value: String): Boolean = e164Regex.matches(value.trim())

    private data class ApproxMeta(
        val iso: String,
        val countryName: String,
        val carrier: String,
        val circle: String,
        val lat: Double,
        val lon: Double
    )

    private fun inferApproxMeta(e164: String): ApproxMeta {
        val digits = e164.removePrefix("+")
        return when {
            digits.startsWith("92") -> {
                val prefix3 = digits.drop(2).take(3)
                val carrier = when (prefix3) {
                    in setOf("300", "301", "302", "303", "304", "305", "306", "307", "308", "309") -> "JAZZ (MOBILINK)"
                    in setOf("320", "321", "322", "323", "324", "325") -> "WARID / JAZZ"
                    in setOf("310", "311", "312", "313", "314", "315", "316", "317", "318") -> "ZONG (CMPak)"
                    in setOf("330", "331", "332", "333", "334", "335", "336", "337") -> "UFONE (PTML)"
                    in setOf("340", "341", "342", "343", "344", "345", "346", "347", "348", "349") -> "TELENOR PK"
                    "355" -> "SCO (SCOM)"
                    else -> "PAKISTAN TELECOM"
                }
                ApproxMeta("PK", "PAKISTAN", carrier, "PK NATIONAL CIRCLE", 30.3753, 69.3451)
            }
            digits.startsWith("91") -> ApproxMeta("IN", "INDIA", "IN MOBILE ALLOCATION", "IN TELECOM CIRCLE", 20.5937, 78.9629)
            digits.startsWith("1") -> ApproxMeta("US", "USA / CANADA", "NANP CARRIER", "NORTH AMERICA", 39.8283, -98.5795)
            digits.startsWith("44") -> ApproxMeta("GB", "UNITED KINGDOM", "UK OFCOM ALLOC", "UK NATIONAL", 55.3781, -3.4360)
            digits.startsWith("971") -> ApproxMeta("AE", "UAE", "ETISALAT / DU", "UAE NATIONAL", 23.4241, 53.8478)
            digits.startsWith("966") -> ApproxMeta("SA", "SAUDI ARABIA", "STC / MOBILY / ZAIN", "KSA NATIONAL", 23.8859, 45.0792)
            digits.startsWith("880") -> ApproxMeta("BD", "BANGLADESH", "GP / ROBI / BANGLALINK", "BD NATIONAL", 23.6850, 90.3563)
            digits.startsWith("49") -> ApproxMeta("DE", "GERMANY", "DE MOBILE ALLOC", "DE NATIONAL", 51.1657, 10.4515)
            digits.startsWith("65") -> ApproxMeta("SG", "SINGAPORE", "SINGTEL / STARHUB / M1", "SG NATIONAL", 1.3521, 103.8198)
            else -> ApproxMeta("INTL", "INTERNATIONAL", "ITU-T E.164 ALLOC", "GLOBAL", 20.0, 45.0)
        }
    }
}
