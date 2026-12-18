@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amicrodust.classschedule.feature.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.ui.ConfirmDialog
import com.amicrodust.classschedule.ui.LabeledValueRow
import com.amicrodust.classschedule.ui.SectionHeader
import com.amicrodust.classschedule.ui.courseColorArgb
import com.amicrodust.classschedule.ui.courseContainerColor
import com.amicrodust.classschedule.ui.dateMonthDayLabel
import com.amicrodust.classschedule.ui.eventTimeLabel
import com.amicrodust.classschedule.ui.sessionSummary

@Composable
fun CourseDetailRoute(
    onBack: () -> Unit,
    onEditCourse: (Long) -> Unit,
    onAddEvent: (Long) -> Unit,
    onEditEvent: (Long) -> Unit,
    onOpenCopiedCourse: (Long) -> Unit,
    viewModel: CourseDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }
    LaunchedEffect(state.copiedCourseId) {
        val id = state.copiedCourseId
        if (id != null) {
            viewModel.consumeCopied()
            onOpenCopiedCourse(id)
        }
    }
    CourseDetailContent(
        state = state,
        onBack = onBack,
        onEditCourse = { state.course?.let { onEditCourse(it.course.id) } },
        onAddEvent = { state.course?.let { onAddEvent(it.course.id) } },
        onEditEvent = onEditEvent,
        onToggleEvent = viewModel::toggleEventDone,
        onDuplicate = viewModel::duplicateCourse,
        onDelete = viewModel::deleteCourse,
    )
}

@Composable
fun CourseDetailContent(
    state: CourseDetailUiState,
    onBack: () -> Unit,
    onEditCourse: () -> Unit,
    onAddEvent: () -> Unit,
    onEditEvent: (Long) -> Unit,
    onToggleEvent: (Long, Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.course?.course?.name ?: stringResource(R.string.course_detail_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.course != null) {
                        IconButton(onClick = onEditCourse) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_course))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.course == null -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(R.string.course_not_found),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.action_back)) }
            }

            else -> CourseDetailBody(
                state = state,
                onEditCourse = onEditCourse,
                onAddEvent = onAddEvent,
                onEditEvent = onEditEvent,
                onToggleEvent = onToggleEvent,
                onDuplicate = onDuplicate,
                onRequestDelete = { showDeleteDialog = true },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }

    val course = state.course
    if (showDeleteDialog && course != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_course_title),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showDeleteDialog = false
                onDelete()
            },
            onDismiss = { showDeleteDialog = false },
            destructive = true,
        ) {
            Text(
                stringResource(
                    R.string.delete_course_message,
                    course.course.name,
                    course.sessions.size,
                    state.events.size,
                ),
            )
        }
    }
}

@Composable
private fun CourseDetailBody(
    state: CourseDetailUiState,
    onEditCourse: () -> Unit,
    onAddEvent: () -> Unit,
    onEditEvent: (Long) -> Unit,
    onToggleEvent: (Long, Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = state.course ?: return
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CourseHeader(item)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.duplicate_course))
            }
            OutlinedButton(onClick = onRequestDelete, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
            }
        }

        SectionHeader(stringResource(R.string.sessions_section_title, item.sessions.size))
        if (item.sessions.isEmpty()) {
            Text(
                stringResource(R.string.no_sessions_for_course),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            item.sessions.forEach { session ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = sessionSummary(session),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }

        SectionHeader(stringResource(R.string.events_section_title, state.events.size))
        OutlinedButton(onClick = onAddEvent, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.add_event))
        }
        if (state.events.isEmpty()) {
            Text(
                stringResource(R.string.no_events_for_course),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            state.events.forEach { event ->
                EventRow(
                    event = event,
                    onToggle = { checked -> onToggleEvent(event.id, checked) },
                    onClick = { onEditEvent(event.id) },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CourseHeader(item: CourseWithSessions) {
    val accent = Color(courseColorArgb(item.course))
    Surface(
        shape = MaterialTheme.shapes.large,
        color = courseContainerColor(courseColorArgb(item.course)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = accent,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(width = 6.dp, height = 28.dp),
                ) {}
                Spacer(Modifier.size(10.dp))
                Text(
                    item.course.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (item.course.teacher.isNotBlank()) {
                LabeledValueRow(stringResource(R.string.field_teacher), item.course.teacher)
            }
            if (item.course.classroom.isNotBlank()) {
                LabeledValueRow(stringResource(R.string.field_classroom), item.course.classroom)
            }
            if (item.course.note.isNotBlank()) {
                LabeledValueRow(stringResource(R.string.field_note), item.course.note)
            }
        }
    }
}

@Composable
private fun EventRow(
    event: CourseEvent,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = event.isDone, onCheckedChange = onToggle)
            Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (event.isDone) TextDecoration.LineThrough else null,
                    color = if (event.isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val date = dateMonthDayLabel(event.date)
                val time = eventTimeLabel(event)
                Text(
                    text = "$date · $time",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (event.note.isNotBlank()) {
                    Text(
                        text = event.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
