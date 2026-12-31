package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RootInfo
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCanvas
import com.example.ui.theme.TerminalComment
import com.example.ui.theme.TerminalKeyword
import com.example.ui.theme.TerminalPrompt
import com.example.ui.theme.TerminalStdout
import com.example.ui.theme.TerminalSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class IndexedLine(val lineNumber: Int, val text: String)

private val ENV_VAR_ASSIGN_REGEX = Regex("^([A-Z][A-Z0-9_]*)(=)(.*)$")

@Composable
fun EditorScreen(
    state: MainUiState,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onRevert: () -> Unit,
    onCheckSyntax: () -> Unit,
    onDeploy: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onPullTermux: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onShowDiff: () -> Unit,
    onResetOriginal: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var wordWrap by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var forceRawEdit by remember { mutableStateOf(false) }
    var focusedEditRange by remember { mutableStateOf<IntRange?>(null) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val isLargeScript = state.editorScript.length > 24_000
    val useLazyViewer = isLargeScript && !forceRawEdit

    val allLines = remember(state.editorScript) {
        state.editorScript.split('\n')
    }
    val lineCount = allLines.size
    val byteCount = remember(state.editorScript) {
        state.editorScript.toByteArray(Charsets.UTF_8).size.toLong()
    }

    val displayedLines = remember(allLines, useLazyViewer, searchQuery) {
        if (!useLazyViewer) emptyList()
        else {
            allLines.mapIndexedNotNull { idx, text ->
                if (searchQuery.isBlank() || text.contains(searchQuery, ignoreCase = true)) {
                    IndexedLine(lineNumber = idx + 1, text = text)
                } else null
            }
        }
    }

    LaunchedEffect(searchQuery, displayedLines.size) {
        activeMatchIdx = 0
    }

    var matchCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.editorScript, searchQuery) {
        val q = searchQuery
        if (q.isBlank()) {
            matchCount = 0
        } else {
            val scriptText = state.editorScript
            matchCount = withContext(Dispatchers.Default) {
                var count = 0
                var idx = 0
                while (true) {
                    val hit = scriptText.indexOf(q, startIndex = idx, ignoreCase = true)
                    if (hit < 0) break
                    count++
                    idx = hit + q.length.coerceAtLeast(1)
                }
                count
            }
        }
    }

    val sectionIndices = remember(allLines, useLazyViewer) {
        if (!useLazyViewer) emptyList()
        else {
            val targets = listOf(
                "Vars" to "SMB_USER=",
                "WakeLock" to "cmd_wakelock()",
                "Mirror Config" to "SCREEN_STATE =",
                "Screen" to "def stream_screen_mp4",
                "Web" to "start_web()",
                "Admin" to "write_admin_app()",
                "Main" to "case \"\$1\" in",
            )
            targets.mapNotNull { (label, needle) ->
                val idx = allLines.indexOfFirst { it.contains(needle) }
                if (idx >= 0) label to idx else null
            }
        }
    }

    val lazyListState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Header & Validation Strip
            GlowHeroSurface(
                glowColor = MaterialTheme.colorScheme.secondary,
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.34f)),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Code,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    "Script Studio",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "$lineCount lines • ${formatBytes(byteCount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            StatusBadge(
                                RootInfo.BUNDLED_SCRIPT_VERSION,
                                active = true,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                            if (state.hasUnsavedEditorChanges) {
                                StatusBadge(
                                    "MOD",
                                    active = true,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                            when {
                                state.validation.isLikelyTruncated -> StatusBadge(
                                    "CUT",
                                    active = true,
                                    accentColor = MaterialTheme.colorScheme.error,
                                )
                                state.validation.bashSyntaxOk == true -> StatusBadge(
                                    "OK",
                                    active = true,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                )
                                state.validation.bashSyntaxOk == false -> StatusBadge(
                                    "ERR",
                                    active = true,
                                    accentColor = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // Scrollable Tool Chips (>= 48.dp height on every chip)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(
                    onClick = onCheckSyntax,
                    enabled = !state.isCheckingSyntax,
                    label = { Text(if (state.isCheckingSyntax) "Checking…" else "Check Syntax") },
                    leadingIcon = {
                        if (state.isCheckingSyntax) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_syntax_button"),
                )
                AssistChip(
                    onClick = onImport,
                    enabled = !state.isImportingScript && !state.isSavingScript,
                    label = { Text(if (state.isImportingScript) "Importing…" else "Import .sh") },
                    leadingIcon = {
                        if (state.isImportingScript) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_import_button"),
                )
                AssistChip(
                    onClick = onExport,
                    label = { Text("Export") },
                    leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_export_button"),
                )
                AssistChip(
                    onClick = onPullTermux,
                    enabled = !state.isPullingScript && !state.isDeploying,
                    label = {
                        Text(
                            if (state.isPullingScript) "Pulling…"
                            else if (state.isStandaloneMode) "Pull Runtime"
                            else "Pull Termux"
                        )
                    },
                    leadingIcon = {
                        if (state.isPullingScript) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_pull_button"),
                )
                AssistChip(
                    onClick = onOpenSnapshots,
                    label = { Text("Snapshots (${state.snapshots.size})") },
                    leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_snapshots_button"),
                )
                AssistChip(
                    onClick = onShowDiff,
                    label = { Text("Diff") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_diff_button"),
                )
                AssistChip(
                    onClick = { showSearch = !showSearch },
                    label = { Text("Find") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_find_button"),
                )
                AssistChip(
                    onClick = { wordWrap = !wordWrap },
                    label = { Text(if (wordWrap) "Wrap ON" else "Wrap OFF") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.WrapText, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_wrap_button"),
                )
                if (isLargeScript) {
                    AssistChip(
                        onClick = { forceRawEdit = !forceRawEdit },
                        label = { Text(if (forceRawEdit) "Fast Viewer" else "Full Raw Edit") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("editor_toggle_raw_button"),
                    )
                }
                AssistChip(
                    onClick = onResetOriginal,
                    label = { Text("Reset") },
                    leadingIcon = { Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_reset_button"),
                )
            }

            // Syntax Feedback Banner
            AnimatedVisibility(visible = state.validation.bashSyntaxMessage.isNotBlank()) {
                val ok = state.validation.bashSyntaxOk == true
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            state.validation.bashSyntaxMessage,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            // Enhanced Find Bar
            AnimatedVisibility(visible = showSearch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search in script") },
                        singleLine = true,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        supportingText = if (searchQuery.isNotBlank()) {
                            val scopeLines = if (useLazyViewer) displayedLines.size else allLines.size
                            val posText = if (useLazyViewer && displayedLines.isNotEmpty()) {
                                "Line ${activeMatchIdx + 1}/$scopeLines • "
                            } else ""
                            { Text("${posText}$matchCount match(es) across $scopeLines line(s)") }
                        } else null,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    if (useLazyViewer && searchQuery.isNotBlank() && displayedLines.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val next = if (activeMatchIdx <= 0) displayedLines.lastIndex else activeMatchIdx - 1
                                activeMatchIdx = next
                                scope.launch { lazyListState.animateScrollToItem(next) }
                            },
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
                        }
                        IconButton(
                            onClick = {
                                val next = (activeMatchIdx + 1) % displayedLines.size
                                activeMatchIdx = next
                                scope.launch { lazyListState.animateScrollToItem(next) }
                            },
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
                        }
                    }
                }
            }

            // Monospace Code Editor Canvas with unified session chrome bar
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
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(TerminalComment.copy(alpha = 0.65f)))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(TerminalSystem.copy(alpha = 0.65f)))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(TerminalPrompt.copy(alpha = 0.75f)))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "smb_script.sh • ${if (useLazyViewer) "indexed" else "raw"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = TerminalStdout.copy(alpha = 0.68f),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (wordWrap) "WRAP" else "NO WRAP",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (wordWrap) TerminalPrompt else TerminalComment,
                        )
                    }
                    HorizontalDivider(color = TerminalBorder.copy(alpha = 0.75f))

                    if (useLazyViewer) {
                        val hScroll = rememberScrollState()
                        val hasQuickJumps = searchQuery.isBlank() && sectionIndices.isNotEmpty()
                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("script_code_editor")
                                .padding(vertical = 4.dp),
                        ) {
                            if (hasQuickJumps) {
                                item(key = "section_quick_jumps") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        sectionIndices.forEach { (label, lineIdx) ->
                                            AssistChip(
                                                onClick = {
                                                    scope.launch { lazyListState.animateScrollToItem(lineIdx + 1) }
                                                },
                                                label = { Text("↳ $label", fontSize = 11.sp) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            itemsIndexed(displayedLines, key = { _, item -> item.lineNumber }) { idx, item ->
                                val isSearchMatch = searchQuery.isNotBlank() &&
                                    item.text.contains(searchQuery, ignoreCase = true)
                                val isActiveMatch = isSearchMatch && idx == activeMatchIdx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val start = (item.lineNumber - 10).coerceAtLeast(1)
                                            val end = (item.lineNumber + 10).coerceAtMost(allLines.size)
                                            focusedEditRange = start..end
                                        }
                                        .background(
                                            when {
                                                isActiveMatch -> TerminalPrompt.copy(alpha = 0.22f)
                                                isSearchMatch -> TerminalSystem.copy(alpha = 0.12f)
                                                else -> TerminalCanvas
                                            }
                                        )
                                        .then(if (wordWrap) Modifier else Modifier.horizontalScroll(hScroll))
                                        .padding(horizontal = 10.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "%5d  ".format(item.lineNumber),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = TerminalStdout.copy(alpha = 0.35f),
                                    )
                                    HighlightedScriptLine(
                                        line = item.text,
                                        softWrap = wordWrap,
                                    )
                                }
                            }
                        }
                    } else {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(vScroll)
                                .padding(vertical = 10.dp),
                        ) {
                            val editModifier = if (wordWrap) {
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            } else {
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScroll)
                                    .padding(horizontal = 12.dp)
                            }
                            BasicTextField(
                                value = state.editorScript,
                                onValueChange = onTextChange,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = TerminalStdout,
                                    fontWeight = FontWeight.Normal,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = editModifier.testTag("script_code_editor"),
                            )
                        }
                    }
                }
            }
        }

        // Docked Action Row
        Surface(
            tonalElevation = 4.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.hasUnsavedEditorChanges) {
                    IconButton(onClick = onRevert, modifier = Modifier.testTag("editor_revert_button")) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Revert edits")
                    }
                }
                OutlinedButton(
                    onClick = onSave,
                    enabled = state.hasUnsavedEditorChanges && !state.isSavingScript && !state.isDeploying,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("editor_save_button"),
                ) {
                    if (state.isSavingScript) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Saving…")
                    } else {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                }
                Button(
                    onClick = onDeploy,
                    enabled = !state.isDeploying && !state.isSavingScript,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("editor_deploy_button"),
                ) {
                    if (state.isDeploying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.isDeploying) "Deploying…"
                        else if (state.isStandaloneMode) "Deploy Script"
                        else "Deploy to Termux"
                    )
                }
            }
        }
    }

    focusedEditRange?.let { range ->
        val initialBlock = remember(range, allLines) {
            allLines.subList(range.first - 1, range.last).joinToString("\n")
        }
        var blockText by remember(range, initialBlock) { mutableStateOf(initialBlock) }
        AlertDialog(
            onDismissRequest = { focusedEditRange = null },
            title = { Text("Edit Lines ${range.first}–${range.last}") },
            text = {
                OutlinedTextField(
                    value = blockText,
                    onValueChange = { blockText = it },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val mutable = allLines.toMutableList()
                    val before = mutable.subList(0, range.first - 1)
                    val after = mutable.subList(range.last, mutable.size)
                    val replacement = blockText.split('\n')
                    val rebuilt = (before + replacement + after).joinToString("\n")
                    onTextChange(rebuilt)
                    focusedEditRange = null
                }) {
                    Text("Apply Block")
                }
            },
            dismissButton = {
                TextButton(onClick = { focusedEditRange = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HighlightedScriptLine(
    line: String,
    softWrap: Boolean,
) {
    if (line.isEmpty()) {
        Text(
            text = " ",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            softWrap = softWrap,
            color = TerminalStdout,
        )
        return
    }
    val trimmed = line.trimStart()
    val envMatch = ENV_VAR_ASSIGN_REGEX.matchEntire(trimmed)
    when {
        trimmed.startsWith("#") -> Text(
            text = line,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            softWrap = softWrap,
            color = TerminalComment,
        )
        trimmed.endsWith("() {") || trimmed.startsWith("function ") || trimmed.startsWith("def ") -> Text(
            text = line,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            softWrap = softWrap,
            fontWeight = FontWeight.SemiBold,
            color = TerminalSystem,
        )
        trimmed.startsWith("case ") || trimmed == "esac" || trimmed.startsWith("if ") ||
            trimmed == "fi" || trimmed.startsWith("elif ") || trimmed == "else" -> Text(
            text = line,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            softWrap = softWrap,
            color = TerminalKeyword,
        )
        envMatch != null -> {
            val indentLen = line.length - trimmed.length
            val annotated = buildAnnotatedString {
                if (indentLen > 0) append(line.substring(0, indentLen))
                withStyle(SpanStyle(color = TerminalPrompt, fontWeight = FontWeight.SemiBold)) {
                    append(envMatch.groupValues[1])
                }
                withStyle(SpanStyle(color = TerminalKeyword)) {
                    append(envMatch.groupValues[2])
                }
                withStyle(SpanStyle(color = TerminalStdout)) {
                    append(envMatch.groupValues[3])
                }
            }
            Text(
                text = annotated,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                softWrap = softWrap,
            )
        }
        else -> Text(
            text = line,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            softWrap = softWrap,
            color = TerminalStdout,
        )
    }
}
