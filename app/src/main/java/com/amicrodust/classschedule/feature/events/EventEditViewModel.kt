package com.amicrodust.classschedule.feature.events

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.reminder.ReminderScheduler
import com.amicrodust.classschedule.domain.Validators
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class EventForm(
    val title: String,
    val date: LocalDate,
    val isAllDay: Boolean,
    val startMinute: Int,
    val endMinute: Int,
    val note: String,
    val reminderMinutesBefore: Int?,
    val isDone: Boolean,
)

data class EventEditUiState(
    val loading: Boolean = true,
    val eventId: Long? = null,
    val courseId: Long? = null,
    val courseName: String = "",
    val form: EventForm? = null,
    val initialForm: EventForm? = null,
    val issues: List<Issue> = emptyList(),
    val showIssues: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val saveFailed: Boolean = false,
    val missing: Boolean = false,
) {
    val isDirty: Boolean
        get() = !loading && !saved && !deleted && form != null && form != initialForm
}

@HiltViewModel
class EventEditViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val initialEventId: Long? = savedStateHandle.get<Long>("eventId")
    private val initialCourseId: Long? = savedStateHandle.get<Long>("courseId")

    private val _uiState = MutableStateFlow(EventEditUiState())
    val uiState: StateFlow<EventEditUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (initialEventId != null) {
                val event = repository.getEvent(initialEventId)
                if (event == null) {
                    _uiState.update { it.copy(loading = false, missing = true) }
                    return@launch
                }
                val course = repository.getCourse(event.courseId)
                val form = EventForm(
                    title = event.title,
                    date = event.date,
                    isAllDay = event.isAllDay,
                    startMinute = event.startMinute ?: DEFAULT_START_MINUTE,
                    endMinute = event.endMinute ?: DEFAULT_END_MINUTE,
                    note = event.note,
                    reminderMinutesBefore = event.reminderMinutesBefore,
                    isDone = event.isDone,
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        eventId = event.id,
                        courseId = event.courseId,
                        courseName = course?.course?.name.orEmpty(),
                        form = form,
                        initialForm = form,
                    )
                }
            } else {
                val course = initialCourseId?.let { repository.getCourse(it) }
                if (initialCourseId == null || course == null) {
                    _uiState.update { it.copy(loading = false, missing = true) }
                    return@launch
                }
                val form = EventForm(
                    title = "",
                    date = LocalDate.now(clock),
                    isAllDay = false,
                    startMinute = DEFAULT_START_MINUTE,
                    endMinute = DEFAULT_END_MINUTE,
                    note = "",
                    reminderMinutesBefore = null,
                    isDone = false,
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        courseId = course.course.id,
                        courseName = course.course.name,
                        form = form,
                        initialForm = form,
                    )
                }
            }
        }
    }

    private fun validateForm(form: EventForm, courseId: Long?): List<Issue> =
        Validators.validateEvent(form.toModel(eventId = null, courseId = courseId ?: 0L))

    private fun updateForm(transform: (EventForm) -> EventForm) {
        _uiState.update { state ->
            val current = state.form ?: return@update state
            if (state.saved || state.deleted) return@update state
            val newForm = transform(current)
            if (newForm == current) return@update state
            val issues = if (state.showIssues) validateForm(newForm, state.courseId) else emptyList()
            state.copy(form = newForm, issues = issues, saveFailed = false)
        }
    }

    fun onTitleChange(value: String) = updateForm { it.copy(title = value) }

    fun onNoteChange(value: String) = updateForm { it.copy(note = value) }

    fun onDateSelected(date: LocalDate) = updateForm { it.copy(date = date) }

    fun onAllDayChange(enabled: Boolean) = updateForm { it.copy(isAllDay = enabled) }

    fun onStartMinuteSelected(minute: Int) = updateForm { it.copy(startMinute = minute) }

    fun onEndMinuteSelected(minute: Int) = updateForm { it.copy(endMinute = minute) }

    fun onReminderSelected(minutes: Int?) = updateForm { it.copy(reminderMinutesBefore = minutes) }

    fun onDoneChange(done: Boolean) = updateForm { it.copy(isDone = done) }

    fun save() {
        val state = _uiState.value
        val form = state.form ?: return
        if (state.loading || state.saving) return
        val event = form.toModel(state.eventId, state.courseId ?: 0L)
        val issues = Validators.validateEvent(event)
        if (issues.isNotEmpty()) {
            _uiState.update { it.copy(issues = issues, showIssues = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true, saveFailed = false) }
            try {
                val savedId = repository.saveEvent(event)
                val savedEvent = event.copy(id = savedId)
                if (savedEvent.reminderMinutesBefore != null && !savedEvent.isDone) {
                    scheduler.schedule(savedEvent)
                } else {
                    scheduler.cancel(savedId)
                }
                _uiState.update { it.copy(saving = false, saved = true, eventId = savedId) }
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    fun delete() {
        val eventId = _uiState.value.eventId ?: return
        viewModelScope.launch {
            scheduler.cancel(eventId)
            repository.deleteEvent(eventId)
            _uiState.update { it.copy(deleted = true) }
        }
    }

    private companion object {
        const val DEFAULT_START_MINUTE = 9 * 60
        const val DEFAULT_END_MINUTE = 10 * 60
    }
}

private fun EventForm.toModel(eventId: Long?, courseId: Long): CourseEvent = CourseEvent(
    id = eventId ?: 0L,
    courseId = courseId,
    title = title.trim(),
    date = date,
    isAllDay = isAllDay,
    startMinute = if (isAllDay) null else startMinute,
    endMinute = if (isAllDay) null else endMinute,
    note = note.trim(),
    reminderMinutesBefore = reminderMinutesBefore,
    isDone = isDone,
)
