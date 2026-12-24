package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConsoleFilter
import com.example.data.model.LogStream
import com.example.ui.MainUiState
import com.example.ui.components.formatShortTime
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCanvas
import com.example.ui.theme.TerminalPrompt
import com.example.ui.theme.TerminalStderr
import com.example.ui.theme.TerminalStdout
import com.example.ui.theme.TerminalSuccess
import com.example.ui.theme.TerminalSystem
import com.example.ui.theme.TerminalWarn

@Composable
fun ConsoleScreen(
    state: MainUiState,
    onSelectFilter: (ConsoleFilter) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleRawRoot: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onCancelProcess: () -> Unit,
    onClearConsole: () -> Unit,
    onOpenHistory: () -> Unit,
    onCopyLogs: () -> String,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    var commandInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filteredLogs = remember(state.consoleLogs, state.consoleFilter) {
        if (state.consoleFilter == ConsoleFilter.ALL) {
            state.consoleLogs
        } else {
            state.consoleLogs.filter { it.stream.name == state.consoleFilter.name }
        }
    }

    LaunchedEffect(filteredLogs.size, state.consoleAutoScroll) {
        if (state.consoleAutoScroll && filteredLogs.isNotEmpty()) {
            listState.scrollToItem(filteredLogs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Active Job Banner / Toolbar
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val job = state.activeJob
                if (job?.isRunning == true) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(job.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(
                            job.commandDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onCancelProcess,
                        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("console_stop_button"),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.cd_stop_process))
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (job != null) "${job.title} • exit ${job.exitCode}" else "libsu Output Stream",
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                job == null -> MaterialTheme.colorScheme.onSurface
                                job.exitCode == 0 -> TerminalSuccess
                                else -> TerminalStderr
                            },
                            maxLines = 1,
                        )
                        Text(
                            "${filteredLogs.size} line(s) • ${if (state.consoleCommandModeIsRawRoot) "Raw # root" else "smb <args>"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                IconButton(onClick = onOpenHistory, modifier = Modifier.testTag("console_history_button")) {
                    Icon(Icons.Filled.History, contentDescription = "Execution history")
                }
                IconButton(onClick = {
                    val text = onCopyLogs()
                    if (text.isNotEmpty()) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("RootSMB Logs", text))
                        onNotify("Copied console output")
                    }
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.cd_copy))
                }
                IconButton(onClick = onClearConsole, modifier = Modifier.testTag("console_clear_button")) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = stringResource(R.string.cd_clear_console))
                }
            }
        }

        // Stream Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConsoleFilter.entries.forEach { filter ->
                FilterChip(
                    selected = state.consoleFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                )
            }
            FilterChip(
                selected = state.consoleAutoScroll,
                onClick = onToggleAutoScroll,
                leadingIcon = {
                    Icon(Icons.Filled.VerticalAlignBottom, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                label = { Text("Follow") },
            )
        }

        // Live Terminal Output View
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = TerminalCanvas,
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No output for ${state.consoleFilter.label.lowercase()} yet.\nRun an action or enter a command below.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TerminalStdout.copy(alpha = 0.45f),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("console_log_list"),
                ) {
                    items(filteredLogs, key = { it.id }) { line ->
                        val color = when (line.stream) {
                            LogStream.STDOUT -> TerminalStdout
                            LogStream.STDERR -> TerminalStderr
                            LogStream.SYSTEM -> TerminalSystem
                            LogStream.EXIT -> if (line.text.startsWith("✓")) TerminalSuccess else TerminalWarn
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (line.stream == LogStream.STDERR) TerminalStderr.copy(alpha = 0.08f)
                                    else TerminalCanvas,
                                    RoundedCornerShape(3.dp),
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = formatShortTime(line.timestampMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = TerminalStdout.copy(alpha = 0.38f),
                                modifier = Modifier.width(56.dp),
                            )
                            Text(
                                text = when (line.stream) {
                                    LogStream.STDERR -> "ERR "
                                    LogStream.SYSTEM -> "SYS "
                                    LogStream.EXIT -> "RET "
                                    LogStream.STDOUT -> ""
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = color.copy(alpha = 0.9f),
                            )
                            Text(
                                text = line.text,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = color,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Command Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                onClick = onToggleRawRoot,
                shape = RoundedCornerShape(10.dp),
                color = if (state.consoleCommandModeIsRawRoot) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.testTag("console_mode_toggle"),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.consoleCommandModeIsRawRoot) "#" else "smb",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (state.consoleCommandModeIsRawRoot) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            TerminalPrompt
                        },
                    )
                }
            }

            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = {
                    Text(
                        if (state.consoleCommandModeIsRawRoot) "id | ls /storage | smbstatus" else "status | test | logs web",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (commandInput.isNotBlank() && state.activeJob?.isRunning != true) {
                            onSubmitCommand(commandInput)
                            commandInput = ""
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("console_command_input"),
            )

            IconButton(
                onClick = {
                    if (commandInput.isNotBlank()) {
                        onSubmitCommand(commandInput)
                        commandInput = ""
                    }
                },
                enabled = commandInput.isNotBlank() && state.activeJob?.isRunning != true,
                modifier = Modifier.testTag("console_send_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Execute command")
            }
        }
    }
}
