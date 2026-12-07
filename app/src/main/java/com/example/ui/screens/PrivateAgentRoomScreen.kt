package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.*
import com.example.ui.components.Robot3DAvatar
import com.example.ui.theme.*
import com.example.ui.viewmodel.TradexViewModel

@Composable
fun PrivateAgentRoomScreen(
    viewModel: TradexViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val agentNumber by viewModel.privateAgentNumber.collectAsStateWithLifecycle()
    val messagesState by viewModel.privateChatMessages.collectAsStateWithLifecycle()
    val memoriesState by viewModel.agentMemories.collectAsStateWithLifecycle()
    val streamingText by viewModel.privateStreamingText.collectAsStateWithLifecycle()
    val isSending by viewModel.isPrivateSending.collectAsStateWithLifecycle()
    val callActive by viewModel.privateCallActive.collectAsStateWithLifecycle()
    val speakingAgentNumber by viewModel.speakingAgentNumber.collectAsStateWithLifecycle()
    val lipSync by viewModel.lipSyncAmplitude.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()

    val agent = AgentRegistry.byNumber(agentNumber)
    val agentSpeaking = speakingAgentNumber == agent.number
    val memoryDoc = (memoriesState as? UiState.Success)?.data?.firstOrNull { it.agentId == agent.id }

    var inputText by remember { mutableStateOf("") }
    var pendingActionAfterMicPermission by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            when (pendingActionAfterMicPermission) {
                "RECORD" -> viewModel.startAuthorizedRecording(agent.id)
                "VOICE" -> viewModel.startVoiceCommandCapture(forPrivateChat = true)
            }
        }
        pendingActionAfterMicPermission = null
    }

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        // 1. Instant Agent Switcher Strip (M + 1..9)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AgentRegistry.allIncludingMaster.forEach { itemAgent ->
                val selected = itemAgent.number == agentNumber
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) itemAgent.accentColor.copy(alpha = 0.2f) else ObsidianSurface,
                    border = BorderStroke(1.dp, if (selected) itemAgent.accentColor else ObsidianBorder),
                    modifier = Modifier
                        .clickable { viewModel.selectPrivateAgent(itemAgent.number) }
                        .minimumInteractiveComponentSize()
                        .testTag("switch_private_agent_${itemAgent.number}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(itemAgent.accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (itemAgent.number == 0) "M" else "${itemAgent.number}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ObsidianDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = itemAgent.shortName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) itemAgent.accentColor else TextSecondary
                        )
                    }
                }
            }
        }

        // 2. Hero 3D Avatar + Private Voice Call Controls
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, if (callActive || agentSpeaking) agent.accentColor else ObsidianBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val expression = when {
                    agentSpeaking -> RobotExpression.SPEAKING
                    isSending -> RobotExpression.THINKING
                    callActive -> RobotExpression.BULLISH
                    else -> RobotExpression.NEUTRAL
                }
                Robot3DAvatar(
                    agent = agent,
                    expression = expression,
                    isSpeaking = agentSpeaking,
                    lipSyncLevel = if (agentSpeaking) lipSync else 0f,
                    isSelected = true,
                    modifier = Modifier.size(96.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${if (agent.number == 0) "MASTER" else "AGENT #${agent.number}"} • ${agent.codeName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = agent.accentColor
                    )
                    Text(
                        text = agent.roleTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = ChampagneGold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (memoryDoc != null && memoryDoc.memorySummary.isNotBlank()) {
                            "Memory Active (${memoryDoc.totalAnalyses} analyses)"
                        } else {
                            "Permanent Memory Ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = BullishEmerald
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.togglePrivateCall(!callActive) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (callActive) BearishContainer else BullishContainer,
                                contentColor = if (callActive) BearishCrimson else BullishEmerald
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("private_voice_call_button")
                        ) {
                            Icon(
                                imageVector = if (callActive) Icons.Rounded.CallEnd else Icons.Rounded.Call,
                                contentDescription = "Toggle private voice call",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (callActive) "End Call" else "Voice Call")
                        }

                        FilledTonalButton(
                            onClick = {
                                if (isRecordingAudio) {
                                    viewModel.stopAndSaveAuthorizedRecording(agent.id)
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.startAuthorizedRecording(agent.id)
                                    else {
                                        pendingActionAfterMicPermission = "RECORD"
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isRecordingAudio) BearishCrimson else ObsidianElevated,
                                contentColor = if (isRecordingAudio) ObsidianDeep else TextPrimary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("authorized_record_button")
                        ) {
                            Icon(
                                imageVector = if (isRecordingAudio) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                                contentDescription = "Authorized recording",
                                tint = if (isRecordingAudio) ObsidianDeep else BearishCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRecordingAudio) "Stop REC" else "REC")
                        }
                    }
                }
            }
        }

        // 3. Private Chat History (Firestore backed)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty() && streamingText.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Private Encrypted Desk: ${agent.codeName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = agent.accentColor
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${agent.personality}\nAsk in English, Hindi (हिंदी), or Hinglish. Your conversation and permanent memory are saved exclusively for ${agent.shortName}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isUser) ElectricCyan.copy(alpha = 0.18f) else ObsidianElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isUser) ElectricCyan.copy(alpha = 0.5f) else agent.accentColor.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (isUser) "YOU" else agent.codeName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) ElectricCyan else agent.accentColor
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            if (streamingText.isNotBlank()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ObsidianElevated,
                            border = BorderStroke(1.dp, agent.accentColor),
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${agent.codeName} • TYPING...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = agent.accentColor
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = streamingText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Multilingual Chat & Voice Input Bar
        Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            "Message ${agent.shortName} (EN / हिंदी / Hinglish)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                viewModel.sendPrivateMessage(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("private_chat_input")
                )

                FilledIconButton(
                    onClick = {
                        if (isListening) {
                            viewModel.stopVoiceCommandCapture()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.startVoiceCommandCapture(forPrivateChat = true)
                            else {
                                pendingActionAfterMicPermission = "VOICE"
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) BearishCrimson else ObsidianElevated,
                        contentColor = if (isListening) ObsidianDeep else ElectricCyan
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("private_voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = "Voice message"
                    )
                }

                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            viewModel.sendPrivateMessage(inputText)
                            inputText = ""
                        }
                    },
                    enabled = !isSending && inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = agent.accentColor,
                        contentColor = ObsidianDeep
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_private_chat_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send private message")
                }
            }
        }
    }
}
