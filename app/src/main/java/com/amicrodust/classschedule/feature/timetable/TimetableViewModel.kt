package com.amicrodust.classschedule.feature.timetable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.EventWithCourse
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.domain.WeekCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class TimetableUiState(
    val loading: Boolean = true,
    val semester: Semester? = null,
    val periods: List<PeriodSlot> = emptyList(),
    val courses: List<CourseWithSessions> = emptyList(),
    val week: Int = 1,
    val currentWeek: Int? = null,
    val today: LocalDate = LocalDate.now(),
    val showWeekend: Boolean = false,
    val eventDaysByCourse: Map<Long, Set<Int>> = emptyMap(),
    val weekHasCourses: Boolean = false,
) {
    val visibleDays: List<Int> get() = if (showWeekend) (1..7).toList() else (1..5).toList()
    val isCurrentWeek: Boolean get() = currentWeek != null && week == currentWeek
    val isOutsideSemester: Boolean get() = currentWeek == null
    val canGoPrevious: Boolean get() = week > 1
    val canGoNext: Boolean get() = semester != null && week < semester.totalWeeks
}

private data class TimetableBase(
    val semester: Semester?,
    val periods: List<PeriodSlot>,
    val courses: List<CourseWithSessions>,
    val preferences: AppPreferences,
)

@HiltViewModel
class TimetableViewModel @Inject constructor(
    repository: ClassScheduleRepository,
    private val clock: Clock,
) : ViewModel() {

    private val selectedWeek = MutableStateFlow<Int?>(null)
    private val todayFlow = MutableStateFlow(LocalDate.now(clock))

    private val baseFlow = combine(
        repository.observeSemester(),
        repository.observePeriods(),
        repository.observeCourses(),
        repository.preferences,
    ) { semester, periods, courses, preferences ->
        TimetableBase(semester, periods, courses, preferences)
    }

    val uiState: StateFlow<TimetableUiState> = combine(
        baseFlow,
        repository.observeAllEvents(),
        selectedWeek,
        todayFlow,
    ) { base, events, selected, today ->
        buildState(base, events, selected, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimetableUiState())

    private fun buildState(
        base: TimetableBase,
        events: List<EventWithCourse>,
        selected: Int?,
        today: LocalDate,
    ): TimetableUiState {
        val semester = base.semester
            ?: return TimetableUiState(
                loading = true,
                periods = base.periods,
                courses = base.courses,
                showWeekend = base.preferences.showWeekend,
                today = today,
            )
        val currentWeek = WeekCalculator.currentWeek(semester, today)
        val week = (selected ?: currentWeek ?: 1).coerceIn(1, semester.totalWeeks.coerceAtLeast(1))
        val weekStart = WeekCalculator.firstDayOfWeek(semester, week)
        val weekEnd = weekStart.plusDays(6)
        val eventDays = events
            .filter { !it.event.isDone && !it.event.date.isBefore(weekStart) && !it.event.date.isAfter(weekEnd) }
            .groupBy { it.event.courseId }
            .mapValues { (_, value) -> value.map { it.event.date.dayOfWeek.value }.toSet() }
        val weekHasCourses = base.courses.any { item ->
            item.sessions.any { WeekCalculator.isActiveInWeek(it, week) }
        }
        return TimetableUiState(
            loading = false,
            semester = semester,
            periods = base.periods,
            courses = base.courses,
            week = week,
            currentWeek = currentWeek,
            today = today,
            showWeekend = base.preferences.showWeekend,
            eventDaysByCourse = eventDays,
            weekHasCourses = weekHasCourses,
        )
    }

    fun previousWeek() {
        val state = uiState.value
        if (state.canGoPrevious) selectedWeek.value = state.week - 1
    }

    fun nextWeek() {
        val state = uiState.value
        if (state.canGoNext) selectedWeek.value = state.week + 1
    }

    fun goToCurrentWeek() {
        selectedWeek.value = null
    }

    fun refreshToday() {
        todayFlow.value = LocalDate.now(clock)
    }

    fun selectWeek(week: Int) {
        val total = uiState.value.semester?.totalWeeks ?: return
        selectedWeek.value = week.coerceIn(1, total)
    }
}
