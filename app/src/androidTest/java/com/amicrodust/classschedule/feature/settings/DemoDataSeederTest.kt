package com.amicrodust.classschedule.feature.settings

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amicrodust.classschedule.core.data.OfflineClassScheduleRepository
import com.amicrodust.classschedule.core.data.PreferencesRepository
import com.amicrodust.classschedule.core.data.local.ClassScheduleDatabase
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DemoDataSeederTest {

    private lateinit var database: ClassScheduleDatabase
    private lateinit var repository: OfflineClassScheduleRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ClassScheduleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = OfflineClassScheduleRepository(database, PreferencesRepository(context))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun seedDemoData_isFictionalIdempotentAndOnlyWhenEmpty() = runBlocking {
        val semester = Semester(
            name = "测试学期",
            firstWeekMonday = LocalDate.of(2026, 9, 7),
            totalWeeks = 20,
        )
        repository.createSemester(semester, DefaultPeriodTemplate.periods())

        assertTrue(DemoDataSeeder.seed(repository, semester, Clock.systemDefaultZone()))
        val courses = repository.getCoursesSnapshot()
        assertEquals(3, courses.size)
        assertTrue(courses.all { it.sessions.isNotEmpty() })
        assertTrue(courses.all { it.course.note.contains("虚构示例") })
        assertEquals(2, repository.getEventsSnapshot().size)

        // A second attempt must not add duplicate courses or events.
        assertFalse(DemoDataSeeder.seed(repository, semester, Clock.systemDefaultZone()))
        assertEquals(3, repository.getCoursesSnapshot().size)
        assertEquals(2, repository.getEventsSnapshot().size)
    }
}
