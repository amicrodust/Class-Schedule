package com.amicrodust.classschedule.core.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ClassScheduleDatabaseTest {

    private lateinit var database: ClassScheduleDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ClassScheduleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun semesterPeriodsCoursesEvents_roundTripAndCascade() = runBlocking {
        database.semesterDao().upsertSemester(
            SemesterEntity(
                id = 1L,
                name = "测试学期",
                firstWeekMondayEpochDay = LocalDate.of(2026, 9, 7).toEpochDay(),
                totalWeeks = 20,
            ),
        )
        val periods = DefaultPeriodTemplate.periods().map {
            PeriodEntity(1L, it.index, it.startMinute, it.endMinute)
        }
        database.semesterDao().insertPeriods(periods)
        assertEquals(12, database.semesterDao().getPeriods(1L).size)
        assertEquals(20, database.semesterDao().getSemester(1L)?.totalWeeks)

        val courseId = database.courseDao().insertCourse(
            CourseEntity(
                semesterId = 1L,
                name = "高等数学",
                teacher = "林老师",
                classroom = "教一-101",
                colorArgb = 0xFF7FA99B.toInt(),
                note = "虚构测试课程",
            ),
        )
        database.courseDao().insertSessions(
            listOf(
                CourseSessionEntity(
                    courseId = courseId, dayOfWeek = 1, startPeriod = 1, endPeriod = 2,
                    startWeek = 1, endWeek = 16, parity = "ALL",
                ),
                CourseSessionEntity(
                    courseId = courseId, dayOfWeek = 3, startPeriod = 3, endPeriod = 4,
                    startWeek = 1, endWeek = 16, parity = "ODD",
                ),
            ),
        )

        val loaded = database.courseDao().getCourseWithSessions(courseId)
        assertEquals("高等数学", loaded?.course?.name)
        assertEquals(2, loaded?.sessions?.size)
        assertTrue(loaded!!.sessions.any { it.parity == "ODD" && it.dayOfWeek == 3 })

        val eventId = database.eventDao().insertEvent(
            CourseEventEntity(
                courseId = courseId,
                title = "交作业一",
                dateEpochDay = LocalDate.of(2026, 10, 8).toEpochDay(),
                isAllDay = false,
                startMinute = 9 * 60,
                endMinute = 10 * 60,
                note = "虚构测试事件",
                reminderMinutesBefore = 15,
                isDone = false,
            ),
        )
        assertEquals(1, database.eventDao().getEventsForCourse(courseId).size)
        val joined = database.eventDao().observeAllEventsWithCourse().first()
        assertEquals(1, joined.size)
        assertEquals("高等数学", joined.single().courseName)
        assertEquals(0xFF7FA99B.toInt(), joined.single().courseColorArgb)
        assertEquals(1, database.eventDao().getActiveReminderEvents().size)
        assertEquals(1, database.courseDao().countEventsForCourse(courseId))

        database.eventDao().setDone(eventId, true)
        assertTrue(database.eventDao().getEvent(eventId)!!.isDone)
        assertTrue(database.eventDao().getActiveReminderEvents().isEmpty())

        database.courseDao().deleteCourse(courseId)
        assertNull(database.courseDao().getCourseWithSessions(courseId))
        assertNull(database.eventDao().getEvent(eventId))
        val cursor = database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM course_sessions WHERE courseId = ?",
            arrayOf<Any?>(courseId),
        )
        cursor.use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        assertEquals(0, database.courseDao().getAllCoursesWithSessions().size)
    }

    @Test
    fun migrationRegistryIsExplicitAtSchemaVersionOne() {
        assertEquals(1, database.openHelper.readableDatabase.version)
        assertTrue(DatabaseMigrations.ALL.isEmpty())
    }

    @Test
    fun transactionFailure_rollsBackCourseAndSessions() = runBlocking {
        database.semesterDao().upsertSemester(SemesterEntity(1L, "测试学期", 0L, 20))
        val failure = runCatching {
            database.withTransaction {
                val courseId = database.courseDao().insertCourse(
                    CourseEntity(semesterId = 1L, name = "回滚测试", teacher = "", classroom = "", colorArgb = null, note = ""),
                )
                database.courseDao().insertSessions(
                    listOf(
                        CourseSessionEntity(
                            courseId = courseId, dayOfWeek = 1, startPeriod = 1, endPeriod = 2,
                            startWeek = 1, endWeek = 16, parity = "ALL",
                        ),
                    ),
                )
                throw IllegalStateException("simulated write failure")
            }
        }
        assertTrue(failure.isFailure)
        assertTrue(database.courseDao().getAllCoursesWithSessions().isEmpty())
        val cursor = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM course_sessions WHERE courseId = ?", arrayOf<Any?>(1L))
        cursor.use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun duplicateCourseNameIsAllowedBySchemaButDifferentIds() = runBlocking {
        database.semesterDao().upsertSemester(SemesterEntity(1L, "测试学期", 0L, 20))
        val first = database.courseDao().insertCourse(
            CourseEntity(semesterId = 1L, name = "同名课程", teacher = "", classroom = "", colorArgb = null, note = ""),
        )
        val second = database.courseDao().insertCourse(
            CourseEntity(semesterId = 1L, name = "同名课程", teacher = "", classroom = "", colorArgb = null, note = ""),
        )
        assertTrue(first != second)
        assertEquals(2, database.courseDao().getAllCoursesWithSessions().size)
    }
}
