package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConsoleFilter
import com.example.data.model.LogStream
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.KillJobPillButton
import com.example.ui.components.PulseStatusDot
import com.example.ui.components.StatusBadge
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
import kotlinx.coroutines.delay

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

    val counts = remember(state.consoleLogs) {
        val total = state.consoleLogs.size
        var out = 0
        var err = 0
        var sys = 0
        for (line in state.consoleLogs) {
            when (line.stream) {
                LogStream.STDOUT -> out++
                LogStream.STDERR -> err++
                LogStream.SYSTEM, LogStream.EXIT -> sys++
            }
        }
        mapOf(
            ConsoleFilter.ALL to total,
            ConsoleFilter.STDOUT to out,
            ConsoleFilter.STDERR to err,
            ConsoleFilter.SYSTEM to sys,
        )
    }

    val filteredLogs = remember(state.consoleLogs, state.consoleFilter) {
        when (state.consoleFilter) {
            ConsoleFilter.ALL -> state.consoleLogs
            ConsoleFilter.STDOUT -> state.consoleLogs.filter { it.stream == LogStream.STDOUT }
            ConsoleFilter.STDERR -> state.consoleLogs.filter { it.stream == LogStream.STDERR }
            ConsoleFilter.SYSTEM -> state.consoleLogs.filter { it.stream == LogStream.SYSTEM || it.stream == LogStream.EXIT }
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.activeJob?.isRunning) {
        while (state.activeJob?.isRunning == true) {
            nowMs = System.currentTimeMillis()
            delay(500)
        }
    }

    val lastLogId = filteredLogs.lastOrNull()?.id
    LaunchedEffect(lastLogId, state.consoleAutoScroll) {
        if (state.consoleAutoScroll && filteredLogs.isNotEmpty()) {
            listState.scrollToItem(filteredLogs.lastIndex)
        }
    }

    val quickCommands = remember(state.consoleCommandModeIsRawRoot) {
        if (state.consoleCommandModeIsRawRoot) {
            listOf(
                "id" to "id",
                "ports" to "ss -tuln 2>/dev/null || cat /proc/net/tcp /proc/net/tcp6 | head -n 25",
                "procs" to "ps -A | grep -E 'smbd|nmbd|quantum|filebrowser|smbadmin|miniserve'",
                "df" to "df -h /storage/emulated/0",
            )
        } else {
            listOf(
                "status" to "status",
                "doctor" to "doctor",
                "test" to "test",
                "who" to "who",
                "smb restart" to "smb restart",
                "web restart" to "web restart",
                "admin restart" to "admin restart",
                "logs" to "logs",
                "logs web" to "logs web",
                "logs admin" to "logs admin",
            )
        }
    }

    val job = state.activeJob
    val headerGlow = when {
        job?.isRunning == true -> TerminalSystem
        job == null -> MaterialTheme.colorScheme.primary
        job.exitCode == 0 -> TerminalSuccess
        else -> TerminalStderr
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Active Job Banner with dedicated Kill button (never cramped next to utility icons)
        GlowHeroSurface(
            glowColor = headerGlow,
            borderColor = if (job?.isRunning == true) {
                TerminalSystem.copy(alpha = 0.58f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (job?.isRunning == true) {
                    val elapsedSec = ((nowMs - job.startedAtMs).coerceAtLeast(0L)) / 1000.0
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = TerminalSystem,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                job.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            StatusBadge(
                                label = "%.1fs".format(elapsedSec),
                                active = true,
                                accentColor = TerminalSystem,
                            )
                        }
                        Text(
                            job.commandDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    KillJobPillButton(
                        isCancelling = state.isCancellingJob,
                        onClick = onCancelProcess,
                        compact = true,
                        modifier = Modifier.testTag("console_stop_button"),
                    )
                } else {
                    PulseStatusDot(
                        color = headerGlow,
                        active = false,
                        size = 8.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                job?.title ?: "libsu Output Stream",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (job != null) {
                                StatusBadge(
                                    label = if (job.wasCancelled) "KILLED" else "EXIT ${job.exitCode}",
                                    active = true,
                                    accentColor = when {
                                        job.wasCancelled -> TerminalWarn
                                        job.exitCode == 0 -> TerminalSuccess
                                        else -> TerminalStderr
                                    },
                                )
                            }
                        }
                        Text(
                            "${filteredLogs.size} line(s) • ${if (state.consoleCommandModeIsRawRoot) "Raw # root" else "smb <args>"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (job != null && job.durationMs > 0L) {
                        StatusBadge(
                            label = if (job.durationMs >= 1000L) "%.1fs".format(job.durationMs / 1000.0) else "${job.durationMs}ms",
                            active = false,
                        )
                    }
                }
            }
        }

        // Stream Filter Chips with counts (>= 48.dp touch target)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConsoleFilter.entries.forEach { filter ->
                val count = counts[filter] ?: 0
                FilterChip(
                    selected = state.consoleFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text("${filter.label} ($count)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("console_filter_${filter.name.lowercase()}"),
                )
            }
            FilterChip(
                selected = state.consoleAutoScroll,
                onClick = onToggleAutoScroll,
                leadingIcon = {
                    Icon(Icons.Filled.VerticalAlignBottom, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                label = { Text("Follow") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("console_follow_chip"),
            )
        }

        // Live Terminal Output View with crisp session chrome bar
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = TerminalCanvas,
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TerminalBorder.copy(alpha = 0.28f))
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(TerminalStderr.copy(alpha = 0.85f)))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(TerminalWarn.copy(alpha = 0.85f)))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(TerminalSuccess.copy(alpha = 0.85f)))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (state.consoleCommandModeIsRawRoot) "root@android:#" else "rootsmb:${if (state.isStandaloneMode) "alpine" else "termux"}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TerminalStdout.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (filteredLogs.isNotEmpty()) {
                        StatusBadge(
                            label = "${filteredLogs.size}L",
                            active = true,
                            accentColor = TerminalSystem,
                        )
                        Spacer(Modifier.width(2.dp))
                    }
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("console_history_button"),
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = "Execution history",
                            tint = TerminalStdout.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val text = onCopyLogs()
                            if (text.isNotEmpty()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("RootSMB Logs", text))
                                onNotify("Copied console output")
                            } else {
                                onNotify("No console lines to copy")
                            }
                        },
                        modifier = Modifier.testTag("console_copy_button"),
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy),
                            tint = TerminalStdout.copy(alpha = 0.78f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(
                        onClick = onClearConsole,
                        modifier = Modifier.testTag("console_clear_button"),
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = stringResource(R.string.cd_clear_console),
                            tint = TerminalStdout.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(color = TerminalBorder.copy(alpha = 0.8f))

                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(TerminalPrompt.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Terminal,
                                    contentDescription = null,
                                    tint = TerminalPrompt.copy(alpha = 0.75f),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                "No ${state.consoleFilter.label.lowercase()} output yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = TerminalStdout.copy(alpha = 0.82f),
                            )
                            Text(
                                "Tap a quick command below (try 'doctor' or 'status')\nor run any action from Control.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TerminalStdout.copy(alpha = 0.50f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("console_log_list"),
                    ) {
                    items(filteredLogs, key = { it.id }) { line ->
                        val color = when (line.stream) {
                            LogStream.STDOUT -> TerminalStdout
                            LogStream.STDERR -> TerminalStderr
                            LogStream.SYSTEM -> TerminalSystem
                            LogStream.EXIT -> if (line.text.startsWith("✓")) TerminalSuccess else TerminalWarn
                        }
                        val hasAccentGutter = line.stream != LogStream.STDOUT
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    when (line.stream) {
                                        LogStream.STDERR -> TerminalStderr.copy(alpha = 0.08f)
                                        LogStream.EXIT -> color.copy(alpha = 0.06f)
                                        else -> TerminalCanvas
                                    },
                                    RoundedCornerShape(4.dp),
                                )
                                .pointerInput(line.id, line.text) {
                                    detectTapGestures(
                                        onLongPress = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("RootSMB Log Line", line.text))
                                            onNotify("Copied log line")
                                        }
                                    )
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (hasAccentGutter) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 3.dp, end = 6.dp)
                                        .width(2.dp)
                                        .height(11.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(color),
                                )
                            }
                            Text(
                                text = formatShortTime(line.timestampMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = TerminalStdout.copy(alpha = 0.38f),
                                modifier = Modifier.width(54.dp),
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
                                color = color.copy(alpha = 0.92f),
                            )
                            Text(
                                text = line.text.ifEmpty { " " },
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
        }

        // Quick Command Chips (>= 48.dp touch target)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            quickCommands.forEach { (label, cmd) ->
                AssistChip(
                    onClick = { if (state.activeJob?.isRunning != true) onSubmitCommand(cmd) },
                    enabled = state.activeJob?.isRunning != true,
                    label = {
                        Text(
                            label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        // Command Input Row
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(
                1.dp,
                if (state.consoleCommandModeIsRawRoot) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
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
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .testTag("console_mode_toggle"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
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
                    shape = RoundedCornerShape(10.dp),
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
}
