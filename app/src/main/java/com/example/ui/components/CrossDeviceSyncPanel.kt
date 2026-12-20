package com.example.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.IronmanViewModel
import com.example.R
import com.example.sync.CrossDeviceSyncRepository
import com.example.sync.CrossDeviceSyncViewModel
import com.example.sync.SyncUiState
import com.example.sync.attemptAutoSignIn
import com.example.sync.authStateFlow
import com.example.sync.onGoogleSignInClicked
import com.example.sync.signOutWithCleanup
import com.example.ui.theme.LocalIronmanColors
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CrossDeviceSyncPanel(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var autoSignInAttempted by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!autoSignInAttempted && auth.currentUser == null) {
            autoSignInAttempted = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { authError = null },
                onUnauthenticated = { },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        UnauthenticatedSyncCard(
            isLoading = isSigningIn,
            errorMessage = authError,
            onSignInClick = {
                isSigningIn = true
                authError = null
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isSigningIn = false
                        authError = null
                        viewModel.showBanner("Signed in with Google for Cross-Device Sync")
                    },
                    onAuthError = { msg ->
                        isSigningIn = false
                        authError = msg
                    },
                    scope = scope,
                    onAuthCancelled = {
                        isSigningIn = false
                    }
                )
            },
            modifier = modifier
        )
    } else {
        key(user.uid) {
            val syncVm: CrossDeviceSyncViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(databaseId)
                        CrossDeviceSyncViewModel(
                            repository = CrossDeviceSyncRepository(firestore),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            AuthenticatedSyncCard(
                user = user,
                mainViewModel = viewModel,
                syncViewModel = syncVm,
                onSignOutClick = {
                    signOutWithCleanup(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {
                            viewModel.showBanner("Signed out of Cloud Sync")
                        }
                    )
                },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun UnauthenticatedSyncCard(
    isLoading: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = "Cloud sync signed out",
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cross-Device Sync Ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Sign in with Google to sync Memories, Offline Agent Vaults, Task Runs, and linked Android devices. API keys never leave Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSignInClick,
            enabled = !isLoading,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("google_sign_in_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("Signing in...")
            } else {
                Text("Sign in with Google")
            }
        }
    }
}

@Composable
private fun AuthenticatedSyncCard(
    user: FirebaseUser,
    mainViewModel: IronmanViewModel,
    syncViewModel: CrossDeviceSyncViewModel,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
    val memories by mainViewModel.memories.collectAsStateWithLifecycle()
    val offlineConfigs by mainViewModel.offlineAgentConfigs.collectAsStateWithLifecycle()
    val cachedRuns by mainViewModel.cachedTaskRuns.collectAsStateWithLifecycle()
    val telemetry by mainViewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val selectedAgent by mainViewModel.selectedAgent.collectAsStateWithLifecycle()

    val workspaceState by syncViewModel.workspaceState.collectAsStateWithLifecycle()
    val isSyncing by syncViewModel.isSyncing.collectAsStateWithLifecycle()
    val lastStatus by syncViewModel.lastStatus.collectAsStateWithLifecycle()

    var localDeviceId by remember { mutableStateOf(prefs.syncDeviceId) }
    LaunchedEffect(user.uid) {
        localDeviceId = mainViewModel.ensureSyncDeviceId()
        if (prefs.cloudAutoSyncEnabled) {
            mainViewModel.refreshDeviceTelemetry()
            syncViewModel.syncNow(
                deviceId = localDeviceId,
                telemetry = mainViewModel.deviceTelemetry.value,
                activeAgentName = selectedAgent.name,
                localMemories = memories,
                localConfigs = offlineConfigs,
                localRuns = cachedRuns,
                onPullFromCloud = { snap -> mainViewModel.mergeSyncedWorkspaceFromCloud(snap) },
                onComplete = { msg -> mainViewModel.showBanner(msg) }
            )
        }
    }

    val lastSyncFormatted = remember(prefs.lastCloudSyncAtMs) {
        if (prefs.lastCloudSyncAtMs <= 0L) "Never"
        else SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(prefs.lastCloudSyncAtMs))
    }

    GlassCard(
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDone,
                    contentDescription = "Google account connected",
                    tint = ext.success
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName?.takeIf { it.isNotBlank() } ?: "Google Sync Active",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = user.email?.takeIf { it.isNotBlank() } ?: "UID: ${user.uid.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onSignOutClick,
                modifier = Modifier.testTag("google_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Logout,
                    contentDescription = "Sign out of Cloud Sync",
                    tint = ext.danger
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-sync on open",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Last sync: $lastSyncFormatted",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.cloudAutoSyncEnabled,
                onCheckedChange = { mainViewModel.setCloudAutoSyncEnabled(it) },
                modifier = Modifier.testTag("cloud_auto_sync_switch")
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    mainViewModel.refreshDeviceTelemetry()
                    syncViewModel.syncNow(
                        deviceId = localDeviceId.ifBlank { "android_primary" },
                        telemetry = mainViewModel.deviceTelemetry.value,
                        activeAgentName = selectedAgent.name,
                        localMemories = memories,
                        localConfigs = offlineConfigs,
                        localRuns = cachedRuns,
                        onPullFromCloud = { snap -> mainViewModel.mergeSyncedWorkspaceFromCloud(snap) },
                        onComplete = { msg -> mainViewModel.showBanner(msg) }
                    )
                },
                enabled = !isSyncing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cloud_sync_now_button")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isSyncing) "Syncing..." else "Sync Now")
            }

            OutlinedButton(
                onClick = {
                    syncViewModel.pullSnapshot(
                        onPullFromCloud = { snap -> mainViewModel.mergeSyncedWorkspaceFromCloud(snap) },
                        onComplete = { msg -> mainViewModel.showBanner(msg) }
                    )
                },
                enabled = !isSyncing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cloud_pull_button")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pull Cloud")
            }
        }

        if (!lastStatus.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = lastStatus.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider()
        Spacer(Modifier.height(10.dp))

        when (val state = workspaceState) {
            SyncUiState.Loading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Connecting live cloud workspace...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is SyncUiState.Error -> {
                Text(
                    text = "Cloud Sync Notice: ${state.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is SyncUiState.Success -> {
                val data = state.data
                Text(
                    text = "Cloud Vault: ${data.memories.size} memories • ${data.agentConfigs.size} agent configs • ${data.taskRuns.size} runs • ${data.devices.size} device(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (data.devices.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = "Linked devices",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Linked Android Devices",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    data.devices.forEach { dev ->
                        val isCurrent = dev.id == localDeviceId
                        val bat = if (dev.batteryPercent >= 0) "${dev.batteryPercent}%" else "N/A"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = dev.deviceLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isCurrent) {
                                        StatusPill(label = "THIS DEVICE", color = ext.success)
                                    }
                                }
                                Text(
                                    text = "${dev.androidVersion} • Bat $bat • ${dev.networkType} • ${dev.activeAgentName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!isCurrent) {
                                IconButton(
                                    onClick = {
                                        syncViewModel.removeRemoteDevice(dev.id) { msg ->
                                            mainViewModel.showBanner(msg)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove ${dev.deviceLabel} from cloud",
                                        tint = ext.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap Sync Now to register ${telemetry.deviceLabel} in your cloud workspace.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
