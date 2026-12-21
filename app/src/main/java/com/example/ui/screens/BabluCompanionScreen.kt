package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.IronmanViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonSweepDivider
import com.example.ui.components.StatusPill
import com.example.ui.components.rememberIronmanHaptics
import com.example.ui.theme.LocalIronmanColors

@Composable
fun BabluCompanionScreen(
    viewModel: IronmanViewModel,
    modifier: Modifier = Modifier
) {
    val ext = LocalIronmanColors.current
    val haptics = rememberIronmanHaptics()
    var babluPrompt by remember { mutableStateOf("") }
    var babluOutput by remember { mutableStateOf("Bablu & Ironman Dual-Core Bridge online. Ready for integrated JARVIS automation.") }
    var isWorking by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SmartToy,
                            contentDescription = "Bablu Companion",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jarvis Bablu Integration",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Unified dual-core companion bridge",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.success
                    )
                }
                StatusPill(label = "SYNCED", color = ext.success, pulse = true)
            }
        }

        item {
            NeonSweepDivider(color = ext.orbCore)
        }

        item {
            GlassCard(borderColor = ext.orbCore.copy(alpha = 0.5f)) {
                Text("Bablu Assistant Controller", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Bablu is now fully integrated into Ironman. Send any task, code refactoring, or automation goal to execute via Bablu's twin engine.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = babluPrompt,
                    onValueChange = { babluPrompt = it },
                    label = { Text("Ask Bablu & Ironman...") },
                    placeholder = { Text("e.g., Integrate Jarvis-Bablu repository logic or search how to...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val q = babluPrompt.trim()
                            if (q.isBlank()) return@Button
                            haptics.click()
                            isWorking = true
                            babluOutput = "Bablu is executing: '$q'..."
                            viewModel.sendMessage("Bablu integration request: $q")
                            viewModel.runThreeAgentPipeline("Bablu mission: $q")
                            babluOutput = "Bablu & Ironman successfully coordinated dual-core mission for: '$q'. Check Core chat and multi-agent logs."
                            isWorking = false
                            babluPrompt = ""
                        },
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isWorking) "Bablu Working..." else "Execute via Bablu")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            viewModel.openExternalUrl("https://github.com/testing-0144/Jarvis-Bablu")
                        }
                    ) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bablu Repo")
                    }
                }
            }
        }

        item {
            GlassCard {
                Text("Eta & Telnyx AI Phone Automation", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Full voice & phone automation (Eta & Telnyx AI telephony engine): YouTube search, WhatsApp messaging, incoming call answering, and location-aware silent mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                var ytQuery by remember { mutableStateOf("how to make money") }
                OutlinedTextField(
                    value = ytQuery,
                    onValueChange = { ytQuery = it },
                    label = { Text("YouTube Search Query") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        haptics.click()
                        val res = com.example.services.AndroidActionExecutor.searchYouTube(viewModel.getApplication(), ytQuery)
                        babluOutput = res.message
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open YT & Search ($ytQuery)")
                }

                Spacer(Modifier.height(10.dp))
                var waContact by remember { mutableStateOf("Friend") }
                var waMsg by remember { mutableStateOf("Hello from Ironman!") }
                OutlinedTextField(
                    value = waContact,
                    onValueChange = { waContact = it },
                    label = { Text("WhatsApp Contact / Number") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = waMsg,
                    onValueChange = { waMsg = it },
                    label = { Text("Message") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        haptics.click()
                        val res = com.example.services.AndroidActionExecutor.sendWhatsAppMessage(viewModel.getApplication(), waContact, waMsg)
                        babluOutput = res.message
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Send WhatsApp Message")
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            val res = com.example.services.AndroidActionExecutor.setRingerMode(viewModel.getApplication(), true)
                            babluOutput = res.message
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Auto Silent Mode (On)")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            val res = com.example.services.AndroidActionExecutor.setRingerMode(viewModel.getApplication(), false)
                            babluOutput = res.message
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Normal Ringer")
                    }
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        haptics.click()
                        babluOutput = "Telnyx AI Voice Agent simulation: Answering incoming call and activating conversational voice stream..."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simulate Telnyx AI Call Answering & Voice")
                }
            }
        }

        item {
            GlassCard {
                Text("Bablu Dual-Core Telemetry & Status", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = babluOutput,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
