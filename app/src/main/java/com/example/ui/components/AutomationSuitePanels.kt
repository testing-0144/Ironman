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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.ai.AutomationMacro
import com.example.ai.CustomPluginSpec
import com.example.ai.GroundedTapTarget
import com.example.ai.MacroStep
import com.example.ai.MacroStepType
import com.example.services.AndroidActionExecutor
import com.example.ui.theme.LocalIronmanColors

/**
 * Freefall VLM coordinate grounding tap buttons.
 */
@Composable
fun FreefallTargetsRow(
    targets: List<GroundedTapTarget>,
    onTapTarget: (GroundedTapTarget) -> Unit
) {
    if (targets.isEmpty()) return
    val ext = LocalIronmanColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Freefall Tap Targets (${targets.size}) — scaled to screen px",
            style = MaterialTheme.typography.labelLarge,
            color = ext.orbCore
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            targets.forEach { target ->
                OutlinedButton(
                    onClick = { onTapTarget(target) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${target.label} (${target.normX},${target.normY})")
                }
            }
        }
    }
}

/**
 * OpenJarvis / Jiwa official Android system quick controls (Alarm, Timer, Dialer, Clipboard).
 */
@Composable
fun SystemQuickControlsCard(viewModel: IronmanViewModel) {
    val context = LocalContext.current
    val haptics = rememberIronmanHaptics()
    var input by remember { mutableStateOf("") }

    GlassCard {
        Text(
            text = "System Automation (OpenJarvis)",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Native Android Alarm, Timer, Dialer & Clipboard intents — zero extra permissions needed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Time (07:30), seconds (300), phone #, or text") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val parts = input.trim().split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 30
                    viewModel.executeActionWithGate("SET_ALARM", "Set alarm for %02d:%02d?".format(h, m)) {
                        AndroidActionExecutor.setAlarm(context, h, m)
                    }
                    haptics.click()
                }
            ) {
                Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Alarm")
            }
            OutlinedButton(
                onClick = {
                    val sec = input.trim().toIntOrNull() ?: 300
                    viewModel.executeActionWithGate("SET_TIMER", "Start ${sec}s timer?") {
                        AndroidActionExecutor.setTimer(context, sec)
                    }
                    haptics.click()
                }
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Timer")
            }
            OutlinedButton(
                onClick = {
                    val num = input.trim()
                    viewModel.executeActionWithGate("OPEN_DIALER", "Open phone dialer for $num?") {
                        AndroidActionExecutor.openDialer(context, num)
                    }
                    haptics.click()
                },
                enabled = input.any { it.isDigit() }
            ) {
                Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dial")
            }
            OutlinedButton(
                onClick = {
                    if (input.isNotBlank()) {
                        viewModel.executeActionWithGate("COPY_CLIPBOARD", "Copy text to clipboard?", sensitive = false) {
                            AndroidActionExecutor.copyToClipboard(context, "Ironman", input)
                        }
                    } else {
                        input = AndroidActionExecutor.getClipboardText(context)
                    }
                    haptics.tap()
                }
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (input.isNotBlank()) "Copy" else "Paste")
            }
        }
    }
}

/**
 * OpenUltron multi-step Android Automation Macro Playbooks panel.
 */
@Composable
fun MacroPlaybookPanel(viewModel: IronmanViewModel) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val macroStatus by viewModel.macroStatus.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }

    GlassCard(borderColor = ext.success.copy(alpha = 0.4f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Automation Macros (OpenUltron)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Multi-step reusable Android workflows with verified checks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    showCreate = true
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("add_macro_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New macro", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New")
            }
        }

        if (macroStatus.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = macroStatus,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            macros.forEach { macro ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(macro.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${macro.steps.size} step(s) • ${macro.description}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                haptics.click()
                                viewModel.runMacroPlaybook(macro)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run ${macro.name}", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Run")
                        }
                        IconButton(onClick = {
                            haptics.reject()
                            viewModel.deleteMacro(macro.id)
                        }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete macro", tint = ext.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var stepType by remember { mutableStateOf(MacroStepType.OPEN_APP) }
        var stepParam by remember { mutableStateOf("") }
        val draftSteps = remember { mutableStateListOf<MacroStep>() }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Automation Macro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Macro Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Short description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MacroStepType.entries.forEach { t ->
                            FilterChip(
                                selected = stepType == t,
                                onClick = { stepType = t },
                                label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = stepParam,
                            onValueChange = { stepParam = it },
                            label = { Text("Param") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            draftSteps.add(MacroStep(stepType, stepParam.trim()))
                            stepParam = ""
                        }) {
                            Text("Add")
                        }
                    }
                    draftSteps.forEachIndexed { idx, s ->
                        Text(
                            "${idx + 1}. ${s.type.label} ${if (s.param.isNotBlank()) "(${s.param})" else ""}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveMacro(
                            AutomationMacro(
                                name = name.trim().ifBlank { "Custom Macro" },
                                description = desc.trim().ifBlank { "${draftSteps.size} automated steps" },
                                steps = draftSteps.toList()
                            )
                        )
                        showCreate = false
                    },
                    enabled = draftSteps.isNotEmpty()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * OpenSky (Saad Kamal) dynamic custom HTTP webhook tool plugin registry panel.
 */
@Composable
fun CustomPluginsPanel(viewModel: IronmanViewModel) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    val plugins by viewModel.customPlugins.collectAsStateWithLifecycle()
    val pluginOutput by viewModel.pluginTestOutput.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var testInput by remember { mutableStateOf("hello") }

    GlassCard(borderColor = ext.orbThinking.copy(alpha = 0.4f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Extension, contentDescription = null, tint = ext.orbThinking)
                Column {
                    Text("Tool Plugins (OpenSky Saad)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${plugins.size} custom webhook plugin(s) registered",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    showAdd = true
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add plugin", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }

        if (plugins.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = testInput,
                onValueChange = { testInput = it },
                label = { Text("Plugin test input") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            plugins.forEach { p ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${p.name} [${p.method}]", style = MaterialTheme.typography.labelLarge)
                        Text(p.endpointUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row {
                        TextButton(onClick = {
                            haptics.click()
                            viewModel.testCustomPlugin(p, testInput)
                        }) { Text("Run") }
                        IconButton(onClick = {
                            haptics.reject()
                            viewModel.deleteCustomPlugin(p.id)
                        }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete plugin", tint = ext.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (pluginOutput.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = pluginOutput,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var method by remember { mutableStateOf("POST") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Tool Plugin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Plugin Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTP Endpoint URL") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("POST", "GET").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCustomPlugin(
                            CustomPluginSpec(
                                name = name.trim().ifBlank { "Custom Plugin" },
                                description = desc.trim(),
                                endpointUrl = url.trim(),
                                method = method
                            )
                        )
                        showAdd = false
                    },
                    enabled = url.startsWith("http")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel") }
            }
        )
    }
}
