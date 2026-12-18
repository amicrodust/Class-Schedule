package com.amicrodust.classschedule.feature.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.EventWithCourse
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.reminder.ReminderScheduler
import com.amicrodust.classschedule.domain.WeekCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class TodayCourseItem(
    val course: Course,
    val session: CourseSession,
)

data class EventsUiState(
    val loading: Boolean = true,
    val semester: Semester? = null,
    val periods: List<PeriodSlot> = emptyList(),
    val todayCourses: List<TodayCourseItem> = emptyList(),
    val todayEvents: List<EventWithCourse> = emptyList(),
    val upcomingEvents: List<EventWithCourse> = emptyList(),
    val overdueEvents: List<EventWithCourse> = emptyList(),
    val completedEvents: List<EventWithCourse> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val hasCourses: Boolean = false,
)

private data class EventsBase(
    val semester: Semester?,
    val periods: List<PeriodSlot>,
    val courses: List<CourseWithSessions>,
)

@HiltViewModel
class EventsViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
) : ViewModel() {

    private val todayFlow = MutableStateFlow(LocalDate.now(clock))

    private val baseFlow = combine(
        repository.observeSemester(),
        repository.observePeriods(),
        repository.observeCourses(),
    ) { semester, periods, courses -> EventsBase(semester, periods, courses) }

    val uiState: StateFlow<EventsUiState> = combine(
        baseFlow,
        repository.observeAllEvents(),
        todayFlow,
    ) { base, events, today ->
        buildState(base, events, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventsUiState())

    private fun buildState(base: EventsBase, events: List<EventWithCourse>, today: LocalDate): EventsUiState {
        val semester = base.semester
        val todayCourses = if (semester == null) {
            emptyList()
        } else {
            base.courses.flatMap { item ->
                WeekCalculator.sessionsOnDate(semester, item, today).map { TodayCourseItem(item.course, it) }
            }.sortedWith(compareBy({ it.session.startPeriod }, { it.session.endPeriod }, { it.course.name }))
        }
        val (completed, open) = events.partition { it.event.isDone }
        val (todayEvents, other) = open.partition { it.event.date == today }
        val (overdue, upcoming) = other.partition { it.event.date < today }
        return EventsUiState(
            loading = semester == null && base.courses.isEmpty(),
            semester = semester,
            periods = base.periods,
            todayCourses = todayCourses,
            todayEvents = todayEvents,
            upcomingEvents = upcoming,
            overdueEvents = overdue,
            completedEvents = completed,
            today = today,
            hasCourses = base.courses.isNotEmpty(),
        )
    }

    fun toggleDone(event: EventWithCourse, done: Boolean) {
        viewModelScope.launch {
            repository.setEventDone(event.event.id, done)
            if (done) {
                scheduler.cancel(event.event.id)
            } else {
                repository.getEvent(event.event.id)?.let { updated ->
                    if (updated.reminderMinutesBefore != null) scheduler.schedule(updated)
                }
            }
        }
    }

    fun deleteEvent(event: EventWithCourse) {
        viewModelScope.launch {
            if (event.event.reminderMinutesBefore != null) scheduler.cancel(event.event.id)
            repository.deleteEvent(event.event.id)
        }
    }

    fun refreshToday() {
        todayFlow.value = LocalDate.now(clock)
    }
}
