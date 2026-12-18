@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amicrodust.classschedule.feature.imports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.domain.SessionConflict
import com.amicrodust.classschedule.ui.ConfirmDialog
import com.amicrodust.classschedule.ui.conflictLine
import com.amicrodust.classschedule.ui.issueLineWithField
import com.amicrodust.classschedule.ui.issueMessage
import com.amicrodust.classschedule.ui.sessionSummary

@Composable
fun ImportRoute(
    onDone: () -> Unit,
    onBack: () -> Unit,
    viewModel: ImportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onFilePicked(uri)
    }
    val createCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ImportTemplateFactory.mimeType(ImportFormat.CSV)),
    ) { uri -> if (uri != null) viewModel.exportTemplate(ImportFormat.CSV, uri) }
    val createXlsx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ImportTemplateFactory.mimeType(ImportFormat.XLSX)),
    ) { uri -> if (uri != null) viewModel.exportTemplate(ImportFormat.XLSX, uri) }
    val createIcs = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ImportTemplateFactory.mimeType(ImportFormat.ICS)),
    ) { uri -> if (uri != null) viewModel.exportTemplate(ImportFormat.ICS, uri) }

    LaunchedEffect(state.messageRes) {
        val message = state.messageRes
        if (message != null) {
            snackbarHostState.showSnackbar(context.getString(message))
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        ImportContent(
            state = state,
            onChooseFile = { openDocument.launch(arrayOf("*/*")) },
            onExportCsv = { createCsv.launch(ImportTemplateFactory.filename(ImportFormat.CSV)) },
            onExportXlsx = { createXlsx.launch(ImportTemplateFactory.filename(ImportFormat.XLSX)) },
            onExportIcs = { createIcs.launch(ImportTemplateFactory.filename(ImportFormat.ICS)) },
            onReplaceModeChange = viewModel::setReplaceMode,
            onRequestApply = viewModel::requestApply,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }

    val replaceAnalysis = state.analysis
    if (state.showReplaceConfirm && replaceAnalysis != null) {
        val analysis = replaceAnalysis
        ConfirmDialog(
            title = stringResource(R.string.import_replace_confirm_title),
            confirmText = stringResource(R.string.import_replace_confirm_action),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = viewModel::confirmReplace,
            onDismiss = viewModel::dismissReplaceConfirm,
            destructive = true,
        ) {
            Text(
                stringResource(
                    R.string.import_replace_confirm_message,
                    analysis.existingCourseCount,
                    analysis.existingSessionCount,
                    analysis.existingEventCount,
                ),
            )
            val conflicts = analysis.internalConflicts.size
            if (conflicts > 0) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.import_replace_with_conflicts, conflicts))
            }
        }
    }

    if (state.showConflictConfirm && replaceAnalysis != null) {
        val analysis = replaceAnalysis
        val conflictCount = analysis.internalConflicts.size + analysis.existingConflicts.size
        ConfirmDialog(
            title = stringResource(R.string.import_conflict_confirm_title),
            confirmText = stringResource(R.string.import_conflict_confirm_action),
            dismissText = stringResource(R.string.back_to_check),
            onConfirm = viewModel::confirmConflicts,
            onDismiss = viewModel::dismissConflictConfirm,
        ) {
            Text(stringResource(R.string.import_conflict_confirm_message, conflictCount))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.import_conflict_confirm_detail))
        }
    }

    val result = state.result
    if (state.showResult && result != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.import_result_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            if (result.replaced) R.string.import_result_replaced else R.string.import_result_merged,
                            result.courseCount,
                            result.sessionCount,
                        ),
                    )
                    if (result.skippedDuplicateSessions > 0) {
                        Text(stringResource(R.string.import_result_skipped, result.skippedDuplicateSessions))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDone) { Text(stringResource(R.string.import_result_view_timetable)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportContent(
    state: ImportUiState,
    onChooseFile: () -> Unit,
    onExportCsv: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportIcs: () -> Unit,
    onReplaceModeChange: (Boolean) -> Unit,
    onRequestApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "intro") {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.import_intro_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.import_intro_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "choose-file") {
            Button(
                onClick = onChooseFile,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(stringResource(R.string.import_choose_file)) }
        }

        if (state.busy) {
            item(key = "busy") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.import_busy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        state.readFailure?.let { issue ->
            item(key = "read-failure") {
                ErrorCard(stringResource(R.string.import_read_failure_title), listOf(issue))
            }
        }

        item(key = "templates") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.import_templates_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.import_templates_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedButton(onClick = onExportCsv, enabled = !state.busy) {
                        Text(stringResource(R.string.import_template_csv))
                    }
                    OutlinedButton(onClick = onExportXlsx, enabled = !state.busy) {
                        Text(stringResource(R.string.import_template_xlsx))
                    }
                    OutlinedButton(onClick = onExportIcs, enabled = !state.busy) {
                        Text(stringResource(R.string.import_template_ics))
                    }
                }
            }
        }

        item(key = "format-help") {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.import_help_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.import_help_csv_xlsx),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.import_help_ics),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val parse = state.parse
        if (parse != null) {
            item(key = "parse-summary") {
                ParseSummaryCard(state.fileName, parse)
            }
            if (!parse.fatal) {
                if (parse.errors.isNotEmpty()) {
                    item(key = "parse-errors") {
                        ErrorCard(
                            stringResource(R.string.import_errors_title, parse.errors.size),
                            parse.errors,
                        )
                    }
                }
                if (parse.warnings.isNotEmpty()) {
                    item(key = "parse-warnings") {
                        WarningCard(
                            stringResource(R.string.import_warnings_title, parse.warnings.size),
                            parse.warnings,
                        )
                    }
                }
                if (parse.canImport) {
                    item(key = "mode") {
                        ImportModeCard(state, onReplaceModeChange)
                    }
                }
                val analysis = state.analysis
                if (analysis != null && parse.canImport) {
                    if (!state.replaceMode && analysis.duplicateWithExisting > 0) {
                        item(key = "duplicates") {
                            Text(
                                stringResource(R.string.import_duplicates_with_existing, analysis.duplicateWithExisting),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (analysis.internalConflicts.isNotEmpty()) {
                        item(key = "internal-conflicts") {
                            ConflictCard(
                                stringResource(R.string.import_internal_conflicts_title, analysis.internalConflicts.size),
                                analysis.internalConflicts,
                            )
                        }
                    }
                    if (!state.replaceMode && analysis.existingConflicts.isNotEmpty()) {
                        item(key = "existing-conflicts") {
                            ConflictCard(
                                stringResource(R.string.import_existing_conflicts_title, analysis.existingConflicts.size),
                                analysis.existingConflicts,
                            )
                        }
                    }
                }
                if (parse.courses.isNotEmpty()) {
                    item(key = "preview-header") {
                        Text(
                            stringResource(R.string.import_preview_courses, parse.courses.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    val previewCourses = parse.courses.take(20)
                    items(previewCourses, key = { "course-${it.name}" }) { course ->
                        ImportedCourseCard(course)
                    }
                    if (parse.courses.size > previewCourses.size) {
                        item(key = "preview-more") {
                            Text(
                                stringResource(R.string.import_preview_more, parse.courses.size - previewCourses.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (parse.canImport) {
                    item(key = "apply") {
                        Button(
                            onClick = onRequestApply,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            if (state.busy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (state.replaceMode) stringResource(R.string.import_apply_replace)
                                    else stringResource(R.string.import_apply_merge),
                                )
                            }
                        }
                    }
                } else if (parse.errors.isNotEmpty()) {
                    item(key = "fix-hint") {
                        Text(
                            stringResource(R.string.import_fix_errors_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (state.applyFailed) {
                    item(key = "apply-failed") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    stringResource(R.string.import_apply_failed_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    stringResource(R.string.import_apply_failed_message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            } else if (parse.errors.isNotEmpty()) {
                item(key = "fatal-errors") {
                    ErrorCard(
                        stringResource(R.string.import_errors_title, parse.errors.size),
                        parse.errors,
                    )
                }
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ParseSummaryCard(fileName: String, parse: ImportParseResult) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.import_parse_summary_title, fileName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!parse.fatal) {
                val sessionCount = parse.courses.sumOf { it.sessions.size }
                Text(
                    stringResource(
                        R.string.import_parse_summary_detail,
                        parse.format.displayName,
                        parse.courses.size,
                        sessionCount,
                        parse.rowCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(title: String, issues: List<Issue>) {
    IssueCard(
        title = title,
        issues = issues,
        container = MaterialTheme.colorScheme.errorContainer,
        content = MaterialTheme.colorScheme.onErrorContainer,
    )
}

@Composable
private fun WarningCard(title: String, issues: List<Issue>) {
    IssueCard(
        title = title,
        issues = issues,
        container = MaterialTheme.colorScheme.tertiaryContainer,
        content = MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

@Composable
private fun IssueCard(title: String, issues: List<Issue>, container: Color, content: Color) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = content)
            issues.take(30).forEach { issue ->
                Text(issueLineWithField(issue), style = MaterialTheme.typography.bodySmall, color = content)
            }
            if (issues.size > 30) {
                Text(
                    stringResource(R.string.issues_more, issues.size - 30),
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                )
            }
        }
    }
}

@Composable
private fun ConflictCard(title: String, conflicts: List<SessionConflict>) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            conflicts.take(15).forEach { conflict ->
                Text(
                    conflictLine(conflict),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            if (conflicts.size > 15) {
                Text(
                    stringResource(R.string.more_conflicts, conflicts.size - 15),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ImportModeCard(state: ImportUiState, onReplaceModeChange: (Boolean) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(4.dp)) {
            ModeOption(
                title = stringResource(R.string.import_mode_merge),
                description = stringResource(R.string.import_mode_merge_description),
                selected = !state.replaceMode,
                onClick = { onReplaceModeChange(false) },
            )
            ModeOption(
                title = stringResource(R.string.import_mode_replace),
                description = stringResource(
                    R.string.import_mode_replace_description,
                    state.analysis?.existingCourseCount ?: 0,
                    state.analysis?.existingSessionCount ?: 0,
                    state.analysis?.existingEventCount ?: 0,
                ),
                selected = state.replaceMode,
                onClick = { onReplaceModeChange(true) },
            )
        }
    }
}

@Composable
private fun ModeOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f).padding(top = 3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ImportedCourseCard(course: ImportedCourse) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(course.name, style = MaterialTheme.typography.titleSmall)
            val secondary = listOf(course.teacher, course.classroom)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (secondary.isNotBlank()) {
                Text(
                    secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            course.sessions.take(6).forEach { session ->
                Text(
                    sessionSummary(
                        CourseSession(
                            courseId = 0L,
                            dayOfWeek = session.dayOfWeek,
                            startPeriod = session.startPeriod,
                            endPeriod = session.endPeriod,
                            startWeek = session.startWeek,
                            endWeek = session.endWeek,
                            parity = session.parity,
                        ),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (course.sessions.size > 6) {
                Text(
                    stringResource(R.string.import_preview_more_sessions, course.sessions.size - 6),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
