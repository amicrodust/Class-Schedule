package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ValidatorsTest {

    @Test
    fun validCourseHasNoIssues() {
        val course = Course(name = "高等数学", teacher = "林老师", classroom = "教一-101", note = "带计算器")
        assertTrue(Validators.validateCourse(course).isEmpty())
    }

    @Test
    fun courseValidation_reportsRequiredAndLengthErrors() {
        val empty = Validators.validateCourse(Course(name = "   "))
        assertEquals(listOf(IssueCode.REQUIRED), empty.map { it.code })
        assertEquals(IssueFields.NAME, empty.first().field)

        val tooLong = Validators.validateCourse(
            Course(
                name = "长".repeat(Limits.COURSE_NAME_MAX + 1),
                teacher = "师".repeat(Limits.TEACHER_MAX + 1),
                classroom = "室".repeat(Limits.CLASSROOM_MAX + 1),
                note = "注".repeat(Limits.COURSE_NOTE_MAX + 1),
            ),
        )
        assertEquals(setOf(IssueFields.NAME, IssueFields.TEACHER, IssueFields.CLASSROOM, IssueFields.NOTE), tooLong.map { it.field }.toSet())
        assertTrue(tooLong.all { it.code == IssueCode.TOO_LONG })
    }

    @Test
    fun sessionValidation_reportsRangeAndOrderIssues() {
        val valid = session()
        assertTrue(Validators.validateSession(valid, totalWeeks = 20, periodCount = 12).isEmpty())

        val invalid = session(dayOfWeek = 8, startPeriod = 0, endPeriod = 13, startWeek = 0, endWeek = 21)
        val codes = Validators.validateSession(invalid, 20, 12).map { it.code }.toSet()
        assertTrue(IssueCode.DAY_INVALID in codes)
        assertTrue(IssueCode.PERIOD_OUT_OF_RANGE in codes)
        assertTrue(IssueCode.WEEK_OUT_OF_RANGE in codes)

        val ordered = session(startPeriod = 4, endPeriod = 2, startWeek = 9, endWeek = 3)
        val orderCodes = Validators.validateSession(ordered, 20, 12).map { it.code }.toSet()
        assertEquals(setOf(IssueCode.PERIOD_ORDER, IssueCode.WEEK_ORDER), orderCodes)

        val indexed = Validators.validateSession(session(dayOfWeek = 0), 20, 12, index = 3)
        assertTrue(indexed.isNotEmpty())
        assertTrue(indexed.all { it.field == IssueFields.session(3) })
    }

    @Test
    fun semesterValidation_requiresNameMondayAndWeekRange() {
        val valid = Semester(name = "测试学期", firstWeekMonday = LocalDate.of(2026, 9, 7), totalWeeks = 20)
        assertTrue(Validators.validateSemester(valid).isEmpty())

        val notMonday = valid.copy(name = "", firstWeekMonday = LocalDate.of(2026, 9, 8), totalWeeks = 31)
        val issues = Validators.validateSemester(notMonday)
        assertEquals(setOf(IssueFields.NAME, IssueFields.FIRST_WEEK_MONDAY, IssueFields.TOTAL_WEEKS), issues.map { it.field }.toSet())
        assertTrue(issues.any { it.code == IssueCode.FIRST_DAY_NOT_MONDAY })
        assertTrue(issues.any { it.code == IssueCode.TOTAL_WEEKS_OUT_OF_RANGE })
        assertEquals(DayOfWeek.MONDAY, LocalDate.of(2026, 9, 7).dayOfWeek)
    }

    @Test
    fun periodTemplateIsValidAndOverlapsAreReported() {
        val defaults = DefaultPeriodTemplate.periods()
        assertTrue(Validators.validatePeriods(defaults).isEmpty())

        val overlap = listOf(
            PeriodSlot(1, 8 * 60, 9 * 60),
            PeriodSlot(2, 8 * 60 + 50, 10 * 60),
        )
        val overlapIssues = Validators.validatePeriods(overlap)
        assertTrue(overlapIssues.any { it.code == IssueCode.PERIOD_OVERLAP && it.field == IssueFields.period(2) })

        val badTime = listOf(PeriodSlot(1, 10 * 60, 9 * 60))
        assertTrue(Validators.validatePeriods(badTime).any { it.code == IssueCode.PERIOD_TIME_ORDER })

        val tooMany = (1..13).map { PeriodSlot(it, (it - 1) * 60, (it - 1) * 60 + 50) }
        assertTrue(Validators.validatePeriods(tooMany).any { it.code == IssueCode.PERIOD_COUNT_INVALID })
    }

    @Test
    fun eventValidation_coversTitleTimeAndReminder() {
        val valid = event()
        assertTrue(Validators.validateEvent(valid).isEmpty())

        val allDay = event(isAllDay = true, startMinute = null, endMinute = null, reminderMinutesBefore = 24 * 60)
        assertTrue(Validators.validateEvent(allDay).isEmpty())

        val invalid = event(
            title = " ",
            courseId = 0L,
            startMinute = 10 * 60,
            endMinute = 9 * 60,
            reminderMinutesBefore = 7,
        )
        val codes = Validators.validateEvent(invalid).map { it.code }.toSet()
        assertEquals(
            setOf(
                IssueCode.EVENT_TITLE_REQUIRED,
                IssueCode.EVENT_COURSE_MISSING,
                IssueCode.EVENT_END_BEFORE_START,
                IssueCode.EVENT_REMINDER_INVALID,
            ),
            codes,
        )

        val missingTime = event(startMinute = null, endMinute = null)
        assertTrue(Validators.validateEvent(missingTime).any { it.code == IssueCode.EVENT_TIME_REQUIRED })
        assertTrue(Validators.validateEvent(event(title = "标".repeat(Limits.EVENT_TITLE_MAX + 1))).any { it.code == IssueCode.TOO_LONG })
        assertTrue(Validators.validateEvent(event(note = "注".repeat(Limits.EVENT_NOTE_MAX + 1))).any { it.code == IssueCode.TOO_LONG })
    }

    @Test
    fun parityParsing_acceptsChineseAndEnglishAliases() {
        assertEquals(WeekParity.ALL, Validators.parseParity("全"))
        assertEquals(WeekParity.ALL, Validators.parseParity("全部"))
        assertEquals(WeekParity.ODD, Validators.parseParity("单"))
        assertEquals(WeekParity.ODD, Validators.parseParity("ODD"))
        assertEquals(WeekParity.EVEN, Validators.parseParity("双周"))
        assertEquals(WeekParity.EVEN, Validators.parseParity("even"))
        assertNull(Validators.parseParity("每周一次"))
        assertTrue(Validators.isValidWeekday(1))
        assertFalse(Validators.isValidWeekday(0))
        assertFalse(Validators.isValidWeekday(8))
    }

    @Test
    fun usedPeriods_countsAllCoveredPeriods() {
        val course = com.amicrodust.classschedule.core.model.CourseWithSessions(
            Course(id = 1, name = "测试"),
            listOf(session(startPeriod = 2, endPeriod = 4), session(startPeriod = 6, endPeriod = 6)),
        )
        assertEquals(setOf(2, 3, 4, 6), Validators.usedPeriods(listOf(course)))
    }

    private fun session(
        dayOfWeek: Int = 1,
        startPeriod: Int = 1,
        endPeriod: Int = 2,
        startWeek: Int = 1,
        endWeek: Int = 16,
        parity: WeekParity = WeekParity.ALL,
    ) = CourseSession(
        dayOfWeek = dayOfWeek,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        startWeek = startWeek,
        endWeek = endWeek,
        parity = parity,
    )

    private fun event(
        courseId: Long = 1L,
        title: String = "交作业一",
        isAllDay: Boolean = false,
        startMinute: Int? = 9 * 60,
        endMinute: Int? = 10 * 60,
        reminderMinutesBefore: Int? = 15,
        note: String = "",
    ) = CourseEvent(
        courseId = courseId,
        title = title,
        date = LocalDate.of(2026, 10, 8),
        isAllDay = isAllDay,
        startMinute = startMinute,
        endMinute = endMinute,
        note = note,
        reminderMinutesBefore = reminderMinutesBefore,
    )
}
