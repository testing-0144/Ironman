package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.data.AgentEntity
import com.example.ui.components.AgentStudioSheet
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.neonGlowBorder
import com.example.ui.components.rememberIronmanHaptics
import com.example.ui.theme.LocalIronmanColors
import java.util.Locale

@Composable
fun AgentsScreen(
    viewModel: IronmanViewModel,
    onSelectAndOpenCore: () -> Unit,
    onOpenProviderConfig: () -> Unit,
    onOpenIde: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()

    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val selectedAgent by viewModel.selectedAgent.collectAsStateWithLifecycle()
    val missionState by viewModel.missionState.collectAsStateWithLifecycle()
    val tasks by viewModel.agentTasks.collectAsStateWithLifecycle()
    val eventLog by viewModel.agentEventLog.collectAsStateWithLifecycle()
    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var goalInput by remember { mutableStateOf("") }
    var browserUrlInput by remember { mutableStateOf("") }
    var showStudioSheet by remember { mutableStateOf(false) }
    var editingAgent by remember { mutableStateOf<AgentEntity?>(null) }
    var showEditLinksDialog by remember { mutableStateOf(false) }
    var previewFileName by remember { mutableStateOf<String?>(null) }
    var previewFileContent by remember { mutableStateOf("") }

    val workspaceFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFileFromUri(uri)
        }
    }

    val providerNameMap = remember(providers) {
        providers.associate { it.id to it.name }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Multi-Agent Command",
                subtitle = "Natural-language agents, tools, files & custom APIs",
                trailing = {
                    Button(
                        onClick = {
                            haptics.click()
                            editingAgent = null
                            showStudioSheet = true
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("create_agent_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }

        // Quick Links Bar: Antigravity + GitHub + Custom API Vault
        item {
            GlassCard(
                modifier = Modifier.neonGlowBorder(
                    color = ext.orbCore,
                    secondaryColor = ext.orbThinking,
                    cornerRadius = 22.dp,
                    active = false,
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
                        text = "Quick Links & Custom API",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            haptics.tap()
                            showEditLinksDialog = true
                        },
                        modifier = Modifier.testTag("edit_quick_links_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit URLs")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.click()
                            onOpenIde()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("open_conzyx_ide_button")
                    ) {
                        Icon(Icons.Filled.Code, contentDescription = "Open Conzyx IDE", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Conzyx IDE")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.click()
                            viewModel.openExternalUrl(prefs.antigravityUrl)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("antigravity_link_button")
                    ) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = "Open Antigravity", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Antigravity")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.click()
                            viewModel.openExternalUrl(prefs.githubUrl)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("github_link_button")
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = "Open GitHub", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.click()
                            onOpenProviderConfig()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("agents_custom_api_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = "Add Custom API", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Custom API")
                    }
                }
            }
        }

        // Parallel DAG Mission Orchestrator Card
        item {
            GlassCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
                Text(
                    text = "Launch Parallel Mission",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Runs specialized Browser, Coding, File & Android Control agents over a shared blackboard with single-retry self-correction.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    label = { Text("Mission objective") },
                    placeholder = { Text("e.g., Research Retrofit caching and write a Kotlin helper file") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mission_goal_input"),
                    maxLines = 3
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            haptics.click()
                            viewModel.runMultiAgentMission(goalInput)
                            goalInput = ""
                        },
                        enabled = goalInput.isNotBlank() && !missionState.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launch_mission_button")
                    ) {
                        if (missionState.isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Running...")
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto DAG")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.click()
                            viewModel.runThreeAgentPipeline(goalInput)
                            goalInput = ""
                        },
                        enabled = goalInput.isNotBlank() && !missionState.isRunning,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("run_3agent_pipeline_button")
                    ) {
                        Text("3-Agent Pipe")
                    }
                    if (missionState.isRunning) {
                        OutlinedButton(onClick = {
                            haptics.impact()
                            viewModel.emergencyStop()
                        }) {
                            Text("Stop", color = ext.danger)
                        }
                    }
                }
                if (missionState.planSummary.isNotBlank() || missionState.error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = missionState.error ?: missionState.planSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (missionState.error != null) ext.danger else MaterialTheme.colorScheme.primary
                    )
                }
                if (eventLog.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    eventLog.takeLast(5).forEach { line ->
                        Text(
                            text = "› $line",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Workspace Files + Import File + Open URL in Browser
        item {
            GlassCard(borderColor = ext.success.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Files & Browser (${workspaceFiles.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Import local files or open docs/GitHub URLs in browser",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            workspaceFilePicker.launch(arrayOf("*/*"))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("workspace_add_file_button")
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Add file", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add File")
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = browserUrlInput,
                        onValueChange = { browserUrlInput = it },
                        label = { Text("Open file or site in browser") },
                        placeholder = { Text("https://github.com/...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workspace_browser_url_input")
                    )
                    Button(
                        onClick = {
                            haptics.click()
                            viewModel.openExternalUrl(browserUrlInput)
                        },
                        enabled = browserUrlInput.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("workspace_open_browser_button")
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open in browser", modifier = Modifier.size(18.dp))
                    }
                }

                if (workspaceFiles.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No files yet. Tap Add File above or run a 3-Agent mission to save verified artifacts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    workspaceFiles.take(10).forEach { file ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    previewFileName = file.name
                                    previewFileContent = viewModel.readWorkspaceFile(file.name)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = ext.success,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${file.name} (${file.sizeBytes} B)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = {
                                haptics.reject()
                                viewModel.deleteWorkspaceFile(file.name)
                            }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete workspace file",
                                    tint = ext.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (tasks.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Mission Tasks",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(tasks.take(6), key = { "task_${it.id}" }) { task ->
                val statusColor = when (task.status) {
                    "DONE" -> ext.success
                    "RUNNING" -> ext.orbCore
                    "ERROR", "CANCELLED" -> ext.danger
                    else -> ext.warning
                }
                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${task.stepOrder}. ${task.agentName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(
                            label = task.status,
                            color = statusColor,
                            pulse = task.status == "RUNNING"
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.subTask,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (task.resultSummary.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = task.resultSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Agent Fleet (${agents.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(agents, key = { it.id }) { agent ->
            val isSelected = selectedAgent.id == agent.id
            val toolList = agent.allowedTools.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val fileCount = agent.attachedFiles.split(",").count { it.isNotBlank() }
            val linkedProvider = agent.providerId.takeIf { it.isNotBlank() }?.let { providerNameMap[it] }

            GlassCard(
                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else null,
                onClick = {
                    haptics.tap()
                    viewModel.selectAgent(agent)
                    onSelectAndOpenCore()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = agentIconFor(agent.iconKey),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = agent.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (agent.isCustom) {
                                StatusPill(label = "CUSTOM", color = ext.orbThinking)
                            }
                        }
                        Text(
                            text = "${agent.role} • ${agent.runCount} runs • T=${String.format(Locale.US, "%.1f", agent.temperature)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = agent.isEnabled,
                        onCheckedChange = {
                            haptics.tap()
                            viewModel.toggleAgentEnabled(agent)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = agent.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Tool / Provider / File metadata chips
                if (toolList.isNotEmpty() || linkedProvider != null || fileCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (linkedProvider != null) {
                            StatusPill(label = "API: $linkedProvider", color = ext.orbCore)
                        }
                        if (fileCount > 0) {
                            StatusPill(label = "$fileCount file(s)", color = ext.success)
                        }
                        toolList.forEach { toolKey ->
                            StatusPill(
                                label = toolKey.replace("_", " "),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (agent.externalUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    haptics.click()
                                    viewModel.openExternalUrl(agent.externalUrl)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.RocketLaunch, contentDescription = "Open link", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if ("antigravity" in agent.externalUrl.lowercase()) "Antigravity" else "Open Link",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (agent.githubUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    haptics.click()
                                    viewModel.openExternalUrl(agent.githubUrl)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.Code, contentDescription = "Open GitHub", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("GitHub", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (agent.externalUrl.isBlank() && agent.githubUrl.isBlank()) {
                            Text(
                                text = if (isSelected) "Active in Core Chat" else "Tap card to chat",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) ext.success else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            haptics.tap()
                            editingAgent = agent
                            showStudioSheet = true
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit agent configuration",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (agent.isCustom) {
                            IconButton(onClick = {
                                haptics.reject()
                                viewModel.deleteAgent(agent)
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete custom agent",
                                    tint = ext.danger,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStudioSheet) {
        AgentStudioSheet(
            existing = editingAgent,
            providers = providers,
            workspaceFiles = workspaceFiles,
            defaultAntigravityUrl = prefs.antigravityUrl,
            defaultGithubUrl = prefs.githubUrl,
            onGenerateFromPrompt = { prompt -> viewModel.generateAgentDraft(prompt) },
            onImportFile = { uri, cb -> viewModel.importFileFromUri(uri, cb) },
            onOpenUrl = { url -> viewModel.openExternalUrl(url) },
            onOpenCustomApiSetup = {
                showStudioSheet = false
                onOpenProviderConfig()
            },
            onDismiss = { showStudioSheet = false },
            onSave = { existingId, name, role, desc, sysPrompt, icon, tools, provId, temp, maxTok, timeout, retries, stream, files, extUrl, ghUrl ->
                viewModel.saveCustomAgent(
                    existingId = existingId,
                    name = name,
                    role = role,
                    description = desc,
                    systemPrompt = sysPrompt,
                    iconKey = icon,
                    allowedTools = tools,
                    providerId = provId,
                    temperature = temp,
                    maxTokens = maxTok,
                    timeoutSeconds = timeout,
                    maxRetries = retries,
                    streamingEnabled = stream,
                    attachedFiles = files,
                    externalUrl = extUrl,
                    githubUrl = ghUrl
                )
                showStudioSheet = false
                editingAgent = null
            }
        )
    }

    if (showEditLinksDialog) {
        var antiInput by remember { mutableStateOf(prefs.antigravityUrl) }
        var ghInput by remember { mutableStateOf(prefs.githubUrl) }
        AlertDialog(
            onDismissRequest = { showEditLinksDialog = false },
            title = { Text("Configure Quick Link URLs") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = antiInput,
                        onValueChange = { antiInput = it },
                        label = { Text("Antigravity URL") },
                        placeholder = { Text("https://antigravity.google") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ghInput,
                        onValueChange = { ghInput = it },
                        label = { Text("GitHub Repo / Profile URL") },
                        placeholder = { Text("https://github.com/your-username/repo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    haptics.confirm()
                    viewModel.updateQuickLinks(antiInput, ghInput)
                    showEditLinksDialog = false
                }) { Text("Save Links") }
            },
            dismissButton = {
                TextButton(onClick = { showEditLinksDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (previewFileName != null) {
        AlertDialog(
            onDismissRequest = { previewFileName = null },
            title = { Text(previewFileName.orEmpty()) },
            text = {
                LazyColumn {
                    item {
                        Text(
                            text = previewFileContent.ifBlank { "(empty file)" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, previewFileName)
                        putExtra(android.content.Intent.EXTRA_TEXT, previewFileContent)
                    }
                    context.startActivity(android.content.Intent.createChooser(share, "Share file"))
                }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { previewFileName = null }) { Text("Close") }
            }
        )
    }
}

private fun agentIconFor(key: String): ImageVector = when (key) {
    "hub" -> Icons.Filled.Hub
    "search" -> Icons.Filled.Search
    "public" -> Icons.Filled.Public
    "chat" -> Icons.Filled.Chat
    "code" -> Icons.Filled.Code
    "folder" -> Icons.Filled.Folder
    "schedule" -> Icons.Filled.CalendarMonth
    "phone" -> Icons.Filled.PhoneAndroid
    "visibility" -> Icons.Filled.Visibility
    "mic" -> Icons.Filled.Mic
    "memory" -> Icons.Filled.Memory
    else -> Icons.Filled.AutoAwesome
}
