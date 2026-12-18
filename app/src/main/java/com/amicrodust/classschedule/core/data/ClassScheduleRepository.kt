package com.amicrodust.classschedule.core.data

import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.EventWithCourse
import com.amicrodust.classschedule.core.model.ImportApplySummary
import com.amicrodust.classschedule.core.model.ImportMutationPlan
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/** Single source of truth for all persisted timetable data and UI preferences. */
interface ClassScheduleRepository {
    val preferences: Flow<AppPreferences>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setShowWeekend(enabled: Boolean)

    fun observeSemester(): Flow<Semester?>
    fun observePeriods(): Flow<List<PeriodSlot>>
    suspend fun getSemester(): Semester?
    suspend fun getPeriods(): List<PeriodSlot>
    suspend fun createSemester(semester: Semester, periods: List<PeriodSlot>)
    suspend fun updateSemester(semester: Semester)
    suspend fun replacePeriods(periods: List<PeriodSlot>)

    fun observeCourses(): Flow<List<CourseWithSessions>>
    fun observeCourse(courseId: Long): Flow<CourseWithSessions?>
    suspend fun getCourse(courseId: Long): CourseWithSessions?
    suspend fun getCoursesSnapshot(): List<CourseWithSessions>
    suspend fun saveCourse(course: Course, sessions: List<CourseSession>): Long
    suspend fun deleteCourse(courseId: Long)
    suspend fun duplicateCourse(courseId: Long, nameSuffix: String): Long?

    fun observeAllEvents(): Flow<List<EventWithCourse>>
    fun observeEventsForCourse(courseId: Long): Flow<List<CourseEvent>>
    suspend fun getEvent(eventId: Long): CourseEvent?
    suspend fun getEventsForCourse(courseId: Long): List<CourseEvent>
    suspend fun getEventsSnapshot(): List<CourseEvent>
    suspend fun saveEvent(event: CourseEvent): Long
    suspend fun setEventDone(eventId: Long, done: Boolean)
    suspend fun deleteEvent(eventId: Long)

    suspend fun applyImport(plan: ImportMutationPlan): ImportApplySummary
}
