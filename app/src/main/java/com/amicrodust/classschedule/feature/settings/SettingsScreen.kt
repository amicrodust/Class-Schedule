package com.amicrodust.classschedule.feature.settings

import android.os.Build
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.BuildConfig
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.AppPreferences
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.ui.AppScaffold
import com.amicrodust.classschedule.ui.MainTab
import com.amicrodust.classschedule.ui.SectionHeader
import com.amicrodust.classschedule.ui.dateFullLabel
import com.amicrodust.classschedule.ui.formatMinutes

@Composable
fun SettingsRoute(
    onTabSelected: (MainTab) -> Unit,
    onOpenSemesterSettings: () -> Unit,
    onOpenPeriodSettings: () -> Unit,
    onOpenImport: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val debugMessage by viewModel.debugMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(debugMessage) {
        debugMessage?.let { message ->
            snackbarHostState.showSnackbar(context.getString(message))
            viewModel.consumeDebugMessage()
        }
    }
    AppScaffold(
        selectedTab = MainTab.SETTINGS,
        onTabSelected = onTabSelected,
        title = stringResource(R.string.settings_title),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        SettingsContent(
            state = state,
            onThemeModeChange = viewModel::setThemeMode,
            onDynamicColorChange = viewModel::setDynamicColor,
            onShowWeekendChange = viewModel::setShowWeekend,
            onOpenSemesterSettings = onOpenSemesterSettings,
            onOpenPeriodSettings = onOpenPeriodSettings,
            onOpenImport = onOpenImport,
            onSeedDemoData = viewModel::seedDemoData,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onShowWeekendChange: (Boolean) -> Unit,
    onOpenSemesterSettings: () -> Unit,
    onOpenPeriodSettings: () -> Unit,
    onOpenImport: () -> Unit,
    onSeedDemoData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preferences = state.preferences
    val semester = state.semester
    val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val semesterDate = semester?.let { dateFullLabel(it.firstWeekMonday) }
    val semesterSummary = if (semester != null && semesterDate != null) {
        stringResource(R.string.semester_settings_summary, semester.name, semesterDate, semester.totalWeeks)
    } else {
        stringResource(R.string.not_set)
    }
    val firstPeriod = state.periods.firstOrNull()
    val periodSummary = if (firstPeriod != null) {
        stringResource(
            R.string.period_settings_summary,
            state.periods.size,
            formatMinutes(firstPeriod.startMinute),
            formatMinutes(firstPeriod.endMinute),
        )
    } else {
        stringResource(R.string.not_set)
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader(stringResource(R.string.settings_appearance))
        ThemeModeSelector(preferences, onThemeModeChange)
        SettingsSwitchRow(
            title = stringResource(R.string.settings_dynamic_color),
            description = stringResource(
                if (dynamicColorSupported) R.string.settings_dynamic_color_description
                else R.string.settings_dynamic_color_unsupported,
            ),
            checked = preferences.dynamicColor && dynamicColorSupported,
            enabled = dynamicColorSupported,
            onCheckedChange = onDynamicColorChange,
        )

        SectionHeader(stringResource(R.string.settings_semester_section))
        SettingsRow(
            title = stringResource(R.string.semester_settings_title),
            subtitle = semesterSummary,
            onClick = onOpenSemesterSettings,
        )
        SettingsRow(
            title = stringResource(R.string.period_settings_title),
            subtitle = periodSummary,
            onClick = onOpenPeriodSettings,
        )

        SectionHeader(stringResource(R.string.settings_timetable_section))
        SettingsSwitchRow(
            title = stringResource(R.string.show_weekend_label),
            description = stringResource(R.string.settings_show_weekend_description),
            checked = preferences.showWeekend,
            enabled = true,
            onCheckedChange = onShowWeekendChange,
        )
        SettingsRow(
            title = stringResource(R.string.import_schedule),
            subtitle = stringResource(R.string.settings_import_summary),
            onClick = onOpenImport,
        )

        SectionHeader(stringResource(R.string.settings_privacy_section))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.settings_privacy_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (BuildConfig.DEBUG) {
            SectionHeader(stringResource(R.string.settings_debug_section))
            SettingsRow(
                title = stringResource(R.string.settings_debug_seed_title),
                subtitle = stringResource(R.string.settings_debug_seed_subtitle),
                onClick = onSeedDemoData,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeModeSelector(preferences: AppPreferences, onThemeModeChange: (ThemeMode) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val label = when (mode) {
                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                ThemeMode.DARK -> stringResource(R.string.theme_dark)
            }
            FilterChip(
                selected = preferences.themeMode == mode,
                onClick = { onThemeModeChange(mode) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
        }
    }
}
