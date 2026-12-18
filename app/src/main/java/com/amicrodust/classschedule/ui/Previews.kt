package com.amicrodust.classschedule.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.amicrodust.classschedule.core.designsystem.ClassScheduleTheme
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import com.amicrodust.classschedule.feature.onboarding.OnboardingContent
import com.amicrodust.classschedule.feature.onboarding.OnboardingUiState
import com.amicrodust.classschedule.feature.timetable.TimetableContent
import com.amicrodust.classschedule.feature.timetable.TimetableUiState
import java.time.LocalDate

/** Design-time previews; all sample data is fictional. */
@Preview(name = "Timetable - light", showBackground = true, widthDp = 400, heightDp = 860)
@Composable
private fun TimetablePreview() {
    val semester = Semester(name = "2026 秋季学期", firstWeekMonday = LocalDate.of(2026, 9, 7), totalWeeks = 20)
    val sessions = listOf(
        CourseSession(1, 7, dayOfWeek = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16, parity = WeekParity.ALL),
        CourseSession(2, 7, dayOfWeek = 3, startPeriod = 3, endPeriod = 4, startWeek = 1, endWeek = 16, parity = WeekParity.ALL),
        CourseSession(3, 8, dayOfWeek = 2, startPeriod = 5, endPeriod = 6, startWeek = 1, endWeek = 16, parity = WeekParity.ODD),
    )
    val courses = listOf(
        CourseWithSessions(
            Course(id = 7, name = "高等数学", teacher = "林老师", classroom = "教一-101", colorArgb = 0xFF7FA99B.toInt()),
            sessions.take(2),
        ),
        CourseWithSessions(
            Course(id = 8, name = "大学英语", teacher = "周老师", classroom = "博雅楼-203", colorArgb = 0xFF8CA8C7.toInt()),
            sessions.drop(2),
        ),
    )
    ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
        TimetableContent(
            state = TimetableUiState(
                loading = false,
                semester = semester,
                periods = DefaultPeriodTemplate.periods(),
                courses = courses,
                week = 1,
                currentWeek = 1,
                today = LocalDate.of(2026, 9, 7),
                showWeekend = false,
                eventDaysByCourse = mapOf(7L to setOf(1)),
                weekHasCourses = true,
            ),
        )
    }
}

@Preview(name = "Onboarding", showBackground = true, widthDp = 400, heightDp = 900)
@Composable
private fun OnboardingPreview() {
    ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
        OnboardingContent(
            state = OnboardingUiState(
                name = "我的学期",
                firstWeekMonday = LocalDate.of(2026, 9, 7),
                totalWeeks = 20,
            ),
            onNameChange = {},
            onDateSelected = {},
            onTotalWeeksChange = {},
            onPeriodCountChange = {},
            onPeriodTimeChange = { _, _, _ -> },
            onShowWeekendChange = {},
            onSubmit = {},
        )
    }
}
