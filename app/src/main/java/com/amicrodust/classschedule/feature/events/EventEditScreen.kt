@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amicrodust.classschedule.feature.events

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.ui.AppDatePickerDialog
import com.amicrodust.classschedule.ui.AppTimePickerDialog
import com.amicrodust.classschedule.ui.ConfirmDialog
import com.amicrodust.classschedule.ui.LabeledValueRow
import com.amicrodust.classschedule.ui.dateFullLabel
import com.amicrodust.classschedule.ui.firstIssueMessage
import com.amicrodust.classschedule.ui.formatMinutes
import com.amicrodust.classschedule.ui.issueMessage
import com.amicrodust.classschedule.ui.reminderLabel
import com.amicrodust.classschedule.ui.reminderOptions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventEditRoute(
    onDone: () -> Unit,
    viewModel: EventEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var timeTarget by remember { mutableStateOf<EventTimeTarget?>(null) }
    var saveHandled by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onDone() }

    LaunchedEffect(state.saved) {
        if (state.saved && !saveHandled) {
            saveHandled = true
            val form = state.form
            val needsPermission = form != null && form.reminderMinutesBefore != null && !form.isDone &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onDone()
            }
        }
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) onDone()
    }

    BackHandler(enabled = state.isDirty && !showDiscardDialog && !showDeleteDialog) {
        showDiscardDialog = true
    }
    val handleBack: () -> Unit = {
        if (state.isDirty) showDiscardDialog = true else onDone()
    }

    if (state.missing) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.edit_event_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDone) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.event_not_found))
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.eventId != null) stringResource(R.string.edit_event_title)
                        else stringResource(R.string.add_event_title),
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
        val form = state.form
        if (state.loading || form == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val titleError = firstIssueMessage(state.issues, IssueFields.TITLE)
            val noteError = firstIssueMessage(state.issues, IssueFields.NOTE)
            val timeError = firstIssueMessage(state.issues, IssueFields.TIME)
            val shownFields = setOf(IssueFields.TITLE, IssueFields.NOTE, IssueFields.TIME)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        LabeledValueRow(stringResource(R.string.event_course_label), state.courseName)
                    }
                }

                OutlinedTextField(
                    value = form.title,
                    onValueChange = viewModel::onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.field_event_title)) },
                    singleLine = true,
                    isError = titleError != null,
                    supportingText = { Text(titleError ?: stringResource(R.string.event_title_helper)) },
                )

                Text(stringResource(R.string.field_date), style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(dateFullLabel(form.date))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.event_all_day),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = form.isAllDay, onCheckedChange = viewModel::onAllDayChange)
                }

                if (!form.isAllDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.event_start_time),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            OutlinedButton(
                                onClick = { timeTarget = EventTimeTarget(isStart = true) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text(formatMinutes(form.startMinute)) }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.event_end_time),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            OutlinedButton(
                                onClick = { timeTarget = EventTimeTarget(isStart = false) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text(formatMinutes(form.endMinute)) }
                        }
                    }
                    if (timeError != null) {
                        Text(
                            timeError,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.event_all_day_helper),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(stringResource(R.string.field_reminder), style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    reminderOptions().forEach { option ->
                        FilterChip(
                            selected = form.reminderMinutesBefore == option,
                            onClick = { viewModel.onReminderSelected(option) },
                            label = { Text(reminderLabel(option)) },
                        )
                    }
                }

                OutlinedTextField(
                    value = form.note,
                    onValueChange = viewModel::onNoteChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.field_note)) },
                    minLines = 3,
                    maxLines = 6,
                    isError = noteError != null,
                    supportingText = noteError?.let { { Text(it) } },
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = form.isDone, onCheckedChange = viewModel::onDoneChange)
                    Text(stringResource(R.string.event_done_label), style = MaterialTheme.typography.bodyLarge)
                }

                if (state.showIssues) {
                    state.issues.filter { it.field !in shownFields }.forEach { issue ->
                        Text(
                            issueMessage(issue),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (state.saveFailed) {
                    Text(
                        stringResource(R.string.save_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (state.saving) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.action_save))
                    }
                }
                if (state.eventId != null) {
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.delete_event), color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showDatePicker) {
        val current = state.form?.date ?: return
        AppDatePickerDialog(
            initialDate = current,
            onConfirm = {
                viewModel.onDateSelected(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    val target = timeTarget
    val form = state.form
    if (target != null && form != null) {
        AppTimePickerDialog(
            title = stringResource(if (target.isStart) R.string.event_pick_start_time else R.string.event_pick_end_time),
            initialMinute = if (target.isStart) form.startMinute else form.endMinute,
            onConfirm = { minute ->
                if (target.isStart) viewModel.onStartMinuteSelected(minute) else viewModel.onEndMinuteSelected(minute)
                timeTarget = null
            },
            onDismiss = { timeTarget = null },
        )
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

    if (showDeleteDialog && state.eventId != null) {
        val title = state.form?.title?.ifBlank { null } ?: stringResource(R.string.untitled_event)
        ConfirmDialog(
            title = stringResource(R.string.delete_event_title),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
            destructive = true,
        ) {
            Text(stringResource(R.string.delete_event_message, title))
        }
    }
}

private data class EventTimeTarget(val isStart: Boolean)
