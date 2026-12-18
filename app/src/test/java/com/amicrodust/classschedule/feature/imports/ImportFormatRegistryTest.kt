package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.IssueCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportFormatRegistryTest {

    private val context = testContext()

    @Test
    fun detectByExtensionAndContent() {
        assertEquals(ImportFormat.CSV, ImportFormatRegistry.detectFormat("schedule.csv", null, ByteArray(0)))
        assertEquals(ImportFormat.XLSX, ImportFormatRegistry.detectFormat("schedule.xlsx", null, ByteArray(0)))
        assertEquals(ImportFormat.ICS, ImportFormatRegistry.detectFormat("schedule.ics", null, ByteArray(0)))

        val calendar = "BEGIN:VCALENDAR\r\nEND:VCALENDAR".toByteArray()
        assertEquals(ImportFormat.ICS, ImportFormatRegistry.detectFormat("upload", null, calendar))

        val zipMagic = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)
        assertEquals(ImportFormat.XLSX, ImportFormatRegistry.detectFormat("upload", null, zipMagic))

        val csv = "课程名称,星期\n高等数学,1".toByteArray()
        assertEquals(ImportFormat.CSV, ImportFormatRegistry.detectFormat("upload", null, csv))

        assertNull(ImportFormatRegistry.detectFormat("legacy.xls", null, csv))
        assertNull(ImportFormatRegistry.detectFormat("unknown.bin", null, byteArrayOf(1, 2, 3)))
    }

    @Test
    fun unsupportedFormat_returnsFatalTypedIssueNotCrash() {
        val result = ImportFormatRegistry.parse("unknown.bin", "application/octet-stream", byteArrayOf(1, 2, 3), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_UNSUPPORTED_FORMAT, result.issues.single().code)
    }

    @Test
    fun registryDelegatesToTheSelectedImporter() {
        val csv = (TEST_CSV_HEADER + "\n高等数学,1,1,2,1,16,全\n").toByteArray()
        val result = ImportFormatRegistry.parse("anything.csv", "text/csv", csv, context)
        assertFalse(result.fatal)
        assertEquals(ImportFormat.CSV, result.format)
        assertEquals("高等数学", result.courses.single().name)
    }

    @Test
    fun csvXlsxAndIcsTemplates_areAllImportable() {
        val csvResult = ImportFormatRegistry.parse(
            ImportTemplateFactory.filename(ImportFormat.CSV),
            ImportTemplateFactory.mimeType(ImportFormat.CSV),
            ImportTemplateFactory.bytes(ImportFormat.CSV, context),
            context,
        )
        val xlsxResult = ImportFormatRegistry.parse(
            ImportTemplateFactory.filename(ImportFormat.XLSX),
            ImportTemplateFactory.mimeType(ImportFormat.XLSX),
            ImportTemplateFactory.bytes(ImportFormat.XLSX, context),
            context,
        )
        val icsResult = ImportFormatRegistry.parse(
            ImportTemplateFactory.filename(ImportFormat.ICS),
            ImportTemplateFactory.mimeType(ImportFormat.ICS),
            ImportTemplateFactory.bytes(ImportFormat.ICS, context),
            context,
        )

        for (result in listOf(csvResult, xlsxResult)) {
            assertFalse(result.fatal)
            assertTrue(result.errors.isEmpty())
            assertEquals(2, result.courses.size)
            assertEquals(3, result.courses.sumOf { it.sessions.size })
            assertTrue(result.issues.isEmpty())
        }
        assertFalse(icsResult.fatal)
        assertTrue(icsResult.errors.isEmpty())
        assertTrue(icsResult.issues.isEmpty())

        val icsCourse = icsResult.courses.single()
        assertEquals("高等数学", icsCourse.name)
        assertEquals(listOf(1), icsCourse.sessions.map { it.dayOfWeek })
        assertEquals(16, icsCourse.sessions.single().endWeek)
        assertEquals(1, icsCourse.sessions.single().startPeriod)
        assertEquals(2, icsCourse.sessions.single().endPeriod)
    }

    @Test
    fun csvTemplate_hasUtf8BomAndFictionalRows() {
        val bytes = ImportTemplateFactory.bytes(ImportFormat.CSV, context)
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("高等数学"))
        assertTrue(text.contains("林老师"))
        assertTrue(text.contains("虚构示例"))
    }
}
