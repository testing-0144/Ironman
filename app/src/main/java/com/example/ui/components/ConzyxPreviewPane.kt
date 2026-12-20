package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.LocalIronmanColors

private enum class PreviewViewport(val label: String, val icon: ImageVector, val maxWidth: Dp) {
    PHONE("Phone", Icons.Filled.PhoneAndroid, 360.dp),
    TABLET("Tablet", Icons.Filled.TabletAndroid, 640.dp),
    DESKTOP("Full", Icons.Filled.DesktopWindows, Dp.Unspecified)
}

/**
 * Conzyx-style live embedded WebView preview with responsive viewport presets,
 * JS console log capture, and DOM/CSS inspection.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ConzyxPreviewPane(
    activeFileName: String?,
    activeFileContent: String,
    onCreateDemoHtml: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()

    var viewport by remember { mutableStateOf(PreviewViewport.PHONE) }
    var urlInput by remember { mutableStateOf("http://localhost:3000") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var previewSourceLabel by remember {
        mutableStateOf(
            if (activeFileName?.endsWith(".html", ignoreCase = true) == true ||
                activeFileName?.endsWith(".htm", ignoreCase = true) == true
            ) "File: $activeFileName"
            else "Live Starter HTML"
        )
    }
    var domReport by remember { mutableStateOf("") }
    var showConsole by remember { mutableStateOf(true) }
    val consoleLogs = remember { mutableStateListOf<String>() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val starterHtml = remember {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <style>
            body { margin:0; padding:24px; font-family: system-ui, sans-serif; background:#070d1a; color:#eaf6ff; }
            .card { background:#111d33; border:1px solid #22d3ee44; border-radius:16px; padding:18px; }
            h1 { margin:0 0 8px; color:#22d3ee; font-size:20px; }
            p { margin:0 0 12px; color:#b8d4ea; line-height:1.45; }
            button { background:#22d3ee; color:#04101f; border:none; border-radius:10px; padding:10px 16px; font-weight:700; }
          </style>
        </head>
        <body>
          <div class="card">
            <h1>Conzyx Live Preview</h1>
            <p>Edit any <code>.html</code> file in the Editor tab or enter a live URL above to inspect DOM & console logs directly inside IRONMAN.</p>
            <button onclick="console.log('Preview button clicked at ' + new Date().toLocaleTimeString()); this.innerText='Verified ✓';">Test JS Console</button>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun renderHtmlSource() {
        val isHtml = activeFileName?.endsWith(".html", ignoreCase = true) == true ||
            activeFileName?.endsWith(".htm", ignoreCase = true) == true
        val html = if (isHtml && activeFileContent.isNotBlank()) activeFileContent else starterHtml
        previewSourceLabel = if (isHtml && activeFileContent.isNotBlank()) "File: $activeFileName" else "Live Starter HTML"
        consoleLogs.clear()
        domReport = ""
        webViewRef?.loadDataWithBaseURL("https://preview.local/", html, "text/html", "UTF-8", null)
    }

    fun loadExternalUrl() {
        val raw = urlInput.trim()
        val normalized = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("localhost") || raw.startsWith("127.0.0.1") -> "http://$raw"
            raw.isNotBlank() -> "https://$raw"
            else -> return
        }
        previewSourceLabel = normalized
        consoleLogs.clear()
        domReport = ""
        webViewRef?.loadUrl(normalized)
    }

    fun inspectDom() {
        val js = """
            (function() {
              const title = document.title || '(untitled)';
              const nodes = document.querySelectorAll('*').length;
              const links = document.querySelectorAll('a').length;
              const buttons = document.querySelectorAll('button').length;
              const h1 = document.querySelector('h1');
              const bodyStyle = window.getComputedStyle(document.body);
              return JSON.stringify({
                title: title,
                nodes: nodes,
                links: links,
                buttons: buttons,
                h1: h1 ? h1.innerText.slice(0, 48) : 'none',
                bg: bodyStyle.backgroundColor,
                color: bodyStyle.color
              });
            })();
        """.trimIndent()
        webViewRef?.evaluateJavascript(js) { raw ->
            domReport = raw?.trim('"')?.replace("\\\"", "\"") ?: "No DOM response"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // URL / Source Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Preview URL / localhost") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ide_preview_url_input")
            )
            Button(
                onClick = {
                    haptics.click()
                    loadExternalUrl()
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier.testTag("ide_preview_go_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Load URL", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = {
                haptics.tap()
                webViewRef?.reload()
            }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload preview")
            }
        }

        // Viewport & Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewViewport.entries.forEach { preset ->
                FilterChip(
                    selected = viewport == preset,
                    onClick = {
                        haptics.tap()
                        viewport = preset
                    },
                    leadingIcon = { Icon(preset.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(preset.label) }
                )
            }
            OutlinedButton(
                onClick = {
                    haptics.click()
                    renderHtmlSource()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Render File")
            }
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    inspectDom()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("ide_preview_inspect_button")
            ) {
                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Inspect DOM")
            }
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    onCreateDemoHtml()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("+ index.html")
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(progress = { loadProgress / 100f }, modifier = Modifier.fillMaxWidth())
        }

        Text(
            text = "Source: $previewSourceLabel • Viewport: ${viewport.label}",
            style = MaterialTheme.typography.labelSmall,
            color = ext.orbCore
        )

        // Responsive WebView Frame
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (viewport.maxWidth != Dp.Unspecified) Modifier.widthIn(max = viewport.maxWidth)
                        else Modifier
                    ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.glassBorder)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                    if (msg != null) {
                                        val entry = "[${msg.messageLevel().name}] ${msg.message()}"
                                        if (consoleLogs.size > 40) consoleLogs.removeAt(0)
                                        consoleLogs.add(entry)
                                    }
                                    return true
                                }
                            }
                            webViewRef = this
                            val isHtml = activeFileName?.endsWith(".html", ignoreCase = true) == true ||
                                activeFileName?.endsWith(".htm", ignoreCase = true) == true
                            val html = if (isHtml && activeFileContent.isNotBlank()) activeFileContent else starterHtml
                            loadDataWithBaseURL("https://preview.local/", html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // DOM Report + Console Panel
        if (domReport.isNotBlank()) {
            GlassCard(contentPadding = PaddingValues(10.dp), borderColor = ext.success.copy(alpha = 0.5f)) {
                Text("DOM Snapshot", style = MaterialTheme.typography.labelLarge, color = ext.success)
                Text(
                    text = domReport,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        if (consoleLogs.isNotEmpty() || showConsole) {
            GlassCard(contentPadding = PaddingValues(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("JS Console (${consoleLogs.size})", style = MaterialTheme.typography.labelLarge)
                    Row {
                        OutlinedButton(
                            onClick = { consoleLogs.clear() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text("Clear") }
                        Spacer(Modifier.width(4.dp))
                        OutlinedButton(
                            onClick = { showConsole = !showConsole },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text(if (showConsole) "Hide" else "Show") }
                    }
                }
                if (showConsole) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (consoleLogs.isEmpty()) {
                            Text(
                                text = "Console ready — JS logs from the preview appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            consoleLogs.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (line.startsWith("[ERROR]")) ext.danger else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
