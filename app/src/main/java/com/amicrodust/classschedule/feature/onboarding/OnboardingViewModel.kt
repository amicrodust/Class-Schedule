package com.amicrodust.classschedule.feature.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import com.amicrodust.classschedule.domain.Limits
import com.amicrodust.classschedule.domain.Validators
import com.amicrodust.classschedule.domain.WeekCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class OnboardingUiState(
    val name: String = "",
    val firstWeekMonday: LocalDate = LocalDate.now(),
    val totalWeeks: Int = 20,
    val periods: List<PeriodSlot> = DefaultPeriodTemplate.periods(),
    val showWeekend: Boolean = false,
    val issues: List<Issue> = emptyList(),
    val showIssues: Boolean = false,
    val submitting: Boolean = false,
    val submitFailed: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val clock: Clock,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnboardingUiState(
            name = context.getString(R.string.default_semester_name),
            firstWeekMonday = WeekCalculator.mondayOf(LocalDate.now(clock)),
            periods = DefaultPeriodTemplate.periods(),
        ),
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, issues = emptyList(), submitFailed = false) }
    }

    fun onDateSelected(date: LocalDate) {
        _uiState.update {
            it.copy(firstWeekMonday = WeekCalculator.mondayOf(date), issues = emptyList(), submitFailed = false)
        }
    }

    fun onTotalWeeksChange(raw: String) {
        val value = raw.filter { it.isDigit() }.take(2).toIntOrNull() ?: 0
        _uiState.update { it.copy(totalWeeks = value, issues = emptyList(), submitFailed = false) }
    }

    fun changePeriodCount(delta: Int) {
        _uiState.update { current ->
            val newCount = (current.periods.size + delta).coerceIn(Limits.MIN_PERIODS, Limits.MAX_PERIODS)
            if (newCount == current.periods.size) return@update current
            val adjusted = if (newCount < current.periods.size) {
                current.periods.take(newCount)
            } else {
                val defaults = DefaultPeriodTemplate.periods(newCount)
                current.periods + defaults.drop(current.periods.size)
            }
            current.copy(periods = adjusted, issues = emptyList(), submitFailed = false)
        }
    }

    fun onPeriodTimeChange(index: Int, startMinute: Int, endMinute: Int) {
        _uiState.update { current ->
            current.copy(
                periods = current.periods.mapIndexed { i, slot ->
                    if (i == index - 1) slot.copy(startMinute = startMinute, endMinute = endMinute) else slot
                },
                issues = emptyList(),
                submitFailed = false,
            )
        }
    }

    fun onShowWeekendChange(enabled: Boolean) {
        _uiState.update { it.copy(showWeekend = enabled) }
    }

    fun submit() {
        val state = _uiState.value
        if (state.submitting) return
        val semester = Semester(
            name = state.name.trim(),
            firstWeekMonday = state.firstWeekMonday,
            totalWeeks = state.totalWeeks,
        )
        val issues = Validators.validateSemester(semester) + Validators.validatePeriods(state.periods)
        if (issues.isNotEmpty()) {
            _uiState.update { it.copy(issues = issues, showIssues = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, submitFailed = false, issues = emptyList()) }
            try {
                repository.createSemester(semester, state.periods)
                repository.setShowWeekend(state.showWeekend)
            } catch (_: Exception) {
                _uiState.update { it.copy(submitting = false, submitFailed = true) }
            }
        }
    }
}
