package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class IcsImporterTest {

    private val importer = IcsImporter()
    private val context = testContext()

    @Test
    fun weeklyEventWithCount_mapsToPeriodsAndParsesFields() {
        val body = event(
            rrule = "RRULE:FREQ=WEEKLY;COUNT=4",
            extra = listOf(
                "LOCATION:教一-101",
                "DESCRIPTION:带作业\\;请带\\n计算器",
            ),
        )
        val result = importer.parse(ics(*body), context)

        assertFalse(result.fatal)
        assertTrue(result.errors.isEmpty())
        assertTrue(result.warnings.isEmpty())
        assertEquals(1, result.courses.size)
        assertEquals(1, result.rowCount)
        val course = result.courses.single()
        assertEquals("高等数学", course.name)
        assertEquals("教一-101", course.classroom)
        assertEquals("带作业;请带\n计算器", course.note)
        val session = course.sessions.single()
        assertEquals(1, session.dayOfWeek)
        assertEquals(1, session.startPeriod)
        assertEquals(2, session.endPeriod)
        assertEquals(1, session.startWeek)
        assertEquals(4, session.endWeek)
        assertEquals(WeekParity.ALL, session.parity)
    }

    @Test
    fun byDayAndCount_allocatesOccurrencesPerWeekday() {
        val body = event(rrule = "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=3")
        val result = importer.parse(ics(*body), context)
        assertTrue(result.errors.isEmpty())
        val sessions = result.courses.single().sessions
        assertEquals(2, sessions.size)
        val monday = sessions.first { it.dayOfWeek == 1 }
        val wednesday = sessions.first { it.dayOfWeek == 3 }
        assertEquals(1, monday.startWeek)
        assertEquals(2, monday.endWeek)
        assertEquals(1, wednesday.startWeek)
        assertEquals(1, wednesday.endWeek)
        assertTrue(sessions.all { it.parity == WeekParity.ALL })
    }

    @Test
    fun intervalTwo_mapsToOddOrEvenParityAndCountsOnlyMatchingWeeks() {
        val body = event(rrule = "RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=3")
        val result = importer.parse(ics(*body), context)
        assertTrue(result.errors.isEmpty())
        val session = result.courses.single().sessions.single()
        assertEquals(WeekParity.ODD, session.parity)
        assertEquals(1, session.startWeek)
        assertEquals(5, session.endWeek)
    }

    @Test
    fun untilDate_limitsTheLastWeek() {
        val body = event(rrule = "RRULE:FREQ=WEEKLY;UNTIL=20260921")
        val result = importer.parse(ics(*body), context)
        assertTrue(result.errors.isEmpty())
        assertEquals(3, result.courses.single().sessions.single().endWeek)
        assertEquals(1, result.courses.single().sessions.single().startWeek)
    }

    @Test
    fun untilUtc_isConvertedInImportTimezone() {
        val losAngeles = testContext(zoneId = ZoneId.of("America/Los_Angeles"))
        val body = event(
            start = "DTSTART;TZID=America/Los_Angeles:20260907T080000",
            end = "DTEND;TZID=America/Los_Angeles:20260907T094000",
            rrule = "RRULE:FREQ=WEEKLY;UNTIL=20260921T020000Z",
        )
        val result = importer.parse(ics(*body), losAngeles)
        assertTrue(result.errors.isEmpty())
        // 2026-09-21T02:00Z is still 2026-09-20 (Sunday) in Los Angeles, so week 3 is excluded.
        assertEquals(2, result.courses.single().sessions.single().endWeek)
    }

    @Test
    fun unboundedRule_isClampedToSemesterWithWarning() {
        val body = event(rrule = "RRULE:FREQ=WEEKLY")
        val result = importer.parse(ics(*body), context)
        assertTrue(result.errors.isEmpty())
        val session = result.courses.single().sessions.single()
        assertEquals(20, session.endWeek)
        val warning = result.warnings.single()
        assertEquals(IssueCode.IMPORT_WEEK_CLAMPED, warning.code)
        assertEquals(listOf("20"), warning.args)
    }

    @Test
    fun utcStartAndEnd_areConvertedToSemesterZone() {
        val body = event(
            start = "DTSTART:20260907T000000Z",
            end = "DTEND:20260907T014000Z",
        )
        val result = importer.parse(ics(*body), context)
        assertTrue(result.errors.isEmpty())
        val session = result.courses.single().sessions.single()
        assertEquals(1, session.startPeriod)
        assertEquals(2, session.endPeriod)
    }

    @Test
    fun nonRecurringEventWithDuration_mapsToSingleWeek() {
        val lines = listOf(
            "BEGIN:VEVENT",
            "SUMMARY:单次讲座",
            "DTSTART;TZID=Asia/Shanghai:20260909T100000",
            "DURATION:PT1H40M",
            "END:VEVENT",
        )
        val result = importer.parse(ics(*lines.toTypedArray()), context)
        assertTrue(result.errors.isEmpty())
        val session = result.courses.single().sessions.single()
        assertEquals(3, session.dayOfWeek)
        assertEquals(1, session.startWeek)
        assertEquals(1, session.endWeek)
        assertEquals(3, session.startPeriod)
        assertEquals(4, session.endPeriod)
    }

    @Test
    fun allDayEvent_isRejectedWithClearIssue() {
        val body = event(
            start = "DTSTART;VALUE=DATE:20260907",
            end = "DTEND;VALUE=DATE:20260908",
        )
        val result = importer.parse(ics(*body), context)
        assertTrue(result.courses.isEmpty())
        assertTrue(result.errors.any { it.code == IssueCode.IMPORT_ICS_ALL_DAY })
    }

    @Test
    fun exdateAndUnsupportedRules_areRejected() {
        val exdate = event(
            rrule = "RRULE:FREQ=WEEKLY;COUNT=4",
            extra = listOf("EXDATE;TZID=Asia/Shanghai:20260914T080000"),
        )
        val exdateResult = importer.parse(ics(*exdate), context)
        assertTrue(exdateResult.errors.any { it.code == IssueCode.IMPORT_ICS_UNSUPPORTED && it.args.contains("EXDATE") })

        val monthly = event(rrule = "RRULE:FREQ=MONTHLY;COUNT=3")
        val monthlyResult = importer.parse(ics(*monthly), context)
        assertTrue(monthlyResult.errors.any { it.code == IssueCode.IMPORT_ICS_UNSUPPORTED })

        val interval = event(rrule = "RRULE:FREQ=WEEKLY;INTERVAL=3;COUNT=3")
        val intervalResult = importer.parse(ics(*interval), context)
        assertTrue(intervalResult.errors.any { it.code == IssueCode.IMPORT_ICS_INTERVAL_UNSUPPORTED })
    }

    @Test
    fun eventOutsideSemester_isReported() {
        val body = event(
            start = "DTSTART;TZID=Asia/Shanghai:20260105T080000",
            end = "DTEND;TZID=Asia/Shanghai:20260105T094000",
        )
        val result = importer.parse(ics(*body), context)
        assertTrue(result.courses.isEmpty())
        assertTrue(result.errors.any { it.code == IssueCode.IMPORT_ICS_WEEK_OUTSIDE })
    }

    @Test
    fun missingSummary_isReported() {
        val body = event(summary = null)
        val result = importer.parse(ics(*body), context)
        assertTrue(result.courses.isEmpty())
        assertEquals(IssueCode.IMPORT_ICS_MISSING_SUMMARY, result.errors.single().code)
    }

    @Test
    fun duplicateEvent_isDeduplicatedWithWarning() {
        val lines = event(rrule = "RRULE:FREQ=WEEKLY;COUNT=2").toList() +
            event(rrule = "RRULE:FREQ=WEEKLY;COUNT=2").toList()
        val result = importer.parse(ics(*lines.toTypedArray()), context)
        assertTrue(result.errors.isEmpty())
        assertEquals(1, result.courses.single().sessions.size)
        assertEquals(IssueCode.IMPORT_DUPLICATE_ROW, result.warnings.single().code)
    }

    @Test
    fun foldedLines_areUnfolded() {
        val lines = listOf(
            "BEGIN:VEVENT",
            "SUMMARY:高等",
            " 数学",
            "DTSTART;TZID=Asia/Shanghai:20260907T080000",
            "DTEND;TZID=Asia/Shanghai:20260907T094000",
            "END:VEVENT",
        )
        val result = importer.parse(ics(*lines.toTypedArray()), context)
        assertTrue(result.errors.isEmpty())
        assertEquals("高等数学", result.courses.single().name)
    }

    @Test
    fun invalidAndEmptyFiles_areReported() {
        val invalid = importer.parse("not a calendar".toByteArray(), context)
        assertTrue(invalid.fatal)
        assertEquals(IssueCode.IMPORT_ICS_INVALID, invalid.issues.single().code)

        val empty = importer.parse(ByteArray(0), context)
        assertTrue(empty.fatal)
        assertEquals(IssueCode.IMPORT_EMPTY_FILE, empty.issues.single().code)

        val calendarWithoutEvents = importer.parse(
            "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nEND:VCALENDAR\r\n".toByteArray(),
            context,
        )
        assertTrue(calendarWithoutEvents.fatal)
        assertEquals(IssueCode.IMPORT_NO_DATA_ROWS, calendarWithoutEvents.issues.single().code)
    }

    @Test
    fun oversizeInput_isRejected() {
        val result = importer.parse(ByteArray(ImportLimits.ICS_MAX_BYTES + 1), context)
        assertTrue(result.fatal)
        assertEquals(IssueCode.IMPORT_TOO_LARGE, result.issues.single().code)
    }

    @Test
    fun invalidDateAndMissingTime_areReported() {
        val invalidDate = event(start = "DTSTART;TZID=Asia/Shanghai:not-a-date")
        val invalidDateResult = importer.parse(ics(*invalidDate), context)
        assertTrue(invalidDateResult.errors.any { it.code == IssueCode.IMPORT_ICS_INVALID_DATE })

        val noTime = event(start = "DTSTART;TZID=Asia/Shanghai:20260907T080000", end = null)
        val noTimeResult = importer.parse(ics(*noTime), context)
        assertTrue(noTimeResult.errors.any { it.code == IssueCode.IMPORT_ICS_NO_TIME })
    }

    private fun ics(vararg body: String): ByteArray = buildString {
        append("BEGIN:VCALENDAR\r\n")
        append("VERSION:2.0\r\n")
        append("PRODID:-//Class-Schedule tests//EN\r\n")
        body.forEach { append(it).append("\r\n") }
        append("END:VCALENDAR\r\n")
    }.toByteArray(Charsets.UTF_8)

    private fun event(
        summary: String? = "高等数学",
        start: String = "DTSTART;TZID=Asia/Shanghai:20260907T080000",
        end: String? = "DTEND;TZID=Asia/Shanghai:20260907T094000",
        rrule: String? = null,
        extra: List<String> = emptyList(),
    ): Array<String> = buildList {
        add("BEGIN:VEVENT")
        add("UID:test@example.invalid")
        if (summary != null) add("SUMMARY:$summary")
        add(start)
        if (end != null) add(end)
        if (rrule != null) add(rrule)
        addAll(extra)
        add("END:VEVENT")
    }.toTypedArray()
}
