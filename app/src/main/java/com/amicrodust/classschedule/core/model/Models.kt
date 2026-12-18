package com.amicrodust.classschedule.core.model

import java.time.LocalDate
import java.time.LocalTime

/** Single semester used by the first release; the id is kept for a future multi-semester UI. */
const val DEFAULT_SEMESTER_ID: Long = 1L

enum class WeekParity(val storageValue: String) {
    ALL("ALL"),
    ODD("ODD"),
    EVEN("EVEN"),
    ;

    companion object {
        fun fromStorage(value: String): WeekParity =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: ALL
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Semester(
    val id: Long = DEFAULT_SEMESTER_ID,
    val name: String,
    val firstWeekMonday: LocalDate,
    val totalWeeks: Int,
)

data class PeriodSlot(
    /** 1-based period number used by courses. */
    val index: Int,
    /** Minutes from midnight. */
    val startMinute: Int,
    /** Minutes from midnight, exclusive end. */
    val endMinute: Int,
) {
    val startTime: LocalTime get() = LocalTime.of(startMinute / 60, startMinute % 60)
    val endTime: LocalTime get() = LocalTime.of(endMinute / 60, endMinute % 60)
}

data class Course(
    val id: Long = 0L,
    val semesterId: Long = DEFAULT_SEMESTER_ID,
    val name: String,
    val teacher: String = "",
    val classroom: String = "",
    val colorArgb: Int? = null,
    val note: String = "",
)

data class CourseSession(
    val id: Long = 0L,
    val courseId: Long = 0L,
    /** ISO day of week: 1 = Monday, 7 = Sunday. */
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val parity: WeekParity = WeekParity.ALL,
)

data class CourseWithSessions(
    val course: Course,
    val sessions: List<CourseSession>,
)

data class CourseEvent(
    val id: Long = 0L,
    val courseId: Long,
    val title: String,
    val date: LocalDate,
    val isAllDay: Boolean = false,
    /** Minutes from midnight; null for all-day events. */
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val note: String = "",
    /** Minutes before the event start; null means no reminder. */
    val reminderMinutesBefore: Int? = null,
    val isDone: Boolean = false,
)

data class EventWithCourse(
    val event: CourseEvent,
    val courseName: String,
    val courseColorArgb: Int?,
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val showWeekend: Boolean = false,
)

/** Preset colors offered when editing a course. Kept in one place for UI and import validation. */
val CourseColorPalette: List<Int> = listOf(
    0xFF7FA99B.toInt(),
    0xFF8CA8C7.toInt(),
    0xFFD7A38A.toInt(),
    0xFFC99AAE.toInt(),
    0xFFA99BCB.toInt(),
    0xFF86B7BE.toInt(),
    0xFFC9B56E.toInt(),
    0xFF99A7B7.toInt(),
)

val ReminderMinuteOptions: List<Int> = listOf(0, 5, 15, 30, 60, 24 * 60)
