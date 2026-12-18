@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amicrodust.classschedule.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.domain.Limits
import com.amicrodust.classschedule.ui.ConfirmDialog

@Composable
fun PeriodSettingsRoute(
    onDone: () -> Unit,
    viewModel: PeriodSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscard by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved) onDone()
    }
    LaunchedEffect(state.messageRes) {
        val message = state.messageRes
        if (message != null) {
            snackbarHostState.showSnackbar(context.getString(message))
            viewModel.consumeMessage()
        }
    }
    BackHandler(enabled = state.isDirty && !showDiscard) { showDiscard = true }
    val handleBack: () -> Unit = {
        if (state.isDirty) showDiscard = true else onDone()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.period_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = !state.loading) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.period_settings_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PeriodTimesList(
                    periods = state.periods,
                    onStartTimeSelected = { index, minute -> viewModel.updateStart(index - 1, minute) },
                    onEndTimeSelected = { index, minute -> viewModel.updateEnd(index - 1, minute) },
                    issues = state.issues,
                    showIssues = state.showIssues,
                    trailingContent = { slot ->
                        if (slot.index == state.periods.lastOrNull()?.index) {
                            val used = (state.usageByPeriod[slot.index] ?: 0) > 0
                            if (used) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = stringResource(R.string.period_in_use_locked, slot.index),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                IconButton(onClick = viewModel::removeLastPeriod) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.period_delete_n, slot.index),
                                    )
                                }
                            }
                        }
                    },
                )

                if (!state.canAddPeriod) {
                    Text(
                        stringResource(
                            if (state.periods.size >= Limits.MAX_PERIODS) R.string.period_max_reached
                            else R.string.period_time_out_of_range,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedButton(
                    onClick = viewModel::addPeriod,
                    enabled = state.canAddPeriod,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.add_period))
                }

                Button(
                    onClick = viewModel::save,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.action_save)) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.discard_changes_title),
            confirmText = stringResource(R.string.discard_changes_confirm),
            dismissText = stringResource(R.string.action_keep_editing),
            onConfirm = {
                showDiscard = false
                onDone()
            },
            onDismiss = { showDiscard = false },
            destructive = true,
        ) {
            Text(stringResource(R.string.discard_changes_message))
        }
    }
}
