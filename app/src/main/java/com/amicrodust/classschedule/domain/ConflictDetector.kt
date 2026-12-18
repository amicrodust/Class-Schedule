package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions

/** A named collection of sessions that participates in conflict detection. */
data class NamedCourse(
    val key: Long,
    val name: String,
    val sessions: List<CourseSession>,
) {
    companion object {
        const val DRAFT_KEY: Long = Long.MIN_VALUE

        fun from(item: CourseWithSessions): NamedCourse =
            NamedCourse(item.course.id, item.course.name, item.sessions)
    }
}

/**
 * Conflict between two concrete sessions. [weeks] lists the exact overlapping week numbers;
 * it is empty only if the sessions do not actually overlap.
 */
data class SessionConflict(
    val first: NamedCourse,
    val second: NamedCourse,
    val firstSession: CourseSession,
    val secondSession: CourseSession,
    val dayOfWeek: Int,
    val overlapStartPeriod: Int,
    val overlapEndPeriod: Int,
    val weeks: List<Int>,
)

object ConflictDetector {

    /** Overlapping active week numbers of two sessions, empty when they never coincide. */
    fun overlappingWeeks(a: CourseSession, b: CourseSession): List<Int> {
        if (a.dayOfWeek != b.dayOfWeek) return emptyList()
        val from = maxOf(a.startWeek, b.startWeek)
        val to = minOf(a.endWeek, b.endWeek)
        if (from > to) return emptyList()
        return (from..to).filter { week ->
            WeekCalculator.parityMatches(a.parity, week) &&
                WeekCalculator.parityMatches(b.parity, week)
        }
    }

    fun sessionsConflict(a: CourseSession, b: CourseSession): Boolean {
        if (a.dayOfWeek != b.dayOfWeek) return false
        val periodsOverlap = a.startPeriod <= b.endPeriod && b.startPeriod <= a.endPeriod
        if (!periodsOverlap) return false
        return overlappingWeeks(a, b).isNotEmpty()
    }

    /** Conflicts among the sessions of one course (a course may accidentally overlap itself). */
    fun findWithin(course: NamedCourse): List<SessionConflict> {
        val result = mutableListOf<SessionConflict>()
        for (i in course.sessions.indices) {
            for (j in i + 1 until course.sessions.size) {
                val a = course.sessions[i]
                val b = course.sessions[j]
                val weeks = overlappingWeeks(a, b)
                if (weeks.isEmpty()) continue
                if (a.startPeriod > b.endPeriod || b.startPeriod > a.endPeriod) continue
                result += SessionConflict(
                    first = course,
                    second = course,
                    firstSession = a,
                    secondSession = b,
                    dayOfWeek = a.dayOfWeek,
                    overlapStartPeriod = maxOf(a.startPeriod, b.startPeriod),
                    overlapEndPeriod = minOf(a.endPeriod, b.endPeriod),
                    weeks = weeks,
                )
            }
        }
        return result
    }

    /** Pairwise conflicts inside [courses] (both directions are not repeated). */
    fun findAmong(courses: List<NamedCourse>): List<SessionConflict> {
        val result = mutableListOf<SessionConflict>()
        for (i in courses.indices) {
            for (j in i + 1 until courses.size) {
                result += conflictPairs(courses[i], courses[j])
            }
        }
        return result
    }

    /** Conflicts between every [candidate] and every course in [existing]. */
    fun findAgainst(candidates: List<NamedCourse>, existing: List<NamedCourse>): List<SessionConflict> {
        val result = mutableListOf<SessionConflict>()
        for (candidate in candidates) {
            for (other in existing) {
                result += conflictPairs(candidate, other)
            }
        }
        return result
    }

    private fun conflictPairs(a: NamedCourse, b: NamedCourse): List<SessionConflict> {
        val result = mutableListOf<SessionConflict>()
        for (sa in a.sessions) {
            for (sb in b.sessions) {
                val weeks = overlappingWeeks(sa, sb)
                if (weeks.isEmpty()) continue
                if (sa.startPeriod > sb.endPeriod || sb.startPeriod > sa.endPeriod) continue
                result += SessionConflict(
                    first = a,
                    second = b,
                    firstSession = sa,
                    secondSession = sb,
                    dayOfWeek = sa.dayOfWeek,
                    overlapStartPeriod = maxOf(sa.startPeriod, sb.startPeriod),
                    overlapEndPeriod = minOf(sa.endPeriod, sb.endPeriod),
                    weeks = weeks,
                )
            }
        }
        return result
    }
}
