package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.McpServerConfig
import com.example.ai.McpToolDescriptor
import com.example.data.AutonomousTaskRunEntity
import com.example.data.OfflineAgentConfigEntity
import com.example.ui.theme.LocalIronmanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val shortTimeFormat = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

fun LazyListScope.taskHistoryItems(
    runs: List<AutonomousTaskRunEntity>,
    searchQuery: String,
    statusFilter: String?,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (String?) -> Unit,
    onDeleteRun: (String) -> Unit,
    onPruneOld: () -> Unit
) {
    item(key = "history_controls") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Autonomous Task History (${runs.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = onPruneOld,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("history_prune_button")
                ) {
                    Icon(Icons.Filled.AutoDelete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Prune >30d")
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search cached task goals & outputs...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(null to "All", "COMPLETED" to "Completed", "RUNNING" to "Running", "PARTIAL" to "Partial", "FAILED" to "Failed", "CANCELLED" to "Cancelled")
                    .forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { onStatusFilterChange(key) },
                            label = { Text(label) }
                        )
                    }
            }
        }
    }

    val filtered = runs.filter { run ->
        val matchStatus = statusFilter == null || run.status.equals(statusFilter, ignoreCase = true)
        val q = searchQuery.trim().lowercase()
        val matchText = q.isEmpty() ||
            run.goal.lowercase().contains(q) ||
            run.planSummary.lowercase().contains(q) ||
            run.synthesisOutput.lowercase().contains(q)
        matchStatus && matchText
    }

    if (filtered.isEmpty()) {
        item(key = "history_empty") {
            GlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("No cached task runs yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Multi-agent missions and Android Control runs are cached locally in Room.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(filtered, key = { "run_${it.runId}" }) { run ->
            val ext = LocalIronmanColors.current
            val badgeColor = when (run.status.uppercase()) {
                "COMPLETED" -> ext.success
                "RUNNING" -> ext.orbCore
                "PARTIAL" -> ext.warning
                else -> ext.danger
            }
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(label = run.status.uppercase(), color = badgeColor)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = shortTimeFormat.format(Date(run.startedAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { onDeleteRun(run.runId) }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete cached run",
                                tint = ext.danger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    text = run.goal,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${run.orchestratorMode} • ${run.stepsSucceeded}/${run.stepsTotal} steps • ${run.durationMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                if (run.synthesisOutput.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = run.synthesisOutput.take(220),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (run.errorMessage.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = run.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.danger
                    )
                }
            }
        }
    }
}

fun LazyListScope.agentVaultItems(
    configs: List<OfflineAgentConfigEntity>,
    pinnedOnly: Boolean,
    onPinnedOnlyChange: (Boolean) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRestore: (String) -> Unit
) {
    item(key = "vault_header") {
        GlassCard(contentPadding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Offline Agent Config Vault", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "SHA-256 deduplicated snapshots cached locally in Room",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilterChip(
                    selected = pinnedOnly,
                    onClick = { onPinnedOnlyChange(!pinnedOnly) },
                    label = { Text("Pinned") }
                )
            }
        }
    }

    val shown = if (pinnedOnly) configs.filter { it.isPinnedOffline } else configs
    if (shown.isEmpty()) {
        item(key = "vault_empty") {
            GlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("No cached agent snapshots", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (pinnedOnly) "Pin any agent snapshot to keep it ready offline."
                        else "Agent configs are automatically snapshotted when created or updated.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(shown, key = { "cfg_${it.configId}" }) { cfg ->
            val ext = LocalIronmanColors.current
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            label = "v${cfg.version}",
                            color = if (cfg.isPinnedOffline) ext.orbCore else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = cfg.checksumSha256.take(8),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onTogglePin(cfg.configId, !cfg.isPinnedOffline) }) {
                            Icon(
                                imageVector = if (cfg.isPinnedOffline) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (cfg.isPinnedOffline) "Unpin snapshot" else "Pin offline",
                                tint = if (cfg.isPinnedOffline) ext.orbCore else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = { onRestore(cfg.configId) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                    }
                }
                Text(
                    text = "${cfg.agentName} • ${cfg.role}",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = cfg.systemPrompt.take(180),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

fun LazyListScope.mcpRegistryItems(
    servers: List<McpServerConfig>,
    discoveredTools: List<McpToolDescriptor>,
    mcpLoading: Boolean,
    mcpLastOutput: String,
    onAddServerClick: () -> Unit,
    onDeleteServer: (String) -> Unit,
    onDiscoverTools: (McpServerConfig) -> Unit,
    onCallTool: (McpToolDescriptor, String) -> Unit
) {
    item(key = "mcp_header") {
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MCP External Tool Hub", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Connect real HTTP JSON-RPC 2.0 MCP servers (tokens encrypted in Keystore).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddServerClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("mcp_add_server_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Server")
                }
            }
            if (mcpLoading) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Calling MCP server...", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    if (servers.isEmpty()) {
        item(key = "mcp_empty") {
            GlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("No MCP servers configured", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Add any JSON-RPC 2.0 HTTP MCP endpoint to discover and invoke external tools.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(servers, key = { "mcp_${it.id}" }) { server ->
            val ext = LocalIronmanColors.current
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(server.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = server.endpointUrl,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { onDeleteServer(server.id) }) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Remove MCP server",
                            tint = ext.danger,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (server.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(server.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = server.lastStatus.take(24),
                        color = if (server.lastStatus.startsWith("OK")) ext.success else MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = { onDiscoverTools(server) },
                        enabled = !mcpLoading,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Discover Tools")
                    }
                }
            }
        }
    }

    if (discoveredTools.isNotEmpty()) {
        item(key = "mcp_tools_title") {
            Text(
                text = "Discovered Tools (${discoveredTools.size})",
                style = MaterialTheme.typography.titleSmall
            )
        }
        items(discoveredTools, key = { "tool_${it.serverId}_${it.name}" }) { tool ->
            McpToolRunnerCard(tool = tool, enabled = !mcpLoading, onCallTool = onCallTool)
        }
    }

    if (mcpLastOutput.isNotBlank()) {
        item(key = "mcp_output") {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                Text("Last MCP Response", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = mcpLastOutput,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun McpToolRunnerCard(
    tool: McpToolDescriptor,
    enabled: Boolean,
    onCallTool: (McpToolDescriptor, String) -> Unit
) {
    var argsJson by remember(tool.serverId, tool.name) { mutableStateOf("{}") }
    GlassCard(contentPadding = PaddingValues(12.dp)) {
        Text(
            text = "${tool.name} (${tool.serverName})",
            style = MaterialTheme.typography.titleSmall,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = tool.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = argsJson,
                onValueChange = { argsJson = it },
                label = { Text("JSON args") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { onCallTool(tool, argsJson) },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Invoke ${tool.name}", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun AddMcpServerDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, url: String, description: String, bearerToken: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add MCP Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Server name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Endpoint URL (https://.../mcp)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Bearer token (Keystore encrypted, optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), url.trim(), desc.trim(), token.trim()) },
                enabled = name.isNotBlank() && url.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
