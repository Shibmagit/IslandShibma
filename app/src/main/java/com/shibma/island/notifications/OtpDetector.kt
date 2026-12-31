package com.shibma.island.notifications

/**
 * Pure Kotlin OTP / 2FA code detector.
 * Requires clear verification context keywords and avoids matching years, prices,
 * dates, or long phone/account numbers.
 */
object OtpDetector {

    private val CONTEXT_KEYWORDS = Regex(
        """\b(otp|code|verification|verify|passcode|pin|one[- ]time|2fa|auth|login|security\s+code|confirm|secret)\b""",
        RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_PREFIX = Regex(
        """(₹|\$|€|£|inr|usd|rs\.?|order\s*#|ref\s*#?)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val CODE_CANDIDATE = Regex("""(?<![A-Za-z0-9/.\-+])(\d{4,8})(?!(?:[A-Za-z0-9/\-]|(?:\.\d)))""")
    private val HYPHENATED_CODE = Regex("""\b(\d{3})-(\d{3})\b""")
    private val YEAR_REGEX = Regex("""^(19|20)\d{2}$""")

    fun extractOtp(title: String?, body: String?): String? {
        val combined = listOfNotNull(title, body).joinToString(" ").trim()
        if (combined.length < 6) return null
        if (!CONTEXT_KEYWORDS.containsMatchIn(combined)) return null

        // Check hyphenated 6-digit codes first (e.g. 123-456)
        HYPHENATED_CODE.find(combined)?.let { m ->
            return m.groupValues[1] + m.groupValues[2]
        }

        val keywordPositions = CONTEXT_KEYWORDS.findAll(combined).map { it.range.first }.toList()
        var bestCode: String? = null
        var bestScore = Int.MIN_VALUE

        for (match in CODE_CANDIDATE.findAll(combined)) {
            val code = match.groupValues[1]
            val start = match.range.first

            // Filter likely currency amounts or order IDs immediately preceding
            val prefix = combined.substring((start - 10).coerceAtLeast(0), start)
            if (EXCLUDED_PREFIX.containsMatchIn(prefix)) continue

            // Filter plain 4-digit years unless adjacent to an explicit code keyword like "code: 2026"
            if (code.length == 4 && YEAR_REGEX.matches(code)) {
                val tightPrefix = combined.substring((start - 14).coerceAtLeast(0), start)
                if (!Regex("""(otp|code|pin|passcode)\s*(is|:|-)?\s*$""", RegexOption.IGNORE_CASE).containsMatchIn(tightPrefix)) {
                    continue
                }
            }

            // Score by proximity to keyword and typical OTP length (6 digits preferred)
            val minDist = keywordPositions.minOf { kotlin.math.abs(it - start) }
            val lengthBonus = when (code.length) {
                6 -> 40
                4 -> 25
                5, 7, 8 -> 20
                else -> 0
            }
            val score = lengthBonus - minDist
            if (score > bestScore) {
                bestScore = score
                bestCode = code
            }
        }

        return bestCode
    }
}
