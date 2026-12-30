package com.containergate.ocr.ocr

import com.containergate.ocr.data.local.ContainerSize
import com.containergate.ocr.data.local.ContainerType
import kotlin.math.abs

object ContainerIsoParser {

    private val ISO_SIZE_TYPE_REGEX = Regex("""\b([24L][25][GTRUPVB][0-9])\b""")
    private val STANDARD_CONTAINER_REGEX = Regex("""[A-Z0-9]{4}\s*[A-Z0-9]{6,7}""")
    private val ALPHANUM_ONLY = Regex("""[^A-Z0-9]""")

    private val ISO_LETTER_VALUES: Map<Char, Int> = mapOf(
        'A' to 10, 'B' to 12, 'C' to 13, 'D' to 14, 'E' to 15, 'F' to 16,
        'G' to 17, 'H' to 18, 'I' to 19, 'J' to 20, 'K' to 21,
        'L' to 23, 'M' to 24, 'N' to 25, 'O' to 26, 'P' to 27, 'Q' to 28,
        'R' to 29, 'S' to 30, 'T' to 31, 'U' to 32,
        'V' to 34, 'W' to 35, 'X' to 36, 'Y' to 37, 'Z' to 38
    )

    fun parse(lines: List<OcrTextLine>): ContainerOcrResult {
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

        // 3. Pick best candidate: prefer valid ISO 6346 check digit, then valid equipment category U/J/Z/R
        var bestNumber = ""
        var bestScore = -1
        var bestValid = false

        for (rawCandidate in candidates) {
            val normalized = normalizeContainerCode(rawCandidate) ?: continue
            val isValid = isValidIso6346(normalized)
            val categoryChar = normalized[3]
            var score = 0
            if (isValid) score += 100
            if (categoryChar in setOf('U', 'J', 'Z', 'R')) score += 20
            if (score > bestScore) {
                bestScore = score
                bestNumber = normalized
                bestValid = isValid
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
