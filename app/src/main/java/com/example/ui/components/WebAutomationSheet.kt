package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.LocalIronmanColors
import org.json.JSONObject

/**
 * OpenSky (Abhishek764) Android adaptation: controlled in-app WebView browser automator
 * supporting page load, DOM/headings/links extraction, safe JS form input fill, and saving
 * extracted content directly into IRONMAN's workspace.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAutomationSheet(
    initialUrl: String = "https://github.com/sunmughan/Conzyx",
    onDismiss: () -> Unit,
    onOpenExternal: (String) -> Unit,
    onSaveExtracted: (fileName: String, content: String) -> Unit
) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var urlInput by remember { mutableStateOf(initialUrl) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var extractedText by remember { mutableStateOf("") }
    var fillFieldHint by remember { mutableStateOf("") }
    var fillValue by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun normalizeUrl(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.isBlank() -> "https://github.com/sunmughan/Conzyx"
            else -> "https://$clean"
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
                .fillMaxHeight(0.92f)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Web Automator (OpenSky)", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "In-app DOM extract, form fill & workspace capture",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    haptics.tap()
                    onDismiss()
                }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close web automator")
                }
            }

            // Address bar + navigation buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { webViewRef?.goBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Web back")
                }
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text("https://...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("web_automator_url_input")
                )
                Button(
                    onClick = {
                        val target = normalizeUrl(urlInput)
                        currentUrl = target
                        webViewRef?.loadUrl(target)
                        haptics.click()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Text("Go")
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reload page")
                }
                IconButton(onClick = { onOpenExternal(currentUrl) }) {
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Open external browser")
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // Embedded WebView
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlInput = url
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }
                            loadUrl(normalizeUrl(initialUrl))
                            webViewRef = this
                        }
                    },
                    update = { webViewRef = it }
                )
            }

            // Form Auto-Fill controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = fillFieldHint,
                    onValueChange = { fillFieldHint = it },
                    label = { Text("Input name/placeholder") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = fillValue,
                    onValueChange = { fillValue = it },
                    label = { Text("Value") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val q = JSONObject.quote(fillFieldHint.trim().lowercase())
                        val v = JSONObject.quote(fillValue)
                        val js = """
                            (function() {
                              var hint = $q;
                              var inputs = Array.from(document.querySelectorAll('input, textarea'));
                              var match = inputs.find(function(el) {
                                var hay = ((el.name||'') + ' ' + (el.placeholder||'') + ' ' + (el.id||'') + ' ' + (el.getAttribute('aria-label')||'')).toLowerCase();
                                return hay.indexOf(hint) !== -1;
                              });
                              if (!match) return 'No matching input found for: ' + hint;
                              match.focus();
                              match.value = $v;
                              match.dispatchEvent(new Event('input', { bubbles: true }));
                              match.dispatchEvent(new Event('change', { bubbles: true }));
                              return 'Filled input: ' + (match.name || match.id || match.placeholder || 'field');
                            })();
                        """.trimIndent()
                        webViewRef?.evaluateJavascript(js) { res ->
                            extractedText = res?.trim('"').orEmpty()
                        }
                        haptics.click()
                    },
                    enabled = fillFieldHint.isNotBlank() && fillValue.isNotBlank()
                ) {
                    Text("Fill")
                }
            }

            // Extract & Save buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val js = """
                            (function() {
                              var title = document.title || '';
                              var headings = Array.from(document.querySelectorAll('h1,h2')).slice(0,8).map(function(h){ return '- ' + (h.innerText||'').trim(); }).join('\n');
                              var links = Array.from(document.querySelectorAll('a[href]')).slice(0,10).map(function(a){ return (a.innerText||'').trim().slice(0,40) + ' -> ' + a.href; }).join('\n');
                              var body = (document.body ? document.body.innerText : '').replace(/\s+/g, ' ').slice(0, 1200);
                              return 'TITLE: ' + title + '\nURL: ' + location.href + '\n\nHEADINGS:\n' + headings + '\n\nLINKS:\n' + links + '\n\nEXCERPT:\n' + body;
                            })();
                        """.trimIndent()
                        webViewRef?.evaluateJavascript(js) { raw ->
                            val unescaped = runCatching {
                                JSONObject("{\"v\":$raw}").optString("v")
                            }.getOrElse { raw.orEmpty() }
                            extractedText = unescaped
                        }
                        haptics.confirm()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("web_extract_dom_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extract Page")
                }
                OutlinedButton(
                    onClick = {
                        val name = "web_capture_${System.currentTimeMillis().toString().takeLast(5)}.md"
                        onSaveExtracted(name, extractedText)
                        haptics.confirm()
                    },
                    enabled = extractedText.isNotBlank()
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save MD")
                }
            }

            if (extractedText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.glassFill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = extractedText,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
