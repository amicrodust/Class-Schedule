package com.amicrodust.classschedule.feature.settings

import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import java.time.Clock
import java.time.LocalDate

/**
 * Debug-only fictional example data. It is never called automatically and the release UI does
 * not expose an entry point. Returns false when the timetable already contains data.
 */
object DemoDataSeeder {
    suspend fun seed(repository: ClassScheduleRepository, semester: Semester, clock: Clock): Boolean {
        if (repository.getCoursesSnapshot().isNotEmpty()) return false
        val periods = repository.getPeriods()
        if (periods.isEmpty()) return false
        val periodCount = periods.size
        val first = 1
        val second = minOf(2, periodCount)
        val third = minOf(3, periodCount)
        val fourth = minOf(third + 1, periodCount)
        val fifth = minOf(5, periodCount)
        val sixth = minOf(fifth + 1, periodCount)
        val longEnd = minOf(16, semester.totalWeeks)
        if (semester.totalWeeks < 1) return false

        val mathId = repository.saveCourse(
            Course(
                name = "高等数学（示例）",
                teacher = "林老师",
                classroom = "教一-101",
                colorArgb = 0xFF7FA99B.toInt(),
                note = "虚构示例数据，仅 Debug 使用",
            ),
            listOf(
                CourseSession(dayOfWeek = 1, startPeriod = first, endPeriod = second, startWeek = 1, endWeek = longEnd, parity = WeekParity.ALL),
                CourseSession(dayOfWeek = 3, startPeriod = third, endPeriod = fourth, startWeek = 1, endWeek = longEnd, parity = WeekParity.ALL),
            ),
        )
        val englishId = repository.saveCourse(
            Course(
                name = "大学英语（示例）",
                teacher = "周老师",
                classroom = "博雅楼-203",
                colorArgb = 0xFF8CA8C7.toInt(),
                note = "虚构示例数据，仅 Debug 使用",
            ),
            listOf(
                CourseSession(dayOfWeek = 2, startPeriod = third, endPeriod = fourth, startWeek = 1, endWeek = longEnd, parity = WeekParity.ODD),
            ),
        )
        repository.saveCourse(
            Course(
                name = "数据结构（示例）",
                teacher = "钱老师",
                classroom = "信息楼-305",
                colorArgb = 0xFFD7A38A.toInt(),
                note = "虚构示例数据，仅 Debug 使用",
            ),
            listOf(
                CourseSession(dayOfWeek = 4, startPeriod = fifth, endPeriod = sixth, startWeek = 1, endWeek = longEnd, parity = WeekParity.ALL),
            ),
        )

        val today = LocalDate.now(clock)
        repository.saveEvent(
            CourseEvent(
                courseId = mathId,
                title = "交作业一（示例）",
                date = today.plusDays(1),
                isAllDay = false,
                startMinute = 9 * 60,
                endMinute = 10 * 60,
                note = "虚构示例事件，仅 Debug 使用",
            ),
        )
        repository.saveEvent(
            CourseEvent(
                courseId = englishId,
                title = "单元测验（示例）",
                date = today.plusDays(3),
                isAllDay = true,
                note = "虚构示例事件，仅 Debug 使用",
            ),
        )
        return true
    }
}
