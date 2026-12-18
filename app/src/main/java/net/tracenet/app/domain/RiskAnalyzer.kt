package net.tracenet.app.domain

import net.tracenet.app.data.db.CnicEntity
import net.tracenet.app.data.db.FootprintEntity
import net.tracenet.app.data.db.IpIntelEntity
import net.tracenet.app.data.db.LookupEntity
import net.tracenet.app.data.db.WaProfileEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RiskLevel { LOW, MEDIUM, ELEVATED, HIGH }

data class RiskAssessment(
    val score: Int,
    val level: RiskLevel,
    val signals: List<String>,
    val summary: String
)

object RiskAnalyzer {

    fun evaluate(
        lookup: LookupEntity?,
        footprints: List<FootprintEntity> = emptyList(),
        ipIntel: IpIntelEntity? = null,
        cnic: CnicEntity? = null
    ): RiskAssessment {
        var score = 18
        val signals = mutableListOf<String>()

        if (lookup != null) {
            val lineUpper = lookup.lineType.uppercase()
            if (lineUpper.contains("VOIP") || lineUpper.contains("VIRTUAL") || lineUpper.contains("DISPOSABLE")) {
                score += 28
                signals += "VOIP / VIRTUAL CARRIER ALLOCATION (+28)"
            } else {
                signals += "STANDARD TELECOM LINE (${lookup.lineType.uppercase()})"
            }

            if (lookup.ported) {
                score += 12
                signals += "MNP NUMBER PORTED FLAG ACTIVE (+12)"
            }
            if (lookup.roaming) {
                score += 10
                signals += "INTERNATIONAL ROAMING DETECTED (+10)"
            }
            if (!lookup.isExact) {
                score += 6
                signals += "APPROXIMATE HLR PREFIX RESOLUTION (+6)"
            } else {
                score -= 6
                signals += "LIVE HLR CARRIER TELEMETRY VERIFIED (-6)"
            }
        }

        if (footprints.isNotEmpty()) {
            val found = footprints.filter { it.status.equals("FOUND", ignoreCase = true) }
            val distinctNames = found.mapNotNull {
                it.displayValue.trim().takeIf { v -> v.isNotBlank() }?.lowercase()
            }.distinct()

            if (distinctNames.size > 1) {
                score += 16
                signals += "IDENTITY ALIAS DIVERGENCE ACROSS PLATFORMS (+16)"
            }
            if (found.size >= 3) {
                score -= 10
                signals += "STRONG MULTI-PLATFORM PRESENCE (${found.size} HITS, -10)"
            } else if (found.isEmpty()) {
                score += 12
                signals += "ZERO DIGITAL FOOTPRINT / LOW-HISTORY LINE (+12)"
            }
        }

        if (ipIntel != null) {
            if (ipIntel.isHostingOrVpn) {
                score += 24
                signals += "HOSTING / VPN / PROXY ASN DETECTED (${ipIntel.asn}, +24)"
            }
            if (ipIntel.isCgnat) {
                score += 10
                signals += "CARRIER-GRADE NAT IP SPACE (+10)"
            }
        }

        if (cnic != null && (cnic.unverified || cnic.confidence < 0.5f)) {
            score += 14
            signals += "UNVERIFIED CROWDSOURCED CNIC LINK (+14)"
        }

        val clamped = score.coerceIn(0, 100)
        val level = when {
            clamped >= 75 -> RiskLevel.HIGH
            clamped >= 50 -> RiskLevel.ELEVATED
            clamped >= 25 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        val summary = when (level) {
            RiskLevel.LOW -> "LOW ANOMALY — CONSISTENT TELECOM & FOOTPRINT PROFILE"
            RiskLevel.MEDIUM -> "MODERATE VARIANCE — MONITOR APPROXIMATE / PORTED SIGNALS"
            RiskLevel.ELEVATED -> "ELEVATED RISK — REVIEW ALIAS OR ROUTING FLAGS"
            RiskLevel.HIGH -> "HIGH RISK — VOIP/VPN/UNVERIFIED ANOMALIES PRESENT"
        }

        return RiskAssessment(
            score = clamped,
            level = level,
            signals = signals,
            summary = summary
        )
    }
}

object DossierFormatter {

    fun formatPhoneDossier(
        lookup: LookupEntity,
        wa: WaProfileEntity?,
        risk: RiskAssessment
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        val ts = fmt.format(Date(lookup.createdAt))
        return buildString {
            appendLine("==========================================")
            appendLine("TRACENET INTELLIGENCE DOSSIER")
            appendLine("==========================================")
            appendLine("TARGET MSISDN : ${lookup.e164}")
            appendLine("COUNTRY ISO   : ${lookup.countryIso}")
            appendLine("CARRIER       : ${lookup.carrier}")
            appendLine("CIRCLE/REGION : ${lookup.circle}")
            appendLine("LINE TYPE     : ${lookup.lineType}")
            appendLine("PORTED/ROAM   : PORTED=${lookup.ported} // ROAMING=${lookup.roaming}")
            appendLine("COORDINATES   : ${String.format(Locale.US, "%.4f, %.4f", lookup.latitude, lookup.longitude)}")
            appendLine("RESOLUTION    : ${if (lookup.isExact) "EXACT (${lookup.sourceLabel})" else "APPROX (${lookup.sourceLabel})"}")
            appendLine("FOOTPRINT     : ${lookup.footprintScore}/100")
            if (wa != null) {
                appendLine("WHATSAPP      : ${wa.status} // EXISTS=${wa.exists} // NAME=${wa.displayName.ifBlank { "HIDDEN" }}")
            }
            appendLine("RISK INDEX    : ${risk.score}/100 [${risk.level.name}]")
            risk.signals.forEach { sig ->
                appendLine("  - $sig")
            }
            appendLine("TIMESTAMP     : $ts")
            appendLine("==========================================")
        }
    }

    fun formatCompactQrPayload(lookup: LookupEntity, risk: RiskAssessment): String {
        return "TRACENET|${lookup.e164}|${lookup.carrier}|${lookup.countryIso}|FP:${lookup.footprintScore}|RISK:${risk.score}-${risk.level.name}"
    }
}
