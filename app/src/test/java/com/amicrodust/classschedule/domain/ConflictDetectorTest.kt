package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictDetectorTest {

    @Test
    fun overlappingWeeks_respectsRangesAndParity() {
        val all = session(startWeek = 1, endWeek = 16)
        val even = session(startWeek = 1, endWeek = 16, parity = WeekParity.EVEN)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), ConflictDetector.overlappingWeeks(all, even))
        assertEquals(emptyList<Int>(), ConflictDetector.overlappingWeeks(session(parity = WeekParity.ODD), same(session(parity = WeekParity.EVEN))))
        assertEquals(emptyList<Int>(), ConflictDetector.overlappingWeeks(all, session(startWeek = 17, endWeek = 18)))
        assertEquals(listOf(3, 4, 5), ConflictDetector.overlappingWeeks(all, session(startWeek = 3, endWeek = 5)))
    }

    @Test
    fun sessionsConflict_requiresSameDayOverlappingPeriodsAndWeeks() {
        val base = session(dayOfWeek = 1, startPeriod = 1, endPeriod = 2)
        assertTrue(ConflictDetector.sessionsConflict(base, session(dayOfWeek = 1, startPeriod = 2, endPeriod = 3)))
        assertTrue(ConflictDetector.sessionsConflict(base, base))
        assertFalse(ConflictDetector.sessionsConflict(base, session(dayOfWeek = 1, startPeriod = 3, endPeriod = 4)))
        assertFalse(ConflictDetector.sessionsConflict(base, session(dayOfWeek = 2, startPeriod = 1, endPeriod = 2)))
        assertFalse(ConflictDetector.sessionsConflict(base, session(startWeek = 17, endWeek = 18)))
        assertFalse(
            ConflictDetector.sessionsConflict(
                session(parity = WeekParity.ODD),
                session(parity = WeekParity.EVEN),
            ),
        )
    }

    @Test
    fun findWithinReportsSelfOverlapButNotAdjacentSessions() {
        val overlapping = NamedCourse(
            key = 1L,
            name = "高等数学",
            sessions = listOf(
                session(dayOfWeek = 1, startPeriod = 1, endPeriod = 2),
                session(dayOfWeek = 1, startPeriod = 2, endPeriod = 3),
            ),
        )
        val conflicts = ConflictDetector.findWithin(overlapping)
        assertEquals(1, conflicts.size)
        assertEquals(2, conflicts.first().overlapStartPeriod)
        assertEquals(2, conflicts.first().overlapEndPeriod)
        assertEquals(conflicts.first().first.key, conflicts.first().second.key)

        val adjacent = overlapping.copy(
            sessions = listOf(
                session(dayOfWeek = 1, startPeriod = 1, endPeriod = 2),
                session(dayOfWeek = 1, startPeriod = 3, endPeriod = 4),
            ),
        )
        assertTrue(ConflictDetector.findWithin(adjacent).isEmpty())
    }

    @Test
    fun findAgainstAndFindAmong_includeCourseNamesAndAccurateOverlap() {
        val draft = NamedCourse(
            key = NamedCourse.DRAFT_KEY,
            name = "新课程",
            sessions = listOf(session(dayOfWeek = 2, startPeriod = 2, endPeriod = 4)),
        )
        val existing = NamedCourse(
            key = 10L,
            name = "已有课程",
            sessions = listOf(
                session(dayOfWeek = 2, startPeriod = 4, endPeriod = 5),
                session(dayOfWeek = 3, startPeriod = 1, endPeriod = 2),
            ),
        )
        val conflicts = ConflictDetector.findAgainst(listOf(draft), listOf(existing))
        assertEquals(1, conflicts.size)
        val conflict = conflicts.first()
        assertEquals(4, conflict.overlapStartPeriod)
        assertEquals(4, conflict.overlapEndPeriod)
        assertEquals(2, conflict.dayOfWeek)
        assertEquals("新课程", conflict.first.name)
        assertEquals("已有课程", conflict.second.name)
        assertEquals(16, conflict.weeks.size)

        val among = ConflictDetector.findAmong(listOf(draft, existing))
        assertEquals(conflicts.size, among.size)
    }

    @Test
    fun findAgainstDoesNotReportNonOverlappingCourses() {
        val draft = NamedCourse(1L, "A", listOf(session(dayOfWeek = 1)))
        val existing = NamedCourse(2L, "B", listOf(session(dayOfWeek = 2), session(dayOfWeek = 1, startPeriod = 3)))
        assertTrue(ConflictDetector.findAgainst(listOf(draft), listOf(existing)).isEmpty())
    }

    private fun same(session: CourseSession): CourseSession = session.copy()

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
