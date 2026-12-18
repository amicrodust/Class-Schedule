@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amicrodust.classschedule.feature.course

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.CourseColorPalette
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.ui.ConfirmDialog
import com.amicrodust.classschedule.ui.LabeledDropdown
import com.amicrodust.classschedule.ui.SectionHeader
import com.amicrodust.classschedule.ui.conflictLine
import com.amicrodust.classschedule.ui.firstIssueMessage
import com.amicrodust.classschedule.ui.issueMessage
import com.amicrodust.classschedule.ui.parityLabel
import com.amicrodust.classschedule.ui.weekdayLabel

@Composable
fun CourseEditRoute(
    onDone: () -> Unit,
    viewModel: CourseEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.savedCourseId) {
        if (state.savedCourseId != null) onDone()
    }
    BackHandler(enabled = state.isDirty && !showDiscardDialog && !state.showConflictDialog) {
        showDiscardDialog = true
    }

    val handleBack: () -> Unit = {
        if (state.isDirty) showDiscardDialog = true else onDone()
    }

    if (state.loadFailed) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.edit_course_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDone) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.course_not_found))
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.form.courseId != null) stringResource(R.string.edit_course_title)
                        else stringResource(R.string.add_course_title),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = !state.loading && !state.saving) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            CourseEditBody(
                state = state,
                onNameChange = viewModel::onNameChange,
                onTeacherChange = viewModel::onTeacherChange,
                onClassroomChange = viewModel::onClassroomChange,
                onNoteChange = viewModel::onNoteChange,
                onColorSelected = viewModel::onColorSelected,
                onAddSession = viewModel::addSession,
                onRemoveSession = viewModel::removeSession,
                onUpdateSession = viewModel::updateSession,
                onSave = viewModel::save,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }

    if (state.showConflictDialog) {
        ConfirmDialog(
            title = stringResource(R.string.conflict_dialog_title),
            confirmText = stringResource(R.string.save_anyway),
            dismissText = stringResource(R.string.back_to_edit),
            onConfirm = viewModel::confirmConflictAndSave,
            onDismiss = viewModel::dismissConflictDialog,
        ) {
            Text(stringResource(R.string.conflict_dialog_message, state.conflicts.size))
            Spacer(Modifier.height(6.dp))
            state.conflicts.take(20).forEach { conflict ->
                Text(conflictLine(conflict), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(2.dp))
            }
            if (state.conflicts.size > 20) {
                Text(stringResource(R.string.more_conflicts, state.conflicts.size - 20))
            }
        }
    }

    if (showDiscardDialog) {
        ConfirmDialog(
            title = stringResource(R.string.discard_changes_title),
            confirmText = stringResource(R.string.discard_changes_confirm),
            dismissText = stringResource(R.string.action_keep_editing),
            onConfirm = {
                showDiscardDialog = false
                onDone()
            },
            onDismiss = { showDiscardDialog = false },
            destructive = true,
        ) {
            Text(stringResource(R.string.discard_changes_message))
        }
    }
}

@Composable
private fun CourseEditBody(
    state: CourseEditUiState,
    onNameChange: (String) -> Unit,
    onTeacherChange: (String) -> Unit,
    onClassroomChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onColorSelected: (Int?) -> Unit,
    onAddSession: () -> Unit,
    onRemoveSession: (Long) -> Unit,
    onUpdateSession: (Long, (SessionDraft) -> SessionDraft) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nameError = firstIssueMessage(state.issues, IssueFields.NAME)
    val teacherError = firstIssueMessage(state.issues, IssueFields.TEACHER)
    val classroomError = firstIssueMessage(state.issues, IssueFields.CLASSROOM)
    val noteError = firstIssueMessage(state.issues, IssueFields.NOTE)
    val sessionsError = firstIssueMessage(state.issues, IssueFields.SESSIONS)

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.form.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.field_course_name)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = {
                Text(nameError ?: stringResource(R.string.course_name_helper))
            },
        )
        OutlinedTextField(
            value = state.form.teacher,
            onValueChange = onTeacherChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.field_teacher)) },
            singleLine = true,
            isError = teacherError != null,
            supportingText = teacherError?.let { { Text(it) } },
        )
        OutlinedTextField(
            value = state.form.classroom,
            onValueChange = onClassroomChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.field_classroom)) },
            singleLine = true,
            isError = classroomError != null,
            supportingText = classroomError?.let { { Text(it) } },
        )
        OutlinedTextField(
            value = state.form.note,
            onValueChange = onNoteChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.field_note)) },
            minLines = 3,
            maxLines = 6,
            isError = noteError != null,
            supportingText = noteError?.let { { Text(it) } },
        )

        SectionHeader(stringResource(R.string.field_color))
        ColorSelector(selected = state.form.colorArgb, onSelect = onColorSelected)

        SectionHeader(stringResource(R.string.sessions_section_edit_title))
        if (sessionsError != null) {
            Text(sessionsError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        state.form.sessions.forEachIndexed { index, draft ->
            SessionEditorCard(
                position = index + 1,
                draft = draft,
                totalWeeks = state.totalWeeks,
                periodCount = state.periodCount,
                errors = state.issues.filter { it.field == IssueFields.session(index) },
                onUpdate = { transform -> onUpdateSession(draft.key, transform) },
                onRemove = { onRemoveSession(draft.key) },
            )
        }
        OutlinedButton(onClick = onAddSession, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.add_session))
        }

        if (state.saveFailed) {
            Text(
                stringResource(R.string.save_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Button(
            onClick = onSave,
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.saving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.action_save))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSelector(selected: Int?, onSelect: (Int?) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ColorSwatch(argb = null, selected = selected == null, onClick = { onSelect(null) })
        CourseColorPalette.forEachIndexed { index, argb ->
            ColorSwatch(
                argb = argb,
                selected = selected == argb,
                index = index,
                onClick = { onSelect(argb) },
            )
        }
    }
}

@Composable
private fun ColorSwatch(argb: Int?, selected: Boolean, index: Int? = null, onClick: () -> Unit) {
    val description = if (argb == null) {
        stringResource(R.string.color_default_description)
    } else {
        stringResource(R.string.color_number, (index ?: 0) + 1)
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                else Modifier,
            )
            .semantics { contentDescription = description }
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(argb?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (argb == null && !selected) {
                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            if (argb == null && selected) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        if (selected && argb != null) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.padding(2.dp).size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionEditorCard(
    position: Int,
    draft: SessionDraft,
    totalWeeks: Int,
    periodCount: Int,
    errors: List<com.amicrodust.classschedule.core.model.Issue>,
    onUpdate: ((SessionDraft) -> SessionDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.session_number, position),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.remove_session))
                }
            }
            LabeledDropdown(
                label = stringResource(R.string.field_day),
                value = draft.dayOfWeek,
                options = (1..7).toList(),
                optionLabel = { weekdayLabel(it) },
                onSelect = { day -> onUpdate { it.copy(dayOfWeek = day) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledDropdown(
                    label = stringResource(R.string.field_start_period),
                    value = draft.startPeriod,
                    options = (1..periodCount).toList(),
                    optionLabel = { stringResource(R.string.period_short, it) },
                    onSelect = { period ->
                        onUpdate { it.copy(startPeriod = period, endPeriod = maxOf(it.endPeriod, period)) }
                    },
                    modifier = Modifier.weight(1f),
                )
                LabeledDropdown(
                    label = stringResource(R.string.field_end_period),
                    value = draft.endPeriod,
                    options = (1..periodCount).toList(),
                    optionLabel = { stringResource(R.string.period_short, it) },
                    onSelect = { period -> onUpdate { it.copy(endPeriod = period) } },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledDropdown(
                    label = stringResource(R.string.field_start_week),
                    value = draft.startWeek,
                    options = (1..totalWeeks).toList(),
                    optionLabel = { stringResource(R.string.week_short, it) },
                    onSelect = { week ->
                        onUpdate { it.copy(startWeek = week, endWeek = maxOf(it.endWeek, week)) }
                    },
                    modifier = Modifier.weight(1f),
                )
                LabeledDropdown(
                    label = stringResource(R.string.field_end_week),
                    value = draft.endWeek,
                    options = (1..totalWeeks).toList(),
                    optionLabel = { stringResource(R.string.week_short, it) },
                    onSelect = { week -> onUpdate { it.copy(endWeek = week) } },
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                stringResource(R.string.field_parity),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeekParity.entries.forEach { parity ->
                    FilterChip(
                        selected = draft.parity == parity,
                        onClick = { onUpdate { it.copy(parity = parity) } },
                        label = { Text(parityLabel(parity)) },
                    )
                }
            }
            errors.forEach { issue ->
                Text(
                    issueMessage(issue),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
