package com.amicrodust.classschedule.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.Semester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AppUiState(
    val loaded: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val semester: Semester? = null,
)

@HiltViewModel
class AppViewModel @Inject constructor(
    repository: ClassScheduleRepository,
) : ViewModel() {
    val uiState: StateFlow<AppUiState> = combine(
        repository.preferences,
        repository.observeSemester(),
    ) { preferences, semester ->
        AppUiState(loaded = true, preferences = preferences, semester = semester)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())
}
