package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.data.MemoryCategory
import com.example.data.MemoryEntity
import com.example.ui.components.AddMcpServerDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.agentVaultItems
import com.example.ui.components.mcpRegistryItems
import com.example.ui.components.taskHistoryItems
import com.example.ui.theme.LocalIronmanColors

private enum class MemoryHubTab(val label: String) {
    NOTES("Notes"),
    HISTORY("History"),
    VAULT("Vault"),
    MCP("MCP")
}

@Composable
fun MemoryScreen(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val allMemories by viewModel.memories.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val cachedRuns by viewModel.cachedTaskRuns.collectAsStateWithLifecycle()
    val offlineConfigs by viewModel.offlineAgentConfigs.collectAsStateWithLifecycle()
    val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
    val mcpTools by viewModel.mcpTools.collectAsStateWithLifecycle()
    val mcpLoading by viewModel.mcpLoading.collectAsStateWithLifecycle()
    val mcpLastOutput by viewModel.mcpLastOutput.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(MemoryHubTab.NOTES) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    var historyQuery by remember { mutableStateOf("") }
    var historyStatusFilter by remember { mutableStateOf<String?>(null) }
    var vaultPinnedOnly by remember { mutableStateOf(false) }
    var showAddMcpDialog by remember { mutableStateOf(false) }

    val filtered = remember(allMemories, searchQuery, selectedCategory) {
        allMemories.filter { m ->
            val matchCat = selectedCategory == null || m.category == selectedCategory!!.name
            val q = searchQuery.trim().lowercase()
            val matchText = q.isEmpty() ||
                m.title.lowercase().contains(q) ||
                m.content.lowercase().contains(q) ||
                m.tags.lowercase().contains(q)
            matchCat && matchText
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Memory & MCP Hub",
                subtitle = "Notes, task cache, offline agent vault & MCP tools",
                trailing = {
                    if (activeTab == MemoryHubTab.NOTES) {
                        Button(
                            onClick = { showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("add_memory_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            )
        }

        item(key = "memory_hub_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MemoryHubTab.entries.forEach { tab ->
                    val countSuffix = when (tab) {
                        MemoryHubTab.NOTES -> " (${allMemories.size})"
                        MemoryHubTab.HISTORY -> " (${cachedRuns.size})"
                        MemoryHubTab.VAULT -> " (${offlineConfigs.size})"
                        MemoryHubTab.MCP -> " (${mcpServers.size})"
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text("${tab.label}$countSuffix") },
                        modifier = Modifier.testTag("memory_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        when (activeTab) {
            MemoryHubTab.HISTORY -> {
                taskHistoryItems(
                    runs = cachedRuns,
                    searchQuery = historyQuery,
                    statusFilter = historyStatusFilter,
                    onSearchChange = { historyQuery = it },
                    onStatusFilterChange = { historyStatusFilter = it },
                    onDeleteRun = { viewModel.deleteCachedTaskRun(it) },
                    onPruneOld = { viewModel.pruneOldTaskHistory(30) }
                )
            }

            MemoryHubTab.VAULT -> {
                agentVaultItems(
                    configs = offlineConfigs,
                    pinnedOnly = vaultPinnedOnly,
                    onPinnedOnlyChange = { vaultPinnedOnly = it },
                    onTogglePin = { id, pin -> viewModel.toggleOfflineConfigPin(id, pin) },
                    onRestore = { viewModel.restoreOfflineAgentConfig(it) }
                )
            }

            MemoryHubTab.MCP -> {
                mcpRegistryItems(
                    servers = mcpServers,
                    discoveredTools = mcpTools,
                    mcpLoading = mcpLoading,
                    mcpLastOutput = mcpLastOutput,
                    onAddServerClick = { showAddMcpDialog = true },
                    onDeleteServer = { viewModel.deleteMcpServer(it) },
                    onDiscoverTools = { viewModel.discoverMcpTools(it) },
                    onCallTool = { tool, args -> viewModel.invokeMcpTool(tool, args) }
                )
            }

            MemoryHubTab.NOTES -> {

        item {
            GlassCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Memory in Replies",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (prefs.memoryEnabled) "Injecting top ${allMemories.size.coerceAtMost(8)} relevant notes into AI context"
                            else "Paused — Ironman will not read stored memories",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.memoryEnabled,
                        onCheckedChange = { viewModel.setMemoryEnabled(it) }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search or test Minerva RAG relevance...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_search_input")
            )
            if (searchQuery.isNotBlank() && allMemories.isNotEmpty()) {
                val ragHits = remember(searchQuery, allMemories) {
                    com.example.ai.SemanticMemoryRetriever.retrieve(searchQuery, allMemories, topK = 3)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Minerva RAG Top Matches: " + ragHits.joinToString(" • ") {
                        "${it.memory.title.take(18)} (${it.matchPercent}%)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (${allMemories.size})") }
                )
                MemoryCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No memories yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap Add to save facts or tap the bookmark icon on any reply in Core chat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { mem ->
                val catLabel = runCatching { MemoryCategory.valueOf(mem.category).label }
                    .getOrDefault(mem.category)
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = "$catLabel • ★${mem.importance}",
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row {
                            IconButton(onClick = { editingMemory = mem }) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Edit memory",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { viewModel.deleteMemory(mem) }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete memory",
                                    tint = ext.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = mem.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = mem.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (mem.tags.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = mem.tags.split(",").joinToString("  ") { "#${it.trim()}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            }
        }
        }
    }

    if (showAddMcpDialog) {
        AddMcpServerDialog(
            onDismiss = { showAddMcpDialog = false },
            onSave = { name, url, desc, token ->
                viewModel.addMcpServer(name, url, desc, token)
                showAddMcpDialog = false
            }
        )
    }

    if (showAddDialog || editingMemory != null) {
        MemoryEditorDialog(
            existing = editingMemory,
            onDismiss = {
                showAddDialog = false
                editingMemory = null
            },
            onSave = { title, content, cat, tags, importance ->
                val target = editingMemory
                if (target != null) {
                    viewModel.updateMemory(
                        target.copy(
                            title = title,
                            content = content,
                            category = cat.name,
                            tags = tags,
                            importance = importance
                        )
                    )
                } else {
                    viewModel.addMemory(title, content, cat, tags, importance)
                }
                showAddDialog = false
                editingMemory = null
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    existing: MemoryEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, MemoryCategory, String, Int) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember { mutableStateOf(existing?.content.orEmpty()) }
    var tags by remember { mutableStateOf(existing?.tags.orEmpty()) }
    var category by remember {
        mutableStateOf(
            runCatching { MemoryCategory.valueOf(existing?.category.orEmpty()) }
                .getOrDefault(MemoryCategory.LONG_TERM)
        )
    }
    var importance by remember { mutableFloatStateOf((existing?.importance ?: 3).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                Text("Importance: ${importance.toInt()}/5", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = importance,
                    onValueChange = { importance = it },
                    valueRange = 1f..5f,
                    steps = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, content, category, tags, importance.toInt()) },
                enabled = title.isNotBlank() && content.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
