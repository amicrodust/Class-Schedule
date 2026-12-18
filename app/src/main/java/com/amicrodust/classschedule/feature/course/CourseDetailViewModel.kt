package com.amicrodust.classschedule.feature.course

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.reminder.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CourseDetailUiState(
    val loading: Boolean = true,
    val course: CourseWithSessions? = null,
    val events: List<CourseEvent> = emptyList(),
    val semester: Semester? = null,
    val periods: List<PeriodSlot> = emptyList(),
    val deleted: Boolean = false,
    val copiedCourseId: Long? = null,
)

@HiltViewModel
class CourseDetailViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val scheduler: ReminderScheduler,
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val courseId: Long = savedStateHandle.get<Long>("courseId") ?: -1L
    private val deletedFlow = MutableStateFlow(false)
    private val copiedFlow = MutableStateFlow<Long?>(null)

    private val baseFlow = combine(
        repository.observeCourse(courseId),
        repository.observeEventsForCourse(courseId),
        repository.observeSemester(),
        repository.observePeriods(),
    ) { course, events, semester, periods ->
        CourseDetailUiState(
            loading = false,
            course = course,
            events = events,
            semester = semester,
            periods = periods,
        )
    }

    val uiState: StateFlow<CourseDetailUiState> = combine(
        baseFlow,
        deletedFlow,
        copiedFlow,
    ) { base, deleted, copied ->
        base.copy(deleted = deleted, copiedCourseId = copied)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CourseDetailUiState())

    fun toggleEventDone(eventId: Long, done: Boolean) {
        viewModelScope.launch {
            repository.setEventDone(eventId, done)
            if (done) {
                scheduler.cancel(eventId)
            } else {
                repository.getEvent(eventId)?.let { event ->
                    if (event.reminderMinutesBefore != null) scheduler.schedule(event)
                }
            }
        }
    }

    fun deleteCourse() {
        viewModelScope.launch {
            repository.getEventsForCourse(courseId).forEach { event ->
                if (event.reminderMinutesBefore != null) scheduler.cancel(event.id)
            }
            repository.deleteCourse(courseId)
            deletedFlow.value = true
        }
    }

    fun duplicateCourse() {
        viewModelScope.launch {
            val newId = repository.duplicateCourse(courseId, context.getString(R.string.course_copy_suffix))
            if (newId != null) copiedFlow.value = newId
        }
    }

    fun consumeCopied() {
        copiedFlow.value = null
    }
}
