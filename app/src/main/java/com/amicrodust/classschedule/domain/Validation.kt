package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.ReminderMinuteOptions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import java.time.DayOfWeek

object Limits {
    const val COURSE_NAME_MAX = 60
    const val TEACHER_MAX = 40
    const val CLASSROOM_MAX = 60
    const val COURSE_NOTE_MAX = 1000
    const val EVENT_TITLE_MAX = 80
    const val EVENT_NOTE_MAX = 1000
    const val SEMESTER_NAME_MAX = 40
    const val MIN_WEEKS = 1
    const val MAX_WEEKS = 30
    const val MIN_PERIODS = 1
    const val MAX_PERIODS = 12
}

/** Pure form validators shared by the UI layer and import validation. */
object Validators {

    fun validateCourse(course: Course): List<Issue> = buildList {
        if (course.name.isBlank()) {
            add(Issue(IssueCode.REQUIRED, field = IssueFields.NAME))
        } else if (course.name.length > Limits.COURSE_NAME_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.NAME, args = listOf(Limits.COURSE_NAME_MAX.toString())))
        }
        if (course.teacher.length > Limits.TEACHER_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.TEACHER, args = listOf(Limits.TEACHER_MAX.toString())))
        }
        if (course.classroom.length > Limits.CLASSROOM_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.CLASSROOM, args = listOf(Limits.CLASSROOM_MAX.toString())))
        }
        if (course.note.length > Limits.COURSE_NOTE_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.NOTE, args = listOf(Limits.COURSE_NOTE_MAX.toString())))
        }
    }

    /**
     * Validates one session. When [index] is given, every issue's field is "session:$index"
     * so the editor can show errors inline under that session card.
     */
    fun validateSession(
        session: CourseSession,
        totalWeeks: Int,
        periodCount: Int,
        index: Int? = null,
    ): List<Issue> {
        fun issue(code: IssueCode, field: String? = null, vararg args: String) = Issue(
            code = code,
            field = index?.let { IssueFields.session(it) } ?: field,
            args = args.toList(),
        )
        return buildList {
            if (session.dayOfWeek !in 1..7) {
                add(issue(IssueCode.DAY_INVALID, IssueFields.DAY))
            }
            if (session.startPeriod !in 1..periodCount || session.endPeriod !in 1..periodCount) {
                add(issue(IssueCode.PERIOD_OUT_OF_RANGE, IssueFields.PERIODS, periodCount.toString()))
            } else if (session.startPeriod > session.endPeriod) {
                add(issue(IssueCode.PERIOD_ORDER, IssueFields.END_PERIOD))
            }
            if (session.startWeek !in 1..totalWeeks || session.endWeek !in 1..totalWeeks) {
                add(issue(IssueCode.WEEK_OUT_OF_RANGE, IssueFields.END_WEEK, totalWeeks.toString()))
            } else if (session.startWeek > session.endWeek) {
                add(issue(IssueCode.WEEK_ORDER, IssueFields.END_WEEK))
            }
        }
    }

    fun validateSemester(semester: Semester): List<Issue> = buildList {
        if (semester.name.isBlank()) {
            add(Issue(IssueCode.REQUIRED, field = IssueFields.NAME))
        } else if (semester.name.length > Limits.SEMESTER_NAME_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.NAME, args = listOf(Limits.SEMESTER_NAME_MAX.toString())))
        }
        if (semester.totalWeeks !in Limits.MIN_WEEKS..Limits.MAX_WEEKS) {
            add(
                Issue(
                    IssueCode.TOTAL_WEEKS_OUT_OF_RANGE,
                    field = IssueFields.TOTAL_WEEKS,
                    args = listOf(Limits.MIN_WEEKS.toString(), Limits.MAX_WEEKS.toString()),
                ),
            )
        }
        if (semester.firstWeekMonday.dayOfWeek != DayOfWeek.MONDAY) {
            add(Issue(IssueCode.FIRST_DAY_NOT_MONDAY, field = IssueFields.FIRST_WEEK_MONDAY))
        }
    }

    fun validatePeriods(periods: List<PeriodSlot>): List<Issue> = buildList {
        if (periods.size !in Limits.MIN_PERIODS..Limits.MAX_PERIODS) {
            add(
                Issue(
                    IssueCode.PERIOD_COUNT_INVALID,
                    field = IssueFields.PERIODS,
                    args = listOf(Limits.MIN_PERIODS.toString(), Limits.MAX_PERIODS.toString()),
                ),
            )
        }
        periods.forEachIndexed { position, slot ->
            val field = IssueFields.period(slot.index)
            if (slot.index != position + 1) {
                add(Issue(IssueCode.PERIOD_COUNT_INVALID, field = field, args = listOf(position + 1, position + 1).map { it.toString() }))
            }
            if (slot.startMinute !in 0..1439 || slot.endMinute !in 0..1439 || slot.startMinute >= slot.endMinute) {
                add(Issue(IssueCode.PERIOD_TIME_ORDER, field = field, args = listOf(slot.index.toString())))
            }
            if (position > 0) {
                val previous = periods[position - 1]
                if (slot.startMinute < previous.endMinute) {
                    add(
                        Issue(
                            IssueCode.PERIOD_OVERLAP,
                            field = field,
                            args = listOf(previous.index.toString(), slot.index.toString()),
                        ),
                    )
                }
            }
        }
    }

    fun validateEvent(event: CourseEvent): List<Issue> = buildList {
        if (event.title.isBlank()) {
            add(Issue(IssueCode.EVENT_TITLE_REQUIRED, field = IssueFields.TITLE))
        } else if (event.title.length > Limits.EVENT_TITLE_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.TITLE, args = listOf(Limits.EVENT_TITLE_MAX.toString())))
        }
        if (event.note.length > Limits.EVENT_NOTE_MAX) {
            add(Issue(IssueCode.TOO_LONG, field = IssueFields.NOTE, args = listOf(Limits.EVENT_NOTE_MAX.toString())))
        }
        if (event.courseId <= 0L) {
            add(Issue(IssueCode.EVENT_COURSE_MISSING, field = IssueFields.COURSE))
        }
        if (!event.isAllDay) {
            val start = event.startMinute
            val end = event.endMinute
            if (start == null || end == null || start !in 0..1439 || end !in 0..1439) {
                add(Issue(IssueCode.EVENT_TIME_REQUIRED, field = IssueFields.TIME))
            } else if (end <= start) {
                add(Issue(IssueCode.EVENT_END_BEFORE_START, field = IssueFields.TIME))
            }
        }
        val reminder = event.reminderMinutesBefore
        if (reminder != null && reminder !in ReminderMinuteOptions) {
            add(Issue(IssueCode.EVENT_REMINDER_INVALID, field = IssueFields.REMINDER))
        }
    }

    /** Period numbers (1-based) used by at least one session among [courses]. */
    fun usedPeriods(courses: List<com.amicrodust.classschedule.core.model.CourseWithSessions>): Set<Int> =
        courses.flatMap { it.sessions }.flatMap { it.startPeriod..it.endPeriod }.toSet()

    /** True when all weekdays are valid and parity is one of the three supported values. */
    fun isValidWeekday(day: Int): Boolean = day in 1..7

    fun parseParity(raw: String): WeekParity? = when (raw.trim().lowercase()) {
        "全", "全部", "all", "每周" -> WeekParity.ALL
        "单", "单周", "odd" -> WeekParity.ODD
        "双", "双周", "even" -> WeekParity.EVEN
        else -> null
    }
}
