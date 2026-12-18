package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportMergePlannerTest {

    @Test
    fun replacePlan_deletesExistingAndUsesNewCoursesWithNullIds() {
        val existing = listOf(existingCourse())
        val incoming = ImportedCourse(
            name = " 运动与健康 ",
            teacher = " 陈老师 ",
            classroom = " 体育馆 ",
            note = " 体育课 ",
            colorArgb = 0xFF7FA99B.toInt(),
            sessions = listOf(importedSession(dayOfWeek = 3)),
        )
        val plan = ImportMergePlanner.plan(existing, listOf(incoming), replaceExisting = true, semesterId = 1L)
        assertTrue(plan.deleteExistingCourses)
        assertEquals(0, plan.skippedDuplicateSessions)
        assertEquals(1, plan.upserts.size)
        assertNull(plan.upserts.single().existingCourseId)
        assertEquals("运动与健康", plan.upserts.single().name)
        assertEquals("陈老师", plan.upserts.single().teacher)
        assertEquals("体育馆", plan.upserts.single().classroom)
        assertEquals("体育课", plan.upserts.single().note)
        assertEquals(1, plan.upserts.single().sessions.size)
        assertEquals(WeekParity.ALL, plan.upserts.single().sessions.single().parity)
    }

    @Test
    fun mergeNewCourse_createsWithoutExistingId() {
        val plan = ImportMergePlanner.plan(emptyList(), listOf(ImportedCourse("线性代数", sessions = listOf(importedSession()))), false, 1L)
        assertFalse(plan.deleteExistingCourses)
        assertNull(plan.upserts.single().existingCourseId)
        assertEquals(1, plan.upserts.single().sessions.size)
    }

    @Test
    fun mergeMatchingCourse_keepsFillsBlanksAndDeduplicatesSessions() {
        val existing = listOf(existingCourse())
        val duplicate = importedSession(dayOfWeek = 1)
        val fresh = importedSession(dayOfWeek = 4, startPeriod = 5, endPeriod = 6)
        val incoming = ImportedCourse(
            name = " 高等数学 ",
            teacher = " 周老师 ",
            classroom = "新教室",
            note = "新备注",
            colorArgb = 0xFF8CA8C7.toInt(),
            sessions = listOf(duplicate, fresh),
        )
        val plan = ImportMergePlanner.plan(existing, listOf(incoming), false, 1L)
        assertFalse(plan.deleteExistingCourses)
        assertEquals(1, plan.skippedDuplicateSessions)
        val upsert = plan.upserts.single()
        assertEquals(1L, upsert.existingCourseId)
        assertEquals("高等数学", upsert.name)
        assertEquals("周老师", upsert.teacher) // existing blank → incoming fills it
        assertEquals("教一-101", upsert.classroom) // existing non-blank wins
        assertEquals("旧备注", upsert.note)
        assertEquals(0xFF8CA8C7.toInt(), upsert.colorArgb)
        assertEquals(2, upsert.sessions.size)
        assertEquals(1, upsert.sessions.count { it.dayOfWeek == 1 })
        assertEquals(1, upsert.sessions.count { it.dayOfWeek == 4 })
    }

    @Test
    fun mergeMatchesCourseNameCaseInsensitivelyAndTrimsWhitespace() {
        val existing = listOf(existingCourse(name = "Linear Algebra"))
        val incoming = ImportedCourse(" linear algebra ", sessions = listOf(importedSession(dayOfWeek = 2)))
        val plan = ImportMergePlanner.plan(existing, listOf(incoming), false, 1L)
        assertEquals(1L, plan.upserts.single().existingCourseId)
        assertEquals("Linear Algebra", plan.upserts.single().name)
        assertEquals(2, plan.upserts.single().sessions.size)
    }

    @Test
    fun mergeOnlyDuplicates_skipsButStillReturnsExistingCourse() {
        val existing = listOf(existingCourse())
        val incoming = ImportedCourse("高等数学", sessions = listOf(importedSession(dayOfWeek = 1)))
        val plan = ImportMergePlanner.plan(existing, listOf(incoming), false, 1L)
        assertEquals(1, plan.skippedDuplicateSessions)
        assertEquals(1L, plan.upserts.single().existingCourseId)
        assertEquals(1, plan.upserts.single().sessions.size)
        assertEquals(1, plan.upserts.single().sessions.single().startWeek)
        assertEquals(16, plan.upserts.single().sessions.single().endWeek)
    }

    @Test
    fun incomingDuplicateSessionsAreDistinct_SkippedCountMatches() {
        val incoming = ImportedCourse(
            "大学英语",
            sessions = listOf(importedSession(), importedSession(), importedSession(dayOfWeek = 2)),
        )
        val plan = ImportMergePlanner.plan(emptyList(), listOf(incoming), false, 1L)
        assertEquals(2, plan.upserts.single().sessions.size)
        assertTrue(plan.upserts.single().sessions.any { it.dayOfWeek == 2 })
    }

    @Test
    fun normalizeName_isStable() {
        assertEquals("高等数学", ImportMergePlanner.normalizeName(" 高等数学 "))
        assertEquals("linear algebra", ImportMergePlanner.normalizeName("LINEAR ALGEBRA"))
    }

    private fun existingCourse(name: String = "高等数学"): CourseWithSessions = CourseWithSessions(
        course = Course(
            id = 1L,
            name = name,
            teacher = "",
            classroom = "教一-101",
            colorArgb = null,
            note = "旧备注",
        ),
        sessions = listOf(
            CourseSession(
                id = 11L,
                courseId = 1L,
                dayOfWeek = 1,
                startPeriod = 1,
                endPeriod = 2,
                startWeek = 1,
                endWeek = 16,
                parity = WeekParity.ALL,
            ),
        ),
    )

    private fun importedSession(
        dayOfWeek: Int = 1,
        startPeriod: Int = 1,
        endPeriod: Int = 2,
        startWeek: Int = 1,
        endWeek: Int = 16,
        parity: WeekParity = WeekParity.ALL,
    ) = ImportedSession(
        dayOfWeek = dayOfWeek,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        startWeek = startWeek,
        endWeek = endWeek,
        parity = parity,
    )
}
