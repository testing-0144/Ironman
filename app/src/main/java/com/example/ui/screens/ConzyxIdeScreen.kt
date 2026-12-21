package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.ide.CommandGuardVerdict
import com.example.ide.CommandRiskLevel
import com.example.ide.ConzyxDiagnosticsEngine
import com.example.ide.ConzyxDiffEngine
import com.example.ide.DiagnosticSeverity
import com.example.ide.DiffLineType
import com.example.ide.GitHubWorkflowClient
import com.example.ide.OperationResult
import com.example.ide.SearchHit
import com.example.ui.components.ConzyxPreviewPane
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonSweepDivider
import com.example.ui.components.StatusPill
import com.example.ui.components.neonGlowBorder
import com.example.ui.components.rememberIronmanHaptics
import com.example.ui.theme.LocalIronmanColors
import java.util.Locale

private enum class IdeMode(val label: String) {
    EDITOR("Editor"),
    PREVIEW("Preview"),
    SEARCH("Search"),
    SYMBOLS("Symbols"),
    TERMINAL("Terminal"),
    GITHUB("GitHub")
}

private data class IdeEditorTab(
    val fileName: String,
    val content: TextFieldValue,
    val dirty: Boolean = false,
    val pinned: Boolean = false,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
)

private data class TerminalEntry(
    val command: String,
    val verdict: CommandGuardVerdict,
    val output: String
)

private const val CONZYX_REPO_URL = "https://github.com/sunmughan/Conzyx"

@Composable
fun ConzyxIdeScreen(
    viewModel: IronmanViewModel,
    onBack: () -> Unit,
    onOpenProviderConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()

    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val symbols by viewModel.ideSymbols.collectAsStateWithLifecycle()
    val budget by viewModel.budgetSnapshot.collectAsStateWithLifecycle()
    val githubOverview by viewModel.githubOverview.collectAsStateWithLifecycle()
    val githubBranches by viewModel.githubBranches.collectAsStateWithLifecycle()
    val githubIssues by viewModel.githubIssues.collectAsStateWithLifecycle()
    val githubRuns by viewModel.githubRuns.collectAsStateWithLifecycle()
    val githubStatus by viewModel.githubStatus.collectAsStateWithLifecycle()
    val githubLoading by viewModel.githubLoading.collectAsStateWithLifecycle()
    val copilotOutput by viewModel.ideCopilotOutput.collectAsStateWithLifecycle()
    val copilotLoading by viewModel.ideCopilotLoading.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(IdeMode.EDITOR) }
    val openTabs = remember { mutableStateListOf<IdeEditorTab>() }
    var activeTabName by remember { mutableStateOf<String?>(null) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var patchPreviewCode by remember { mutableStateOf<String?>(null) }
    var showPatDialog by remember { mutableStateOf(false) }
    var hasPat by remember { mutableStateOf(viewModel.hasGitHubPat()) }
    var aiInstruction by remember { mutableStateOf("") }

    // Search state
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searchStatus by remember { mutableStateOf("Ready to search workspace") }

    // Symbols & ranked context state
    var contextQuery by remember { mutableStateOf("") }

    // Terminal state
    var termInput by remember { mutableStateOf("") }
    val termEntries = remember { mutableStateListOf<TerminalEntry>() }

    // GitHub & Budget state
    var repoInput by remember { mutableStateOf("sunmughan/Conzyx") }
    var workflowFileInput by remember { mutableStateOf("ci.yml") }
    var dispatchBranchInput by remember { mutableStateOf("main") }
    var capInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", budget.monthlyCapUsd)) }

    val ideSystemVoiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                aiInstruction = if (aiInstruction.isBlank()) spoken else "$aiInstruction $spoken"
            }
        }
    }

    fun launchIdeSystemVoice() {
        runCatching {
            ideSystemVoiceLauncher.launch(
                com.example.ai.VoiceEngine.buildRecognizerIntent(prefs.language, context.packageName)
            )
        }.onFailure {
            viewModel.showBanner("Speech recognition service unavailable on this device.")
        }
    }

    fun startIdeVoice() {
        viewModel.startIdeVoiceDictation(
            onTranscript = { spoken ->
                aiInstruction = if (aiInstruction.isBlank()) spoken else "$aiInstruction $spoken"
            },
            onNeedsSystemVoiceFallback = ::launchIdeSystemVoice
        )
    }

    val ideMicPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startIdeVoice()
    }

    fun triggerIdeVoice() {
        haptics.tap()
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startIdeVoice() else ideMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFileFromUri(uri) { savedName ->
                val text = viewModel.readIdeFile(savedName)
                val existingIdx = openTabs.indexOfFirst { it.fileName == savedName }
                val tab = IdeEditorTab(savedName, TextFieldValue(text), dirty = false)
                if (existingIdx >= 0) openTabs[existingIdx] = tab else openTabs.add(tab)
                activeTabName = savedName
                mode = IdeMode.EDITOR
            }
        }
    }

    fun openFileInTab(name: String) {
        val existing = openTabs.indexOfFirst { it.fileName == name }
        if (existing < 0) {
            val content = viewModel.readIdeFile(name)
            openTabs.add(IdeEditorTab(name, TextFieldValue(content), dirty = false))
        }
        activeTabName = name
        mode = IdeMode.EDITOR
    }

    fun updateActiveText(newValue: TextFieldValue, pushUndo: Boolean = true) {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val tab = openTabs[idx]
        val changedText = newValue.text != tab.content.text
        val nextUndo = if (pushUndo && changedText) (tab.undoStack + tab.content.text).takeLast(25) else tab.undoStack
        val nextRedo = if (pushUndo && changedText) emptyList() else tab.redoStack
        openTabs[idx] = tab.copy(
            content = newValue,
            dirty = tab.dirty || changedText,
            undoStack = nextUndo,
            redoStack = nextRedo
        )
    }

    fun undoActiveTab() {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val tab = openTabs[idx]
        val prev = tab.undoStack.lastOrNull() ?: return
        openTabs[idx] = tab.copy(
            content = TextFieldValue(prev, TextRange(prev.length)),
            dirty = true,
            undoStack = tab.undoStack.dropLast(1),
            redoStack = (tab.redoStack + tab.content.text).takeLast(25)
        )
        haptics.tap()
    }

    fun redoActiveTab() {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val tab = openTabs[idx]
        val next = tab.redoStack.lastOrNull() ?: return
        openTabs[idx] = tab.copy(
            content = TextFieldValue(next, TextRange(next.length)),
            dirty = true,
            undoStack = (tab.undoStack + tab.content.text).takeLast(25),
            redoStack = tab.redoStack.dropLast(1)
        )
        haptics.tap()
    }

    fun togglePinActiveTab() {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val updated = openTabs[idx].copy(pinned = !openTabs[idx].pinned)
        openTabs.removeAt(idx)
        val sorted = (openTabs + updated).sortedByDescending { it.pinned }
        openTabs.clear()
        openTabs.addAll(sorted)
        haptics.tap()
    }

    fun saveActiveTab() {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val tab = openTabs[idx]
        val res = viewModel.saveIdeFile(tab.fileName, tab.content.text)
        if (res is OperationResult.Success) {
            openTabs[idx] = tab.copy(dirty = false)
            haptics.confirm()
        } else {
            haptics.reject()
        }
    }

    fun insertTokenIntoActiveTab(snippet: String, cursorOffsetBack: Int = 0) {
        val idx = openTabs.indexOfFirst { it.fileName == activeTabName }
        if (idx < 0) return
        val tab = openTabs[idx]
        val text = tab.content.text
        val start = tab.content.selection.min.coerceIn(0, text.length)
        val end = tab.content.selection.max.coerceIn(0, text.length)
        val newText = text.replaceRange(start, end, snippet)
        val newCursor = (start + snippet.length - cursorOffsetBack).coerceIn(0, newText.length)
        updateActiveText(TextFieldValue(newText, TextRange(newCursor)))
        haptics.tap()
    }

    fun runTerminal(cmd: String) {
        val clean = cmd.trim()
        if (clean.equals("clear", ignoreCase = true)) {
            termEntries.clear()
            termInput = ""
            return
        }
        val (verdict, output) = viewModel.runSafeTerminalCommand(clean)
        termEntries.add(TerminalEntry(clean, verdict, output))
        termInput = ""
        if (verdict.level == CommandRiskLevel.BLOCK) haptics.reject() else haptics.click()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshIdeIndex()
        if (openTabs.isEmpty() && workspaceFiles.isNotEmpty()) {
            openFileInTab(workspaceFiles.first().name)
        }
    }

    val activeTab = openTabs.firstOrNull { it.fileName == activeTabName }
    val activeDiagnostics = remember(activeTab?.fileName, activeTab?.content?.text) {
        if (activeTab == null) emptyList()
        else ConzyxDiagnosticsEngine.analyze(activeTab.fileName, activeTab.content.text)
    }
    val errCount = activeDiagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warnCount = activeDiagnostics.count { it.severity == DiagnosticSeverity.WARNING }
    val extractedPatch = remember(copilotOutput) { ConzyxDiffEngine.extractFirstCodeBlock(copilotOutput) }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptics.tap()
                    onBack()
                },
                modifier = Modifier.testTag("ide_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back from Conzyx IDE")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Conzyx AI IDE",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${workspaceFiles.size} files • ${symbols.size} symbols • ${errCount}E ${warnCount}W",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (errCount > 0) ext.danger else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    showCommandPalette = true
                },
                modifier = Modifier.testTag("ide_command_palette_button")
            ) {
                Icon(Icons.Filled.Search, contentDescription = "Open command palette", tint = ext.orbCore)
            }
            IconButton(
                onClick = {
                    haptics.click()
                    viewModel.openExternalUrl(CONZYX_REPO_URL)
                },
                modifier = Modifier.testTag("ide_open_conzyx_github_button")
            ) {
                Icon(Icons.Filled.Public, contentDescription = "Open Conzyx GitHub", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(
                onClick = {
                    haptics.click()
                    viewModel.openExternalUrl(prefs.antigravityUrl)
                },
                modifier = Modifier.testTag("ide_open_antigravity_button")
            ) {
                Icon(Icons.Filled.RocketLaunch, contentDescription = "Open Antigravity", tint = ext.orbThinking)
            }
        }
        NeonSweepDivider(color = ext.orbCore)

        // Mode Switcher Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IdeMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = {
                        haptics.tap()
                        mode = m
                    },
                    label = { Text(m.label) },
                    modifier = Modifier.testTag("ide_mode_${m.name.lowercase()}")
                )
            }
        }

        when (mode) {
            IdeMode.EDITOR -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // File Tab Strip & Actions (with pin protection)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    showNewFileDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("ide_new_file_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "New file", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New")
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    filePicker.launch(arrayOf("*/*"))
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("ide_import_file_button")
                            ) {
                                Icon(Icons.Filled.AttachFile, contentDescription = "Import file", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import")
                            }
                            openTabs.forEach { tab ->
                                val selected = tab.fileName == activeTabName
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else ext.glassFill,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else ext.glassBorder
                                    ),
                                    onClick = {
                                        haptics.tap()
                                        activeTabName = tab.fileName
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = if (tab.pinned) 10.dp else 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (tab.pinned) {
                                            Icon(
                                                Icons.Filled.PushPin,
                                                contentDescription = "Pinned tab",
                                                tint = ext.orbCore,
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .padding(end = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = if (tab.dirty) "• ${tab.fileName}" else tab.fileName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!tab.pinned) {
                                            IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    openTabs.removeAll { it.fileName == tab.fileName }
                                                    if (activeTabName == tab.fileName) {
                                                        activeTabName = openTabs.lastOrNull()?.fileName
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.Close,
                                                    contentDescription = "Close tab ${tab.fileName}",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Code Editor + Undo/Redo/Pin/Diagnostics
                    item {
                        if (activeTab == null) {
                            GlassCard {
                                Text("No file open", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tap New to create a Kotlin/JSON/MD file, Import from storage, or open any workspace file below.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (workspaceFiles.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        workspaceFiles.take(8).forEach { f ->
                                            OutlinedButton(onClick = { openFileInTab(f.name) }) {
                                                Text(f.name)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            GlassCard(
                                modifier = Modifier.neonGlowBorder(
                                    color = if (errCount > 0) ext.danger else ext.orbCore,
                                    cornerRadius = 20.dp,
                                    active = activeTab.dirty || errCount > 0,
                                    strokeWidth = 1.2.dp
                                ),
                                contentPadding = PaddingValues(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${activeTab.fileName} (${activeTab.content.text.lines().size}L)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { togglePinActiveTab() },
                                        modifier = Modifier.testTag("ide_pin_tab_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.PushPin,
                                            contentDescription = "Pin or unpin tab",
                                            tint = if (activeTab.pinned) ext.orbCore else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showRenameDialog = true },
                                        modifier = Modifier.testTag("ide_rename_file_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.DriveFileRenameOutline,
                                            contentDescription = "Rename file",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            when (val res = viewModel.duplicateIdeFile(activeTab.fileName)) {
                                                is OperationResult.Success -> {
                                                    openFileInTab(res.data.name)
                                                    haptics.confirm()
                                                }
                                                is OperationResult.Failure -> haptics.reject()
                                            }
                                        },
                                        modifier = Modifier.testTag("ide_duplicate_file_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = "Duplicate file",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val toDelete = activeTab.fileName
                                            viewModel.deleteIdeFile(toDelete)
                                            openTabs.removeAll { it.fileName == toDelete }
                                            if (activeTabName == toDelete) {
                                                activeTabName = openTabs.lastOrNull()?.fileName
                                            }
                                            haptics.reject()
                                        },
                                        modifier = Modifier.testTag("ide_delete_file_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete file",
                                            tint = ext.danger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { undoActiveTab() },
                                        enabled = activeTab.undoStack.isNotEmpty()
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { redoActiveTab() },
                                        enabled = activeTab.redoStack.isNotEmpty()
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                                    }
                                    Button(
                                        onClick = { saveActiveTab() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("ide_save_file_button")
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = "Save atomically", modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (activeTab.dirty) "Save*" else "Saved")
                                    }
                                }

                                // Live LSP-inspired Diagnostics Strip
                                if (activeDiagnostics.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = (if (errCount > 0) ext.danger else ext.warning).copy(alpha = 0.14f),
                                        onClick = { showDiagnosticsDialog = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.BugReport,
                                                contentDescription = null,
                                                tint = if (errCount > 0) ext.danger else ext.warning,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "$errCount error(s), $warnCount warning(s), ${activeDiagnostics.size - errCount - warnCount} info — tap to inspect",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (errCount > 0) ext.danger else ext.warning
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "{}" to ("{\n    \n}" to 2),
                                        "()" to ("()" to 1),
                                        "[]" to ("[]" to 1),
                                        "Tab" to ("    " to 0),
                                        "//" to ("// " to 0),
                                        "->" to (" -> " to 0),
                                        "=" to (" = " to 0),
                                        ";" to (";" to 0)
                                    ).forEach { (label, pair) ->
                                        OutlinedButton(
                                            onClick = { insertTokenIntoActiveTab(pair.first, pair.second) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(label, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = activeTab.content,
                                    onValueChange = { updateActiveText(it) },
                                    textStyle = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    minLines = 10,
                                    maxLines = 22,
                                    placeholder = { Text("// Write code or notes here...", fontFamily = FontFamily.Monospace) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ide_code_editor_input")
                                )
                            }
                        }
                    }

                    // Inline AI Copilot + Patch Diff Apply + LobsterAI Team Review
                    item {
                        GlassCard(borderColor = ext.orbThinking.copy(alpha = 0.45f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AI Coding Copilot & Team", style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    label = "$${String.format(Locale.US, "%.2f", budget.remainingUsd)} left",
                                    color = if (budget.utilizationRatio > 0.85f) ext.danger else ext.success
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = aiInstruction,
                                onValueChange = { aiInstruction = it },
                                label = { Text("Ask AI to explain, refactor, or patch") },
                                placeholder = { Text("e.g., Fix edge cases and return full patched Kotlin file") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { triggerIdeVoice() },
                                        modifier = Modifier.testTag("ide_ai_mic_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                                            contentDescription = if (isListening) "Stop voice dictation" else "Dictate instruction",
                                            tint = if (isListening) ext.danger else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ide_ai_instruction_input"),
                                maxLines = 2
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.click()
                                        viewModel.runIdeAiCopilot(
                                            activeFileName = activeTab?.fileName.orEmpty(),
                                            activeCode = activeTab?.content?.text.orEmpty(),
                                            instruction = aiInstruction.ifBlank { "Explain this file and suggest concrete improvements" }
                                        )
                                    },
                                    enabled = !copilotLoading,
                                    modifier = Modifier.testTag("ide_ai_run_button")
                                ) {
                                    if (copilotLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Coding...")
                                    } else {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copilot")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.click()
                                        viewModel.runIdeTeamReview(
                                            activeFileName = activeTab?.fileName.orEmpty().ifBlank { "workspace" },
                                            activeCode = activeTab?.content?.text.orEmpty()
                                        )
                                    },
                                    enabled = activeTab != null,
                                    modifier = Modifier.testTag("ide_team_review_button")
                                ) {
                                    Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Team Review")
                                }
                                if (extractedPatch != null && activeTab != null) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            patchPreviewCode = extractedPatch
                                        },
                                        modifier = Modifier.testTag("ide_preview_patch_button")
                                    ) {
                                        Icon(Icons.Filled.Difference, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Diff & Apply")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        onOpenProviderConfig()
                                    },
                                    modifier = Modifier.testTag("ide_custom_api_button")
                                ) {
                                    Icon(Icons.Filled.Key, contentDescription = "Custom API", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("API")
                                }
                            }
                            if (copilotOutput.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = copilotOutput,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            IdeMode.PREVIEW -> {
                ConzyxPreviewPane(
                    activeFileName = activeTab?.fileName,
                    activeFileContent = activeTab?.content?.text.orEmpty(),
                    onCreateDemoHtml = {
                        val starter = """
                            <!DOCTYPE html>
                            <html>
                            <head><meta name="viewport" content="width=device-width,initial-scale=1.0"><title>IRONMAN App</title></head>
                            <body style="font-family:sans-serif;background:#081020;color:#eaf6ff;padding:24px;">
                              <h1 style="color:#22d3ee;">Hello from Conzyx Preview!</h1>
                              <p>Edit index.html in the Editor tab and tap Render File to refresh.</p>
                            </body>
                            </html>
                        """.trimIndent()
                        val res = viewModel.saveIdeFile("index.html", starter)
                        if (res is OperationResult.Success) {
                            openFileInTab(res.data.name)
                            mode = IdeMode.PREVIEW
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            IdeMode.SEARCH -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        GlassCard {
                            Text("Global Search & Atomic Replace", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search query") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ide_search_query_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                label = { Text("Replacement text") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ide_replace_query_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = useRegex,
                                    onClick = {
                                        haptics.tap()
                                        useRegex = !useRegex
                                    },
                                    label = { Text("Regex") }
                                )
                                Button(
                                    onClick = {
                                        haptics.click()
                                        when (val r = viewModel.searchWorkspace(searchQuery, useRegex)) {
                                            is OperationResult.Success -> {
                                                searchResults = r.data
                                                searchStatus = r.message
                                            }
                                            is OperationResult.Failure -> {
                                                searchResults = emptyList()
                                                searchStatus = r.error
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ide_search_run_button")
                                ) {
                                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Search")
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.impact()
                                        when (val r = viewModel.replaceWorkspace(searchQuery, replaceQuery, useRegex)) {
                                            is OperationResult.Success -> searchStatus = r.message
                                            is OperationResult.Failure -> searchStatus = r.error
                                        }
                                    },
                                    enabled = searchQuery.isNotBlank(),
                                    modifier = Modifier.testTag("ide_replace_all_button")
                                ) {
                                    Icon(Icons.Filled.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Replace")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = searchStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    items(searchResults) { hit ->
                        GlassCard(
                            contentPadding = PaddingValues(12.dp),
                            onClick = {
                                haptics.tap()
                                openFileInTab(hit.fileName)
                            }
                        ) {
                            Text(
                                text = "${hit.fileName}:${hit.lineNumber}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = hit.linePreview,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            IdeMode.SYMBOLS -> {
                val ranked = remember(contextQuery, symbols, workspaceFiles) {
                    viewModel.getRankedContext(contextQuery)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Semantic Index & Context Ranker", style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = {
                                    haptics.tap()
                                    viewModel.refreshIdeIndex()
                                }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Re-index workspace")
                                }
                            }
                            OutlinedTextField(
                                value = contextQuery,
                                onValueChange = { contextQuery = it },
                                label = { Text("Test ranked AI context query") },
                                placeholder = { Text("e.g., auth token repository") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (ranked.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                ranked.forEach { snippet ->
                                    Text(
                                        text = "• ${snippet.fileName} (relevance score=${snippet.score})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.success
                                    )
                                }
                            }
                        }
                    }
                    if (symbols.isEmpty()) {
                        item {
                            GlassCard {
                                Text(
                                    text = "No symbols indexed yet. Add Kotlin/Python/JS code files in the Editor tab to index classes, interfaces, objects, functions, and constants.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(symbols) { sym ->
                            GlassCard(
                                contentPadding = PaddingValues(12.dp),
                                onClick = {
                                    haptics.tap()
                                    openFileInTab(sym.fileName)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sym.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${sym.fileName}:${sym.lineNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(label = sym.kind.uppercase(Locale.US), color = ext.orbCore)
                                }
                            }
                        }
                    }
                }
            }

            IdeMode.TERMINAL -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        borderColor = ext.warning.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                            Text("Sandboxed App Shell + DangerousCommandGuard", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Honest runtime note: Full PRoot/Ubuntu ARM64 binaries are not bundled in this lightweight APK. Real workspace commands (ls, cat, touch, rm, grep, find, budget) run here with active safety blocking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("help", "ls", "find", "budget", "uname", "rm -rf /").forEach { preset ->
                            OutlinedButton(
                                onClick = { runTerminal(preset) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(preset, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(termEntries) { entry ->
                            val pillColor = when (entry.verdict.level) {
                                CommandRiskLevel.ALLOW -> ext.success
                                CommandRiskLevel.WARN -> ext.warning
                                CommandRiskLevel.BLOCK -> ext.danger
                            }
                            GlassCard(contentPadding = PaddingValues(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$ ${entry.command}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    StatusPill(label = entry.verdict.level.label, color = pillColor)
                                }
                                if (entry.output.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = entry.output,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (entry.verdict.level == CommandRiskLevel.BLOCK) ext.danger else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = termInput,
                            onValueChange = { termInput = it },
                            label = { Text("Shell command") },
                            placeholder = { Text("ls, cat notes.kt, grep fun, rm -rf /") },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ide_terminal_input")
                        )
                        Button(
                            onClick = { runTerminal(termInput) },
                            enabled = termInput.isNotBlank(),
                            modifier = Modifier.testTag("ide_terminal_run_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run command")
                        }
                    }
                }
            }

            IdeMode.GITHUB -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Persistent 30-day AI Budget Guard
                    item {
                        GlassCard(borderColor = ext.orbCore.copy(alpha = 0.4f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Monthly AI Spend Cap (Local Tracker)", style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { viewModel.resetBudgetCycle() }) {
                                    Text("Reset")
                                }
                            }
                            Text(
                                text = "Optional cost safety meter for AI Copilot jobs. GitHub and IRONMAN do NOT expire after 30 days.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { budget.utilizationRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Spent $${String.format(Locale.US, "%.5f", budget.spentUsd)} of $${String.format(Locale.US, "%.2f", budget.monthlyCapUsd)} • ${budget.jobCount} Copilot job(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = capInput,
                                    onValueChange = { capInput = it },
                                    label = { Text("Monthly Cap (USD)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    capInput.toDoubleOrNull()?.let { viewModel.updateBudgetCap(it) }
                                    haptics.confirm()
                                }) {
                                    Text("Set Cap")
                                }
                            }
                        }
                    }

                    // Full GitHub Workflow, Branch, Issue/PR & Authenticated Dispatch Suite
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("GitHub Engineering Suite", style = MaterialTheme.typography.titleMedium)
                                OutlinedButton(
                                    onClick = { showPatDialog = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (hasPat) "PAT Set" else "Add PAT")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = repoInput,
                                onValueChange = { repoInput = it },
                                label = { Text("Repository (owner/repo or URL)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ide_github_repo_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.click()
                                        viewModel.fetchFullGitHubSuite(repoInput)
                                    },
                                    enabled = !githubLoading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ide_github_fetch_button")
                                ) {
                                    if (githubLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Syncing...")
                                    } else {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Sync Repo")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        val slug = GitHubWorkflowClient.normalizeRepoSlug(repoInput)
                                        viewModel.openExternalUrl(if (slug.isNotBlank()) "https://github.com/$slug" else CONZYX_REPO_URL)
                                    }
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open repo", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = githubStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            if (githubOverview != null) {
                                val ov = githubOverview!!
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "${ov.fullName} • ★${ov.stars} • Forks ${ov.forks} • Default: ${ov.defaultBranch}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.success
                                )
                                Text(
                                    text = ov.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = workflowFileInput,
                                    onValueChange = { workflowFileInput = it },
                                    label = { Text("Workflow file") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dispatchBranchInput,
                                    onValueChange = { dispatchBranchInput = it },
                                    label = { Text("Branch") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.75f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        haptics.impact()
                                        viewModel.triggerGitHubWorkflow(repoInput, workflowFileInput, dispatchBranchInput)
                                    },
                                    enabled = !githubLoading
                                ) {
                                    Text("Dispatch")
                                }
                            }
                        }
                    }

                    if (githubBranches.isNotEmpty()) {
                        item {
                            Text("Branches (${githubBranches.size})", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                githubBranches.forEach { br ->
                                    StatusPill(
                                        label = "${br.name}@${br.shaShort}",
                                        color = if (br.protected) ext.warning else ext.orbCore
                                    )
                                }
                            }
                        }
                    }

                    if (githubIssues.isNotEmpty()) {
                        item {
                            Text("Open Issues & PRs (${githubIssues.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        items(githubIssues.take(8), key = { "iss_${it.number}" }) { issue ->
                            GlassCard(
                                contentPadding = PaddingValues(10.dp),
                                onClick = { viewModel.openExternalUrl(issue.htmlUrl) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("#${issue.number} ${issue.title}", style = MaterialTheme.typography.labelLarge)
                                        Text("by ${issue.author}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(
                                        label = if (issue.isPullRequest) "PR" else "ISSUE",
                                        color = if (issue.isPullRequest) ext.orbThinking else ext.success
                                    )
                                }
                            }
                        }
                    }

                    if (githubRuns.isNotEmpty()) {
                        item {
                            Text("Recent CI Workflow Runs (${githubRuns.size})", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    items(githubRuns, key = { it.id }) { run ->
                        val color = when (run.conclusion.lowercase()) {
                            "success" -> ext.success
                            "failure", "cancelled" -> ext.danger
                            else -> ext.warning
                        }
                        GlassCard(
                            contentPadding = PaddingValues(12.dp),
                            onClick = { viewModel.openExternalUrl(run.htmlUrl) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(run.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = "branch: ${run.branch} • status: ${run.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(label = run.conclusion.uppercase(Locale.US), color = color)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && activeTab != null) {
        var renameInput by remember(activeTab.fileName) { mutableStateOf(activeTab.fileName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val oldName = activeTab.fileName
                    val res = viewModel.renameIdeFile(oldName, renameInput)
                    if (res is OperationResult.Success) {
                        val idx = openTabs.indexOfFirst { it.fileName == oldName }
                        if (idx >= 0) {
                            openTabs[idx] = openTabs[idx].copy(fileName = res.data.name)
                        }
                        activeTabName = res.data.name
                        haptics.confirm()
                    } else {
                        haptics.reject()
                    }
                    showRenameDialog = false
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        var nameInput by remember { mutableStateOf("MainHelper.kt") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create Workspace File") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Filename") },
                    placeholder = { Text("e.g., AuthRepo.kt, notes.md, config.json") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val starter = if (nameInput.endsWith(".kt")) {
                        "package workspace\n\nclass ${nameInput.removeSuffix(".kt").replace(Regex("[^A-Za-z0-9_]"), "")} {\n    fun run(): String = \"Ready\"\n}\n"
                    } else ""
                    val res = viewModel.saveIdeFile(nameInput, starter)
                    if (res is OperationResult.Success) {
                        openFileInTab(res.data.name)
                        haptics.confirm()
                    }
                    showNewFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiagnosticsDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            title = { Text("Code Diagnostics (${activeDiagnostics.size})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeDiagnostics.forEach { d ->
                        val c = when (d.severity) {
                            DiagnosticSeverity.ERROR -> ext.danger
                            DiagnosticSeverity.WARNING -> ext.warning
                            DiagnosticSeverity.INFO -> ext.orbCore
                        }
                        Text(
                            text = "L${d.line} [${d.severity.label}] ${d.message}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = c
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) { Text("Close") }
            }
        )
    }

    if (patchPreviewCode != null && activeTab != null) {
        val candidate = patchPreviewCode!!
        val diffLines = remember(activeTab.content.text, candidate) {
            ConzyxDiffEngine.computeDiff(activeTab.content.text, candidate)
        }
        AlertDialog(
            onDismissRequest = { patchPreviewCode = null },
            title = { Text("Patch Diff Preview (${activeTab.fileName})") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    diffLines.forEach { dl ->
                        val prefix = when (dl.type) {
                            DiffLineType.ADDED -> "+ "
                            DiffLineType.REMOVED -> "- "
                            DiffLineType.SAME -> "  "
                        }
                        val bg = when (dl.type) {
                            DiffLineType.ADDED -> ext.success.copy(alpha = 0.16f)
                            DiffLineType.REMOVED -> ext.danger.copy(alpha = 0.16f)
                            DiffLineType.SAME -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                        }
                        Text(
                            text = "$prefix${dl.lineNumber}: ${dl.text}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    updateActiveText(TextFieldValue(candidate, TextRange(0)))
                    saveActiveTab()
                    patchPreviewCode = null
                    haptics.confirm()
                }) { Text("Apply & Save") }
            },
            dismissButton = {
                TextButton(onClick = { patchPreviewCode = null }) { Text("Cancel") }
            }
        )
    }

    if (showPatDialog) {
        var patInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPatDialog = false },
            title = { Text("Encrypted GitHub Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stored securely inside Android Keystore. Used only when you click Sync Repo or Dispatch workflow.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        label = { Text("GitHub PAT (ghp_...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveGitHubPat(patInput)
                        hasPat = viewModel.hasGitHubPat()
                        showPatDialog = false
                    },
                    enabled = patInput.isNotBlank()
                ) { Text("Encrypt & Save") }
            },
            dismissButton = {
                Row {
                    if (hasPat) {
                        TextButton(onClick = {
                            viewModel.clearGitHubPat()
                            hasPat = false
                            showPatDialog = false
                        }) { Text("Clear", color = ext.danger) }
                    }
                    TextButton(onClick = { showPatDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showCommandPalette) {
        var query by remember { mutableStateOf("") }
        val filteredFiles = workspaceFiles.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showCommandPalette = false },
            title = { Text("Command Palette") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Filter files & commands") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { showCommandPalette = false; showNewFileDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New File")
                    }
                    TextButton(onClick = { showCommandPalette = false; saveActiveTab() }) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Active Tab Atomically")
                    }
                    TextButton(onClick = { showCommandPalette = false; togglePinActiveTab() }) {
                        Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pin / Unpin Active Tab")
                    }
                    TextButton(onClick = { showCommandPalette = false; showDiagnosticsDialog = true }) {
                        Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect Code Diagnostics")
                    }
                    TextButton(onClick = { showCommandPalette = false; mode = IdeMode.TERMINAL }) {
                        Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Guarded Terminal")
                    }
                    TextButton(onClick = { showCommandPalette = false; mode = IdeMode.GITHUB }) {
                        Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open GitHub Engineering Suite")
                    }
                    TextButton(onClick = { showCommandPalette = false; onOpenProviderConfig() }) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Custom API Vault")
                    }
                    if (filteredFiles.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Workspace Files", style = MaterialTheme.typography.labelSmall)
                        filteredFiles.take(8).forEach { f ->
                            TextButton(onClick = {
                                showCommandPalette = false
                                openFileInTab(f.name)
                            }) {
                                Text(f.name, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCommandPalette = false }) { Text("Close") }
            }
        )
    }
}
