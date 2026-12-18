package com.amicrodust.classschedule.feature.imports

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.ImportApplySummary
import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.reminder.ReminderScheduler
import com.amicrodust.classschedule.domain.ConflictDetector
import com.amicrodust.classschedule.domain.ImportMergePlanner
import com.amicrodust.classschedule.domain.NamedCourse
import com.amicrodust.classschedule.domain.SessionConflict
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class ImportAnalysis(
    val internalConflicts: List<SessionConflict>,
    val existingConflicts: List<SessionConflict>,
    val duplicateWithExisting: Int,
    val existingCourseCount: Int,
    val existingSessionCount: Int,
    val existingEventCount: Int,
)

data class ImportUiState(
    val busy: Boolean = false,
    val fileName: String = "",
    val parse: ImportParseResult? = null,
    val analysis: ImportAnalysis? = null,
    val replaceMode: Boolean = false,
    val showReplaceConfirm: Boolean = false,
    val showConflictConfirm: Boolean = false,
    val result: ImportApplySummary? = null,
    val showResult: Boolean = false,
    val messageRes: Int? = null,
    val readFailure: Issue? = null,
    val applyFailed: Boolean = false,
)

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val repository: ClassScheduleRepository,
    private val scheduler: ReminderScheduler,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    fun onFilePicked(uri: Uri) {
        if (_uiState.value.busy) return
        _uiState.value = ImportUiState(busy = true)
        viewModelScope.launch {
            val fileName = queryDisplayName(uri) ?: "schedule"
            val mimeType = context.contentResolver.getType(uri)
            when (val outcome = readBounded(uri)) {
                ReadOutcome.TooLarge -> {
                    _uiState.update {
                        it.copy(
                            busy = false,
                            readFailure = Issue(
                                IssueCode.IMPORT_TOO_LARGE,
                                args = listOf((ImportLimits.XLSX_MAX_BYTES / 1024).toString()),
                            ),
                        )
                    }
                    return@launch
                }
                ReadOutcome.Failed -> {
                    _uiState.update {
                        it.copy(busy = false, readFailure = Issue(IssueCode.IMPORT_FILE_READ_FAILED))
                    }
                    return@launch
                }
                is ReadOutcome.Success -> {
                    val semester = repository.getSemester()
                    val periods = repository.getPeriods()
                    if (semester == null) {
                        _uiState.update {
                            it.copy(busy = false, readFailure = Issue(IssueCode.IMPORT_FILE_READ_FAILED))
                        }
                        return@launch
                    }
                    val importContext = ImportContext(
                        totalWeeks = semester.totalWeeks,
                        periods = periods,
                        semesterStart = semester.firstWeekMonday,
                        zoneId = ZoneId.systemDefault(),
                    )
                    val parse = withContext(Dispatchers.Default) {
                        ImportFormatRegistry.parse(fileName, mimeType, outcome.bytes, importContext)
                    }
                    val existing = repository.getCoursesSnapshot()
                    val events = repository.getEventsSnapshot()
                    val analysis = analyze(parse, existing, events.size)
                    _uiState.value = ImportUiState(
                        busy = false,
                        fileName = fileName,
                        parse = parse,
                        analysis = analysis,
                    )
                }
            }
        }
    }

    private fun analyze(
        parse: ImportParseResult,
        existing: List<CourseWithSessions>,
        existingEventCount: Int,
    ): ImportAnalysis {
        val incoming = parse.courses.mapIndexed { index, course ->
            NamedCourse(
                key = -1L - index,
                name = course.name,
                sessions = course.sessions.map { it.toCourseSession() },
            )
        }
        val internal = incoming.flatMap { ConflictDetector.findWithin(it) } +
            ConflictDetector.findAmong(incoming)
        val existingNames = existing.map(NamedCourse::from)
        val existingConflicts = ConflictDetector.findAgainst(incoming, existingNames)
        val duplicates = ImportMergePlanner.plan(
            existing = existing,
            incoming = parse.courses,
            replaceExisting = false,
            semesterId = 1L,
        ).skippedDuplicateSessions
        return ImportAnalysis(
            internalConflicts = internal,
            existingConflicts = existingConflicts,
            duplicateWithExisting = duplicates,
            existingCourseCount = existing.size,
            existingSessionCount = existing.sumOf { it.sessions.size },
            existingEventCount = existingEventCount,
        )
    }

    fun setReplaceMode(replace: Boolean) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(replaceMode = replace) }
    }

    fun requestApply() {
        val state = _uiState.value
        val parse = state.parse ?: return
        if (state.busy || !parse.canImport) return
        if (state.replaceMode) {
            _uiState.update { it.copy(showReplaceConfirm = true) }
            return
        }
        val conflicts = state.analysis?.let { it.internalConflicts.isNotEmpty() || it.existingConflicts.isNotEmpty() } == true
        if (conflicts) {
            _uiState.update { it.copy(showConflictConfirm = true) }
        } else {
            applyImport()
        }
    }

    fun dismissReplaceConfirm() {
        _uiState.update { it.copy(showReplaceConfirm = false) }
    }

    fun dismissConflictConfirm() {
        _uiState.update { it.copy(showConflictConfirm = false) }
    }

    fun confirmReplace() {
        _uiState.update { it.copy(showReplaceConfirm = false) }
        applyImport()
    }

    fun confirmConflicts() {
        _uiState.update { it.copy(showConflictConfirm = false) }
        applyImport()
    }

    private fun applyImport() {
        val state = _uiState.value
        val parse = state.parse ?: return
        if (state.busy) return
        val replace = state.replaceMode
        _uiState.update { it.copy(busy = true, applyFailed = false) }
        viewModelScope.launch {
            try {
                val existing = repository.getCoursesSnapshot()
                val plan = ImportMergePlanner.plan(
                    existing = existing,
                    incoming = parse.courses,
                    replaceExisting = replace,
                    semesterId = 1L,
                )
                if (replace) {
                    repository.getEventsSnapshot().forEach { event ->
                        if (event.reminderMinutesBefore != null) scheduler.cancel(event.id)
                    }
                }
                val summary = repository.applyImport(plan)
                _uiState.update { it.copy(busy = false, result = summary, showResult = true) }
            } catch (_: Exception) {
                _uiState.update { it.copy(busy = false, applyFailed = true) }
            }
        }
    }

    fun exportTemplate(format: ImportFormat, uri: Uri) {
        viewModelScope.launch {
            try {
                val semester = repository.getSemester()
                val periods = repository.getPeriods()
                val importContext = ImportContext(
                    totalWeeks = semester?.totalWeeks ?: 20,
                    periods = periods,
                    semesterStart = semester?.firstWeekMonday ?: LocalDate.now(),
                    zoneId = ZoneId.systemDefault(),
                )
                val bytes = ImportTemplateFactory.bytes(format, importContext)
                val written = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(bytes)
                        output.flush()
                        true
                    } ?: false
                }
                _uiState.update {
                    it.copy(
                        messageRes = if (written) R.string.import_template_saved else R.string.import_template_failed,
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(messageRes = R.string.import_template_failed) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private sealed interface ReadOutcome {
        data class Success(val bytes: ByteArray) : ReadOutcome
        data object TooLarge : ReadOutcome
        data object Failed : ReadOutcome
    }

    private suspend fun readBounded(uri: Uri): ReadOutcome = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext ReadOutcome.Failed
            input.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > ImportLimits.XLSX_MAX_BYTES) return@withContext ReadOutcome.TooLarge
                    out.write(buffer, 0, read)
                }
                ReadOutcome.Success(out.toByteArray())
            }
        } catch (_: Exception) {
            ReadOutcome.Failed
        }
    }
}

private fun ImportedSession.toCourseSession(): CourseSession = CourseSession(
    courseId = 0L,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    startWeek = startWeek,
    endWeek = endWeek,
    parity = parity,
)
