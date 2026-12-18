package com.amicrodust.classschedule.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueFields
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.ui.AppTimePickerDialog
import com.amicrodust.classschedule.ui.formatMinutes
import com.amicrodust.classschedule.ui.issueMessage

private data class TimeEditTarget(val index: Int, val isStart: Boolean, val minute: Int)

/** Shared period time editor used by first-run onboarding and the period settings screen. */
@Composable
fun PeriodTimesList(
    periods: List<PeriodSlot>,
    onStartTimeSelected: (Int, Int) -> Unit,
    onEndTimeSelected: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    issues: List<Issue> = emptyList(),
    showIssues: Boolean = false,
    trailingContent: (@Composable (PeriodSlot) -> Unit)? = null,
) {
    var editing by remember { mutableStateOf<TimeEditTarget?>(null) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        periods.forEach { slot ->
            val slotIssues = if (showIssues) {
                issues.filter { it.field == IssueFields.period(slot.index) }
            } else {
                emptyList()
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.period_number, slot.index),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        trailingContent?.invoke(slot)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { editing = TimeEditTarget(slot.index, true, slot.startMinute) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.period_start_time, formatMinutes(slot.startMinute)),
                                textAlign = TextAlign.Center,
                            )
                        }
                        OutlinedButton(
                            onClick = { editing = TimeEditTarget(slot.index, false, slot.endMinute) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.period_end_time, formatMinutes(slot.endMinute)),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    slotIssues.forEach { issue ->
                        Text(
                            text = issueMessage(issue),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
    val target = editing
    if (target != null) {
        AppTimePickerDialog(
            title = stringResource(
                if (target.isStart) R.string.pick_start_time else R.string.pick_end_time,
                target.index,
            ),
            initialMinute = target.minute,
            onConfirm = { minute ->
                if (target.isStart) {
                    onStartTimeSelected(target.index, minute)
                } else {
                    onEndTimeSelected(target.index, minute)
                }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}
