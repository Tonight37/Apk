package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WrapText
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.MainUiState
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalCanvas
import com.example.ui.theme.TerminalStdout

@OptIn(ExperimentalLayoutApi::class)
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
    var wordWrap by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val lineCount = remember(state.editorScript) {
        if (state.editorScript.isEmpty()) 0 else state.editorScript.count { it == '\n' } + 1
    }
    val matchCount = remember(state.editorScript, searchQuery) {
        if (searchQuery.isBlank()) 0
        else Regex(Regex.escape(searchQuery), RegexOption.IGNORE_CASE).findAll(state.editorScript).count()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Metadata & Validation Strip
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "$lineCount lines • ${formatBytes(state.editorScript.toByteArray().size)}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.hasUnsavedEditorChanges) {
                    StatusBadge("MODIFIED", active = true, accentColor = MaterialTheme.colorScheme.tertiary)
                }
                when {
                    state.validation.isLikelyTruncated -> StatusBadge(
                        "TRUNCATED",
                        active = true,
                        accentColor = MaterialTheme.colorScheme.error,
                    )
                    state.validation.bashSyntaxOk == true -> StatusBadge(
                        "SYNTAX OK",
                        active = true,
                        accentColor = MaterialTheme.colorScheme.primary,
                    )
                    state.validation.bashSyntaxOk == false -> StatusBadge(
                        "SYNTAX ERR",
                        active = true,
                        accentColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // Scrollable Tool Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = onCheckSyntax,
                label = {
                    if (state.isCheckingSyntax) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Check Syntax")
                    }
                },
                leadingIcon = { Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_syntax_button"),
            )
            AssistChip(
                onClick = onImport,
                label = { Text("Import .sh") },
                leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_import_button"),
            )
            AssistChip(
                onClick = onExport,
                label = { Text("Export") },
                leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_export_button"),
            )
            AssistChip(
                onClick = onPullTermux,
                label = { Text("Pull Termux") },
                leadingIcon = { Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_pull_button"),
            )
            AssistChip(
                onClick = onOpenSnapshots,
                label = { Text("Snapshots (${state.snapshots.size})") },
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_snapshots_button"),
            )
            AssistChip(
                onClick = onShowDiff,
                label = { Text("Diff") },
                leadingIcon = { Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("editor_diff_button"),
            )
            AssistChip(
                onClick = { showSearch = !showSearch },
                label = { Text("Find") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = { wordWrap = !wordWrap },
                label = { Text(if (wordWrap) "Wrap ON" else "Wrap OFF") },
                leadingIcon = { Icon(Icons.Filled.WrapText, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = onResetOriginal,
                label = { Text("Reset") },
                leadingIcon = { Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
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

        // Find Bar
        AnimatedVisibility(visible = showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search in script") },
                singleLine = true,
                supportingText = if (searchQuery.isNotBlank()) {
                    { Text("$matchCount match(es)") }
                } else null,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Monospace Code Editor Canvas
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = TerminalCanvas,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxSize()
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

        // Bottom Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.hasUnsavedEditorChanges) {
                IconButton(onClick = onRevert, modifier = Modifier.testTag("editor_revert_button")) {
                    Icon(Icons.Filled.Undo, contentDescription = "Revert edits")
                }
            }
            OutlinedButton(
                onClick = onSave,
                enabled = state.hasUnsavedEditorChanges,
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_save_button"),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save")
            }
            Button(
                onClick = onDeploy,
                enabled = !state.isDeploying,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("editor_deploy_button"),
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.isDeploying) "Deploying…" else "Deploy to Termux")
            }
        }
    }
}
