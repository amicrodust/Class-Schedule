package com.amicrodust.classschedule.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.BuildConfig
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import com.amicrodust.classschedule.domain.Limits
import com.amicrodust.classschedule.domain.Validators
import com.amicrodust.classschedule.domain.WeekCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class SettingsUiState(
    val loaded: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val semester: Semester? = null,
    val periods: List<PeriodSlot> = emptyList(),
    val courseCount: Int = 0,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val clock: Clock,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = combine(
        repository.preferences,
        repository.observeSemester(),
        repository.observePeriods(),
        repository.observeCourses(),
    ) { preferences, semester, periods, courses ->
        SettingsUiState(
            loaded = true,
            preferences = preferences,
            semester = semester,
            periods = periods,
            courseCount = courses.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repository.setDynamicColor(enabled) }
    }

    fun setShowWeekend(enabled: Boolean) {
        viewModelScope.launch { repository.setShowWeekend(enabled) }
    }

    private val _debugMessage = MutableStateFlow<Int?>(null)
    val debugMessage: StateFlow<Int?> = _debugMessage.asStateFlow()

    /** Debug-only fictional example data; guarded here as well as in the debug-only UI entry. */
    fun seedDemoData() {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            val semester = repository.getSemester()
            val seeded = semester != null &&
                runCatching { DemoDataSeeder.seed(repository, semester, clock) }.getOrDefault(false)
            _debugMessage.value = if (seeded) {
                R.string.settings_debug_seed_done
            } else {
                R.string.settings_debug_seed_failed
            }
        }
    }

    fun consumeDebugMessage() {
        _debugMessage.value = null
    }
}

data class SemesterSettingsUiState(
    val loading: Boolean = true,
    val name: String = "",
    val firstWeekMonday: LocalDate = LocalDate.now(),
    val totalWeeks: Int = 20,
    val initialName: String? = null,
    val initialFirstWeekMonday: LocalDate? = null,
    val initialTotalWeeks: Int? = null,
    val issues: List<Issue> = emptyList(),
    val showIssues: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val blockingSessionCount: Int = 0,
) {
    val isDirty: Boolean
        get() = !loading && !saved && initialName != null &&
            (name != initialName || firstWeekMonday != initialFirstWeekMonday || totalWeeks != initialTotalWeeks)
}

@HiltViewModel
class SemesterSettingsViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SemesterSettingsUiState())
    val uiState: StateFlow<SemesterSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val semester = repository.getSemester()
            if (semester == null) {
                _uiState.update { it.copy(loading = false) }
            } else {
                _uiState.value = SemesterSettingsUiState(
                    loading = false,
                    name = semester.name,
                    firstWeekMonday = semester.firstWeekMonday,
                    totalWeeks = semester.totalWeeks,
                    initialName = semester.name,
                    initialFirstWeekMonday = semester.firstWeekMonday,
                    initialTotalWeeks = semester.totalWeeks,
                )
            }
        }
    }

    private fun update(transform: (SemesterSettingsUiState) -> SemesterSettingsUiState) {
        _uiState.update { current ->
            val next = transform(current).copy(blockingSessionCount = 0, saved = false)
            if (next.showIssues) {
                next.copy(issues = validate(next.name, next.firstWeekMonday, next.totalWeeks))
            } else {
                next.copy(issues = emptyList())
            }
        }
    }

    private fun validate(name: String, firstWeekMonday: LocalDate, totalWeeks: Int): List<Issue> =
        Validators.validateSemester(Semester(name = name.trim(), firstWeekMonday = firstWeekMonday, totalWeeks = totalWeeks))

    fun onNameChange(value: String) = update { it.copy(name = value) }

    fun onDateSelected(date: LocalDate) =
        update { it.copy(firstWeekMonday = WeekCalculator.mondayOf(date)) }

    fun onTotalWeeksChange(raw: String) {
        val value = raw.filter { it.isDigit() }.take(2).toIntOrNull() ?: 0
        update { it.copy(totalWeeks = value) }
    }

    fun save() {
        val state = _uiState.value
        if (state.loading || state.saving) return
        val issues = validate(state.name, state.firstWeekMonday, state.totalWeeks)
        if (issues.isNotEmpty()) {
            _uiState.update { it.copy(issues = issues, showIssues = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true) }
            try {
                val courses: List<CourseWithSessions> = repository.getCoursesSnapshot()
                val blocking = courses.sumOf { course ->
                    course.sessions.count { it.startWeek > state.totalWeeks || it.endWeek > state.totalWeeks }
                }
                if (blocking > 0) {
                    _uiState.update {
                        it.copy(saving = false, blockingSessionCount = blocking, showIssues = true)
                    }
                    return@launch
                }
                repository.updateSemester(
                    Semester(
                        name = state.name.trim(),
                        firstWeekMonday = state.firstWeekMonday,
                        totalWeeks = state.totalWeeks,
                    ),
                )
                _uiState.update { it.copy(saving = false, saved = true) }
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }
}

data class PeriodSettingsUiState(
    val loading: Boolean = true,
    val periods: List<PeriodSlot> = emptyList(),
    val initialPeriods: List<PeriodSlot> = emptyList(),
    val usageByPeriod: Map<Int, Int> = emptyMap(),
    val issues: List<Issue> = emptyList(),
    val showIssues: Boolean = false,
    val messageRes: Int? = null,
    val saved: Boolean = false,
    val canAddPeriod: Boolean = false,
) {
    val isDirty: Boolean get() = !loading && !saved && initialPeriods != periods
}

@HiltViewModel
class PeriodSettingsViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PeriodSettingsUiState())
    val uiState: StateFlow<PeriodSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val periods = repository.getPeriods()
            val courses = repository.getCoursesSnapshot()
            val usage = usageByPeriod(courses)
            _uiState.value = PeriodSettingsUiState(
                loading = false,
                periods = periods,
                initialPeriods = periods,
                usageByPeriod = usage,
                canAddPeriod = periods.size < Limits.MAX_PERIODS && DefaultPeriodTemplate.appendPeriod(periods) != null,
            )
        }
    }

    private fun usageByPeriod(courses: List<CourseWithSessions>): Map<Int, Int> {
        val result = mutableMapOf<Int, Int>()
        for (session in courses.flatMap { it.sessions }) {
            for (period in session.startPeriod..session.endPeriod) {
                result[period] = (result[period] ?: 0) + 1
            }
        }
        return result
    }

    private fun setPeriods(periods: List<PeriodSlot>) {
        _uiState.update { current ->
            val issues = if (current.showIssues) Validators.validatePeriods(periods) else emptyList()
            current.copy(
                periods = periods,
                issues = issues,
                messageRes = null,
                saved = false,
                canAddPeriod = periods.size < Limits.MAX_PERIODS && DefaultPeriodTemplate.appendPeriod(periods) != null,
            )
        }
    }

    fun updateStart(position: Int, minute: Int) {
        val periods = _uiState.value.periods.toMutableList()
        if (position !in periods.indices) return
        periods[position] = periods[position].copy(startMinute = minute)
        setPeriods(periods)
    }

    fun updateEnd(position: Int, minute: Int) {
        val periods = _uiState.value.periods.toMutableList()
        if (position !in periods.indices) return
        periods[position] = periods[position].copy(endMinute = minute)
        setPeriods(periods)
    }

    fun addPeriod() {
        val current = _uiState.value
        if (current.periods.size >= Limits.MAX_PERIODS) {
            _uiState.update { it.copy(messageRes = R.string.period_max_reached) }
            return
        }
        val newSlot = DefaultPeriodTemplate.appendPeriod(current.periods)
        if (newSlot == null) {
            _uiState.update { it.copy(messageRes = R.string.period_time_out_of_range) }
            return
        }
        setPeriods(current.periods + newSlot)
    }

    fun removeLastPeriod() {
        val current = _uiState.value
        if (current.periods.size <= Limits.MIN_PERIODS) {
            _uiState.update { it.copy(messageRes = R.string.period_min_required) }
            return
        }
        val last = current.periods.last()
        val count = current.usageByPeriod[last.index] ?: 0
        if (count > 0) {
            _uiState.update {
                it.copy(
                    showIssues = true,
                    issues = listOf(
                        Issue(
                            code = IssueCode.PERIOD_IN_USE,
                            field = IssueFields.period(last.index),
                            args = listOf(count.toString()),
                        ),
                    ),
                )
            }
            return
        }
        setPeriods(current.periods.dropLast(1))
    }

    fun consumeMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    fun save() {
        val state = _uiState.value
        if (state.loading) return
        val issues = Validators.validatePeriods(state.periods)
        if (issues.isNotEmpty()) {
            _uiState.update { it.copy(issues = issues, showIssues = true) }
            return
        }
        viewModelScope.launch {
            try {
                repository.replacePeriods(state.periods)
                _uiState.update { it.copy(saved = true, issues = emptyList()) }
            } catch (_: Exception) {
                _uiState.update { it.copy(messageRes = R.string.save_failed) }
            }
        }
    }
}
