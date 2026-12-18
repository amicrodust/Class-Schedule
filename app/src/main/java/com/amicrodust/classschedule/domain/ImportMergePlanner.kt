package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseImportUpsert
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.ImportMutationPlan
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.WeekParity
import java.util.Locale

/** Comparable identity of one session, ignoring database ids. */
data class SessionSignature(
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val parity: WeekParity,
) {
    companion object {
        fun of(session: ImportedSession) = SessionSignature(
            session.dayOfWeek, session.startPeriod, session.endPeriod,
            session.startWeek, session.endWeek, session.parity,
        )

        fun of(session: CourseSession) = SessionSignature(
            session.dayOfWeek, session.startPeriod, session.endPeriod,
            session.startWeek, session.endWeek, session.parity,
        )
    }
}

/**
 * Pure merge/replace planning. The repository persists the resulting plan atomically.
 * Merge keeps existing courses and extends them when the name matches; identical sessions are
 * skipped with a count so the UI can warn instead of silently duplicating data.
 */
object ImportMergePlanner {

    fun normalizeName(name: String): String = name.trim().lowercase(Locale.ROOT)

    fun plan(
        existing: List<CourseWithSessions>,
        incoming: List<ImportedCourse>,
        replaceExisting: Boolean,
        semesterId: Long,
    ): ImportMutationPlan {
        if (replaceExisting) {
            val upserts = incoming.map { course ->
                CourseImportUpsert(
                    existingCourseId = null,
                    semesterId = semesterId,
                    name = course.name.trim(),
                    teacher = course.teacher.trim(),
                    classroom = course.classroom.trim(),
                    colorArgb = course.colorArgb,
                    note = course.note.trim(),
                    sessions = course.sessions.distinctBy(SessionSignature::of),
                )
            }
            return ImportMutationPlan(
                deleteExistingCourses = true,
                upserts = upserts,
                skippedDuplicateSessions = 0,
            )
        }

        val existingByName = existing.groupBy { normalizeName(it.course.name) }
        var skipped = 0
        val upserts = mutableListOf<CourseImportUpsert>()

        for (course in incoming) {
            val match = existingByName[normalizeName(course.name)]?.firstOrNull()
            if (match == null) {
                upserts += CourseImportUpsert(
                    existingCourseId = null,
                    semesterId = semesterId,
                    name = course.name.trim(),
                    teacher = course.teacher.trim(),
                    classroom = course.classroom.trim(),
                    colorArgb = course.colorArgb,
                    note = course.note.trim(),
                    sessions = course.sessions.distinctBy(SessionSignature::of),
                )
                continue
            }

            val existingSessions = match.sessions
            val known = existingSessions.map(SessionSignature::of).toMutableSet()
            val newSessions = mutableListOf<ImportedSession>()
            for (session in course.sessions) {
                val signature = SessionSignature.of(session)
                if (known.add(signature)) {
                    newSessions += session
                } else {
                    skipped++
                }
            }
            val mergedSessions = existingSessions.map { it.toImported() } + newSessions
            upserts += CourseImportUpsert(
                existingCourseId = match.course.id,
                semesterId = match.course.semesterId,
                name = match.course.name,
                teacher = match.course.teacher.ifBlank { course.teacher.trim() },
                classroom = match.course.classroom.ifBlank { course.classroom.trim() },
                colorArgb = match.course.colorArgb ?: course.colorArgb,
                note = match.course.note.ifBlank { course.note.trim() },
                sessions = mergedSessions,
            )
        }

        return ImportMutationPlan(
            deleteExistingCourses = false,
            upserts = upserts,
            skippedDuplicateSessions = skipped,
        )
    }
}

fun CourseSession.toImported(): ImportedSession = ImportedSession(
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    startWeek = startWeek,
    endWeek = endWeek,
    parity = parity,
)
