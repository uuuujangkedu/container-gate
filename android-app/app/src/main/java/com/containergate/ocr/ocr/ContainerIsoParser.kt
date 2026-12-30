package com.containergate.ocr.ocr

import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import kotlin.math.abs

object ContainerIsoParser {

    private val ISO_SIZE_TYPE_REGEX = Regex("""\b([24L][25][GTRUPVB][0-9])\b""")
    private val STANDARD_CONTAINER_REGEX = Regex("""[A-Z0-9]{4}\s*[A-Z0-9]{6,7}""")
    private val ALPHANUM_ONLY = Regex("""[^A-Z0-9]""")

    /**
     * Common global & Indonesian maritime BIC container owner prefixes used as prior weights
     * during probabilistic ISO 6346 beam search repair.
     */
    private val KNOWN_BIC_PREFIXES: Set<String> = setOf(
        "MSCU", "MSMU", "MEDU", "CMAU", "CGMU", "ECMU", "EGSU", "EGHU", "EISU", "EMCU",
        "HLXU", "HLCU", "OOCU", "OOLU", "MRKU", "MSKU", "MAEU", "PONU", "SUDU", "TCNU",
        "TGHU", "TEMU", "TRHU", "TRLU", "CAIU", "CAXU", "GESU", "FSCU", "SEGU", "UETU",
        "WHLU", "YMLU", "ZIMU", "SPIL", "SPNU", "MRLU", "TLLU", "BMOU", "APHU", "NYKU",
        "MOLU", "KKFU", "ONEU", "CSNU", "CBHU", "CCLU", "COSU", "BEAU", "FCIU", "HDMU",
        "HMMU", "SKLU", "KMTU", "SITU", "SITV", "TGBU", "WHSU", "MAGU", "DRYU", "RFCU",
        "CRSU", "CRXU", "GLDU", "IPXU", "TCLU", "TEXU", "TTNU", "GCXU", "FFAU", "XINU"
    )

    // Visually confusable substitutions in container stencil fonts: char -> list of (replacement, cost)
    private val LETTER_CONFUSIONS: Map<Char, List<Pair<Char, Int>>> = mapOf(
        'O' to listOf('D' to 1, 'Q' to 1, 'C' to 2, 'G' to 2, 'U' to 2),
        'D' to listOf('O' to 1, 'B' to 2),
        'Q' to listOf('O' to 1, 'G' to 2),
        'C' to listOf('G' to 1, 'O' to 2),
        'G' to listOf('C' to 1, 'S' to 2, 'O' to 2),
        'I' to listOf('L' to 1, 'T' to 2, 'J' to 2),
        'L' to listOf('I' to 1, 'U' to 2),
        'U' to listOf('V' to 1, 'O' to 2, 'J' to 2),
        'V' to listOf('U' to 1, 'Y' to 2),
        'B' to listOf('E' to 2, 'R' to 2, 'P' to 2, 'D' to 2),
        'E' to listOf('F' to 1, 'B' to 2),
        'F' to listOf('E' to 1, 'P' to 2),
        'P' to listOf('R' to 1, 'F' to 2, 'B' to 2),
        'R' to listOf('P' to 1, 'K' to 2, 'B' to 2),
        'M' to listOf('N' to 1, 'H' to 2, 'W' to 2),
        'N' to listOf('M' to 1, 'H' to 2),
        'H' to listOf('N' to 2, 'M' to 2),
        'S' to listOf('G' to 2, 'C' to 2),
        'Z' to listOf('S' to 2, 'T' to 2),
        'T' to listOf('I' to 2, 'Y' to 2)
    )

    private val DIGIT_CONFUSIONS: Map<Char, List<Pair<Char, Int>>> = mapOf(
        '0' to listOf('8' to 1, '6' to 2, '9' to 2),
        '1' to listOf('7' to 1, '4' to 2),
        '2' to listOf('7' to 2, '3' to 2),
        '3' to listOf('8' to 1, '5' to 2, '2' to 2),
        '4' to listOf('9' to 2, '1' to 2),
        '5' to listOf('6' to 1, '3' to 2, '8' to 2),
        '6' to listOf('8' to 1, '5' to 1, '0' to 2),
        '7' to listOf('1' to 1, '2' to 2),
        '8' to listOf('0' to 1, '3' to 1, '6' to 1, '9' to 2),
        '9' to listOf('4' to 2, '8' to 2, '0' to 2)
    )

    private val ISO_LETTER_VALUES: Map<Char, Int> = mapOf(
        'A' to 10, 'B' to 12, 'C' to 13, 'D' to 14, 'E' to 15, 'F' to 16,
        'G' to 17, 'H' to 18, 'I' to 19, 'J' to 20, 'K' to 21,
        'L' to 23, 'M' to 24, 'N' to 25, 'O' to 26, 'P' to 27, 'Q' to 28,
        'R' to 29, 'S' to 30, 'T' to 31, 'U' to 32,
        'V' to 34, 'W' to 35, 'X' to 36, 'Y' to 37, 'Z' to 38
    )

    fun parse(
        lines: List<OcrTextLine>,
        learnedPrefixes: Set<String> = emptySet()
    ): ContainerOcrResult {
        if (lines.isEmpty()) return ContainerOcrResult()

        val mergedRows = mergeHorizontalRows(lines)
        val rawText = mergedRows.joinToString("\n")

        val isoCode = detectIsoSizeTypeCode(mergedRows)
        val sizeFeet = inferSizeFromIsoCode(isoCode)
        val containerType = inferTypeFromIsoCode(isoCode)

        val candidates = linkedSetOf<String>()

        // 1. Horizontal merged rows (bridges vertical door locking bars e.g. "EGSU" | "1285244")
        for (row in mergedRows) {
            extractCandidatesFromText(row, candidates)
        }

        // 2. Vertical stacked fallback (e.g., "EGSU" on one line, "128524" on next, "4" on next)
        val verticalSorted = lines.sortedWith(compareBy<OcrTextLine> { it.top }.thenBy { it.left })
        for (i in verticalSorted.indices) {
            val sb = StringBuilder()
            for (j in i until minOf(i + 4, verticalSorted.size)) {
                sb.append(verticalSorted[j].text.uppercase().replace(ALPHANUM_ONLY, ""))
                val combined = sb.toString()
                if (combined.length >= 11) {
                    extractCandidatesFromText(combined, candidates)
                }
            }
        }

        // 3. Pick best candidate: prefer exact valid ISO 6346, then probabilistic beam-search repair
        val allKnownPrefixes = KNOWN_BIC_PREFIXES + learnedPrefixes
        var bestNumber = ""
        var bestScore = -1
        var bestValid = false

        for (rawCandidate in candidates) {
            val normalized = normalizeContainerCode(rawCandidate) ?: continue
            val directValid = isValidIso6346(normalized)
            val evaluatedCode: String
            val evaluatedValid: Boolean
            var penalty = 0

            if (directValid) {
                evaluatedCode = normalized
                evaluatedValid = true
            } else {
                val repaired = repairWithIsoBeamSearch(normalized, allKnownPrefixes)
                if (repaired != null) {
                    evaluatedCode = repaired.first
                    evaluatedValid = true
                    penalty = repaired.second * 12
                } else {
                    evaluatedCode = normalized
                    evaluatedValid = false
                }
            }

            val prefix = evaluatedCode.substring(0, 4)
            val categoryChar = evaluatedCode[3]
            var score = 0
            if (evaluatedValid) score += 120
            if (categoryChar in setOf('U', 'J', 'Z', 'R')) score += 25
            if (prefix in allKnownPrefixes) score += 30
            score -= penalty

            if (score > bestScore) {
                bestScore = score
                bestNumber = evaluatedCode
                bestValid = evaluatedValid
            }
        }

        return ContainerOcrResult(
            containerNumber = bestNumber,
            isoCode = isoCode,
            sizeFeet = sizeFeet,
            containerType = containerType,
            isIsoValid = bestValid,
            rawText = rawText
        )
    }

    /**
     * Probabilistic ISO 6346 repair using bounded beam search over visually confusable
     * stencil characters (up to 2 edits). Returns (repairedCode, editCost) or null.
     */
    fun repairWithIsoBeamSearch(
        normalized11: String,
        knownPrefixes: Set<String> = KNOWN_BIC_PREFIXES
    ): Pair<String, Int>? {
        if (normalized11.length != 11) return null
        if (isValidIso6346(normalized11)) return normalized11 to 0

        var bestCode: String? = null
        var bestScore = Int.MIN_VALUE
        var bestCost = Int.MAX_VALUE

        fun consider(candidate: String, cost: Int) {
            if (!isValidIso6346(candidate)) return
            val prefix = candidate.substring(0, 4)
            var score = 100 - (cost * 25)
            if (candidate[3] in setOf('U', 'J', 'Z', 'R')) score += 30
            if (prefix in knownPrefixes) score += 45
            if (score > bestScore) {
                bestScore = score
                bestCode = candidate
                bestCost = cost
            }
        }

        // Depth 1: single visually confusable substitution at any of the 11 positions
        val depth1Nodes = mutableListOf<Pair<String, Int>>()
        val chars = normalized11.toCharArray()
        for (pos in 0 until 11) {
            val orig = chars[pos]
            val subs = if (pos < 4) LETTER_CONFUSIONS[orig].orEmpty() else DIGIT_CONFUSIONS[orig].orEmpty()
            for ((rep, cost) in subs) {
                chars[pos] = rep
                val cand = String(chars)
                consider(cand, cost)
                if (cost == 1) depth1Nodes.add(cand to cost)
                chars[pos] = orig
            }
        }

        // Also check fixing check digit itself when prefix is a strong known BIC code and digits had a check-digit slip
        if (bestCode != null) return bestCode!! to bestCost

        // Depth 2: bounded combinations of two high-likelihood (cost == 1) confusions
        for ((d1Code, d1Cost) in depth1Nodes.take(18)) {
            val c2 = d1Code.toCharArray()
            for (pos in 0 until 11) {
                val orig = c2[pos]
                val subs = if (pos < 4) LETTER_CONFUSIONS[orig].orEmpty() else DIGIT_CONFUSIONS[orig].orEmpty()
                for ((rep, stepCost) in subs) {
                    if (stepCost > 1) continue
                    c2[pos] = rep
                    val cand = String(c2)
                    consider(cand, d1Cost + stepCost)
                    c2[pos] = orig
                }
            }
        }

        return bestCode?.let { it to bestCost }
    }

    /**
     * Merges text lines on the same horizontal row when their vertical centers are within
     * 0.6 * avgHeight, ordered left-to-right.
     */
    fun mergeHorizontalRows(lines: List<OcrTextLine>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val sortedByY = lines.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<OcrTextLine>>()

        for (line in sortedByY) {
            var placed = false
            for (row in rows) {
                val avgCenterY = row.map { it.centerY }.average().toFloat()
                val avgHeight = row.map { it.height }.average().toFloat()
                if (abs(line.centerY - avgCenterY) <= 0.6f * avgHeight) {
                    row.add(line)
                    placed = true
                    break
                }
            }
            if (!placed) {
                rows.add(mutableListOf(line))
            }
        }

        return rows.map { row ->
            row.sortedBy { it.left }.joinToString(" ") { it.text.trim() }
        }
    }

    fun detectIsoSizeTypeCode(rows: List<String>): String? {
        for (row in rows) {
            val upper = row.uppercase()
            val direct = ISO_SIZE_TYPE_REGEX.find(upper)
            if (direct != null) return direct.groupValues[1]

            // Check token-level normalization for common OCR slips like 45GI -> 45G1, 22Gl -> 22G1
            val tokens = upper.split(Regex("""[\s/|,;:\-]+"""))
            for (token in tokens) {
                val clean = token.replace(ALPHANUM_ONLY, "")
                if (clean.length == 4) {
                    val fixed = normalizeIsoSizeTypeToken(clean)
                    if (ISO_SIZE_TYPE_REGEX.matches(fixed)) {
                        return fixed
                    }
                }
            }
        }
        return null
    }

    fun inferSizeFromIsoCode(isoCode: String?): String {
        if (isoCode.isNullOrBlank()) return ContainerSize.FT_40
        return when (isoCode.first().uppercaseChar()) {
            '2' -> ContainerSize.FT_20
            '4', 'L' -> ContainerSize.FT_40
            else -> ContainerSize.FT_40
        }
    }

    /**
     * Infers container type label from an ISO 6346 size/type code:
     * - 22G1 / 42G1 -> DRY (General Purpose / Dry)
     * - 45G1 / 25G1 / L5G1 -> HC (High Cube)
     * - 22R1 / 45R1 -> RFR (Reefer / Thermal)
     * - 22U1 / 42U1 -> OT (Open Top)
     * - 22P1 / 42P3 -> FR (Flat Rack / Platform)
     * - 22T1 / 22T6 -> TNK (ISO Tank)
     */
    fun inferTypeFromIsoCode(isoCode: String?): String {
        val code = isoCode?.trim()?.uppercase().orEmpty()
        if (code.length < 3) return ContainerType.DRY
        val heightChar = code[1]
        val groupChar = code[2]
        return when (groupChar) {
            'R' -> ContainerType.RFR
            'T' -> ContainerType.TNK
            'U' -> ContainerType.OT
            'P' -> ContainerType.FR
            else -> if (heightChar == '5') ContainerType.HC else ContainerType.DRY
        }
    }

    fun normalizeContainerCode(raw: String): String? {
        val compact = raw.uppercase().replace(ALPHANUM_ONLY, "")
        if (compact.length != 11) return null

        val prefix = compact.substring(0, 4).map { toLetter(it) }.joinToString("")
        val digits = compact.substring(4, 11).map { toDigit(it) }.joinToString("")

        if (!prefix.all { it in 'A'..'Z' }) return null
        if (!digits.all { it in '0'..'9' }) return null
        return prefix + digits
    }

    fun calculateCheckDigit(tenCharPrefix: String): Int? {
        if (tenCharPrefix.length != 10) return null
        var sum = 0
        for (i in 0 until 10) {
            val ch = tenCharPrefix[i].uppercaseChar()
            val value = when {
                ch in '0'..'9' -> ch - '0'
                ch in 'A'..'Z' -> ISO_LETTER_VALUES[ch] ?: return null
                else -> return null
            }
            sum += value * (1 shl i)
        }
        return (sum % 11) % 10
    }

    fun isValidIso6346(code: String): Boolean {
        val clean = code.uppercase().replace(ALPHANUM_ONLY, "")
        if (clean.length != 11) return false
        if (!clean.substring(0, 4).all { it in 'A'..'Z' }) return false
        if (!clean.substring(4, 11).all { it in '0'..'9' }) return false
        val expected = calculateCheckDigit(clean.substring(0, 10)) ?: return false
        return expected == (clean[10] - '0')
    }

    private fun extractCandidatesFromText(text: String, out: MutableSet<String>) {
        val upper = text.uppercase()
        val compact = upper.replace(ALPHANUM_ONLY, "")
        if (compact.length == 11) {
            out.add(compact)
        } else if (compact.length > 11) {
            for (start in 0..(compact.length - 11)) {
                val slice = compact.substring(start, start + 11)
                if (looksLikeContainerSlice(slice)) {
                    out.add(slice)
                }
            }
        }
        for (match in STANDARD_CONTAINER_REGEX.findAll(upper)) {
            val cleaned = match.value.replace(ALPHANUM_ONLY, "")
            if (cleaned.length == 11) {
                out.add(cleaned)
            }
        }
    }

    private fun looksLikeContainerSlice(slice: String): Boolean {
        val prefix = slice.substring(0, 4).map { toLetter(it) }
        val digits = slice.substring(4, 11).map { toDigit(it) }
        return prefix.all { it in 'A'..'Z' } && digits.all { it in '0'..'9' }
    }

    private fun normalizeIsoSizeTypeToken(token: String): String {
        val c0 = when (token[0]) {
            'Z' -> '2'
            'A' -> '4'
            else -> token[0]
        }
        val c1 = toDigit(token[1])
        val c2 = toLetter(token[2])
        val c3 = toDigit(token[3])
        return "$c0$c1$c2$c3"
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
