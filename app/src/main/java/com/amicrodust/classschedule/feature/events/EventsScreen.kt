package com.amicrodust.classschedule.feature.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.EventWithCourse
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.ui.AppScaffold
import com.amicrodust.classschedule.ui.ConfirmDialog
import com.amicrodust.classschedule.ui.MainTab
import com.amicrodust.classschedule.ui.dateFullLabel
import com.amicrodust.classschedule.ui.eventTimeLabel
import com.amicrodust.classschedule.ui.formatMinutes
import com.amicrodust.classschedule.ui.weekdayLabel

@Composable
fun EventsRoute(
    onTabSelected: (MainTab) -> Unit,
    onEditEvent: (Long) -> Unit,
    onGoToTimetable: () -> Unit,
    viewModel: EventsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<EventWithCourse?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshToday() }

    AppScaffold(
        selectedTab = MainTab.EVENTS,
        onTabSelected = onTabSelected,
        title = stringResource(R.string.events_title),
        subtitle = dateFullLabel(state.today),
    ) { padding ->
        EventsContent(
            state = state,
            onToggleDone = viewModel::toggleDone,
            onEditEvent = onEditEvent,
            onDeleteRequest = { pendingDelete = it },
            onGoToTimetable = onGoToTimetable,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.delete_event_title),
            confirmText = stringResource(R.string.action_delete),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                pendingDelete = null
                viewModel.deleteEvent(target)
            },
            onDismiss = { pendingDelete = null },
            destructive = true,
        ) {
            Text(stringResource(R.string.delete_event_message, target.event.title))
        }
    }
}

@Composable
fun EventsContent(
    state: EventsUiState,
    onToggleDone: (EventWithCourse, Boolean) -> Unit,
    onEditEvent: (Long) -> Unit,
    onDeleteRequest: (EventWithCourse) -> Unit,
    onGoToTimetable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.loading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!state.hasCourses) {
            item(key = "no-courses-guide") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.events_no_courses_guide),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onGoToTimetable) {
                            Text(stringResource(R.string.go_to_timetable))
                        }
                    }
                }
            }
        }

        item(key = "today-courses-header") {
            SectionTitle(stringResource(R.string.today_courses_title))
        }
        if (state.todayCourses.isEmpty()) {
            item(key = "today-courses-empty") {
                Text(
                    stringResource(R.string.today_courses_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.todayCourses, key = { "today-course-${it.course.id}-${it.session.id}" }) { item ->
                TodayCourseRow(item, state.periods)
            }
        }

        item(key = "today-events-header") {
            SectionTitle(stringResource(R.string.today_events_title))
        }
        if (state.todayEvents.isEmpty()) {
            item(key = "today-events-empty") {
                Text(
                    stringResource(R.string.today_events_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.todayEvents, key = { "event-${it.event.id}" }) { event ->
                EventCard(
                    item = event,
                    onToggle = { checked -> onToggleDone(event, checked) },
                    onClick = { onEditEvent(event.event.id) },
                    onDelete = { onDeleteRequest(event) },
                )
            }
        }

        item(key = "upcoming-header") {
            SectionTitle(stringResource(R.string.upcoming_events_title))
        }
        if (state.upcomingEvents.isEmpty()) {
            item(key = "upcoming-empty") {
                Text(
                    stringResource(R.string.upcoming_events_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.upcomingEvents, key = { "event-${it.event.id}" }) { event ->
                EventCard(
                    item = event,
                    onToggle = { checked -> onToggleDone(event, checked) },
                    onClick = { onEditEvent(event.event.id) },
                    onDelete = { onDeleteRequest(event) },
                )
            }
        }

        if (state.overdueEvents.isNotEmpty()) {
            item(key = "overdue-header") {
                SectionTitle(stringResource(R.string.overdue_events_title))
            }
            items(state.overdueEvents, key = { "event-${it.event.id}" }) { event ->
                EventCard(
                    item = event,
                    onToggle = { checked -> onToggleDone(event, checked) },
                    onClick = { onEditEvent(event.event.id) },
                    onDelete = { onDeleteRequest(event) },
                )
            }
        }

        item(key = "completed-header") {
            SectionTitle(stringResource(R.string.completed_events_title))
        }
        if (state.completedEvents.isEmpty()) {
            item(key = "completed-empty") {
                Text(
                    stringResource(R.string.completed_events_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.completedEvents, key = { "event-${it.event.id}" }) { event ->
                EventCard(
                    item = event,
                    onToggle = { checked -> onToggleDone(event, checked) },
                    onClick = { onEditEvent(event.event.id) },
                    onDelete = { onDeleteRequest(event) },
                )
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun TodayCourseRow(item: TodayCourseItem, periods: List<PeriodSlot>) {
    val start = periods.firstOrNull { it.index == item.session.startPeriod }?.startMinute
    val end = periods.firstOrNull { it.index == item.session.endPeriod }?.endMinute
    val time = if (start != null && end != null) {
        formatMinutes(start) + "–" + formatMinutes(end)
    } else {
        ""
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(84.dp)) {
                Text(
                    stringResource(R.string.period_range_short, item.session.startPeriod, item.session.endPeriod),
                    style = MaterialTheme.typography.labelLarge,
                )
                if (time.isNotEmpty()) {
                    Text(
                        time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.course.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val secondary = listOf(item.course.classroom, item.course.teacher)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (secondary.isNotBlank()) {
                    Text(
                        secondary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EventCard(
    item: EventWithCourse,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val event = item.event
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(checked = event.isDone, onCheckedChange = onToggle)
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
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
                Text(
                    text = "${
                        stringResource(
                            R.string.date_month_day_weekday,
                            event.date.monthValue,
                            event.date.dayOfMonth,
                            weekdayLabel(event.date.dayOfWeek.value),
                        )
                    } · ${eventTimeLabel(event)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = item.courseName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete_event))
            }
        }
    }
}
