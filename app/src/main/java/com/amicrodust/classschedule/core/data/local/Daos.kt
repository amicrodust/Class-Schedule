package com.amicrodust.classschedule.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semesters WHERE id = :semesterId")
    fun observeSemester(semesterId: Long): Flow<SemesterEntity?>

    @Query("SELECT * FROM semesters WHERE id = :semesterId")
    suspend fun getSemester(semesterId: Long): SemesterEntity?

    @Query("SELECT * FROM periods WHERE semesterId = :semesterId ORDER BY periodIndex ASC")
    fun observePeriods(semesterId: Long): Flow<List<PeriodEntity>>

    @Query("SELECT * FROM periods WHERE semesterId = :semesterId ORDER BY periodIndex ASC")
    suspend fun getPeriods(semesterId: Long): List<PeriodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSemester(semester: SemesterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriods(periods: List<PeriodEntity>)

    @Query("DELETE FROM periods WHERE semesterId = :semesterId")
    suspend fun deletePeriods(semesterId: Long)
}

@Dao
interface CourseDao {
    @Transaction
    @Query("SELECT * FROM courses ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeCoursesWithSessions(): Flow<List<CourseWithSessionsRow>>

    @Transaction
    @Query("SELECT * FROM courses ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun getAllCoursesWithSessions(): List<CourseWithSessionsRow>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    fun observeCourseWithSessions(courseId: Long): Flow<CourseWithSessionsRow?>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseWithSessions(courseId: Long): CourseWithSessionsRow?

    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseEntity(courseId: Long): CourseEntity?

    @Insert
    suspend fun insertCourse(course: CourseEntity): Long

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Insert
    suspend fun insertSessions(sessions: List<CourseSessionEntity>)

    @Query("DELETE FROM course_sessions WHERE courseId = :courseId")
    suspend fun deleteSessionsForCourse(courseId: Long)

    @Query("DELETE FROM courses WHERE id = :courseId")
    suspend fun deleteCourse(courseId: Long)

    @Query("DELETE FROM courses")
    suspend fun deleteAllCourses()

    @Query("SELECT COUNT(*) FROM course_events WHERE courseId = :courseId")
    suspend fun countEventsForCourse(courseId: Long): Int
}

@Dao
interface EventDao {
    @Query(
        "SELECT e.*, c.name AS courseName, c.colorArgb AS courseColorArgb " +
            "FROM course_events e INNER JOIN courses c ON c.id = e.courseId " +
            "ORDER BY e.dateEpochDay ASC, e.isAllDay DESC, e.startMinute ASC, e.id ASC",
    )
    fun observeAllEventsWithCourse(): Flow<List<CourseEventWithCourseRow>>

    @Query(
        "SELECT e.* FROM course_events e " +
            "WHERE e.courseId = :courseId ORDER BY e.dateEpochDay ASC, e.isAllDay DESC, e.startMinute ASC, e.id ASC",
    )
    fun observeEventsForCourse(courseId: Long): Flow<List<CourseEventEntity>>

    @Query(
        "SELECT * FROM course_events WHERE courseId = :courseId " +
            "ORDER BY dateEpochDay ASC, isAllDay DESC, startMinute ASC, id ASC",
    )
    suspend fun getEventsForCourse(courseId: Long): List<CourseEventEntity>

    @Query("SELECT * FROM course_events WHERE id = :eventId")
    suspend fun getEvent(eventId: Long): CourseEventEntity?

    @Query("SELECT * FROM course_events ORDER BY dateEpochDay ASC, startMinute ASC, id ASC")
    suspend fun getAllEvents(): List<CourseEventEntity>

    @Query("SELECT * FROM course_events WHERE reminderMinutesBefore IS NOT NULL AND isDone = 0")
    suspend fun getActiveReminderEvents(): List<CourseEventEntity>

    @Insert
    suspend fun insertEvent(event: CourseEventEntity): Long

    @Update
    suspend fun updateEvent(event: CourseEventEntity)

    @Query("UPDATE course_events SET isDone = :isDone WHERE id = :eventId")
    suspend fun setDone(eventId: Long, isDone: Boolean)

    @Query("DELETE FROM course_events WHERE id = :eventId")
    suspend fun deleteEvent(eventId: Long)
}
