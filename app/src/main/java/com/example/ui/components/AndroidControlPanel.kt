package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.agents.ControlProtocol
import com.example.agents.ControlStepState
import com.example.services.AndroidActionExecutor
import com.example.ui.theme.LocalIronmanColors

private data class FormRowDraft(
    val id: Int,
    var field: String,
    var value: String
)

private val QUICK_CONTROL_GOALS = listOf(
    "Open Settings, scroll down",
    "Go Home",
    "Scroll down, click Battery",
    "Open Notifications"
)

@Composable
fun AndroidControlPanel(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val controlState by viewModel.controlAgentState.collectAsStateWithLifecycle()
    val isA11yConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val screenElements by viewModel.screenElements.collectAsStateWithLifecycle()

    var goalInput by remember { mutableStateOf("") }
    var nextRowId by remember { mutableStateOf(3) }
    val formRows = remember {
        mutableStateListOf(
            FormRowDraft(1, "", ""),
            FormRowDraft(2, "", "")
        )
    }

    val detectedEditableHints = remember(screenElements) {
        screenElements
            .filter { it.isEditable }
            .map { it.hintText.ifBlank { it.contentDescription }.ifBlank { it.viewIdResourceName.substringAfterLast('/') }.ifBlank { "Input" } }
            .distinct()
            .take(6)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Autonomous Android Control Agent Card
        GlassCard(borderColor = ext.orbCore.copy(alpha = 0.45f)) {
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
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = "Android Control Agent",
                        tint = if (isA11yConnected) ext.orbCore else ext.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Android Control Agent",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Plan & execute multi-step navigation, clicks, and form fills",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = when {
                        controlState.isRunning -> "RUNNING"
                        isA11yConnected -> "READY"
                        else -> "A11Y OFF"
                    },
                    color = when {
                        controlState.isRunning -> ext.orbSpeaking
                        isA11yConnected -> ext.success
                        else -> ext.warning
                    },
                    pulse = controlState.isRunning
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = goalInput,
                onValueChange = { goalInput = it },
                label = { Text("Autonomous task instruction") },
                placeholder = { Text("e.g., Open Settings, scroll down, click Battery") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("control_agent_goal_input")
            )

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QUICK_CONTROL_GOALS.forEach { preset ->
                    FilterChip(
                        selected = goalInput == preset,
                        onClick = { goalInput = preset },
                        label = { Text(preset) },
                        modifier = Modifier.testTag("quick_goal_${preset.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (controlState.isRunning) {
                    Button(
                        onClick = { viewModel.stopControlAgentTask() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_agent_stop_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop agent", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Agent")
                    }
                } else {
                    Button(
                        onClick = { viewModel.runControlAgentTask(goalInput) },
                        enabled = goalInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_agent_run_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Plan and run task", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Plan & Run")
                    }
                }
            }

            if (controlState.statusMessage.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = controlState.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (controlState.error != null) ext.danger else MaterialTheme.colorScheme.primary
                )
            }

            if (controlState.steps.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = ext.glassBorder.copy(alpha = 0.35f))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Step-by-Step Execution Trace",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    controlState.steps.forEach { step ->
                        val stepColor = when (step.state) {
                            ControlStepState.OK -> ext.success
                            ControlStepState.RUNNING -> ext.orbCore
                            ControlStepState.FAILED -> ext.danger
                            ControlStepState.SKIPPED -> ext.warning
                            ControlStepState.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.glassFill,
                            border = BorderStroke(1.dp, stepColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when (step.state) {
                                    ControlStepState.RUNNING -> CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    ControlStepState.OK -> Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Step succeeded",
                                        tint = stepColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    ControlStepState.FAILED -> Icon(
                                        Icons.Filled.ErrorOutline,
                                        contentDescription = "Step failed",
                                        tint = stepColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    else -> StatusPill(label = "${step.index}", color = stepColor)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${step.index}. ${step.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (step.detail.isNotBlank()) {
                                        Text(
                                            text = step.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Global Navigation Strip
        GlassCard {
            Text(
                text = "Device Navigation",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("BACK", "Send global Back navigation action?") {
                            AndroidActionExecutor.pressBack()
                        }
                    },
                    modifier = Modifier.testTag("nav_global_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Back")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("HOME", "Navigate to Android Home screen?") {
                            AndroidActionExecutor.pressHome()
                        }
                    },
                    modifier = Modifier.testTag("nav_global_home")
                ) {
                    Icon(Icons.Filled.Home, contentDescription = "Home", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Home")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("RECENTS", "Open Recent Apps overview?") {
                            AndroidActionExecutor.openRecents()
                        }
                    },
                    modifier = Modifier.testTag("nav_global_recents")
                ) {
                    Icon(Icons.Filled.Apps, contentDescription = "Recents", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Recents")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("NOTIFICATIONS", "Expand Android notification shade?") {
                            AndroidActionExecutor.openNotifications()
                        }
                    },
                    modifier = Modifier.testTag("nav_global_notifications")
                ) {
                    Icon(Icons.Filled.Notifications, contentDescription = "Notifications", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Alerts")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("SCROLL_UP", "Scroll up on current screen?") {
                            AndroidActionExecutor.scroll(down = false)
                        }
                    },
                    modifier = Modifier.testTag("nav_global_scroll_up")
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Scroll up", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate("SCROLL_DOWN", "Scroll down on current screen?") {
                            AndroidActionExecutor.scroll(down = true)
                        }
                    },
                    modifier = Modifier.testTag("nav_global_scroll_down")
                ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Scroll down", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = {
                        viewModel.executeActionWithGate(
                            actionName = "READ_SCREEN",
                            description = "Read visible UI node hierarchy via Accessibility Service?",
                            sensitive = false
                        ) { AndroidActionExecutor.readActiveScreen() }
                    },
                    modifier = Modifier.testTag("nav_global_read_ui")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = "Read UI", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Read UI")
                }
            }
        }

        // 3. Multi-Field Form Filler Card
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Form Filler",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Matches fields by hint, label, or view ID. Password values are masked in logs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        formRows.add(FormRowDraft(nextRowId++, "", ""))
                    },
                    modifier = Modifier.testTag("form_add_field_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add form field")
                }
            }

            if (detectedEditableHints.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    detectedEditableHints.forEach { hint ->
                        FilterChip(
                            selected = formRows.any { it.field.equals(hint, ignoreCase = true) },
                            onClick = {
                                val emptyIdx = formRows.indexOfFirst { it.field.isBlank() }
                                if (emptyIdx >= 0) {
                                    formRows[emptyIdx] = formRows[emptyIdx].copy(field = hint)
                                } else {
                                    formRows.add(FormRowDraft(nextRowId++, hint, ""))
                                }
                            },
                            label = { Text("+ $hint") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                formRows.forEachIndexed { idx, row ->
                    val isSensitive = ControlProtocol.isSensitiveField(row.field)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = row.field,
                            onValueChange = { formRows[idx] = row.copy(field = it) },
                            label = { Text("Field") },
                            placeholder = { Text("Email") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("form_field_name_$idx")
                        )
                        OutlinedTextField(
                            value = row.value,
                            onValueChange = { formRows[idx] = row.copy(value = it) },
                            label = { Text("Value") },
                            placeholder = { Text("Value") },
                            singleLine = true,
                            visualTransformation = if (isSensitive) PasswordVisualTransformation() else VisualTransformation.None,
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("form_field_value_$idx")
                        )
                        if (formRows.size > 1) {
                            IconButton(
                                onClick = { formRows.removeAt(idx) },
                                modifier = Modifier.testTag("form_remove_row_$idx")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove field", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    viewModel.fillFormWithGate(formRows.map { it.field to it.value })
                },
                enabled = formRows.any { it.field.isNotBlank() && it.value.isNotBlank() },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_fill_submit_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Fill form", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fill Active Screen Form")
            }
        }
    }
}
