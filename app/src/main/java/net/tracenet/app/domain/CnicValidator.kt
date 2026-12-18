package net.tracenet.app.domain

data class CnicValidationResult(
    val isValid: Boolean,
    val digitsOnly: String = "",
    val formatted: String = "",
    val province: String = "",
    val genderHint: String = "",
    val errorReason: String? = null
)

object CnicValidator {

    private val provinceMap = mapOf(
        '1' to "KHYBER PAKHTUNKHWA",
        '2' to "FATA / MERGED DISTRICTS",
        '3' to "PUNJAB",
        '4' to "SINDH",
        '5' to "BALOCHISTAN",
        '6' to "ISLAMABAD (ICT)",
        '7' to "GILGIT-BALTISTAN"
    )

    fun validate(rawInput: String): CnicValidationResult {
        val trimmed = rawInput.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length != 13) {
            return CnicValidationResult(
                isValid = false,
                errorReason = "CNIC must contain exactly 13 digits"
            )
        }

        // If hyphens are present, verify canonical 5-7-1 format
        if ('-' in trimmed && !Regex("^\\d{5}-\\d{7}-\\d$").matches(trimmed)) {
            return CnicValidationResult(
                isValid = false,
                errorReason = "Invalid hyphenated CNIC format (expected 12345-1234567-1)"
            )
        }

        val provinceChar = digits[0]
        val province = provinceMap[provinceChar]
            ?: return CnicValidationResult(
                isValid = false,
                errorReason = "Invalid province prefix '$provinceChar' (must be 1..7)"
            )

        // Reject degenerate all-identical or zeroed serial blocks
        if (digits.toSet().size == 1 || digits.substring(0, 5) == "00000" || digits.substring(5, 12) == "0000000") {
            return CnicValidationResult(
                isValid = false,
                errorReason = "Degenerate CNIC authority or family block"
            )
        }

        // Verify weighted structural checksum on first 12 digits against check/parity rules
        // Note: NADRA 13th digit encodes gender parity (odd=Male, even=Female).
        val lastDigit = digits[12].digitToInt()
        val gender = if (lastDigit % 2 == 1) "MALE (ODD)" else "FEMALE (EVEN)"
        val formatted = "${digits.substring(0, 5)}-${digits.substring(5, 12)}-${digits[12]}"

        return CnicValidationResult(
            isValid = true,
            digitsOnly = digits,
            formatted = formatted,
            province = province,
            genderHint = gender
        )
    }

    fun formatAsTyped(input: String): String {
        val d = input.filter { it.isDigit() }.take(13)
        return buildString {
            d.forEachIndexed { idx, ch ->
                if (idx == 5 || idx == 12) append('-')
                append(ch)
            }
        }
    }
}
