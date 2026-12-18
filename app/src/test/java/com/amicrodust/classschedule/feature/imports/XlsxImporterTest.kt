package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class XlsxImporterTest {

    private val importer = XlsxImporter()
    private val context = testContext()

    @Test
    fun xlsxTemplate_roundTripMatchesCsvTemplate() {
        val bytes = ImportTemplateFactory.bytes(ImportFormat.XLSX, context)
        val result = importer.parse(bytes, context)

        assertFalse(result.fatal)
        assertTrue(result.errors.isEmpty())
        assertEquals(2, result.courses.size)
        assertEquals(3, result.courses.sumOf { it.sessions.size })
        assertEquals(listOf("高等数学", "大学英语"), result.courses.map { it.name }.distinct())
        val math = result.courses.first { it.name == "高等数学" }
        assertEquals("林老师", math.teacher)
        assertEquals("教一-101", math.classroom)
        assertEquals(0xFF7FA99B.toInt(), math.colorArgb)
        assertEquals(2, math.sessions.size)

        val csvResult = CsvImporter().parse(ImportTemplateFactory.bytes(ImportFormat.CSV, context), context)
        assertEquals(
            csvResult.courses.map { it.name to it.sessions.size },
            result.courses.map { it.name to it.sessions.size },
        )
    }

    @Test
    fun sharedStringsAndNumericCells_areResolved() {
        val template = entriesOf(ImportTemplateFactory.bytes(ImportFormat.XLSX, context))
        val headers = listOf("课程名称", "星期", "开始节次", "结束节次", "开始周", "结束周", "单双周", "教师", "教室", "备注", "颜色")
        val headerRow = headers.mapIndexed { index, value ->
            inlineCell(columnName(index) + "1", value)
        }.joinToString("")
        val row2 = buildString {
            append("<c r=\"A2\" t=\"s\"><v>0</v></c>")
            append("<c r=\"B2\"><v>1</v></c>")
            append("<c r=\"C2\"><v>1</v></c>")
            append("<c r=\"D2\"><v>2</v></c>")
            append("<c r=\"E2\"><v>1</v></c>")
            append("<c r=\"F2\"><v>16</v></c>")
            append("<c r=\"G2\" t=\"s\"><v>1</v></c>")
            append(inlineCell("H2", "张老师"))
            append(inlineCell("I2", "教一-101"))
        }
        val sheet = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>" +
            "<row r=\"1\">$headerRow</row><row r=\"2\">$row2</row></sheetData></worksheet>"
        val shared = "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"2\" uniqueCount=\"2\">" +
            "<si><t>高等数学</t></si><si><t>全</t></si></sst>"
        template["xl/worksheets/sheet1.xml"] = sheet.toByteArray(Charsets.UTF_8)
        template["xl/sharedStrings.xml"] = shared.toByteArray(Charsets.UTF_8)

        val result = importer.parse(zipOf(template), context)

        assertFalse(result.fatal)
        assertTrue(result.errors.isEmpty())
        val course = result.courses.single()
        assertEquals("高等数学", course.name)
        assertEquals("张老师", course.teacher)
        assertEquals("教一-101", course.classroom)
        assertEquals(WeekParity.ALL, course.sessions.single().parity)
        assertEquals(1, course.sessions.single().dayOfWeek)
        assertEquals(1, course.sessions.single().startPeriod)
        assertEquals(2, course.sessions.single().endPeriod)
        assertEquals(16, course.sessions.single().endWeek)
    }

    @Test
    fun sheetSelection_usesWorkbookRelationships() {
        val template = entriesOf(ImportTemplateFactory.bytes(ImportFormat.XLSX, context))
        // Rename the real worksheet and point the first sheet relationship at the new name.
        template["xl/worksheets/sheet_renamed.xml"] = template.remove("xl/worksheets/sheet1.xml")!!
        template["xl/_rels/workbook.xml.rels"] = template.getValue("xl/_rels/workbook.xml.rels")
            .toString(Charsets.UTF_8)
            .replace("worksheets/sheet1.xml", "worksheets/sheet_renamed.xml")
            .toByteArray(Charsets.UTF_8)

        val result = importer.parse(zipOf(template), context)
        assertFalse(result.fatal)
        assertEquals(2, result.courses.size)
    }

    @Test
    fun invalidZipAndEmptyInput_areReported() {
        val invalid = importer.parse(byteArrayOf(1, 2, 3, 4), context)
        assertTrue(invalid.fatal)
        assertEquals(IssueCode.IMPORT_XLSX_INVALID, invalid.issues.single().code)

        val empty = importer.parse(ByteArray(0), context)
        assertTrue(empty.fatal)
        assertEquals(IssueCode.IMPORT_EMPTY_FILE, empty.issues.single().code)
    }

    @Test
    fun oversizeCompressedInput_isRejected() {
        val result = importer.parse(ByteArray(ImportLimits.XLSX_MAX_BYTES + 1), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_TOO_LARGE, result.issues.single().code)
    }

    @Test
    fun missingWorksheet_isReportedAsNoSheet() {
        val entries = mapOf(
            "xl/workbook.xml" to (
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                    "<sheets/></workbook>"
                ).toByteArray(Charsets.UTF_8),
        )
        val result = importer.parse(zipOf(entries), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_XLSX_NO_SHEET, result.issues.single().code)
    }

    @Test
    fun zipBombEntry_isStoppedByDecompressionLimit() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val chunk = ByteArray(64 * 1024) { 'a'.code.toByte() }
            var remaining = ImportLimits.MAX_ZIP_ENTRY_BYTES + 1
            while (remaining > 0) {
                val write = minOf(remaining, chunk.size)
                zip.write(chunk, 0, write)
                remaining -= write
            }
            zip.closeEntry()
        }
        val result = importer.parse(out.toByteArray(), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_XLSX_TOO_LARGE, result.issues.single().code)
    }

    @Test
    fun doctypeInXmlPart_isRejected() {
        val template = entriesOf(ImportTemplateFactory.bytes(ImportFormat.XLSX, context))
        val sheet = String(template.getValue("xl/worksheets/sheet1.xml"), Charsets.UTF_8)
        template["xl/worksheets/sheet1.xml"] = sheet.replaceFirst(
            "<worksheet",
            "<!DOCTYPE worksheet [<!ENTITY xxe \"boom\">]><worksheet",
        ).toByteArray(Charsets.UTF_8)
        val result = importer.parse(zipOf(template), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_XLSX_INVALID, result.issues.single().code)
    }

    private fun entriesOf(bytes: ByteArray): LinkedHashMap<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes()
            }
        }
        return result
    }

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun inlineCell(ref: String, value: String): String =
        "<c r=\"$ref\" t=\"inlineStr\"><is><t>$value</t></is></c>"

    private fun columnName(index: Int): String {
        var n = index + 1
        val builder = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            builder.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return builder.reverse().toString()
    }
}
