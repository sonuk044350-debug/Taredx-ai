package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AgentRegistry
import com.example.domain.model.UiState
import com.example.ui.auth.signOutUser
import com.example.ui.theme.*
import com.example.ui.viewmodel.TradexViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun VaultScreen(
    viewModel: TradexViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val reportsState by viewModel.savedReports.collectAsStateWithLifecycle()
    val memoriesState by viewModel.agentMemories.collectAsStateWithLifecycle()
    val recordingsState by viewModel.authorizedRecordings.collectAsStateWithLifecycle()
    val playingName by viewModel.playingRecordingName.collectAsStateWithLifecycle()

    val user = Firebase.auth.currentUser

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDeep),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Account Header & Sign-Out
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user?.displayName ?: "Tradex AI Strategist",
                            style = MaterialTheme.typography.titleLarge,
                            color = ChampagneGold
                        )
                        Text(
                            text = user?.email ?: "Authenticated Vault",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            signOutUser(credentialManager, scope) {
                                onSignedOut()
                            }
                        },
                        border = BorderStroke(1.dp, BearishCrimson),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BearishCrimson),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // 2. Saved Trading Reports & Snapshots
        item {
            Text(
                text = "SAVED TRADING REPORTS & SNAPSHOTS",
                style = MaterialTheme.typography.titleSmall,
                color = ChampagneGold
            )
        }

        val reports = (reportsState as? UiState.Success)?.data ?: emptyList()
        if (reports.isEmpty()) {
            item {
                EmptyVaultBanner("No saved reports yet. Run All 9 Boardroom analysis and tap Save Report.")
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                val decColor = when (rep.decision) {
                    "BUY" -> BullishEmerald
                    "SELL" -> BearishCrimson
                    else -> WaitAmber
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${rep.symbol} (${rep.timeframe}) • ${rep.decision} ${rep.confidence}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = decColor
                            )
                            Text(
                                text = "R:R ${rep.riskReward}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Entry: ${rep.entryPrice} | SL: ${rep.stopLoss} | TP1: ${rep.takeProfit1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = rep.masterSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 3
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { viewModel.shareSavedReport(rep) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share report", tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share", color = ElectricCyan)
                            }
                            TextButton(
                                onClick = { viewModel.deleteReport(rep.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete report", tint = BearishCrimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = BearishCrimson)
                            }
                        }
                    }
                }
            }
        }

        // 3. Authorized Voice Recordings
        item {
            Text(
                text = "AUTHORIZED VOICE RECORDINGS",
                style = MaterialTheme.typography.titleSmall,
                color = ElectricCyan
            )
        }

        val recs = (recordingsState as? UiState.Success)?.data ?: emptyList()
        if (recs.isEmpty()) {
            item {
                EmptyVaultBanner("No authorized recordings yet. Use the REC button inside Agent Call when authorized.")
            }
        } else {
            items(recs, key = { it.id }) { rec ->
                val isPlaying = playingName == rec.fileName
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(1.dp, if (isPlaying) BullishEmerald else ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = rec.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = "Duration: ${rec.durationSec}s • Authorized",
                                style = MaterialTheme.typography.labelSmall,
                                color = BullishEmerald
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { viewModel.toggleRecordingPlayback(rec.fileName) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or stop recording",
                                    tint = ElectricCyan
                                )
                            }
                            IconButton(
                                onClick = { viewModel.deleteRecording(rec) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recording", tint = BearishCrimson)
                            }
                        }
                    }
                }
            }
        }

        // 4. Separate Permanent Agent Memory Banks (All 9 + Master AI)
        item {
            Text(
                text = "PERMANENT AGENT MEMORY BANKS (1–9 & MASTER)",
                style = MaterialTheme.typography.titleSmall,
                color = ChampagneGold
            )
        }

        val memoriesByAgent = ((memoriesState as? UiState.Success)?.data ?: emptyList())
            .associateBy { it.agentId }

        items(AgentRegistry.allIncludingMaster, key = { it.id }) { agent ->
            val mem = memoriesByAgent[agent.id]
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(agent.accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (agent.number == 0) "M" else "${agent.number}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianDeep,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${agent.codeName} • ${mem?.totalAnalyses ?: 0} analyses",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = mem?.memorySummary?.takeIf { it.isNotBlank() } ?: "Clean memory bank (no stored sessions yet)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2
                        )
                    }
                    IconButton(
                        onClick = { viewModel.clearAgentMemoryAndHistory(agent.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = "Reset agent memory", tint = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}
