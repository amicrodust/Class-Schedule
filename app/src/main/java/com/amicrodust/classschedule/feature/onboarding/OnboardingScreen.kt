package com.amicrodust.classschedule.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.feature.settings.PeriodTimesList
import com.amicrodust.classschedule.ui.AppDatePickerDialog
import com.amicrodust.classschedule.ui.dateFullLabel
import com.amicrodust.classschedule.ui.issueMessage

@Composable
fun OnboardingRoute(viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingContent(
        state = state,
        onNameChange = viewModel::onNameChange,
        onDateSelected = viewModel::onDateSelected,
        onTotalWeeksChange = viewModel::onTotalWeeksChange,
        onPeriodCountChange = viewModel::changePeriodCount,
        onPeriodTimeChange = viewModel::onPeriodTimeChange,
        onShowWeekendChange = viewModel::onShowWeekendChange,
        onSubmit = viewModel::submit,
    )
}

@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    onNameChange: (String) -> Unit,
    onDateSelected: (java.time.LocalDate) -> Unit,
    onTotalWeeksChange: (String) -> Unit,
    onPeriodCountChange: (Int) -> Unit,
    onPeriodTimeChange: (Int, Int, Int) -> Unit,
    onShowWeekendChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp).size(32.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        stringResource(R.string.onboarding_heading),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Text(
                stringResource(R.string.onboarding_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = state.name,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.semester_name_label)) },
                singleLine = true,
                isError = state.showIssues && state.issues.any { it.field == IssueFields.NAME },
            )
            Text(
                stringResource(R.string.semester_name_helper),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(stringResource(R.string.first_week_monday_label), style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Default.DateRange, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(dateFullLabel(state.firstWeekMonday))
            }
            Text(
                stringResource(R.string.first_week_monday_helper),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = state.totalWeeks.toString(),
                onValueChange = onTotalWeeksChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.total_weeks_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text(stringResource(R.string.total_weeks_helper)) },
                isError = state.showIssues && state.issues.any { it.field == IssueFields.TOTAL_WEEKS },
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.periods_per_day_label),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        stringResource(R.string.periods_per_day_helper),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { onPeriodCountChange(-1) },
                    enabled = state.periods.size > 1,
                ) { Text(stringResource(R.string.action_decrease)) }
                Text(
                    state.periods.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                OutlinedButton(
                    onClick = { onPeriodCountChange(1) },
                    enabled = state.periods.size < 12,
                ) { Text(stringResource(R.string.action_increase)) }
            }

            Text(stringResource(R.string.period_times_title), style = MaterialTheme.typography.titleSmall)
            PeriodTimesList(
                periods = state.periods,
                onStartTimeSelected = { index, minute ->
                    val slot = state.periods.getOrNull(index - 1)
                    if (slot != null) onPeriodTimeChange(index, minute, slot.endMinute)
                },
                onEndTimeSelected = { index, minute ->
                    val slot = state.periods.getOrNull(index - 1)
                    if (slot != null) onPeriodTimeChange(index, slot.startMinute, minute)
                },
                issues = state.issues,
                showIssues = state.showIssues,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.show_weekend_label),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(checked = state.showWeekend, onCheckedChange = onShowWeekendChange)
            }

            if (state.showIssues && state.issues.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        state.issues.forEach { issue ->
                            Text(
                                text = issueMessage(issue),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            if (state.submitFailed) {
                Text(
                    stringResource(R.string.onboarding_submit_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Button(
                onClick = onSubmit,
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.onboarding_submit))
                }
            }
            Text(
                stringResource(R.string.onboarding_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = state.firstWeekMonday,
            onConfirm = {
                onDateSelected(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}
