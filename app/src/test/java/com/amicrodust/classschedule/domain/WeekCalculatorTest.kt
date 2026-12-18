package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WeekCalculatorTest {

    private val semester = Semester(
        name = "测试学期",
        firstWeekMonday = LocalDate.of(2026, 9, 7),
        totalWeeks = 20,
    )

    @Test
    fun mondayOf_returnsSameOrPreviousMonday() {
        assertEquals(LocalDate.of(2026, 9, 7), WeekCalculator.mondayOf(LocalDate.of(2026, 9, 7)))
        assertEquals(LocalDate.of(2026, 9, 7), WeekCalculator.mondayOf(LocalDate.of(2026, 9, 13)))
        assertEquals(LocalDate.of(2026, 9, 14), WeekCalculator.mondayOf(LocalDate.of(2026, 9, 14)))
        assertEquals(LocalDate.of(2026, 9, 14), WeekCalculator.mondayOf(LocalDate.of(2026, 9, 20)))
    }

    @Test
    fun weekOf_handlesBoundariesAndOutsideDates() {
        assertNull(WeekCalculator.weekOf(LocalDate.of(2026, 9, 6), semester))
        assertEquals(1, WeekCalculator.weekOf(LocalDate.of(2026, 9, 7), semester))
        assertEquals(1, WeekCalculator.weekOf(LocalDate.of(2026, 9, 13), semester))
        assertEquals(2, WeekCalculator.weekOf(LocalDate.of(2026, 9, 14), semester))
        assertEquals(20, WeekCalculator.weekOf(LocalDate.of(2027, 1, 24), semester))
        assertNull(WeekCalculator.weekOf(LocalDate.of(2027, 1, 25), semester))
    }

    @Test
    fun firstDayAndDateOf_areOneBasedAndAnchoredToMonday() {
        val first = WeekCalculator.firstDayOfWeek(semester, 1)
        assertEquals(LocalDate.of(2026, 9, 7), first)
        assertEquals(DayOfWeek.MONDAY, first.dayOfWeek)
        assertEquals(LocalDate.of(2026, 9, 13), WeekCalculator.dateOf(semester, 1, 7))
        assertEquals(LocalDate.of(2026, 9, 21), WeekCalculator.dateOf(semester, 3, 1))
    }

    @Test
    fun parityAndWeekRange_areCalculatedFromWeekNumber() {
        val odd = session(parity = WeekParity.ODD, startWeek = 1, endWeek = 6)
        val even = session(parity = WeekParity.EVEN, startWeek = 1, endWeek = 6)
        val all = session(parity = WeekParity.ALL, startWeek = 2, endWeek = 4)

        assertTrue(WeekCalculator.isActiveInWeek(odd, 1))
        assertFalse(WeekCalculator.isActiveInWeek(odd, 2))
        assertTrue(WeekCalculator.isActiveInWeek(odd, 5))
        assertFalse(WeekCalculator.isActiveInWeek(odd, 7))

        assertFalse(WeekCalculator.isActiveInWeek(even, 1))
        assertTrue(WeekCalculator.isActiveInWeek(even, 6))

        assertFalse(WeekCalculator.isActiveInWeek(all, 1))
        assertTrue(WeekCalculator.isActiveInWeek(all, 2))
        assertTrue(WeekCalculator.isActiveInWeek(all, 4))
        assertFalse(WeekCalculator.isActiveInWeek(all, 5))
    }

    @Test
    fun isActiveOnDate_matchesWeekdayWeekAndParity() {
        val mondayOdd = session(dayOfWeek = 1, startWeek = 1, endWeek = 5, parity = WeekParity.ODD)
        assertTrue(WeekCalculator.isActiveOnDate(mondayOdd, semester, LocalDate.of(2026, 9, 7)))
        assertFalse(WeekCalculator.isActiveOnDate(mondayOdd, semester, LocalDate.of(2026, 9, 14)))
        assertFalse(WeekCalculator.isActiveOnDate(mondayOdd, semester, LocalDate.of(2026, 9, 8)))
        assertFalse(WeekCalculator.isActiveOnDate(mondayOdd, semester, LocalDate.of(2027, 2, 1)))
        assertFalse(WeekCalculator.isActiveOnDate(mondayOdd, semester, LocalDate.of(2026, 8, 31)))
    }

    @Test
    fun sessionsOnDate_andCoursesOnDate_filterCorrectlyAndSortByPeriod() {
        val earlier = session(dayOfWeek = 3, startPeriod = 1, endPeriod = 2)
        val later = session(dayOfWeek = 3, startPeriod = 5, endPeriod = 6)
        val otherDay = session(dayOfWeek = 4, startPeriod = 1, endPeriod = 2)
        val withSessions = CourseWithSessions(
            Course(id = 1, name = "测试课程"),
            listOf(later, otherDay, earlier),
        )
        val date = LocalDate.of(2026, 9, 9) // Wednesday of week 1
        val active = WeekCalculator.sessionsOnDate(semester, withSessions, date)
        assertEquals(listOf(1, 5), active.map { it.startPeriod })
        assertEquals(listOf(withSessions), WeekCalculator.coursesOnDate(semester, listOf(withSessions), date))
        assertTrue(WeekCalculator.sessionsOnDate(semester, withSessions, LocalDate.of(2026, 9, 10)).map { it.startPeriod } == listOf(1))
    }

    @Test
    fun activeSessionsInWeek_groupsAndSortsByDayThenPeriod() {
        val course = Course(id = 1, name = "测试课程")
        val sessions = listOf(
            session(dayOfWeek = 3, startPeriod = 5, endPeriod = 6),
            session(dayOfWeek = 1, startPeriod = 3, endPeriod = 4),
            session(dayOfWeek = 1, startPeriod = 1, endPeriod = 2),
        )
        val result = WeekCalculator.activeSessionsInWeek(listOf(CourseWithSessions(course, sessions)), week = 1)
        assertEquals(listOf(1, 1, 3), result.map { it.second.dayOfWeek })
        assertEquals(listOf(1, 3, 5), result.map { it.second.startPeriod })
        assertTrue(WeekCalculator.activeSessionsInWeek(emptyList(), 1).isEmpty())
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
}
