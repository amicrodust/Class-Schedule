package com.amicrodust.classschedule.feature.timetable

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amicrodust.classschedule.core.designsystem.ClassScheduleTheme
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TimetableContentTest {

    @get:Rule
    val rule = createComposeRule()

    private val semester = Semester(
        name = "测试学期",
        firstWeekMonday = LocalDate.of(2026, 9, 7),
        totalWeeks = 20,
    )
    private val periods = DefaultPeriodTemplate.periods()

    @Test
    fun courseCard_showsKeyInfoEventBadgeAndOpensCourse() {
        var openedCourseId: Long? = null
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                TimetableContent(
                    state = sampleState(),
                    onOpenCourse = { openedCourseId = it },
                )
            }
        }

        rule.onNodeWithText("第 1 周").assertIsDisplayed()
        rule.onNodeWithText("高等数学").assertIsDisplayed()
        rule.onNodeWithText("教一-101").assertIsDisplayed()
        rule.onNodeWithContentDescription("这门课程当天有未完成的事件").assertExists()

        rule.onNodeWithText("高等数学").performClick()
        assertEquals(7L, openedCourseId)
    }

    @Test
    fun emptyCell_opensAddCourseWithDayAndPeriod() {
        var selectedDay: Int? = -1
        var selectedPeriod: Int? = -1
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                TimetableContent(
                    state = sampleState(),
                    onAddCourse = { day, period ->
                        selectedDay = day
                        selectedPeriod = period
                    },
                )
            }
        }

        rule.onNodeWithContentDescription("在周三第3节添加课程").performClick()
        assertEquals(3, selectedDay)
        assertEquals(3, selectedPeriod)
    }

    @Test
    fun emptyTimetable_showsOnboardingActions() {
        var added = false
        var imported = false
        val emptyState = TimetableUiState(
            loading = false,
            semester = semester,
            periods = periods,
            courses = emptyList(),
            week = 1,
            currentWeek = 1,
            today = LocalDate.of(2026, 9, 7),
            showWeekend = false,
            weekHasCourses = false,
        )
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                TimetableContent(
                    state = emptyState,
                    onAddCourse = { _, _ -> added = true },
                    onOpenImport = { imported = true },
                )
            }
        }

        rule.onNodeWithText("还没有课程").assertIsDisplayed()
        rule.onNodeWithText("添加课程").performClick()
        rule.onNodeWithText("导入课表").performClick()
        assertEquals(true, added)
        assertEquals(true, imported)
    }

    @Test
    fun weekNavigation_usesCallbacksAndDisablesPreviousAtFirstWeek() {
        var previous = 0
        var next = 0
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                TimetableContent(
                    state = sampleState(),
                    onPreviousWeek = { previous++ },
                    onNextWeek = { next++ },
                )
            }
        }
        rule.onNodeWithContentDescription("上一周").assertIsNotEnabled()
        rule.onNodeWithContentDescription("下一周").performClick()
        assertEquals(1, next)
        assertEquals(0, previous)
    }

    @Test
    fun showWeekendPreference_changesVisibleDayHeaders() {
        var showWeekend by mutableStateOf(false)
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                TimetableContent(state = sampleState(showWeekend = showWeekend))
            }
        }
        rule.onNodeWithText("周六").assertDoesNotExist()
        rule.onNodeWithText("周日").assertDoesNotExist()

        rule.runOnIdle { showWeekend = true }
        rule.onNodeWithText("周六").assertExists()
        rule.onNodeWithText("周日").assertExists()
    }

    private fun sampleState(showWeekend: Boolean = false): TimetableUiState {
        val course = Course(
            id = 7L,
            name = "高等数学",
            teacher = "林老师",
            classroom = "教一-101",
            colorArgb = 0xFF7FA99B.toInt(),
        )
        val session = CourseSession(
            id = 11L,
            courseId = 7L,
            dayOfWeek = 1,
            startPeriod = 1,
            endPeriod = 2,
            startWeek = 1,
            endWeek = 16,
            parity = WeekParity.ALL,
        )
        return TimetableUiState(
            loading = false,
            semester = semester,
            periods = periods,
            courses = listOf(CourseWithSessions(course, listOf(session))),
            week = 1,
            currentWeek = 1,
            today = LocalDate.of(2026, 9, 7),
            showWeekend = showWeekend,
            eventDaysByCourse = mapOf(7L to setOf(1)),
            weekHasCourses = true,
        )
    }
}
