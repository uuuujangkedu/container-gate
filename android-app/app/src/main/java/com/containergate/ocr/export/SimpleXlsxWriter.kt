package com.containergate.ocr.export

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class XlsxSheetData(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val columnWidths: List<Double> = emptyList()
)

/**
 * Lightweight, zero-dependency OOXML (.xlsx) workbook writer using standard Java ZipOutputStream.
 * Produces standard Excel workbooks with bold headers and custom column widths.
 */
object SimpleXlsxWriter {

    fun writeWorkbook(outputFile: File, sheets: List<XlsxSheetData>) {
        require(sheets.isNotEmpty()) { "At least one sheet is required" }
        outputFile.parentFile?.mkdirs()

        val safeSheets = sheets.mapIndexed { idx, s ->
            val cleanName = s.name
                .replace(Regex("""[:\\/?*\[\]]"""), " ")
                .trim()
                .take(31)
                .ifBlank { "Sheet${idx + 1}" }
            s.copy(name = cleanName)
        }

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            putTextEntry(zos, "[Content_Types].xml", buildContentTypesXml(safeSheets.size))
            putTextEntry(zos, "_rels/.rels", buildRootRelsXml())
            putTextEntry(zos, "xl/workbook.xml", buildWorkbookXml(safeSheets))
            putTextEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(safeSheets.size))
            putTextEntry(zos, "xl/styles.xml", buildStylesXml())
            safeSheets.forEachIndexed { idx, sheet ->
                putTextEntry(zos, "xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(sheet))
            }
        }
    }

    private fun putTextEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("</Types>")
        return sb.toString()
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            "</Relationships>"

    private fun buildWorkbookXml(sheets: List<XlsxSheetData>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("<sheets>")
        sheets.forEachIndexed { idx, s ->
            val n = idx + 1
            sb.append("""<sheet name="${xmlEscape(s.name)}" sheetId="$n" r:id="rId$n"/>""")
        }
        sb.append("</sheets></workbook>")
        return sb.toString()
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        sb.append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun buildStylesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF0F2942"/><bgColor indexed="64"/></patternFill></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="2">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>""" +
            """</cellXfs></styleSheet>"""

    private fun buildSheetXml(sheet: XlsxSheetData): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")

        if (sheet.columnWidths.isNotEmpty()) {
            sb.append("<cols>")
            sheet.columnWidths.forEachIndexed { idx, width ->
                val col = idx + 1
                sb.append("""<col min="$col" max="$col" width="$width" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }

        sb.append("<sheetData>")
        // Header row (style s="1" = bold white on Harbor Navy)
        sb.append("""<row r="1">""")
        sheet.headers.forEachIndexed { colIdx, text ->
            val ref = "${colLetter(colIdx)}1"
            sb.append("""<c r="$ref" t="inlineStr" s="1"><is><t>${xmlEscape(text)}</t></is></c>""")
        }
        sb.append("</row>")

        // Data rows
        sheet.rows.forEachIndexed { rowIdx, row ->
            val excelRow = rowIdx + 2
            sb.append("""<row r="$excelRow">""")
            row.forEachIndexed { colIdx, value ->
                val ref = "${colLetter(colIdx)}$excelRow"
                val num = value.toLongOrNull()
                if (num != null && !value.startsWith("0") && value.length <= 10) {
                    sb.append("""<c r="$ref"><v>$num</v></c>""")
                } else {
                    sb.append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(value)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }

        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun colLetter(zeroBasedIndex: Int): String {
        var n = zeroBasedIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun xmlEscape(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
