package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.agents.WorkspaceFileInfo
import com.example.ai.AgentBlueprint
import com.example.data.AgentEntity
import com.example.data.AiProviderEntity
import com.example.data.IRONMAN_AGENT_TOOLS
import com.example.ui.theme.LocalIronmanColors
import kotlinx.coroutines.launch
import java.util.Locale

private val AGENT_ICON_CHOICES = listOf(
    "sparkles" to "Spark",
    "code" to "Code",
    "public" to "Web",
    "folder" to "Files",
    "search" to "Search",
    "phone" to "Control",
    "memory" to "Memory",
    "hub" to "Hub"
)

private val MAX_TOKEN_PRESETS = listOf(512, 1024, 2048, 4096, 8192)
private val RETRY_PRESETS = listOf(0, 1, 2, 3)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgentStudioSheet(
    existing: AgentEntity?,
    providers: List<AiProviderEntity>,
    workspaceFiles: List<WorkspaceFileInfo>,
    defaultAntigravityUrl: String,
    defaultGithubUrl: String,
    onGenerateFromPrompt: suspend (String) -> AgentBlueprint,
    onImportFile: (android.net.Uri, (String) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenCustomApiSetup: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        role: String,
        description: String,
        systemPrompt: String,
        iconKey: String,
        allowedTools: List<String>,
        providerId: String,
        temperature: Float,
        maxTokens: Int,
        timeoutSeconds: Int,
        maxRetries: Int,
        streamingEnabled: Boolean,
        attachedFiles: List<String>,
        externalUrl: String,
        githubUrl: String
    ) -> Unit
) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var nlSpec by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var role by remember { mutableStateOf(existing?.role.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var systemPrompt by remember { mutableStateOf(existing?.systemPrompt.orEmpty()) }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "sparkles") }
    val selectedTools = remember {
        mutableStateListOf<String>().apply {
            existing?.allowedTools?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.let { addAll(it) }
        }
    }
    var selectedProviderId by remember { mutableStateOf(existing?.providerId.orEmpty()) }
    var temperature by remember { mutableFloatStateOf(existing?.temperature ?: 0.7f) }
    var maxTokens by remember { mutableIntStateOf(existing?.maxTokens ?: 2048) }
    var timeoutText by remember { mutableStateOf((existing?.timeoutSeconds ?: 30).toString()) }
    var maxRetries by remember { mutableIntStateOf(existing?.maxRetries ?: 1) }
    var streamingEnabled by remember { mutableStateOf(existing?.streamingEnabled ?: true) }
    val attachedFiles = remember {
        mutableStateListOf<String>().apply {
            existing?.attachedFiles?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.let { addAll(it) }
        }
    }
    var externalUrl by remember { mutableStateOf(existing?.externalUrl.orEmpty()) }
    var githubUrl by remember { mutableStateOf(existing?.githubUrl.orEmpty()) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportFile(uri) { savedName ->
                if (savedName !in attachedFiles) attachedFiles.add(savedName)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existing == null) "Natural-Language Agent Studio" else "Edit Specialized Agent",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Describe your agent in plain English, Hindi, or Hinglish",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close agent studio")
                }
            }

            // AI Natural-Language Generator Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ext.orbThinking.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ext.orbThinking.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = nlSpec,
                        onValueChange = { nlSpec = it },
                        label = { Text("Describe your agent") },
                        placeholder = {
                            Text("e.g., GitHub PR reviewer with coding & web search tools, temp 0.2, link Antigravity")
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_nl_prompt_input")
                    )
                    Button(
                        onClick = {
                            if (nlSpec.isBlank()) return@Button
                            haptics.click()
                            isGenerating = true
                            scope.launch {
                                val bp = onGenerateFromPrompt(nlSpec)
                                name = bp.name
                                role = bp.role
                                description = bp.description
                                systemPrompt = bp.systemPrompt
                                iconKey = bp.iconKey
                                selectedTools.clear()
                                selectedTools.addAll(bp.allowedTools)
                                temperature = bp.temperature
                                maxTokens = bp.maxTokens
                                timeoutText = bp.timeoutSeconds.toString()
                                maxRetries = bp.maxRetries
                                streamingEnabled = bp.streamingEnabled
                                if (bp.externalUrl.isNotBlank()) externalUrl = bp.externalUrl
                                if (bp.githubUrl.isNotBlank()) githubUrl = bp.githubUrl
                                isGenerating = false
                                haptics.confirm()
                            }
                        },
                        enabled = nlSpec.isNotBlank() && !isGenerating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agent_generate_blueprint_button")
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Designing Agent...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Config from Description")
                        }
                    }
                }
            }

            // Core Identity
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Agent Name") },
                placeholder = { Text("e.g., GitHub Reviewer") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_name_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role") },
                    placeholder = { Text("Code Auditor") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = timeoutText,
                    onValueChange = { timeoutText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Timeout (s)") },
                    singleLine = true,
                    modifier = Modifier.width(116.dp)
                )
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Short Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it },
                label = { Text("System Prompt") },
                placeholder = { Text("Define expertise, response style, rules, and verification behavior...") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_system_prompt_input")
            )

            // Icon Selector
            Text("Badge Icon", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AGENT_ICON_CHOICES.forEach { (key, label) ->
                    FilterChip(
                        selected = iconKey == key,
                        onClick = {
                            haptics.tap()
                            iconKey = key
                        },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.3f))

            // Allowed Tools Multi-Select
            Text("Allowed Tools (${selectedTools.size})", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IRONMAN_AGENT_TOOLS.forEach { tool ->
                    val chosen = tool.key in selectedTools
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            haptics.tap()
                            if (chosen) selectedTools.remove(tool.key) else selectedTools.add(tool.key)
                        },
                        label = { Text(tool.label) },
                        modifier = Modifier.testTag("agent_tool_${tool.key}")
                    )
                }
            }

            HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.3f))

            // Execution Parameters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Temperature", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = String.format(Locale.US, "%.2f", temperature),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = temperature,
                onValueChange = { temperature = it },
                valueRange = 0f..2f,
                modifier = Modifier.testTag("agent_temperature_slider")
            )

            Text("Max Tokens", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MAX_TOKEN_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = maxTokens == preset,
                        onClick = {
                            haptics.tap()
                            maxTokens = preset
                        },
                        label = { Text("$preset") }
                    )
                }
            }

            Text("Max Retries", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RETRY_PRESETS.forEach { retries ->
                    FilterChip(
                        selected = maxRetries == retries,
                        onClick = {
                            haptics.tap()
                            maxRetries = retries
                        },
                        label = { Text("$retries") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stream responses token-by-token", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = streamingEnabled, onCheckedChange = { streamingEnabled = it })
            }

            HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.3f))

            // Custom API / Provider Assignment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom API / AI Provider", style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = {
                        haptics.tap()
                        onOpenCustomApiSetup()
                    },
                    modifier = Modifier.testTag("agent_add_custom_api_button")
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("+ Add API")
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedProviderId.isBlank(),
                    onClick = {
                        haptics.tap()
                        selectedProviderId = ""
                    },
                    label = { Text("Active Default") }
                )
                providers.forEach { p ->
                    FilterChip(
                        selected = selectedProviderId == p.id,
                        onClick = {
                            haptics.tap()
                            selectedProviderId = p.id
                        },
                        label = { Text(p.name) }
                    )
                }
            }

            HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.3f))

            // Attach Files (Zero-permission OpenDocument picker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Attached Files (${attachedFiles.size})", style = MaterialTheme.typography.labelLarge)
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        filePicker.launch(arrayOf("*/*"))
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("agent_attach_file_button")
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "Attach file", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add File")
                }
            }
            if (workspaceFiles.isNotEmpty() || attachedFiles.isNotEmpty()) {
                val allNames = (workspaceFiles.map { it.name } + attachedFiles).distinct()
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allNames.forEach { fname ->
                        val isAttached = fname in attachedFiles
                        FilterChip(
                            selected = isAttached,
                            onClick = {
                                haptics.tap()
                                if (isAttached) attachedFiles.remove(fname) else attachedFiles.add(fname)
                            },
                            label = { Text(fname) }
                        )
                    }
                }
            }

            HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.3f))

            // External URL (Antigravity) & GitHub Link Buttons
            Text("Linked Action Buttons (Browser)", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = externalUrl,
                    onValueChange = { externalUrl = it },
                    label = { Text("Action / Antigravity URL") },
                    placeholder = { Text(defaultAntigravityUrl) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_external_url_input")
                )
                IconButton(
                    onClick = {
                        haptics.tap()
                        onOpenUrl(externalUrl.ifBlank { defaultAntigravityUrl })
                    },
                    modifier = Modifier.testTag("agent_open_external_url_button")
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open action URL in browser")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = externalUrl == defaultAntigravityUrl,
                    onClick = {
                        haptics.tap()
                        externalUrl = defaultAntigravityUrl
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Use Antigravity URL") }
                )
                FilterChip(
                    selected = githubUrl == defaultGithubUrl,
                    onClick = {
                        haptics.tap()
                        githubUrl = defaultGithubUrl
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Use GitHub Link") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = githubUrl,
                    onValueChange = { githubUrl = it },
                    label = { Text("GitHub Repo / Profile URL") },
                    placeholder = { Text(defaultGithubUrl) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_github_url_input")
                )
                IconButton(
                    onClick = {
                        haptics.tap()
                        onOpenUrl(githubUrl.ifBlank { defaultGithubUrl })
                    },
                    modifier = Modifier.testTag("agent_open_github_url_button")
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open GitHub URL in browser")
                }
            }

            Spacer(Modifier.height(4.dp))

            // Save Button
            Button(
                onClick = {
                    haptics.confirm()
                    onSave(
                        existing?.id,
                        name,
                        role,
                        description,
                        systemPrompt,
                        iconKey,
                        selectedTools.toList(),
                        selectedProviderId,
                        temperature,
                        maxTokens,
                        timeoutText.toIntOrNull() ?: 30,
                        maxRetries,
                        streamingEnabled,
                        attachedFiles.toList(),
                        externalUrl,
                        githubUrl
                    )
                },
                enabled = name.isNotBlank() && systemPrompt.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("agent_save_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (existing == null) "Save Specialized Agent" else "Update Agent")
            }
        }
    }
}
