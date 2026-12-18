package com.amicrodust.classschedule.feature.course

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.Course
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.DEFAULT_SEMESTER_ID
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.ConflictDetector
import com.amicrodust.classschedule.domain.NamedCourse
import com.amicrodust.classschedule.domain.SessionConflict
import com.amicrodust.classschedule.domain.Validators
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SessionDraft(
    val key: Long,
    val id: Long = 0L,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val parity: WeekParity = WeekParity.ALL,
) {
    fun toModel(courseId: Long): CourseSession = CourseSession(
        id = id,
        courseId = courseId,
        dayOfWeek = dayOfWeek,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        startWeek = startWeek,
        endWeek = endWeek,
        parity = parity,
    )
}

data class CourseForm(
    val courseId: Long? = null,
    val name: String = "",
    val teacher: String = "",
    val classroom: String = "",
    val note: String = "",
    val colorArgb: Int? = null,
    val sessions: List<SessionDraft> = emptyList(),
    val nextKey: Long = 1L,
)

data class CourseEditUiState(
    val loading: Boolean = true,
    val form: CourseForm = CourseForm(),
    val initialForm: CourseForm? = null,
    val totalWeeks: Int = 20,
    val periodCount: Int = 12,
    val semesterId: Long = DEFAULT_SEMESTER_ID,
    val issues: List<Issue> = emptyList(),
    val showIssues: Boolean = false,
    val conflicts: List<SessionConflict> = emptyList(),
    val showConflictDialog: Boolean = false,
    val saving: Boolean = false,
    val savedCourseId: Long? = null,
    val saveFailed: Boolean = false,
    val loadFailed: Boolean = false,
) {
    val isDirty: Boolean
        get() = !loading && savedCourseId == null && initialForm != null && form != initialForm
}

@HiltViewModel
class CourseEditViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val editCourseId: Long? = savedStateHandle.get<Long>("courseId")
    private val presetDay: Int? = savedStateHandle.get<Int>("presetDay")
    private val presetPeriod: Int? = savedStateHandle.get<Int>("presetPeriod")

    private val _uiState = MutableStateFlow(CourseEditUiState())
    val uiState: StateFlow<CourseEditUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val semester = repository.getSemester()
            val periods = repository.getPeriods()
            val totalWeeks = semester?.totalWeeks ?: 20
            val periodCount = periods.size.coerceAtLeast(1)
            val existing = editCourseId?.let { repository.getCourse(it) }
            if (editCourseId != null && existing == null) {
                _uiState.update { it.copy(loading = false, loadFailed = true) }
                return@launch
            }
            val form = if (existing != null) {
                val drafts = existing.sessions.mapIndexed { index, session ->
                    SessionDraft(
                        key = index + 1L,
                        id = session.id,
                        dayOfWeek = session.dayOfWeek,
                        startPeriod = session.startPeriod,
                        endPeriod = session.endPeriod,
                        startWeek = session.startWeek,
                        endWeek = session.endWeek,
                        parity = session.parity,
                    )
                }
                CourseForm(
                    courseId = existing.course.id,
                    name = existing.course.name,
                    teacher = existing.course.teacher,
                    classroom = existing.course.classroom,
                    note = existing.course.note,
                    colorArgb = existing.course.colorArgb,
                    sessions = drafts,
                    nextKey = drafts.size + 1L,
                )
            } else {
                val day = (presetDay ?: 1).coerceIn(1, 7)
                val start = (presetPeriod ?: 1).coerceIn(1, periodCount)
                val draft = SessionDraft(
                    key = 1L,
                    dayOfWeek = day,
                    startPeriod = start,
                    endPeriod = start,
                    startWeek = 1,
                    endWeek = totalWeeks,
                    parity = WeekParity.ALL,
                )
                CourseForm(sessions = listOf(draft), nextKey = 2L)
            }
            _uiState.update {
                it.copy(
                    loading = false,
                    form = form,
                    initialForm = form,
                    totalWeeks = totalWeeks,
                    periodCount = periodCount,
                    semesterId = semester?.id ?: DEFAULT_SEMESTER_ID,
                )
            }
        }
    }

    private fun validateForm(form: CourseForm, totalWeeks: Int, periodCount: Int, semesterId: Long): List<Issue> {
        val course = Course(
            id = form.courseId ?: 0L,
            semesterId = semesterId,
            name = form.name.trim(),
            teacher = form.teacher.trim(),
            classroom = form.classroom.trim(),
            colorArgb = form.colorArgb,
            note = form.note.trim(),
        )
        val issues = Validators.validateCourse(course).toMutableList()
        if (form.sessions.isEmpty()) {
            issues += Issue(IssueCode.REQUIRED, field = IssueFields.SESSIONS)
        }
        form.sessions.forEachIndexed { index, draft ->
            issues += Validators.validateSession(draft.toModel(courseId = course.id), totalWeeks, periodCount, index)
        }
        return issues
    }

    private fun updateForm(transform: (CourseForm) -> CourseForm) {
        _uiState.update { state ->
            if (state.loading || state.savedCourseId != null) return@update state
            val newForm = transform(state.form)
            if (newForm == state.form) return@update state
            val issues = if (state.showIssues) {
                validateForm(newForm, state.totalWeeks, state.periodCount, state.semesterId)
            } else {
                emptyList()
            }
            state.copy(
                form = newForm,
                issues = issues,
                conflicts = emptyList(),
                showConflictDialog = false,
                saveFailed = false,
            )
        }
    }

    fun onNameChange(value: String) = updateForm { it.copy(name = value) }

    fun onTeacherChange(value: String) = updateForm { it.copy(teacher = value) }

    fun onClassroomChange(value: String) = updateForm { it.copy(classroom = value) }

    fun onNoteChange(value: String) = updateForm { it.copy(note = value) }

    fun onColorSelected(colorArgb: Int?) = updateForm { it.copy(colorArgb = colorArgb) }

    fun addSession() {
        val state = _uiState.value
        val key = state.form.nextKey
        val draft = SessionDraft(
            key = key,
            dayOfWeek = 1,
            startPeriod = 1,
            endPeriod = minOf(2, state.periodCount.coerceAtLeast(1)),
            startWeek = 1,
            endWeek = state.totalWeeks.coerceAtLeast(1),
            parity = WeekParity.ALL,
        )
        updateForm { it.copy(sessions = it.sessions + draft, nextKey = key + 1L) }
    }

    fun removeSession(key: Long) {
        updateForm { form -> form.copy(sessions = form.sessions.filterNot { it.key == key }) }
    }

    fun updateSession(key: Long, transform: (SessionDraft) -> SessionDraft) {
        updateForm { form ->
            form.copy(sessions = form.sessions.map { if (it.key == key) transform(it) else it })
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.loading || state.saving) return
        val issues = validateForm(state.form, state.totalWeeks, state.periodCount, state.semesterId)
        if (issues.isNotEmpty()) {
            _uiState.update { it.copy(issues = issues, showIssues = true) }
            return
        }
        viewModelScope.launch {
            val existing = repository.getCoursesSnapshot()
            val courseId = state.form.courseId ?: 0L
            val draft = NamedCourse(
                key = NamedCourse.DRAFT_KEY,
                name = state.form.name.trim(),
                sessions = state.form.sessions.map { it.toModel(courseId) },
            )
            val others = existing
                .filter { it.course.id != courseId }
                .map(NamedCourse::from)
            val conflicts = ConflictDetector.findWithin(draft) +
                ConflictDetector.findAgainst(listOf(draft), others)
            if (conflicts.isNotEmpty()) {
                _uiState.update { it.copy(conflicts = conflicts, showConflictDialog = true) }
                return@launch
            }
            persist()
        }
    }

    fun confirmConflictAndSave() {
        if (_uiState.value.conflicts.isNotEmpty()) persist()
    }

    fun dismissConflictDialog() {
        _uiState.update { it.copy(showConflictDialog = false) }
    }

    private fun persist() {
        val state = _uiState.value
        if (state.saving) return
        _uiState.update { it.copy(saving = true, showConflictDialog = false) }
        viewModelScope.launch {
            try {
                val form = _uiState.value.form
                val courseId = form.courseId ?: 0L
                val course = Course(
                    id = courseId,
                    semesterId = _uiState.value.semesterId,
                    name = form.name.trim(),
                    teacher = form.teacher.trim(),
                    classroom = form.classroom.trim(),
                    colorArgb = form.colorArgb,
                    note = form.note.trim(),
                )
                val sessions = form.sessions.map { it.toModel(courseId) }
                val savedId = repository.saveCourse(course, sessions)
                _uiState.update { it.copy(saving = false, savedCourseId = savedId) }
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }
}
