package com.containergate.ocr.ocr

object LicensePlateParser {

    private val TNKB_REGEX = Regex("""^([A-Z]{1,2})(\d{1,4})([A-Z]{1,3})$""")
    private val TAX_DATE_REGEX = Regex("""^\d{2}[.\-/]\d{2}$""")
    private val PURE_NUMBER_REGEX = Regex("""^\d{1,5}$""")

    private val IGNORED_BRAND_WORDS = setOf(
        "HINO", "ISUZU", "FUSO", "MITSUBISHI", "MERCEDES", "BENZ",
        "VOLVO", "SCANIA", "QUESTER", "GIGA", "RANGER", "DUTRO",
        "NISSAN", "TRUCKS", "TRUCK", "DIESEL", "TURBO", "EURO",
        "INDONESIA", "KORLANTAS", "POLRI", "EXP", "MAX", "TARE"
    )

    private val VALID_REGION_CODES = setOf(
        "A", "B", "D", "E", "F", "G", "H", "K", "L", "M", "N", "P", "R", "S", "T", "W", "Z",
        "AA", "AB", "AD", "AE", "AG", "BA", "BB", "BD", "BE", "BG", "BH", "BK", "BL", "BM", "BN", "BP",
        "CC", "CD", "DA", "DB", "DC", "DD", "DE", "DG", "DH", "DK", "DL", "DM", "DN", "DP", "DR", "DS", "DT", "DW",
        "EA", "EB", "ED", "KB", "KH", "KT", "KU", "PA", "PB"
    )

    fun parse(
        lines: List<OcrTextLine>,
        knownPlates: Set<String> = emptySet()
    ): LicensePlateOcrResult {
        if (lines.isEmpty()) return LicensePlateOcrResult()

        val mergedRows = ContainerIsoParser.mergeHorizontalRows(lines)
        val rawText = mergedRows.joinToString("\n")

        val candidates = mutableListOf<Pair<String, Int>>()

        // Evaluate merged rows first (most Indonesian plates sit on one horizontal row)
        for (row in mergedRows) {
            evaluateTextCandidate(row)?.let { candidates.add(it) }
        }

        // Evaluate individual lines as fallback
        for (line in lines) {
            evaluateTextCandidate(line.text)?.let { candidates.add(it) }
        }

        val rawBest = candidates.maxByOrNull { it.second }?.first ?: ""
        val adaptedBest = snapToKnownFleetPlate(rawBest, knownPlates)
        return LicensePlateOcrResult(
            licensePlate = adaptedBest,
            rawText = rawText
        )
    }

    /**
     * On-device fleet memory adaptation: if an OCR plate is within 1 visually confusable
     * character of a recurring verified truck plate at this gate, snap to the known plate.
     */
    fun snapToKnownFleetPlate(candidate: String, knownPlates: Set<String>): String {
        if (candidate.isBlank() || knownPlates.isEmpty()) return candidate
        if (candidate in knownPlates) return candidate

        var bestMatch: String? = null
        for (known in knownPlates) {
            if (known.length != candidate.length) continue
            var diffCount = 0
            var allConfusable = true
            for (i in candidate.indices) {
                if (candidate[i] != known[i]) {
                    diffCount++
                    if (diffCount > 1 || !areVisuallySimilar(candidate[i], known[i])) {
                        allConfusable = false
                        break
                    }
                }
            }
            if (diffCount == 1 && allConfusable) {
                if (bestMatch != null) return candidate // Ambiguous between 2 fleet trucks, keep OCR
                bestMatch = known
            }
        }
        return bestMatch ?: candidate
    }

    private fun areVisuallySimilar(a: Char, b: Char): Boolean {
        val pair = setOf(a, b)
        return pair in VISUALLY_SIMILAR_PAIRS
    }

    private val VISUALLY_SIMILAR_PAIRS = setOf(
        setOf('0', '8'), setOf('0', '6'), setOf('0', 'D'), setOf('0', 'O'),
        setOf('1', '7'), setOf('1', 'I'), setOf('1', 'L'),
        setOf('3', '8'), setOf('4', '9'), setOf('5', '6'), setOf('5', 'S'),
        setOf('6', '8'), setOf('8', 'B'), setOf('2', 'Z'),
        setOf('C', 'G'), setOf('U', 'V'), setOf('E', 'F'), setOf('P', 'R'),
        setOf('M', 'N'), setOf('K', 'X'), setOf('W', 'V')
    )

    fun evaluateTextCandidate(rawLine: String): Pair<String, Int>? {
        val cleanedTokens = rawLine.uppercase()
            .replace(Regex("""[^A-Z0-9.\-/\s]"""), " ")
            .trim()
            .split(Regex("""\s+"""))
            .filter { token ->
                token.isNotBlank() &&
                    !TAX_DATE_REGEX.matches(token) &&
                    token !in IGNORED_BRAND_WORDS
            }

        if (cleanedTokens.isEmpty()) return null

        // Try 3-token, 2-token, and single-token windows
        val windows = mutableListOf<String>()
        for (i in cleanedTokens.indices) {
            if (i + 2 < cleanedTokens.size) {
                windows.add("${cleanedTokens[i]} ${cleanedTokens[i + 1]} ${cleanedTokens[i + 2]}")
            }
            if (i + 1 < cleanedTokens.size) {
                windows.add("${cleanedTokens[i]} ${cleanedTokens[i + 1]}")
            }
            windows.add(cleanedTokens[i])
        }

        var bestMatch: Pair<String, Int>? = null
        for (window in windows) {
            if (PURE_NUMBER_REGEX.matches(window.replace(" ", ""))) continue
            val parsed = tryNormalizeTnkb(window) ?: continue
            val (region, number, suffix) = parsed
            val compactFormatted = "$region$number$suffix"
            val score = scorePlate(region, number, suffix)
            if (bestMatch == null || score > bestMatch.second) {
                bestMatch = compactFormatted to score
            }
        }
        return bestMatch
    }

    private fun tryNormalizeTnkb(window: String): Triple<String, String, String>? {
        val tokens = window.trim().split(Regex("""\s+"""))
        if (tokens.size == 3) {
            val region = tokens[0].map { toLetter(it) }.joinToString("")
            val number = tokens[1].map { toDigit(it) }.joinToString("")
            val suffix = tokens[2].map { toLetter(it) }.joinToString("")
            if (region.length in 1..2 && number.length in 1..4 && suffix.length in 1..3) {
                val formatted = "$region$number$suffix"
                if (TNKB_REGEX.matches(formatted)) return Triple(region, number, suffix)
            }
        }

        val compact = window.replace(Regex("""[^A-Z0-9]"""), "")
        if (compact.length !in 4..9) return null

        // Try splitting compact string into [region 1..2][number 1..4][suffix 1..3]
        for (rLen in listOf(2, 1)) {
            if (rLen >= compact.length) continue
            val regionRaw = compact.substring(0, rLen)
            val region = regionRaw.map { toLetter(it) }.joinToString("")
            if (!region.all { it in 'A'..'Z' }) continue
            if (region !in VALID_REGION_CODES) continue

            val rest = compact.substring(rLen)
            for (sLen in listOf(3, 2, 1)) {
                val nLen = rest.length - sLen
                if (nLen !in 1..4) continue
                val numRaw = rest.substring(0, nLen)
                val sufRaw = rest.substring(nLen)

                // Guard against turning pure-letter words like "HINO500" or brand words into plates
                val numDigitRatio = numRaw.count { it in '0'..'9' || it in setOf('O', 'I', 'L', 'S', 'B', 'Z') }
                if (numDigitRatio < nLen) continue

                val number = numRaw.map { toDigit(it) }.joinToString("")
                val suffix = sufRaw.map { toLetter(it) }.joinToString("")
                if (number.all { it in '0'..'9' } && suffix.all { it in 'A'..'Z' }) {
                    // Reject if suffix originally contained digits only unless plausible
                    if (sufRaw.all { it in '0'..'9' }) continue
                    val formatted = "$region$number$suffix"
                    if (TNKB_REGEX.matches(formatted)) return Triple(region, number, suffix)
                }
            }
        }
        return null
    }

    private fun scorePlate(region: String, number: String, suffix: String): Int {
        var score = 10
        if (region in VALID_REGION_CODES) score += 40
        if (number.length == 4) score += 20 else if (number.length == 3) score += 10
        if (suffix.length in 2..3) score += 15
        if (region in setOf("B", "L", "D", "F", "T", "A", "W", "N", "H")) score += 5
        return score
    }

    private fun toLetter(c: Char): Char = when (c) {
        '0' -> 'O'
        '1' -> 'I'
        '5' -> 'S'
        '8' -> 'B'
        else -> c
    }

    private fun toDigit(c: Char): Char = when (c) {
        'O', 'Q', 'D' -> '0'
        'I', 'L' -> '1'
        'S' -> '5'
        'B' -> '8'
        'Z' -> '2'
        'G' -> '6'
        else -> c
    }
}
