package com.example.ui.screens

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IronmanViewModel
import com.example.services.AndroidActionExecutor
import com.example.ui.components.AndroidControlPanel
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIronmanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScreenControlScreen(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalIronmanColors.current

    val isA11yConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val activePkg by viewModel.activeAccessibilityPackage.collectAsStateWithLifecycle()
    val screenElements by viewModel.screenElements.collectAsStateWithLifecycle()
    val analysis by viewModel.screenAnalysis.collectAsStateWithLifecycle()
    val logs by viewModel.executionLogs.collectAsStateWithLifecycle()

    var screenPrompt by remember { mutableStateOf("") }
    var targetAppOrUrl by remember { mutableStateOf("") }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showWebAutomator by remember { mutableStateOf(false) }

    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                viewModel.analyzeScreenshot(bitmap, screenPrompt)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Screen & Control",
                subtitle = "Official Android Accessibility, MediaProjection & Vision grounding"
            )
        }

        // Permission & Service Status Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.AccessibilityNew,
                            contentDescription = null,
                            tint = if (isA11yConnected) ext.success else ext.warning
                        )
                        Column {
                            Text("Accessibility Control", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (isA11yConnected) "Active ($activePkg)" else "Enable in Android Settings",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (isA11yConnected) "ON" else "OFF",
                        color = if (isA11yConnected) ext.success else ext.warning
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { AndroidActionExecutor.openAccessibilitySettings(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Accessibility")
                    }
                    OutlinedButton(
                        onClick = {
                            AndroidActionExecutor.openOverlaySettings(context)
                            overlayGranted = Settings.canDrawOverlays(context)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (overlayGranted) "Overlay ON" else "Overlay")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Only runs when you enable Accessibility in Android Settings. Password fields are masked, sensitive actions ask for confirmation, and Stop halts tasks immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Autonomous Android Control Agent, Global Navigation & Smart Form Filler
        item {
            AndroidControlPanel(viewModel = viewModel)
        }

        // Visual Screen Understanding (Zero-permission Photo Picker + Gemini Vision)
        item {
            GlassCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
                Text(
                    text = "Visual Screen Understanding",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Select any screenshot using the Android Photo Picker (no broad storage permission needed). Ironman Vision extracts OCR, UI buttons, and suggests actions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = screenPrompt,
                    onValueChange = { screenPrompt = it },
                    label = { Text("Optional question") },
                    placeholder = { Text("e.g., Where is the checkout button? Summarize this screen.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_screenshot_button")
                ) {
                    Icon(Icons.Filled.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Screenshot & Analyze")
                }

                if (analysis.previewBitmap != null) {
                    Spacer(Modifier.height(12.dp))
                    Image(
                        bitmap = analysis.previewBitmap!!.asImageBitmap(),
                        contentDescription = "Selected screenshot preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                if (analysis.isAnalyzing) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Analyzing visual layout...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (analysis.result.isNotBlank()) {
                    val freefallTargets = remember(analysis.result) {
                        com.example.ai.FreefallCoordinateGrounder.parseTargets(analysis.result)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = analysis.result,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (freefallTargets.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        com.example.ui.components.FreefallTargetsRow(targets = freefallTargets) { target ->
                            val (w, h) = AndroidActionExecutor.getScreenSizePx(context)
                            val (px, py) = target.toScreenPixels(w, h)
                            viewModel.executeActionWithGate(
                                actionName = "FREEFALL_TAP",
                                description = "Tap \"${target.label}\" at (${px.toInt()}, ${py.toInt()}) px via Accessibility?"
                            ) {
                                AndroidActionExecutor.tapCoordinates(px, py)
                            }
                        }
                    }
                }

                if (analysis.error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = analysis.error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.danger
                    )
                }
            }
        }

        // Confirmed Android Actions Pad
        item {
            GlassCard {
                Text(
                    text = "Safe Android Control",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Actions verify Android API return values and respect confirmation gates.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetAppOrUrl,
                    onValueChange = { targetAppOrUrl = it },
                    label = { Text("App name or website URL") },
                    placeholder = { Text("e.g., Chrome, Settings, or wikipedia.org") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val target = targetAppOrUrl.trim()
                            viewModel.executeActionWithGate(
                                actionName = "OPEN_APP",
                                description = "Launch installed Android app matching \"$target\"?"
                            ) { AndroidActionExecutor.launchAppByLabel(context, target) }
                        },
                        enabled = targetAppOrUrl.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open App")
                    }
                    OutlinedButton(
                        onClick = {
                            val target = targetAppOrUrl.trim()
                            viewModel.executeActionWithGate(
                                actionName = "OPEN_URL",
                                description = "Open browser to \"$target\"?"
                            ) { AndroidActionExecutor.openUrl(context, target) }
                        },
                        enabled = targetAppOrUrl.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open URL")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.executeActionWithGate(
                                actionName = "READ_SCREEN",
                                description = "Read visible UI node hierarchy via Accessibility Service?",
                                sensitive = false
                            ) { AndroidActionExecutor.readActiveScreen() }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Read UI")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.executeActionWithGate(
                                actionName = "SCROLL_DOWN",
                                description = "Perform downward scroll gesture?"
                            ) { AndroidActionExecutor.scroll(down = true) }
                        }
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Scroll down", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.executeActionWithGate(
                                actionName = "SCROLL_UP",
                                description = "Perform upward scroll gesture?"
                            ) { AndroidActionExecutor.scroll(down = false) }
                        }
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Scroll up", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.executeActionWithGate(
                                actionName = "BACK",
                                description = "Send Android global Back action?"
                            ) { AndroidActionExecutor.pressBack() }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                    }
                }

                if (screenElements.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Detected UI Nodes (${screenElements.size}) — tap clickable items",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    screenElements.take(12).forEach { el ->
                        val label = el.displayLabel()
                        val tag = buildString {
                            if (el.isClickable) append("[tap]")
                            if (el.isEditable) append(if (el.isPassword) "[password]" else "[input]")
                            if (el.isScrollable) append("[scroll]")
                        }
                        TextButton(
                            onClick = {
                                if (el.isClickable) {
                                    viewModel.executeActionWithGate(
                                        actionName = "CLICK_NODE",
                                        description = "Tap UI element \"$label\"?"
                                    ) {
                                        if (el.viewIdResourceName.isNotBlank()) {
                                            AndroidActionExecutor.clickByViewId(el.viewIdResourceName)
                                        } else {
                                            AndroidActionExecutor.clickElement(label)
                                        }
                                    }
                                }
                            },
                            enabled = el.isClickable,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "• $label ${if (tag.isNotBlank()) tag else ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (el.isClickable) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                var nodeActionInput by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = nodeActionInput,
                    onValueChange = { nodeActionInput = it },
                    label = { Text("Button label to click or text to type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val label = nodeActionInput.trim()
                            viewModel.executeActionWithGate(
                                actionName = "CLICK_ELEMENT",
                                description = "Click visible UI element matching \"$label\"?"
                            ) { AndroidActionExecutor.clickElement(label) }
                        },
                        enabled = nodeActionInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Click Label")
                    }
                    OutlinedButton(
                        onClick = {
                            val txt = nodeActionInput
                            viewModel.executeActionWithGate(
                                actionName = "TYPE_TEXT",
                                description = "Type \"$txt\" into the currently focused field?"
                            ) { AndroidActionExecutor.typeIntoFocusedField(txt) }
                        },
                        enabled = nodeActionInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Type Text")
                    }
                }
            }
        }

        // OpenSky (Abhishek764) In-App Web Automator Launcher
        item {
            GlassCard(borderColor = ext.orbCore.copy(alpha = 0.4f)) {
                Text("Web Automator (OpenSky)", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Browse inside an embedded WebView, extract page headings/links/text, auto-fill forms via JS, and save captures straight to your workspace.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { showWebAutomator = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_web_automator_button")
                ) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Launch In-App Web Automator")
                }
            }
        }

        // OpenJarvis System Controls (Alarm, Timer, Dialer, Clipboard)
        item {
            com.example.ui.components.SystemQuickControlsCard(viewModel = viewModel)
        }

        // OpenUltron Multi-Step Automation Macros / Playbooks
        item {
            com.example.ui.components.MacroPlaybookPanel(viewModel = viewModel)
        }

        // OpenSky (Saad) Dynamic Webhook Tool Plugins
        item {
            com.example.ui.components.CustomPluginsPanel(viewModel = viewModel)
        }

        // Built-in Tools & MCP HTTP Webhook Hub
        item {
            val lastToolOutput by viewModel.lastToolOutput.collectAsStateWithLifecycle()
            var toolInput by remember { mutableStateOf("") }
            GlassCard(borderColor = ext.orbThinking.copy(alpha = 0.4f)) {
                Text(
                    text = "Tools & MCP Bridge",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Run real device tools, deterministic math, web search, or test an HTTP MCP endpoint.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = toolInput,
                    onValueChange = { toolInput = it },
                    label = { Text("Expression, search query, or MCP URL") },
                    placeholder = { Text("e.g., (24 * 7) + 12  or  https://your-mcp/rpc") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.runBuiltInTool("tool_time", "") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Clock") }
                    OutlinedButton(
                        onClick = { viewModel.runBuiltInTool("tool_battery", "") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Battery") }
                    OutlinedButton(
                        onClick = { viewModel.runBuiltInTool("tool_calc", toolInput) },
                        enabled = toolInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Calc") }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.runBuiltInTool("tool_web_search", toolInput) },
                        enabled = toolInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Search Web") }
                    Button(
                        onClick = { viewModel.runBuiltInTool("tool_mcp_http", toolInput) },
                        enabled = toolInput.startsWith("http"),
                        modifier = Modifier.weight(1f)
                    ) { Text("Call MCP") }
                }
                if (lastToolOutput.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = lastToolOutput,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Verified Execution Logs
        item {
            SectionHeader(
                title = "Execution Audit Log",
                subtitle = "Verified record of actions and confirmations",
                trailing = {
                    if (logs.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearExecutionLogs() }) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear logs")
                        }
                    }
                }
            )
        }

        if (logs.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = "No actions logged yet. Run a screenshot analysis, mission, or Android action to see verified audit entries here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(logs.take(25), key = { "log_${it.id}" }) { log ->
                val color = when (log.status) {
                    "SUCCESS" -> ext.success
                    "CANCELLED" -> ext.warning
                    else -> ext.danger
                }
                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${log.action} • ${log.agentName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(
                            label = if (log.verified) "${log.status} ✓" else log.status,
                            color = color
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = log.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeFormatter.format(Date(log.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }

    if (showWebAutomator) {
        com.example.ui.components.WebAutomationSheet(
            initialUrl = targetAppOrUrl.takeIf { it.contains(".") } ?: "https://github.com/sunmughan/Conzyx",
            onDismiss = { showWebAutomator = false },
            onOpenExternal = { url -> viewModel.openExternalUrl(url) },
            onSaveExtracted = { fname, content -> viewModel.saveExtractedWebPage(fname, content) }
        )
    }
}
