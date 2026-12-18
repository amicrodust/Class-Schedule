package com.amicrodust.classschedule.core.data

import androidx.room.withTransaction
import com.amicrodust.classschedule.core.data.local.ClassScheduleDatabase
import com.amicrodust.classschedule.core.data.local.CourseEntity
import com.amicrodust.classschedule.core.data.local.CourseEventEntity
import com.amicrodust.classschedule.core.data.local.CourseEventWithCourseRow
import com.amicrodust.classschedule.core.data.local.CourseSessionEntity
import com.amicrodust.classschedule.core.data.local.CourseWithSessionsRow
import com.amicrodust.classschedule.core.data.local.PeriodEntity
import com.amicrodust.classschedule.core.data.local.SemesterEntity
import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.DEFAULT_SEMESTER_ID
import com.amicrodust.classschedule.core.model.EventWithCourse
import com.amicrodust.classschedule.core.model.ImportApplySummary
import com.amicrodust.classschedule.core.model.ImportMutationPlan
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.Limits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineClassScheduleRepository @Inject constructor(
    private val database: ClassScheduleDatabase,
    private val preferencesRepository: PreferencesRepository,
) : ClassScheduleRepository {

    private val semesterDao get() = database.semesterDao()
    private val courseDao get() = database.courseDao()
    private val eventDao get() = database.eventDao()

    override val preferences: Flow<AppPreferences> = preferencesRepository.preferences

    override suspend fun setThemeMode(mode: ThemeMode) = preferencesRepository.setThemeMode(mode)

    override suspend fun setDynamicColor(enabled: Boolean) = preferencesRepository.setDynamicColor(enabled)

    override suspend fun setShowWeekend(enabled: Boolean) = preferencesRepository.setShowWeekend(enabled)

    override fun observeSemester(): Flow<Semester?> =
        semesterDao.observeSemester(DEFAULT_SEMESTER_ID).map { it?.toDomain() }

    override fun observePeriods(): Flow<List<PeriodSlot>> =
        semesterDao.observePeriods(DEFAULT_SEMESTER_ID).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getSemester(): Semester? =
        semesterDao.getSemester(DEFAULT_SEMESTER_ID)?.toDomain()

    override suspend fun getPeriods(): List<PeriodSlot> =
        semesterDao.getPeriods(DEFAULT_SEMESTER_ID).map { it.toDomain() }

    override suspend fun createSemester(semester: Semester, periods: List<PeriodSlot>) {
        database.withTransaction {
            semesterDao.upsertSemester(semester.toEntity())
            semesterDao.deletePeriods(semester.id)
            semesterDao.insertPeriods(periods.map { it.toEntity(semester.id) })
        }
    }

    override suspend fun updateSemester(semester: Semester) {
        semesterDao.upsertSemester(semester.toEntity())
    }

    override suspend fun replacePeriods(periods: List<PeriodSlot>) {
        database.withTransaction {
            semesterDao.deletePeriods(DEFAULT_SEMESTER_ID)
            semesterDao.insertPeriods(periods.map { it.toEntity(DEFAULT_SEMESTER_ID) })
        }
    }

    override fun observeCourses(): Flow<List<CourseWithSessions>> =
        courseDao.observeCoursesWithSessions().map { rows -> rows.map { it.toDomain() } }

    override fun observeCourse(courseId: Long): Flow<CourseWithSessions?> =
        courseDao.observeCourseWithSessions(courseId).map { it?.toDomain() }

    override suspend fun getCourse(courseId: Long): CourseWithSessions? =
        courseDao.getCourseWithSessions(courseId)?.toDomain()

    override suspend fun getCoursesSnapshot(): List<CourseWithSessions> =
        courseDao.getAllCoursesWithSessions().map { it.toDomain() }

    override suspend fun saveCourse(course: Course, sessions: List<CourseSession>): Long =
        database.withTransaction {
            val courseId: Long
            if (course.id == 0L) {
                courseId = courseDao.insertCourse(
                    CourseEntity(
                        semesterId = course.semesterId,
                        name = course.name.trim(),
                        teacher = course.teacher.trim(),
                        classroom = course.classroom.trim(),
                        colorArgb = course.colorArgb,
                        note = course.note.trim(),
                    ),
                )
            } else {
                val existing = courseDao.getCourseEntity(course.id)
                val entity = (existing ?: CourseEntity(id = course.id, semesterId = course.semesterId, name = course.name, teacher = "", classroom = "", colorArgb = null, note = ""))
                    .copy(
                        name = course.name.trim(),
                        teacher = course.teacher.trim(),
                        classroom = course.classroom.trim(),
                        colorArgb = course.colorArgb,
                        note = course.note.trim(),
                    )
                courseDao.updateCourse(entity)
                courseDao.deleteSessionsForCourse(course.id)
                courseId = course.id
            }
            courseDao.insertSessions(
                sessions.map { session ->
                    CourseSessionEntity(
                        courseId = courseId,
                        dayOfWeek = session.dayOfWeek,
                        startPeriod = session.startPeriod,
                        endPeriod = session.endPeriod,
                        startWeek = session.startWeek,
                        endWeek = session.endWeek,
                        parity = session.parity.storageValue,
                    )
                },
            )
            courseId
        }

    override suspend fun deleteCourse(courseId: Long) {
        courseDao.deleteCourse(courseId)
    }

    override suspend fun duplicateCourse(courseId: Long, nameSuffix: String): Long? =
        database.withTransaction {
            val source = courseDao.getCourseWithSessions(courseId) ?: return@withTransaction null
            val suffix = nameSuffix.trim()
            val baseName = if (suffix.isEmpty()) {
                source.course.name
            } else {
                source.course.name.take((Limits.COURSE_NAME_MAX - suffix.length).coerceAtLeast(1)) + suffix
            }
            val newId = courseDao.insertCourse(
                CourseEntity(
                    semesterId = source.course.semesterId,
                    name = baseName.take(Limits.COURSE_NAME_MAX),
                    teacher = source.course.teacher,
                    classroom = source.course.classroom,
                    colorArgb = source.course.colorArgb,
                    note = source.course.note,
                ),
            )
            courseDao.insertSessions(
                source.sessions.map { session ->
                    CourseSessionEntity(
                        courseId = newId,
                        dayOfWeek = session.dayOfWeek,
                        startPeriod = session.startPeriod,
                        endPeriod = session.endPeriod,
                        startWeek = session.startWeek,
                        endWeek = session.endWeek,
                        parity = session.parity,
                    )
                },
            )
            newId
        }

    override fun observeAllEvents(): Flow<List<EventWithCourse>> =
        eventDao.observeAllEventsWithCourse().map { rows -> rows.map { it.toDomain() } }

    override fun observeEventsForCourse(courseId: Long): Flow<List<CourseEvent>> =
        eventDao.observeEventsForCourse(courseId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getEvent(eventId: Long): CourseEvent? =
        eventDao.getEvent(eventId)?.toDomain()

    override suspend fun getEventsForCourse(courseId: Long): List<CourseEvent> =
        eventDao.getEventsForCourse(courseId).map { it.toDomain() }

    override suspend fun getEventsSnapshot(): List<CourseEvent> =
        eventDao.getAllEvents().map { it.toDomain() }

    override suspend fun saveEvent(event: CourseEvent): Long {
        val entity = event.toEntity()
        return if (event.id == 0L) {
            eventDao.insertEvent(entity)
        } else {
            eventDao.updateEvent(entity)
            event.id
        }
    }

    override suspend fun setEventDone(eventId: Long, done: Boolean) {
        eventDao.setDone(eventId, done)
    }

    override suspend fun deleteEvent(eventId: Long) {
        eventDao.deleteEvent(eventId)
    }

    override suspend fun applyImport(plan: ImportMutationPlan): ImportApplySummary =
        database.withTransaction {
            if (plan.deleteExistingCourses) {
                courseDao.deleteAllCourses()
            }
            var storedSessions = 0
            for (upsert in plan.upserts) {
                val existing = upsert.existingCourseId?.let { courseDao.getCourseEntity(it) }
                val courseId: Long
                if (existing != null) {
                    courseDao.updateCourse(
                        existing.copy(
                            name = upsert.name,
                            teacher = upsert.teacher,
                            classroom = upsert.classroom,
                            colorArgb = upsert.colorArgb,
                            note = upsert.note,
                        ),
                    )
                    courseDao.deleteSessionsForCourse(existing.id)
                    courseId = existing.id
                } else {
                    courseId = courseDao.insertCourse(
                        CourseEntity(
                            semesterId = upsert.semesterId,
                            name = upsert.name,
                            teacher = upsert.teacher,
                            classroom = upsert.classroom,
                            colorArgb = upsert.colorArgb,
                            note = upsert.note,
                        ),
                    )
                }
                courseDao.insertSessions(
                    upsert.sessions.map { session ->
                        CourseSessionEntity(
                            courseId = courseId,
                            dayOfWeek = session.dayOfWeek,
                            startPeriod = session.startPeriod,
                            endPeriod = session.endPeriod,
                            startWeek = session.startWeek,
                            endWeek = session.endWeek,
                            parity = session.parity.storageValue,
                        )
                    },
                )
                storedSessions += upsert.sessions.size
            }
            ImportApplySummary(
                courseCount = plan.upserts.size,
                sessionCount = storedSessions,
                skippedDuplicateSessions = plan.skippedDuplicateSessions,
                replaced = plan.deleteExistingCourses,
            )
        }
}

private fun SemesterEntity.toDomain(): Semester = Semester(
    id = id,
    name = name,
    firstWeekMonday = LocalDate.ofEpochDay(firstWeekMondayEpochDay),
    totalWeeks = totalWeeks,
)

private fun Semester.toEntity(): SemesterEntity = SemesterEntity(
    id = id,
    name = name,
    firstWeekMondayEpochDay = firstWeekMonday.toEpochDay(),
    totalWeeks = totalWeeks,
)

private fun PeriodEntity.toDomain(): PeriodSlot = PeriodSlot(
    index = periodIndex,
    startMinute = startMinute,
    endMinute = endMinute,
)

private fun PeriodSlot.toEntity(semesterId: Long): PeriodEntity = PeriodEntity(
    semesterId = semesterId,
    periodIndex = index,
    startMinute = startMinute,
    endMinute = endMinute,
)

private fun CourseWithSessionsRow.toDomain(): CourseWithSessions = CourseWithSessions(
    course = Course(
        id = course.id,
        semesterId = course.semesterId,
        name = course.name,
        teacher = course.teacher,
        classroom = course.classroom,
        colorArgb = course.colorArgb,
        note = course.note,
    ),
    sessions = sessions
        .sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }, { it.id }))
        .map { it.toDomain() },
)

private fun CourseSessionEntity.toDomain(): CourseSession = CourseSession(
    id = id,
    courseId = courseId,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    startWeek = startWeek,
    endWeek = endWeek,
    parity = WeekParity.fromStorage(parity),
)

private fun CourseEventEntity.toDomain(): CourseEvent = CourseEvent(
    id = id,
    courseId = courseId,
    title = title,
    date = LocalDate.ofEpochDay(dateEpochDay),
    isAllDay = isAllDay,
    startMinute = startMinute,
    endMinute = endMinute,
    note = note,
    reminderMinutesBefore = reminderMinutesBefore,
    isDone = isDone,
)

private fun CourseEvent.toEntity(): CourseEventEntity = CourseEventEntity(
    id = id,
    courseId = courseId,
    title = title.trim(),
    dateEpochDay = date.toEpochDay(),
    isAllDay = isAllDay,
    startMinute = if (isAllDay) null else startMinute,
    endMinute = if (isAllDay) null else endMinute,
    note = note.trim(),
    reminderMinutesBefore = reminderMinutesBefore,
    isDone = isDone,
)

private fun CourseEventWithCourseRow.toDomain(): EventWithCourse = EventWithCourse(
    event = event.toDomain(),
    courseName = courseName,
    courseColorArgb = courseColorArgb,
)
