package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.*
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun ConferenceRoom3DStage(
    boardroomState: BoardroomSessionState,
    marketSnapshot: MarketSnapshot?,
    lipSyncAmplitude: Float,
    onSelectAgent: (Int) -> Unit,
    onOpenPrivateAgent: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
            .fillMaxWidth()
            .height(352.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val stageW = maxWidth
            val stageH = maxHeight

            // 1. Futuristic Architectural Conference Room Backdrop
            Image(
                painter = painterResource(id = R.drawable.img_conference_room_bg),
                contentDescription = "Futuristic 3D Trading Conference Room",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.48f)
            )

            // Cinematic depth vignette
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianDeep.copy(alpha = 0.72f),
                                ObsidianDeep.copy(alpha = 0.35f),
                                ObsidianDeep.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            // 2. 3D Perspective Arc Conference Table + Holographic Glow Rings
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val tableTopY = h * 0.52f
                val tableBottomY = h * 0.94f

                val arcPath = Path().apply {
                    moveTo(w * 0.04f, tableBottomY)
                    cubicTo(
                        w * 0.06f, tableTopY,
                        w * 0.94f, tableTopY,
                        w * 0.96f, tableBottomY
                    )
                    lineTo(w * 0.80f, tableBottomY)
                    cubicTo(
                        w * 0.76f, tableTopY + h * 0.14f,
                        w * 0.24f, tableTopY + h * 0.14f,
                        w * 0.20f, tableBottomY
                    )
                    close()
                }

                drawPath(
                    path = arcPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xCC121E36),
                            Color(0xE609101E)
                        ),
                        startY = tableTopY,
                        endY = tableBottomY
                    )
                )

                drawPath(
                    path = arcPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.65f),
                            ChampagneGold.copy(alpha = 0.9f),
                            ElectricCyan.copy(alpha = 0.65f)
                        )
                    ),
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // Center Hologram Emitter Ring
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.28f),
                            ChampagneGold.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, h * 0.68f),
                        radius = w * 0.22f
                    ),
                    topLeft = Offset(w * 0.32f, h * 0.58f),
                    size = Size(w * 0.36f, h * 0.20f)
                )
            }

            // 3. Top HUD Strip inside Conference Room
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianDeep.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = if (boardroomState.mode == SmartAgentMode.ALL_NINE) "ALL 9 BOARDROOM" else "SINGLE AGENT FOCUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (marketSnapshot != null) {
                    val priceColor = if (marketSnapshot.change24hPercent >= 0) BullishEmerald else BearishCrimson
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianDeep.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = marketSnapshot.instrument.displaySymbol,
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(Locale.US, "%.${marketSnapshot.instrument.decimals.coerceIn(2, 4)}f", marketSnapshot.currentPrice),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = String.format(Locale.US, "%+.2f%%", marketSnapshot.change24hPercent),
                                style = MaterialTheme.typography.labelSmall,
                                color = priceColor
                            )
                        }
                    }
                }
            }

            // 4. Back Arc Seats: Agents 1, 2, 3, 4, 5, 6, 7, 8, 9 seated around Master AI (Center)
            // Back row (Agents 2, 3, 4, 6, 7, 8) + Front flank seats (1, 5, 9) arranged in clean 3D perspective
            val seatCoords = listOf(
                SeatPlacement(1, 0.09f, 0.46f, 66.dp, lookX = 0.55f),
                SeatPlacement(2, 0.19f, 0.25f, 62.dp, lookX = 0.4f),
                SeatPlacement(3, 0.30f, 0.14f, 60.dp, lookX = 0.25f),
                SeatPlacement(4, 0.40f, 0.11f, 58.dp, lookX = 0.1f),
                SeatPlacement(5, 0.60f, 0.11f, 58.dp, lookX = -0.1f),
                SeatPlacement(6, 0.70f, 0.14f, 60.dp, lookX = -0.25f),
                SeatPlacement(7, 0.81f, 0.25f, 62.dp, lookX = -0.4f),
                SeatPlacement(8, 0.91f, 0.46f, 66.dp, lookX = -0.55f),
                SeatPlacement(9, 0.21f, 0.64f, 68.dp, lookX = 0.45f)
            )

            // Wait — let's make sure all 9 seats are cleanly symmetric without overlap!
            // Left arc: 1, 2, 3, 4 | Center: Master AI (0) | Right arc: 5, 6, 7, 8 | Front-center-right / left-bottom: let's place 9 symmetrically!
            val symmetricSeats = listOf(
                SeatPlacement(1, 0.08f, 0.58f, 64.dp, lookX = 0.5f),
                SeatPlacement(2, 0.14f, 0.34f, 62.dp, lookX = 0.4f),
                SeatPlacement(3, 0.25f, 0.18f, 60.dp, lookX = 0.28f),
                SeatPlacement(4, 0.38f, 0.13f, 58.dp, lookX = 0.15f),
                SeatPlacement(5, 0.50f, 0.12f, 58.dp, lookX = 0f),
                SeatPlacement(6, 0.62f, 0.13f, 58.dp, lookX = -0.15f),
                SeatPlacement(7, 0.75f, 0.18f, 60.dp, lookX = -0.28f),
                SeatPlacement(8, 0.86f, 0.34f, 62.dp, lookX = -0.4f),
                SeatPlacement(9, 0.92f, 0.58f, 64.dp, lookX = -0.5f)
            )

            symmetricSeats.forEach { seat ->
                val agent = AgentRegistry.byNumber(seat.number)
                val status = boardroomState.agentStatuses[seat.number] ?: AgentRunStatus.IDLE
                val result = boardroomState.agentResults[seat.number]
                val isSpeaking = boardroomState.speakingAgentNumber == seat.number
                val isSelected = boardroomState.selectedAgentNumber == seat.number

                val expression = when {
                    isSpeaking -> RobotExpression.SPEAKING
                    status == AgentRunStatus.ANALYZING -> RobotExpression.THINKING
                    result?.decision == TradeSignalAction.BUY -> RobotExpression.BULLISH
                    result?.decision == TradeSignalAction.SELL -> RobotExpression.BEARISH
                    else -> RobotExpression.NEUTRAL
                }

                val xPos = stageW * seat.xFraction - (seat.size / 2)
                val yPos = stageH * seat.yFraction

                SeatedAgentNode(
                    agent = agent,
                    expression = expression,
                    status = status,
                    decision = result?.decision,
                    isSpeaking = isSpeaking,
                    isSelected = isSelected,
                    lipSyncAmplitude = if (isSpeaking) lipSyncAmplitude else 0f,
                    lookX = seat.lookX,
                    avatarSize = seat.size,
                    onClick = { onSelectAgent(seat.number) },
                    onDoubleOrCallClick = { onOpenPrivateAgent(seat.number) },
                    modifier = Modifier
                        .offset(x = xPos, y = yPos)
                        .testTag("seat_agent_${seat.number}")
                )
            }

            // 5. Master AI Seated in Center Dais
            val master = AgentRegistry.masterAi
            val masterSpeaking = boardroomState.speakingAgentNumber == 0
            val masterSelected = boardroomState.selectedAgentNumber == 0
            val masterExpression = when {
                masterSpeaking -> RobotExpression.SPEAKING
                boardroomState.masterStatus == AgentRunStatus.ANALYZING -> RobotExpression.THINKING
                boardroomState.masterDecision?.decision == TradeSignalAction.BUY -> RobotExpression.BULLISH
                boardroomState.masterDecision?.decision == TradeSignalAction.SELL -> RobotExpression.BEARISH
                else -> RobotExpression.NEUTRAL
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clickable { onSelectAgent(0) }
                    .testTag("seat_master_ai")
            ) {
                // Name tag above Master AI seat
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianDeep.copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.dp,
                        if (masterSpeaking || masterSelected) ChampagneGold else ChampagneGold.copy(alpha = 0.55f)
                    )
                ) {
                    Text(
                        text = "M • ${master.codeName}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = ChampagneGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Box(contentAlignment = Alignment.BottomCenter) {
                    Robot3DAvatar(
                        agent = master,
                        expression = masterExpression,
                        isSpeaking = masterSpeaking,
                        lipSyncLevel = if (masterSpeaking) lipSyncAmplitude else 0f,
                        isSelected = masterSelected,
                        modifier = Modifier.size(92.dp)
                    )

                    val dec = boardroomState.masterDecision
                    if (dec != null) {
                        val badgeColor = when (dec.decision) {
                            TradeSignalAction.BUY -> BullishEmerald
                            TradeSignalAction.SELL -> BearishCrimson
                            TradeSignalAction.WAIT -> WaitAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeColor,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = "${dec.decision.name} ${dec.confidence}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ObsidianDeep,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class SeatPlacement(
    val number: Int,
    val xFraction: Float,
    val yFraction: Float,
    val size: Dp,
    val lookX: Float
)

@Composable
private fun SeatedAgentNode(
    agent: AgentProfile,
    expression: RobotExpression,
    status: AgentRunStatus,
    decision: TradeSignalAction?,
    isSpeaking: Boolean,
    isSelected: Boolean,
    lipSyncAmplitude: Float,
    lookX: Float,
    avatarSize: Dp,
    onClick: () -> Unit,
    onDoubleOrCallClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(avatarSize + 14.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        // Agent Name & Permanent Number displayed above its seat
        val borderCol = when {
            isSpeaking -> agent.accentColor
            isSelected -> ChampagneGold
            status == AgentRunStatus.ANALYZING -> ElectricCyan
            else -> ObsidianBorder
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = ObsidianDeep.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, borderCol)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(agent.accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${agent.number}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 9.sp),
                        color = ObsidianDeep,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = agent.shortName,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }

        Box(contentAlignment = Alignment.BottomCenter) {
            Robot3DAvatar(
                agent = agent,
                expression = expression,
                isSpeaking = isSpeaking,
                lipSyncLevel = lipSyncAmplitude,
                isSelected = isSelected,
                lookAtOffsetX = lookX,
                modifier = Modifier.size(avatarSize)
            )

            if (decision != null) {
                val badgeBg = when (decision) {
                    TradeSignalAction.BUY -> BullishEmerald
                    TradeSignalAction.SELL -> BearishCrimson
                    TradeSignalAction.WAIT -> WaitAmber
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeBg.copy(alpha = 0.92f),
                    modifier = Modifier.clickable(onClick = onDoubleOrCallClick)
                ) {
                    Text(
                        text = decision.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, lineHeight = 8.sp),
                        color = ObsidianDeep,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
