package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Minimal, dependency-free OOXML reader for the first worksheet.
 *
 * Security: input and decompressed sizes, entry count and row count are capped; DTD/entity
 * declarations are rejected; macros and external links are never executed or resolved.
 */
class XlsxImporter : ScheduleImporter {
    override val format: ImportFormat = ImportFormat.XLSX

    override fun parse(bytes: ByteArray, context: ImportContext): ImportParseResult {
        if (bytes.size > ImportLimits.XLSX_MAX_BYTES) {
            return fatalResult(format, IssueCode.IMPORT_TOO_LARGE, (ImportLimits.XLSX_MAX_BYTES / 1024).toString())
        }
        if (bytes.isEmpty()) return fatalResult(format, IssueCode.IMPORT_EMPTY_FILE)
        return try {
            parseInternal(bytes, context)
        } catch (_: XlsxTooLargeException) {
            fatalResult(format, IssueCode.IMPORT_XLSX_TOO_LARGE)
        } catch (_: XlsxTooManyRowsException) {
            fatalResult(format, IssueCode.IMPORT_TOO_MANY_ROWS)
        } catch (_: Exception) {
            fatalResult(format, IssueCode.IMPORT_XLSX_INVALID)
        }
    }

    private fun parseInternal(bytes: ByteArray, context: ImportContext): ImportParseResult {
        val entries = readZipEntries(bytes)
        if (entries.isEmpty()) return fatalResult(format, IssueCode.IMPORT_XLSX_INVALID)

        val workbookBytes = entries["xl/workbook.xml"]
        val workbook = workbookBytes?.let { parseXml(it) }
        val sheetPath = findFirstSheetPath(entries, workbook)
        if (sheetPath == null || sheetPath !in entries) {
            return fatalResult(format, IssueCode.IMPORT_XLSX_NO_SHEET)
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val sheet = parseXml(entries.getValue(sheetPath))
        val rowNodes = sheet.getElementsByTagName("row")
        if (rowNodes.length > ImportLimits.MAX_ROWS + 2) throw XlsxTooManyRowsException()

        val rows = mutableListOf<TabularRow>()
        for (i in 0 until rowNodes.length) {
            val row = rowNodes.item(i) as? Element ?: continue
            val rowNumber = row.getAttribute("r").toIntOrNull() ?: (i + 1)
            val cells = mutableListOf<String>()
            var nextColumn = 0
            val cellNodes = row.getElementsByTagName("c")
            for (j in 0 until cellNodes.length) {
                val cell = cellNodes.item(j) as? Element ?: continue
                val column = columnIndex(cell.getAttribute("r")) ?: nextColumn
                while (cells.size <= column) cells.add("")
                cells[column] = cellText(cell, sharedStrings).trim()
                nextColumn = column + 1
            }
            if (cells.isNotEmpty()) rows.add(TabularRow(rowNumber, cells))
        }
        return TabularScheduleParser.parse(rows, context, format)
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val wanted: (String) -> Boolean = { name ->
            name == "xl/workbook.xml" ||
                name == "xl/_rels/workbook.xml.rels" ||
                name == "xl/sharedStrings.xml" ||
                (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
        }
        val entries = mutableMapOf<String, ByteArray>()
        var entryCount = 0
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > ImportLimits.MAX_ZIP_ENTRIES) throw XlsxTooLargeException()
                val name = entry.name.replace('\\', '/').removePrefix("/")
                val keep = wanted(name)
                val out = if (keep) ByteArrayOutputStream() else null
                val buffer = ByteArray(16 * 1024)
                var entryBytes = 0
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    entryBytes += read
                    total += read
                    if (entryBytes > ImportLimits.MAX_ZIP_ENTRY_BYTES || total > ImportLimits.MAX_ZIP_TOTAL_BYTES) {
                        throw XlsxTooLargeException()
                    }
                    out?.write(buffer, 0, read)
                }
                if (out != null) entries[name] = out.toByteArray()
            }
        }
        return entries
    }

    private fun findFirstSheetPath(entries: Map<String, ByteArray>, workbook: Document?): String? {
        if (workbook != null) {
            val sheets = workbook.getElementsByTagName("sheet")
            for (i in 0 until sheets.length) {
                val sheet = sheets.item(i) as? Element ?: continue
                val relId = sheet.getAttribute("r:id").takeIf { it.isNotBlank() } ?: continue
                val relsBytes = entries["xl/_rels/workbook.xml.rels"] ?: break
                val rels = parseXml(relsBytes).getElementsByTagName("Relationship")
                for (j in 0 until rels.length) {
                    val rel = rels.item(j) as? Element ?: continue
                    if (rel.getAttribute("Id") == relId) {
                        val path = resolveTarget(rel.getAttribute("Target"))
                        if (path in entries) return path
                    }
                }
            }
        }
        return entries.keys
            .filter { Regex("^xl/worksheets/sheet\\d+\\.xml$").matches(it) }
            .minByOrNull { it.length }
    }

    private fun resolveTarget(target: String): String {
        if (target.isBlank()) return ""
        if (target.startsWith("/")) return target.trimStart('/')
        val parts = ("xl/$target").split('/')
        val stack = mutableListOf<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else -> stack.add(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = parseXml(bytes)
        val items = doc.getElementsByTagName("si")
        val result = ArrayList<String>(items.length)
        for (i in 0 until items.length) {
            val si = items.item(i) as? Element ?: continue
            val texts = si.getElementsByTagName("t")
            val builder = StringBuilder()
            for (j in 0 until texts.length) builder.append(texts.item(j).textContent ?: "")
            result.add(builder.toString())
        }
        return result
    }

    private fun cellText(cell: Element, sharedStrings: List<String>): String {
        return when (cell.getAttribute("t")) {
            "s" -> firstText(cell, "v").toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
            "inlineStr" -> {
                val texts = cell.getElementsByTagName("t")
                buildString {
                    for (i in 0 until texts.length) append(texts.item(i).textContent ?: "")
                }
            }
            "b" -> when (firstText(cell, "v")) {
                "1" -> "TRUE"
                "0" -> "FALSE"
                else -> firstText(cell, "v")
            }
            else -> firstText(cell, "v")
        }
    }

    private fun firstText(parent: Element, tag: String): String =
        (parent.getElementsByTagName(tag).item(0) as? Element)?.textContent ?: ""

    private fun columnIndex(reference: String): Int? {
        if (reference.isBlank()) return null
        var column = 0
        var found = false
        for (ch in reference) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                found = true
                column = column * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return if (found) column - 1 else null
    }

    private fun parseXml(bytes: ByteArray): Document {
        val text = String(bytes, Charsets.ISO_8859_1)
        if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) {
            throw IllegalArgumentException("DTD is not allowed in XLSX parts")
        }
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isValidating = false
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private class XlsxTooLargeException : Exception()
    private class XlsxTooManyRowsException : Exception()
}
