package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.*
import com.example.ui.components.ConferenceRoom3DStage
import com.example.ui.theme.*
import com.example.ui.viewmodel.TradexViewModel
import java.util.Locale

@Composable
fun ConferenceScreen(
    viewModel: TradexViewModel,
    onOpenAgentPrivateRoom: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val marketState by viewModel.marketState.collectAsStateWithLifecycle()
    val boardroomState by viewModel.boardroomState.collectAsStateWithLifecycle()
    val selectedInstrument by viewModel.selectedInstrument.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val lipSync by viewModel.lipSyncAmplitude.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.liveTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()

    var commandText by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCommandCapture(forPrivateChat = false)
        }
    }

    val snapshot = (marketState as? UiState.Success)?.data

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDeep),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header & Mode / Language Switchers
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TRADEX AI BOARDROOM",
                        style = MaterialTheme.typography.titleLarge,
                        color = ChampagneGold
                    )
                    Text(
                        text = "9 Independent Humanoid Agents + Master AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                IconButton(
                    onClick = { viewModel.refreshMarketData() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_market_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh live market",
                        tint = ElectricCyan
                    )
                }
            }
        }

        // 2. Smart Agent Mode + Language Mode Pills
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeChip(
                    label = stringResource(R.string.mode_all_nine),
                    selected = boardroomState.mode == SmartAgentMode.ALL_NINE,
                    accent = ChampagneGold,
                    onClick = { viewModel.setSmartMode(SmartAgentMode.ALL_NINE) },
                    testTag = "mode_all_nine_chip"
                )
                ModeChip(
                    label = stringResource(R.string.mode_single),
                    selected = boardroomState.mode == SmartAgentMode.SINGLE,
                    accent = ElectricCyan,
                    onClick = { viewModel.setSmartMode(SmartAgentMode.SINGLE) },
                    testTag = "mode_single_chip"
                )

                Spacer(modifier = Modifier.width(4.dp))

                LanguageMode.entries.forEach { lang ->
                    ModeChip(
                        label = lang.label,
                        selected = boardroomState.languageMode == lang,
                        accent = BullishEmerald,
                        onClick = { viewModel.setLanguageMode(lang) },
                        testTag = "lang_${lang.code.lowercase()}"
                    )
                }
            }
        }

        // 3. Quick Instrument & Timeframe Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlobalMarkets.instruments.take(10).forEach { inst ->
                    val active = inst.displaySymbol == selectedInstrument.displaySymbol
                    FilterChip(
                        selected = active,
                        onClick = { viewModel.selectInstrument(inst) },
                        label = {
                            Text(
                                text = inst.displaySymbol,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ObsidianElevated,
                            selectedLabelColor = ElectricCyan,
                            containerColor = ObsidianSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = ElectricCyan
                        )
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Timeframe.entries.forEach { tf ->
                    val active = tf == selectedTimeframe
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) ChampagneGold.copy(alpha = 0.2f) else ObsidianSurface,
                        border = BorderStroke(1.dp, if (active) ChampagneGold else ObsidianBorder),
                        modifier = Modifier
                            .clickable { viewModel.selectTimeframe(tf) }
                            .minimumInteractiveComponentSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) ChampagneGold else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 4. 3D Cinematic Conference Room Stage
        item {
            ConferenceRoom3DStage(
                boardroomState = boardroomState,
                marketSnapshot = snapshot,
                lipSyncAmplitude = lipSync,
                onSelectAgent = { num -> viewModel.selectBoardroomAgent(num) },
                onOpenPrivateAgent = onOpenAgentPrivateRoom
            )
        }

        // 5. Active Voice Meeting / Speaking Queue Bar
        item {
            AnimatedVisibility(visible = isSpeaking || boardroomState.isAnalyzing || isListening) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(1.dp, if (isListening) BullishEmerald else ElectricCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val title = when {
                                isListening -> "Listening (English / Hindi / Agent 1–9)..."
                                isSpeaking -> {
                                    val spNum = boardroomState.speakingAgentNumber ?: 0
                                    val spAgent = AgentRegistry.byNumber(spNum)
                                    "Speaking: ${if (spNum == 0) "Master AI" else "Agent $spNum"} (${spAgent.codeName})"
                                }
                                else -> "Boardroom Analyzing (${boardroomState.completedCount}/9 agents complete)..."
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isListening) BullishEmerald else ElectricCyan
                            )
                            if (liveTranscript.isNotBlank() && isListening) {
                                Text(
                                    text = liveTranscript,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 2
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isSpeaking) {
                                TextButton(
                                    onClick = { viewModel.skipCurrentSpeaker() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Next", color = ChampagneGold)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (isListening) viewModel.stopVoiceCommandCapture()
                                    else viewModel.interruptVoiceMeeting()
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = BearishContainer,
                                    contentColor = BearishCrimson
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("interrupt_voice_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Interrupt", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_interrupt))
                            }
                        }
                    }
                }
            }
        }

        // 6. Voice & Text Command Center
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commandText,
                            onValueChange = { commandText = it },
                            placeholder = {
                                Text(
                                    "Ask All 9, 'Agent 3 check RSI', or Hindi...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val q = commandText.ifBlank { "Analyze ${selectedInstrument.displaySymbol} on ${selectedTimeframe.label}" }
                                    viewModel.handleCommandInput(q, autoSpeak = true)
                                    commandText = ""
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("boardroom_command_input")
                        )

                        FilledIconButton(
                            onClick = {
                                if (isListening) {
                                    viewModel.stopVoiceCommandCapture()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.startVoiceCommandCapture(forPrivateChat = false)
                                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isListening) BearishCrimson else ObsidianElevated,
                                contentColor = if (isListening) ObsidianDeep else ElectricCyan
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Voice command microphone"
                            )
                        }

                        FilledIconButton(
                            onClick = {
                                val q = commandText.ifBlank { "Analyze ${selectedInstrument.displaySymbol} on ${selectedTimeframe.label}" }
                                viewModel.handleCommandInput(q, autoSpeak = true)
                                commandText = ""
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = ChampagneGold,
                                contentColor = ObsidianDeep
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_boardroom_command")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run AI analysis")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.runBoardroomAnalysis(
                                    commandText.ifBlank { "Full institutional SMC, ICT, Quant & Risk analysis for ${selectedInstrument.displaySymbol} ${selectedTimeframe.label}" },
                                    autoSpeak = true
                                )
                            },
                            enabled = !boardroomState.isAnalyzing && snapshot != null,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianDeep
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_boardroom_analysis_button")
                        ) {
                            if (boardroomState.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianDeep,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Analyzing ${boardroomState.completedCount}/9")
                            } else {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (boardroomState.mode == SmartAgentMode.ALL_NINE) "Activate All 9 + Master"
                                    else "Ask Agent ${boardroomState.selectedAgentNumber.coerceAtLeast(1)}"
                                )
                            }
                        }

                        val selNum = boardroomState.selectedAgentNumber
                        OutlinedButton(
                            onClick = { onOpenAgentPrivateRoom(selNum) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ChampagneGold),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ChampagneGold),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_private_call_button")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = "Private chat and voice call", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selNum == 0) "Call Master" else "Call #$selNum")
                        }
                    }

                    if (!voiceError.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = voiceError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = BearishCrimson
                        )
                    }
                }
            }
        }

        // Error Banner if market or AI failed
        if (marketState is UiState.Error || boardroomState.errorMessage != null) {
            item {
                val msg = boardroomState.errorMessage ?: (marketState as? UiState.Error)?.message.orEmpty()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BearishContainer,
                    border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = BearishCrimson,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // 7. Master AI Decision Card
        boardroomState.masterDecision?.let { decision ->
            item {
                MasterDecisionCard(
                    decision = decision,
                    decimals = selectedInstrument.decimals,
                    onSaveReport = { viewModel.saveBoardroomReportAndSnapshot(shareSnapshot = false) },
                    onShareSnapshot = { viewModel.saveBoardroomReportAndSnapshot(shareSnapshot = true) }
                )
            }
        }

        // 8. Individual Agent Findings (1-9)
        if (boardroomState.agentResults.isNotEmpty()) {
            item {
                Text(
                    text = "INDEPENDENT AGENT BRIEFINGS",
                    style = MaterialTheme.typography.titleSmall,
                    color = ChampagneGold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            val orderedResults = boardroomState.agentResults.values.sortedBy { it.agentNumber }
            items(orderedResults, key = { it.agentNumber }) { res ->
                val agent = AgentRegistry.byNumber(res.agentNumber)
                AgentFindingCard(
                    agent = agent,
                    result = res,
                    isSpeaking = boardroomState.speakingAgentNumber == res.agentNumber,
                    onSpeakClick = { viewModel.speakSingleAgentResult(res.agentNumber) },
                    onPrivateCallClick = { onOpenAgentPrivateRoom(res.agentNumber) }
                )
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else ObsidianSurface,
        border = BorderStroke(1.dp, if (selected) accent else ObsidianBorder),
        modifier = Modifier
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun MasterDecisionCard(
    decision: MasterDecision,
    decimals: Int,
    onSaveReport: () -> Unit,
    onShareSnapshot: () -> Unit
) {
    val decColor = when (decision.decision) {
        TradeSignalAction.BUY -> BullishEmerald
        TradeSignalAction.SELL -> BearishCrimson
        TradeSignalAction.WAIT -> WaitAmber
    }
    val d = decimals.coerceIn(2, 5)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.5.dp, decColor.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("master_decision_card")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(decColor.copy(alpha = 0.12f), Color.Transparent)
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "MASTER AI VERDICT • ${decision.symbol} (${decision.timeframe})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${decision.decision.name}  •  ${decision.confidence}% PROB",
                        style = MaterialTheme.typography.headlineMedium,
                        color = decColor
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianDeep,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Text(
                        text = "R:R ${decision.riskReward}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Consensus: ${decision.bullCount} BUY  •  ${decision.bearCount} SELL  •  ${decision.waitCount} WAIT",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LevelBox("ENTRY", fmt(decision.entryPrice, d), ElectricCyan, Modifier.weight(1f))
                LevelBox("STOP LOSS", fmt(decision.stopLoss, d), BearishCrimson, Modifier.weight(1f))
                LevelBox("TP 1", fmt(decision.takeProfit1, d), BullishEmerald, Modifier.weight(1f))
                LevelBox("TP 2", fmt(decision.takeProfit2, d), BullishEmerald, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = decision.executiveSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSaveReport,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_report_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_save_report))
                }

                OutlinedButton(
                    onClick = onShareSnapshot,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_snapshot_button")
                ) {
                    Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_share_snapshot))
                }
            }
        }
    }
}

@Composable
private fun LevelBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianDeep.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AgentFindingCard(
    agent: AgentProfile,
    result: AgentAnalysisResult,
    isSpeaking: Boolean,
    onSpeakClick: () -> Unit,
    onPrivateCallClick: () -> Unit
) {
    val decColor = when (result.decision) {
        TradeSignalAction.BUY -> BullishEmerald
        TradeSignalAction.SELL -> BearishCrimson
        TradeSignalAction.WAIT -> WaitAmber
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, if (isSpeaking) agent.accentColor else ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(agent.accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${agent.number}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ObsidianDeep,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column {
                        Text(
                            text = "${agent.codeName} • ${agent.roleTitle}",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Key Level: ${result.keyLevel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = decColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, decColor)
                ) {
                    Text(
                        text = "${result.decision.name} ${result.confidence}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = decColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(text = result.headline, style = MaterialTheme.typography.titleMedium, color = ChampagneGold)
            Spacer(Modifier.height(4.dp))
            Text(text = result.explanation, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onSpeakClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak finding", tint = agent.accentColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Speak", color = agent.accentColor)
                }
                TextButton(
                    onClick = onPrivateCallClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Chat, contentDescription = "Private chat", tint = ChampagneGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Private Chat / Call", color = ChampagneGold)
                }
            }
        }
    }
}

private fun fmt(v: Double, dec: Int): String = String.format(Locale.US, "%.${dec}f", v)
