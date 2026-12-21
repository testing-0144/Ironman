package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.ThemeMode
import com.example.ui.components.LocalIronmanHapticsEnabled
import com.example.ui.components.NeonSweepDivider
import com.example.ui.components.neonTabTransition
import com.example.ui.components.orbColorsFor
import com.example.ui.components.rememberIronmanHaptics
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.BabluCompanionScreen
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.ScreenControlScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.IronmanTheme

enum class IronmanTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CORE("Core", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "tab_core"),
    AGENTS("Agents", Icons.Filled.Hub, Icons.Outlined.Hub, "tab_agents"),
    BABLU("Bablu", Icons.Filled.SmartToy, Icons.Outlined.SmartToy, "tab_bablu"),
    SCREEN("Screen", Icons.Filled.ScreenshotMonitor, Icons.Outlined.ScreenshotMonitor, "tab_screen"),
    MEMORY("Memory", Icons.Filled.Memory, Icons.Outlined.Memory, "tab_memory"),
    SETTINGS("Setup", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

class MainActivity : ComponentActivity() {
    private var assistantLaunchTrigger by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before setContent, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)
        if (isAssistantLaunchIntent(intent)) {
            assistantLaunchTrigger++
        }

        enableEdgeToEdge()
        setContent {
            val viewModel: IronmanViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            IronmanTheme(
                darkTheme = prefs.themeMode == ThemeMode.DARK,
                dynamicColor = prefs.dynamicColorEnabled
            ) {
                CompositionLocalProvider(LocalIronmanHapticsEnabled provides prefs.hapticsEnabled) {
                    IronmanAppRoot(
                        viewModel = viewModel,
                        assistantLaunchTrigger = assistantLaunchTrigger
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (BuildConfig.DEBUG && intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
        if (isAssistantLaunchIntent(intent)) {
            assistantLaunchTrigger++
        }
    }

    companion object {
        const val ACTION_QUICK_ASSIST = "com.example.ironman.QUICK_ASSIST"
        const val EXTRA_START_VOICE = "extra_start_voice"

        fun isAssistantLaunchIntent(intent: Intent?): Boolean {
            if (intent == null) return false
            return intent.action == Intent.ACTION_ASSIST ||
                intent.action == Intent.ACTION_VOICE_COMMAND ||
                intent.action == ACTION_QUICK_ASSIST ||
                intent.getBooleanExtra(EXTRA_START_VOICE, false)
        }
    }
}

@Composable
fun IronmanAppRoot(
    viewModel: IronmanViewModel,
    assistantLaunchTrigger: Int = 0
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(IronmanTab.CORE) }
    var showProviderConfig by rememberSaveable { mutableStateOf(false) }
    var showIdeScreen by rememberSaveable { mutableStateOf(false) }
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val (navGlowColor, _) = orbColorsFor(orbState)
    val haptics = rememberIronmanHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    val openIdeEvent by viewModel.openIdeEvent.collectAsStateWithLifecycle()

    LaunchedEffect(assistantLaunchTrigger) {
        if (assistantLaunchTrigger > 0) {
            showProviderConfig = false
            showIdeScreen = false
            currentTab = IronmanTab.CORE
            viewModel.refreshDeviceTelemetry()
            val micGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (micGranted) {
                viewModel.toggleListening()
            }
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    LaunchedEffect(openIdeEvent) {
        if (openIdeEvent) {
            showIdeScreen = true
            viewModel.consumeOpenIdeEvent()
        }
    }

    // Back handler pops full-screen overlays first, then returns secondary tabs to Core home screen
    BackHandler(enabled = showProviderConfig || showIdeScreen || currentTab != IronmanTab.CORE) {
        haptics.tap()
        when {
            showProviderConfig -> showProviderConfig = false
            showIdeScreen -> showIdeScreen = false
            else -> currentTab = IronmanTab.CORE
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0
        var sideMenuExpanded by remember { mutableStateOf(false) }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                if (useRail && !showProviderConfig && !showIdeScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        IronmanTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (currentTab != tab) haptics.tap()
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentMod = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)

                    if (showProviderConfig) {
                        com.example.ui.screens.ProviderConfigScreen(
                            viewModel = viewModel,
                            onBack = { showProviderConfig = false },
                            modifier = contentMod
                        )
                    } else if (showIdeScreen) {
                        com.example.ui.screens.ConzyxIdeScreen(
                            viewModel = viewModel,
                            onBack = { showIdeScreen = false },
                            onOpenProviderConfig = { showProviderConfig = true },
                            modifier = contentMod
                        )
                    } else {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                neonTabTransition(forward = targetState.ordinal >= initialState.ordinal)
                            },
                            label = "tab_content"
                        ) { tab ->
                            when (tab) {
                                IronmanTab.CORE -> CoreScreen(
                                    viewModel = viewModel,
                                    onJumpToScreenTab = { currentTab = IronmanTab.SCREEN },
                                    onJumpToAgentsTab = { currentTab = IronmanTab.AGENTS },
                                    onJumpToMemoryTab = { currentTab = IronmanTab.MEMORY },
                                    onJumpToSettingsTab = { showProviderConfig = true },
                                    isImeVisible = isImeVisible,
                                    modifier = contentMod
                                )
                                IronmanTab.AGENTS -> AgentsScreen(
                                    viewModel = viewModel,
                                    onSelectAndOpenCore = { currentTab = IronmanTab.CORE },
                                    onOpenProviderConfig = { showProviderConfig = true },
                                    onOpenIde = { showIdeScreen = true },
                                    modifier = contentMod
                                )
                                IronmanTab.BABLU -> BabluCompanionScreen(
                                    viewModel = viewModel,
                                    modifier = contentMod
                                )
                                IronmanTab.SCREEN -> ScreenControlScreen(
                                    viewModel = viewModel,
                                    modifier = contentMod
                                )
                                IronmanTab.MEMORY -> MemoryScreen(
                                    viewModel = viewModel,
                                    modifier = contentMod
                                )
                                IronmanTab.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    onOpenProviderConfig = { showProviderConfig = true },
                                    modifier = contentMod
                                )
                            }
                        }

                        // Side-docked 3-dot navigation menu button (replaces bottom bar)
                        if (!useRail) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                            ) {
                                Surface(
                                    onClick = {
                                        haptics.tap()
                                        sideMenuExpanded = true
                                    },
                                    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                    border = BorderStroke(1.dp, navGlowColor.copy(alpha = 0.65f)),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.testTag("side_three_dot_menu_button")
                                ) {
                                    Box(
                                        modifier = Modifier.size(width = 36.dp, height = 56.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = "Open navigation menu",
                                            tint = navGlowColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = sideMenuExpanded,
                                    onDismissRequest = { sideMenuExpanded = false }
                                ) {
                                    IronmanTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        DropdownMenuItem(
                                            text = { Text(tab.label) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = null,
                                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            trailingIcon = {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Active",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                haptics.tap()
                                                currentTab = tab
                                                sideMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("menu_${tab.testTag}")
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Conzyx AI IDE") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Code,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            haptics.tap()
                                            sideMenuExpanded = false
                                            showIdeScreen = true
                                        },
                                        modifier = Modifier.testTag("menu_open_ide")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("API Key Vault") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Key,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            haptics.tap()
                                            sideMenuExpanded = false
                                            showProviderConfig = true
                                        },
                                        modifier = Modifier.testTag("menu_open_vault")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("System Briefing") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Speed,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            haptics.confirm()
                                            sideMenuExpanded = false
                                            currentTab = IronmanTab.CORE
                                            viewModel.runDailyBriefing()
                                        },
                                        modifier = Modifier.testTag("menu_system_briefing")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Cloud Sync") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.CloudSync,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            haptics.tap()
                                            sideMenuExpanded = false
                                            currentTab = IronmanTab.SETTINGS
                                        },
                                        modifier = Modifier.testTag("menu_cloud_sync")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Chat") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Share,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            haptics.tap()
                                            sideMenuExpanded = false
                                            viewModel.exportChatTranscript()
                                        },
                                        modifier = Modifier.testTag("menu_export_chat")
                                    )
                                }
                            }
                        }

                        // Draggable Floating AI Orb overlay visible across secondary dashboard tabs (hidden while typing)
                        if (currentTab != IronmanTab.CORE && !isImeVisible) {
                            val orbState by viewModel.orbState.collectAsStateWithLifecycle()
                            val amplitude by viewModel.voiceEngine.amplitude.collectAsStateWithLifecycle()
                            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
                            com.example.ui.components.FloatingAiOrbOverlay(
                                orbState = orbState,
                                amplitude = amplitude,
                                languageLabel = prefs.language.label,
                                onToggleVoice = { viewModel.toggleListening() },
                                onOpenCore = { currentTab = IronmanTab.CORE },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 16.dp, bottom = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingConfirmation?.let { req ->
        AlertDialog(
            onDismissRequest = {
                haptics.reject()
                viewModel.dismissConfirmation()
            },
            title = { Text(req.title) },
            text = { Text(req.description) },
            confirmButton = {
                Button(onClick = {
                    haptics.confirm()
                    req.onConfirm()
                }) { Text(req.actionLabel) }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptics.reject()
                    viewModel.dismissConfirmation()
                }) { Text("Cancel") }
            }
        )
    }
}
