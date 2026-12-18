package com.amicrodust.classschedule.feature.timetable

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.CourseSession
import com.amicrodust.classschedule.core.model.CourseWithSessions
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.domain.WeekCalculator
import com.amicrodust.classschedule.ui.AppScaffold
import com.amicrodust.classschedule.ui.MainTab
import com.amicrodust.classschedule.ui.courseColorArgb
import com.amicrodust.classschedule.ui.courseContainerColor
import com.amicrodust.classschedule.ui.dateMonthDayLabel
import com.amicrodust.classschedule.ui.formatMinutes
import com.amicrodust.classschedule.ui.weekDatesLabel
import com.amicrodust.classschedule.ui.weekdayLabel
import java.time.LocalDate

@Composable
fun TimetableRoute(
    onTabSelected: (MainTab) -> Unit,
    onOpenCourse: (Long) -> Unit,
    onAddCourse: (Int?, Int?) -> Unit,
    onOpenImport: () -> Unit,
    viewModel: TimetableViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshToday() }

    AppScaffold(
        selectedTab = MainTab.TIMETABLE,
        onTabSelected = onTabSelected,
        title = stringResource(R.string.timetable_title),
        subtitle = state.semester?.name,
        actions = {
            if (!state.loading && state.currentWeek != null && !state.isCurrentWeek) {
                TextButton(onClick = viewModel::goToCurrentWeek) {
                    Text(stringResource(R.string.back_to_current_week))
                }
            }
        },
        floatingActionButton = {
            if (!state.loading && state.semester != null && state.courses.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { onAddCourse(null, null) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_course)) },
                )
            }
        },
    ) { padding ->
        TimetableContent(
            state = state,
            modifier = Modifier.fillMaxSize().padding(padding),
            onPreviousWeek = viewModel::previousWeek,
            onNextWeek = viewModel::nextWeek,
            onBackToCurrentWeek = viewModel::goToCurrentWeek,
            onAddCourse = onAddCourse,
            onOpenCourse = onOpenCourse,
            onOpenImport = onOpenImport,
        )
    }
}

@Composable
fun TimetableContent(
    state: TimetableUiState,
    modifier: Modifier = Modifier,
    onPreviousWeek: () -> Unit = {},
    onNextWeek: () -> Unit = {},
    onBackToCurrentWeek: () -> Unit = {},
    onAddCourse: (Int?, Int?) -> Unit = { _, _ -> },
    onOpenCourse: (Long) -> Unit = {},
    onOpenImport: () -> Unit = {},
) {
    if (state.loading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val semester = state.semester ?: return
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPreviousWeek, enabled = state.canGoPrevious) {
                Icon(
                    Icons.Default.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.previous_week),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.week_title, state.week),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    weekDatesLabel(semester, state.week),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNextWeek, enabled = state.canGoNext) {
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.next_week),
                )
            }
        }

        if (state.isOutsideSemester && !state.isCurrentWeek) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(R.string.outside_semester_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (state.courses.isEmpty()) {
            TimetableEmptyState(onAddCourse = onAddCourse, onOpenImport = onOpenImport)
            return@Column
        }

        if (!state.weekHasCourses) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.no_courses_this_week),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.currentWeek != null && !state.isCurrentWeek) {
                        TextButton(onClick = onBackToCurrentWeek) {
                            Text(stringResource(R.string.back_to_current_week))
                        }
                    }
                }
            }
        }

        TimetableGrid(
            state = state,
            semester = semester,
            modifier = Modifier.fillMaxWidth().weight(1f),
            onAddCourse = onAddCourse,
            onOpenCourse = onOpenCourse,
        )
    }
}

@Composable
private fun TimetableEmptyState(
    onAddCourse: (Int?, Int?) -> Unit,
    onOpenImport: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.DateRange,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            stringResource(R.string.timetable_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(6.dp))
        Text(
            stringResource(R.string.timetable_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(16.dp))
        Button(
            onClick = { onAddCourse(null, null) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.add_course)) }
        Spacer(Modifier.size(8.dp))
        OutlinedButton(
            onClick = onOpenImport,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.import_schedule)) }
    }
}

@Composable
private fun TimetableGrid(
    state: TimetableUiState,
    semester: Semester,
    modifier: Modifier = Modifier,
    onAddCourse: (Int?, Int?) -> Unit,
    onOpenCourse: (Long) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val cellHeight = 58.dp * fontScale
    val headerHeight = 46.dp * fontScale
    val axisWidth = 46.dp * fontScale.coerceIn(1f, 1.7f)
    val minDayWidth = 62.dp * fontScale.coerceIn(1f, 1.5f)
    val days = state.visibleDays
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()

    Column(modifier = modifier.verticalScroll(verticalScroll)) {
        Row {
            Column(modifier = Modifier.width(axisWidth)) {
                Spacer(Modifier.height(headerHeight))
                state.periods.forEach { slot ->
                    Column(
                        modifier = Modifier.fillMaxWidth().height(cellHeight).padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            slot.index.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            formatMinutes(slot.startMinute),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val dayWidth = maxOf(maxWidth / days.size, minDayWidth)
                val tableWidth = dayWidth * days.size
                Column(modifier = Modifier.horizontalScroll(horizontalScroll).width(tableWidth)) {
                    Row(modifier = Modifier.height(headerHeight)) {
                        days.forEach { day ->
                            val date = WeekCalculator.dateOf(semester, state.week, day)
                            DayHeader(
                                day = day,
                                date = date,
                                isToday = date == state.today,
                                modifier = Modifier.width(dayWidth).height(headerHeight),
                            )
                        }
                    }
                    Row(modifier = Modifier.width(tableWidth)) {
                        days.forEach { day ->
                            DayColumn(
                                day = day,
                                width = dayWidth,
                                cellHeight = cellHeight,
                                state = state,
                                onAddCourse = onAddCourse,
                                onOpenCourse = onOpenCourse,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(
    day: Int,
    date: LocalDate,
    isToday: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.padding(2.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    weekdayLabel(day),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    if (isToday) stringResource(R.string.today_label) else dateMonthDayLabel(date),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

private fun assignLanes(sessions: List<CourseSession>): List<Int> {
    val lanes = IntArray(sessions.size)
    val laneEnds = mutableListOf<Int>()
    val order = sessions.indices.sortedWith(
        compareBy({ sessions[it].startPeriod }, { sessions[it].endPeriod }),
    )
    for (index in order) {
        val session = sessions[index]
        var assigned = laneEnds.indexOfFirst { it < session.startPeriod }
        if (assigned == -1) {
            assigned = laneEnds.size
            laneEnds.add(session.endPeriod)
        } else {
            laneEnds[assigned] = session.endPeriod
        }
        lanes[index] = assigned
    }
    return lanes.toList()
}

@Composable
private fun DayColumn(
    day: Int,
    width: Dp,
    cellHeight: Dp,
    state: TimetableUiState,
    onAddCourse: (Int?, Int?) -> Unit,
    onOpenCourse: (Long) -> Unit,
) {
    val cards: List<Pair<CourseWithSessions, CourseSession>> = state.courses.flatMap { item ->
        item.sessions
            .filter { it.dayOfWeek == day && WeekCalculator.isActiveInWeek(it, state.week) }
            .map { item to it }
    }.sortedWith(compareBy({ it.second.startPeriod }, { it.second.endPeriod }, { it.first.course.name }))

    BoxWithConstraints(modifier = Modifier.width(width).height(cellHeight * state.periods.size)) {
        Column(modifier = Modifier.fillMaxSize()) {
            state.periods.forEach { slot ->
                val label = stringResource(R.string.add_course_in_slot, weekdayLabel(day), slot.index)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cellHeight)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        .semantics { contentDescription = label }
                        .clickable(onClickLabel = label) { onAddCourse(day, slot.index) },
                )
            }
        }

        if (cards.isNotEmpty()) {
            val laneAssignments = assignLanes(cards.map { it.second })
            val laneCount = (laneAssignments.maxOrNull() ?: 0) + 1
            val laneWidth = maxWidth / laneCount
            cards.forEachIndexed { index, (item, session) ->
                val lane = laneAssignments.getOrElse(index) { 0 }
                val top = cellHeight * (session.startPeriod - 1) + 2.dp
                val height = cellHeight * (session.endPeriod - session.startPeriod + 1) - 4.dp
                CourseCard(
                    item = item,
                    session = session,
                    hasEvent = state.eventDaysByCourse[item.course.id]?.contains(day) == true,
                    modifier = Modifier
                        .width(laneWidth)
                        .height(height)
                        .offset(x = laneWidth * lane, y = top)
                        .padding(1.5.dp),
                    onClick = { onOpenCourse(item.course.id) },
                )
            }
        }
    }
}

@Composable
private fun CourseCard(
    item: CourseWithSessions,
    session: CourseSession,
    hasEvent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val span = session.endPeriod - session.startPeriod + 1
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = courseContainerColor(courseColorArgb(item.course)),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 3.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = item.course.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (span >= 2) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hasEvent) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = stringResource(R.string.course_card_has_event),
                        modifier = Modifier.size(16.dp).padding(start = 2.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            val secondary = item.course.classroom.ifBlank { item.course.teacher }
            if (secondary.isNotBlank()) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (span >= 3 && item.course.classroom.isNotBlank() && item.course.teacher.isNotBlank()) {
                Text(
                    text = item.course.teacher,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
