package com.amicrodust.classschedule.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseColorPalette
import com.amicrodust.classschedule.core.model.ReminderMinuteOptions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.SessionConflict
import com.amicrodust.classschedule.domain.WeekCalculator
import java.time.LocalDate
import java.util.Locale

fun formatMinutes(minute: Int): String =
    String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)

@Composable
fun weekdayLabel(dayOfWeek: Int): String {
    val labels = stringArrayResource(R.array.weekdays)
    return labels.getOrElse(dayOfWeek - 1) { labels.first() }
}

@Composable
fun parityLabel(parity: WeekParity): String = when (parity) {
    WeekParity.ALL -> stringResource(R.string.parity_all)
    WeekParity.ODD -> stringResource(R.string.parity_odd)
    WeekParity.EVEN -> stringResource(R.string.parity_even)
}

@Composable
fun weekRangeLabel(startWeek: Int, endWeek: Int): String =
    if (startWeek == endWeek) {
        stringResource(R.string.week_range_single, startWeek)
    } else {
        stringResource(R.string.week_range, startWeek, endWeek)
    }

@Composable
fun sessionSummary(session: CourseSession): String = stringResource(
    R.string.session_summary,
    weekdayLabel(session.dayOfWeek),
    session.startPeriod,
    session.endPeriod,
    weekRangeLabel(session.startWeek, session.endWeek),
    parityLabel(session.parity),
)

@Composable
fun dateFullLabel(date: LocalDate): String = stringResource(
    R.string.date_full,
    date.year,
    date.monthValue,
    date.dayOfMonth,
    weekdayLabel(date.dayOfWeek.value),
)

@Composable
fun dateMonthDayLabel(date: LocalDate): String =
    stringResource(R.string.date_month_day, date.monthValue, date.dayOfMonth)

@Composable
fun weekDatesLabel(semester: Semester, week: Int): String {
    val start = WeekCalculator.firstDayOfWeek(semester, week)
    val end = start.plusDays(6)
    return stringResource(
        R.string.date_range_short,
        start.monthValue,
        start.dayOfMonth,
        end.monthValue,
        end.dayOfMonth,
    )
}

@Composable
fun eventTimeLabel(event: CourseEvent): String {
    if (event.isAllDay) return stringResource(R.string.event_all_day)
    val start = event.startMinute
    val end = event.endMinute
    return if (start != null && end != null) formatMinutes(start) + "–" + formatMinutes(end) else ""
}

@Composable
fun reminderLabel(minutes: Int?): String = when (minutes) {
    null -> stringResource(R.string.reminder_none)
    0 -> stringResource(R.string.reminder_at_time)
    24 * 60 -> stringResource(R.string.reminder_one_day_before)
    else -> stringResource(R.string.reminder_minutes_before, minutes)
}

@Composable
fun conflictLine(conflict: SessionConflict): String = stringResource(
    R.string.conflict_line,
    weekdayLabel(conflict.dayOfWeek),
    conflict.overlapStartPeriod,
    conflict.overlapEndPeriod,
    conflict.weeks.joinToString("、"),
    conflict.first.name,
    conflict.second.name,
)

/** Stable fallback color when a course has no explicit color. */
fun courseColorArgb(course: Course): Int =
    course.colorArgb ?: CourseColorPalette[(course.id.mod(CourseColorPalette.size.toLong())).toInt()]

/** Soft container color that stays readable for both light and dark themes. */
@Composable
fun courseContainerColor(argb: Int?): Color {
    val scheme = MaterialTheme.colorScheme
    val base = Color(argb ?: CourseColorPalette.first())
    val darkSurface = scheme.surface.luminance() < 0.5f
    return base.copy(alpha = if (darkSurface) 0.26f else 0.30f).compositeOver(scheme.surface)
}

@Composable
fun eventDayLabel(date: LocalDate): String = stringResource(
    R.string.date_month_day_weekday,
    date.monthValue,
    date.dayOfMonth,
    weekdayLabel(date.dayOfWeek.value),
)

fun reminderOptions(): List<Int?> = listOf<Int?>(null) + ReminderMinuteOptions
