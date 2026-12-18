package net.tracenet.app.domain

import net.tracenet.app.data.db.FootprintEntity
import kotlin.math.roundToInt

data class FootprintScoreResult(
    val score: Int,
    val foundCount: Int,
    val totalChecked: Int,
    val nameConsistency: Float,
    val verdict: String
)

object FootprintScorer {

    /**
     * Computes FOOTPRINT SCORE 0–100 from:
     * platforms found × confidence × name-consistency.
     */
    fun compute(items: List<FootprintEntity>): FootprintScoreResult {
        if (items.isEmpty()) {
            return FootprintScoreResult(0, 0, 0, 0f, "NO TELEMETRY")
        }

        val foundItems = items.filter { it.status == "FOUND" }
        if (foundItems.isEmpty()) {
            return FootprintScoreResult(0, 0, items.size, 0f, "ZERO PUBLIC SURFACE")
        }

        val names = foundItems
            .map { it.displayValue.trim().lowercase() }
            .filter { it.isNotBlank() && it != "registered" && it != "true" }

        val nameConsistency = if (names.size <= 1) {
            1.0f
        } else {
            val freq = names.groupingBy { normalizeName(it) }.eachCount()
            val maxFreq = freq.values.maxOrNull() ?: 1
            (maxFreq.toFloat() / names.size.toFloat()).coerceIn(0.4f, 1.0f)
        }

        val sumConfidence = foundItems.sumOf { it.confidence.toDouble() }.toFloat()
        // Normalize against a realistic 8-platform strong footprint saturation point
        val coverageFactor = (sumConfidence / 6.0f).coerceIn(0f, 1f)
        val rawScore = (coverageFactor * nameConsistency * 100f).roundToInt().coerceIn(0, 100)

        val verdict = when {
            rawScore >= 80 -> "CRITICAL IDENTITY EXPOSURE"
            rawScore >= 55 -> "HIGH DIGITAL FOOTPRINT"
            rawScore >= 30 -> "MODERATE FOOTPRINT"
            rawScore >= 10 -> "LOW SURFACE PRESENCE"
            else -> "MINIMAL FOOTPRINT"
        }

        return FootprintScoreResult(
            score = rawScore,
            foundCount = foundItems.size,
            totalChecked = items.size,
            nameConsistency = nameConsistency,
            verdict = verdict
        )
    }

    private fun normalizeName(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9 ]"), "")
            .trim()
            .split(Regex("\\s+"))
            .sorted()
            .joinToString(" ")
    }
}
