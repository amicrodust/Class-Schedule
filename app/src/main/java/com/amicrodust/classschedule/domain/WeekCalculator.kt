package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Pure week and weekday calculations. Weeks are 1-based and relative to the semester start. */
object WeekCalculator {

    fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Returns the 1-based week containing [date], or null when outside the semester. */
    fun weekOf(date: LocalDate, semester: Semester): Int? {
        val days = ChronoUnit.DAYS.between(semester.firstWeekMonday, date)
        if (days < 0) return null
        val week = (days / 7L).toInt() + 1
        return week.takeIf { it in 1..semester.totalWeeks }
    }

    fun currentWeek(semester: Semester, today: LocalDate): Int? = weekOf(today, semester)

    fun firstDayOfWeek(semester: Semester, week: Int): LocalDate =
        semester.firstWeekMonday.plusDays(7L * (week - 1))

    fun dateOf(semester: Semester, week: Int, dayOfWeek: Int): LocalDate =
        firstDayOfWeek(semester, week).plusDays((dayOfWeek - 1).toLong())

    fun parityMatches(parity: WeekParity, week: Int): Boolean = when (parity) {
        WeekParity.ALL -> true
        WeekParity.ODD -> week % 2 == 1
        WeekParity.EVEN -> week % 2 == 0
    }

    fun isActiveInWeek(session: CourseSession, week: Int): Boolean =
        week in session.startWeek..session.endWeek &&
            parityMatches(session.parity, week)

    fun isActiveOnDate(session: CourseSession, semester: Semester, date: LocalDate): Boolean {
        val week = weekOf(date, semester) ?: return false
        return session.dayOfWeek == date.dayOfWeek.value && isActiveInWeek(session, week)
    }

    /** Courses that have at least one session on [date] in [semester]. */
    fun coursesOnDate(
        semester: Semester,
        courses: List<CourseWithSessions>,
        date: LocalDate,
    ): List<CourseWithSessions> = courses.filter { item ->
        item.sessions.any { isActiveOnDate(it, semester, date) }
    }

    /**
     * Sessions active on [date] for [item], sorted by start period. Useful for the daily timeline.
     */
    fun sessionsOnDate(
        semester: Semester,
        item: CourseWithSessions,
        date: LocalDate,
    ): List<CourseSession> = item.sessions
        .filter { isActiveOnDate(it, semester, date) }
        .sortedBy { it.startPeriod }

    /** All sessions active in [week] grouped by weekday, sorted by start period. */
    fun activeSessionsInWeek(
        courses: List<CourseWithSessions>,
        week: Int,
    ): List<Pair<CourseWithSessions, CourseSession>> = courses.flatMap { item ->
        item.sessions.filter { isActiveInWeek(it, week) }.map { item to it }
    }.sortedWith(compareBy({ it.second.dayOfWeek }, { it.second.startPeriod }))
}
