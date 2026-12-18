package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueSeverity
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvImporterTest {

    private val importer = CsvImporter()
    private val context = testContext()

    @Test
    fun validCsvWithBomQuotesAndRepeatedCourse_parsesAllRows() {
        val csv = "\uFEFF" + TEST_CSV_HEADER + "\r\n" +
            "高等数学,1,1,2,1,16,全,张老师,\"教一,101\",\"带\"\"计算器\"\"\",#8CA8C7\r\n" +
            "大学英语,2,3,4,1,16,单,李老师,教二201,,\r\n" +
            "大学英语,4,5,6,1,16,单,李老师,教二201,,\r\n" +
            "体育,6,7,8,1,16,双,王老师,操场,,not-a-color\r\n"

        val result = importer.parse(csv.toByteArray(Charsets.UTF_8), context)

        assertFalse(result.fatal)
        assertTrue(result.errors.isEmpty())
        assertEquals(4, result.rowCount)
        assertEquals(3, result.courses.size)
        assertEquals(4, result.courses.sumOf { it.sessions.size })

        val math = result.courses.first { it.name == "高等数学" }
        assertEquals("张老师", math.teacher)
        assertEquals("教一,101", math.classroom)
        assertEquals("带\"计算器\"", math.note)
        assertEquals(0xFF8CA8C7.toInt(), math.colorArgb)
        assertEquals(WeekParity.ALL, math.sessions.single().parity)

        val english = result.courses.first { it.name == "大学英语" }
        assertEquals(2, english.sessions.size)
        assertEquals(listOf(2, 4), english.sessions.map { it.dayOfWeek })
        assertTrue(english.sessions.all { it.parity == WeekParity.ODD })

        val pe = result.courses.first { it.name == "体育" }
        assertEquals(WeekParity.EVEN, pe.sessions.single().parity)

        val warning = result.warnings.single()
        assertEquals(IssueCode.IMPORT_COLOR_IGNORED, warning.code)
        assertEquals(IssueSeverity.WARNING, warning.severity)
        assertEquals("颜色", warning.field)
        assertEquals(5, warning.line)
    }

    @Test
    fun invalidRows_reportLineAndFieldAndAreNotImported() {
        val csv = TEST_CSV_HEADER + "\n" +
            ",1,1,2,1,16,全\n" +
            "物理,8,1,2,1,16,全\n" +
            "化学,2,5,3,1,16,全\n" +
            "生物,2,1,2,20,10,全\n" +
            "地理,2,1,2,1,16,隔周\n" +
            "历史,2,1,2,1,99,全\n" +
            "语文,2,1,2,1,16,全,张老师,教一,正常\n"

        val result = importer.parse(csv.toByteArray(), context)

        assertFalse(result.fatal)
        assertFalse(result.canImport)
        assertEquals(1, result.courses.size)
        assertEquals("语文", result.courses.single().name)

        assertEquals(IssueCode.REQUIRED, result.errors.first { it.line == 2 }.code)
        assertEquals("课程名称", result.errors.first { it.line == 2 }.field)
        assertEquals(IssueCode.DAY_INVALID, result.errors.first { it.line == 3 }.code)
        assertEquals("星期", result.errors.first { it.line == 3 }.field)
        assertEquals(IssueCode.PERIOD_ORDER, result.errors.first { it.line == 4 }.code)
        assertEquals(IssueCode.WEEK_ORDER, result.errors.first { it.line == 5 }.code)
        assertEquals(IssueCode.PARITY_INVALID, result.errors.first { it.line == 6 }.code)
        assertTrue(result.errors.filter { it.line == 7 }.any { it.code == IssueCode.WEEK_OUT_OF_RANGE })
    }

    @Test
    fun missingColumn_isFatalAndNamesTheColumn() {
        val csv = "课程名称,星期\n高等数学,1\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertTrue(result.fatal)
        val issue = result.issues.single()
        assertEquals(IssueCode.IMPORT_MISSING_COLUMN, issue.code)
        assertTrue(issue.args.single().contains("开始节次"))
        assertEquals(1, issue.line)
    }

    @Test
    fun emptyBlankAndBomOnlyFiles_areFatalEmptyFile() {
        assertEquals(IssueCode.IMPORT_EMPTY_FILE, importer.parse(ByteArray(0), context).issues.single().code)
        assertEquals(IssueCode.IMPORT_EMPTY_FILE, importer.parse("  \r\n \n".toByteArray(), context).issues.single().code)
        val bomOnly = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertTrue(importer.parse(bomOnly, context).fatal)
    }

    @Test
    fun malformedUtf8AndUnterminatedQuote_areReportedWithoutCrash() {
        val badUtf8 = TEST_CSV_HEADER.toByteArray() + byteArrayOf('\n'.code.toByte()) +
            byteArrayOf(0xC3.toByte(), 0x28.toByte())
        val decode = importer.parse(badUtf8, context)
        assertTrue(decode.fatal)
        assertEquals(IssueCode.IMPORT_CSV_DECODE_ERROR, decode.issues.single().code)

        val unterminated = (TEST_CSV_HEADER + "\n高等数学,1,1,2,1,16,全,张老师,\"教一\n").toByteArray()
        val quote = importer.parse(unterminated, context)
        assertTrue(quote.fatal)
        assertEquals(IssueCode.IMPORT_CSV_DECODE_ERROR, quote.issues.single().code)
    }

    @Test
    fun quotedNewline_doesNotBreakReportingLineNumbers() {
        val csv = TEST_CSV_HEADER + "\n" +
            "高等数学,1,1,2,1,16,全,张老师,\"教一\n101\",,\n" +
            "物理,9,1,2,1,16,全\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertEquals(1, result.courses.size)
        assertEquals("教一\n101", result.courses.single().classroom)
        val issue = result.errors.single()
        assertEquals(IssueCode.DAY_INVALID, issue.code)
        assertEquals(4, issue.line)
    }

    @Test
    fun duplicateRows_areSkippedWithWarning() {
        val csv = TEST_CSV_HEADER + "\n" +
            "高等数学,1,1,2,1,16,全,张老师,教一,,\n" +
            "高等数学,1,1,2,1,16,全,张老师,教一,,\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertTrue(result.errors.isEmpty())
        assertEquals(1, result.courses.single().sessions.size)
        val warning = result.warnings.single()
        assertEquals(IssueCode.IMPORT_DUPLICATE_ROW, warning.code)
        assertEquals(listOf("2"), warning.args)
        assertEquals(3, warning.line)
        assertTrue(result.canImport)
    }

    @Test
    fun optionalColumnsMayBeMissing() {
        val csv = "课程名称,星期,开始节次,结束节次,开始周,结束周,单双周\n高等数学,1,1,2,1,16,全\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertTrue(result.errors.isEmpty())
        val course = result.courses.single()
        assertEquals("", course.teacher)
        assertEquals("", course.classroom)
        assertEquals(null, course.colorArgb)
    }

    @Test
    fun englishHeaderAliases_areAccepted() {
        val csv = "name,day,startperiod,endperiod,startweek,endweek,parity,teacher\n" +
            "Math,1,1,2,1,16,ODD,Lin\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertTrue(result.fatal.not())
        assertTrue(result.errors.isEmpty())
        assertEquals("Math", result.courses.single().name)
        assertEquals(WeekParity.ODD, result.courses.single().sessions.single().parity)
    }

    @Test
    fun oversizeFile_isRejectedBeforeParsing() {
        val bytes = "a".repeat(ImportLimits.CSV_MAX_BYTES + 1).toByteArray()
        val result = importer.parse(bytes, context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_TOO_LARGE, result.issues.single().code)
        assertEquals(listOf("512"), result.issues.single().args)
    }

    @Test
    fun dataOnlyFileWithoutHeader_isFatalMissingColumns() {
        val csv = "高等数学,1,1,2,1,16,全\n"
        val result = importer.parse(csv.toByteArray(), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_MISSING_COLUMN, result.issues.single().code)
    }

    @Test
    fun headerOnlyFile_isFatalNoDataRows() {
        val result = importer.parse((TEST_CSV_HEADER + "\r\n").toByteArray(), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_NO_DATA_ROWS, result.issues.single().code)
    }

    @Test
    fun tooManyRows_isRejected() {
        val rows = buildString {
            append(TEST_CSV_HEADER).append('\n')
            repeat(2001) { append("课程").append(it).append(",1,1,2,1,16,全\n") }
        }
        val result = importer.parse(rows.toByteArray(), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_TOO_MANY_ROWS, result.issues.single().code)
        assertEquals(listOf("2000"), result.issues.single().args)
    }
}
