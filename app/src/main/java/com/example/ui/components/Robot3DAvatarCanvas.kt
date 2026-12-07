package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.example.domain.model.AgentProfile
import com.example.domain.model.RobotExpression
import com.example.domain.model.RobotHeadShape
import com.example.domain.model.RobotOutfitStyle
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.ObsidianDeep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Robot3DAvatar(
    agent: AgentProfile,
    expression: RobotExpression,
    isSpeaking: Boolean,
    lipSyncLevel: Float,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    lookAtOffsetX: Float = 0f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "robot_${agent.id}")

    val eyeSweep by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800 + agent.number * 240, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eye_sweep"
    )

    val blinkPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200 + agent.number * 190),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val hoverBreath by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val scanAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan"
    )

    // Natural blink occurs briefly at end of cycle
    val eyeOpenRatio = if (blinkPhase > 0.94f) {
        val t = (blinkPhase - 0.94f) / 0.06f
        kotlin.math.abs(t - 0.5f) * 2f
    } else {
        1f
    }

    val effectiveLookX = (lookAtOffsetX * 0.65f + eyeSweep * 0.35f).coerceIn(-1f, 1f)
    val effectiveLookY = if (expression == RobotExpression.THINKING) -0.28f else 0.06f * sin(eyeSweep * PI.toFloat())
    val effectiveMouthOpen = if (isSpeaking) lipSyncLevel.coerceIn(0.15f, 1f) else 0.06f

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val breathY = hoverBreath * h * 0.012f

            // 1. Ambient Holographic Aura & Voice Rings
            if (isSpeaking || isSelected || expression == RobotExpression.THINKING) {
                val auraRadius = w * if (isSpeaking) (0.48f + 0.06f * effectiveMouthOpen) else 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            agent.accentColor.copy(alpha = if (isSpeaking) 0.42f else 0.24f),
                            agent.accentColor.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(cx, h * 0.44f),
                        radius = auraRadius
                    ),
                    radius = auraRadius,
                    center = Offset(cx, h * 0.44f)
                )
            }

            if (isSpeaking) {
                for (ring in 1..2) {
                    val r = w * (0.36f + ring * 0.07f + effectiveMouthOpen * 0.04f)
                    drawCircle(
                        color = agent.accentColor.copy(alpha = (0.55f / ring) * effectiveMouthOpen),
                        radius = r,
                        center = Offset(cx, h * 0.42f),
                        style = Stroke(width = w * 0.012f)
                    )
                }
            }

            // 2. Sculpted 3D Outfit / Torso Shoulders
            drawRobotOutfit(
                agent = agent,
                cx = cx,
                w = w,
                h = h,
                breathY = breathY
            )

            // 3. Articulated Metallic Neck & Hydraulic Struts
            val neckW = w * 0.17f
            val neckTop = h * 0.58f + breathY
            val neckBottom = h * 0.72f + breathY
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF1A2234), Color(0xFF47556E), Color(0xFF1A2234)),
                    startX = cx - neckW * 0.5f,
                    endX = cx + neckW * 0.5f
                ),
                topLeft = Offset(cx - neckW * 0.5f, neckTop),
                size = Size(neckW, neckBottom - neckTop),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
            )
            // Illuminated throat core line
            drawLine(
                color = agent.accentColor.copy(alpha = 0.65f),
                start = Offset(cx, neckTop + h * 0.02f),
                end = Offset(cx, neckBottom - h * 0.02f),
                strokeWidth = w * 0.015f,
                cap = StrokeCap.Round
            )

            // 4. 3D Sculpted Humanoid Cranium & Jaw
            val headCenterY = h * 0.37f + breathY + (if (isSpeaking) effectiveMouthOpen * h * 0.008f else 0f)
            val headW = w * 0.44f
            val headH = h * 0.44f
            val headPath = buildHeadPath(agent.headShape, cx, headCenterY, headW, headH)

            // Subtle outer metallic drop shadow
            drawPath(
                path = headPath,
                color = Color.Black.copy(alpha = 0.55f),
                style = Stroke(width = w * 0.022f)
            )

            // 3D Volumetric Face Shading
            val metalBase = if (agent.number == 0) Color(0xFF393E52) else Color(0xFF283247)
            val metalHighlight = if (agent.number == 0) Color(0xFFE7D3A3) else Color(0xFF90A6CC)
            val metalShadow = Color(0xFF0E1422)

            drawPath(
                path = headPath,
                brush = Brush.radialGradient(
                    colors = listOf(metalHighlight, metalBase, metalShadow),
                    center = Offset(cx - headW * 0.14f, headCenterY - headH * 0.16f),
                    radius = headW * 0.95f
                )
            )

            // Rim lighting & cybernetic cheek seams
            clipPath(headPath) {
                // Cheekbone specular rim
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(agent.accentColor.copy(alpha = 0.32f), Color.Transparent),
                        start = Offset(cx - headW * 0.5f, headCenterY - headH * 0.2f),
                        end = Offset(cx, headCenterY + headH * 0.2f)
                    ),
                    topLeft = Offset(cx - headW * 0.52f, headCenterY - headH * 0.12f),
                    size = Size(headW * 0.36f, headH * 0.48f)
                )

                // Cheek panel lines for realistic humanoid chassis
                val seamColor = agent.accentColor.copy(alpha = 0.38f)
                drawLine(
                    color = seamColor,
                    start = Offset(cx - headW * 0.42f, headCenterY + headH * 0.04f),
                    end = Offset(cx - headW * 0.18f, headCenterY + headH * 0.22f),
                    strokeWidth = w * 0.008f
                )
                drawLine(
                    color = seamColor,
                    start = Offset(cx + headW * 0.42f, headCenterY + headH * 0.04f),
                    end = Offset(cx + headW * 0.18f, headCenterY + headH * 0.22f),
                    strokeWidth = w * 0.008f
                )

                // Forehead neural crest / hair plate
                drawHeadCrest(agent, cx, headCenterY, headW, headH)
            }

            // Crisp metallic silhouette border
            drawPath(
                path = headPath,
                brush = Brush.linearGradient(
                    colors = listOf(agent.accentColor.copy(alpha = 0.85f), agent.secondaryColor.copy(alpha = 0.4f)),
                    start = Offset(cx - headW * 0.5f, headCenterY - headH * 0.5f),
                    end = Offset(cx + headW * 0.5f, headCenterY + headH * 0.5f)
                ),
                style = Stroke(width = w * 0.014f)
            )

            // 5. Cybernetic Audio Ear Modules
            val earW = w * 0.055f
            val earH = h * 0.13f
            drawRoundRect(
                color = agent.accentColor.copy(alpha = 0.78f),
                topLeft = Offset(cx - headW * 0.53f, headCenterY - earH * 0.45f),
                size = Size(earW, earH),
                cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f)
            )
            drawRoundRect(
                color = agent.accentColor.copy(alpha = 0.78f),
                topLeft = Offset(cx + headW * 0.53f - earW, headCenterY - earH * 0.45f),
                size = Size(earW, earH),
                cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f)
            )

            // 6. Lifelike Animated Eyes & Brows
            val eyeColor = when (expression) {
                RobotExpression.BULLISH -> BullishEmerald
                RobotExpression.BEARISH -> BearishCrimson
                else -> agent.accentColor
            }
            val eyeY = headCenterY - headH * 0.07f
            val eyeSpacing = headW * 0.22f
            val eyeRadius = headW * 0.105f

            drawRobotEye(
                center = Offset(cx - eyeSpacing, eyeY),
                radius = eyeRadius,
                irisColor = eyeColor,
                lookX = effectiveLookX,
                lookY = effectiveLookY,
                openRatio = eyeOpenRatio,
                isThinking = expression == RobotExpression.THINKING,
                scanAngle = scanAngle
            )
            drawRobotEye(
                center = Offset(cx + eyeSpacing, eyeY),
                radius = eyeRadius,
                irisColor = eyeColor,
                lookX = effectiveLookX,
                lookY = effectiveLookY,
                openRatio = eyeOpenRatio,
                isThinking = expression == RobotExpression.THINKING,
                scanAngle = -scanAngle
            )

            // Expressive Brow Ridges
            val browTilt = when (expression) {
                RobotExpression.BEARISH -> -0.14f
                RobotExpression.BULLISH -> 0.12f
                RobotExpression.THINKING -> 0.08f
                else -> 0f
            }
            val browY = eyeY - eyeRadius * 1.45f
            drawLine(
                color = agent.secondaryColor,
                start = Offset(cx - eyeSpacing - eyeRadius, browY - eyeRadius * browTilt),
                end = Offset(cx - eyeSpacing + eyeRadius * 0.9f, browY + eyeRadius * browTilt),
                strokeWidth = w * 0.015f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = agent.secondaryColor,
                start = Offset(cx + eyeSpacing - eyeRadius * 0.9f, browY + eyeRadius * browTilt),
                end = Offset(cx + eyeSpacing + eyeRadius, browY - eyeRadius * browTilt),
                strokeWidth = w * 0.015f,
                cap = StrokeCap.Round
            )

            // Sculpted Nose Bridge
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(cx, eyeY + eyeRadius * 0.3f),
                end = Offset(cx, headCenterY + headH * 0.13f),
                strokeWidth = w * 0.012f,
                cap = StrokeCap.Round
            )

            // 7. Articulated Lip-Sync Vocal Mouth
            val mouthY = headCenterY + headH * 0.26f
            val mouthW = headW * 0.34f
            val mouthH = (headH * 0.035f) + (headH * 0.095f * effectiveMouthOpen)
            drawRoundRect(
                color = ObsidianDeep,
                topLeft = Offset(cx - mouthW * 0.5f, mouthY - mouthH * 0.5f),
                size = Size(mouthW, mouthH),
                cornerRadius = CornerRadius(mouthH * 0.5f, mouthH * 0.5f)
            )
            // Equalizer vocal lip glow bars inside mouth
            val segments = 5
            val segW = (mouthW * 0.78f) / segments
            val startX = cx - (mouthW * 0.39f)
            for (s in 0 until segments) {
                val barFactor = if (isSpeaking) {
                    (0.4f + 0.6f * kotlin.math.abs(sin((s * 0.9f + effectiveMouthOpen * 5f).toDouble()).toFloat()))
                } else {
                    0.25f
                }
                val barH = (mouthH * 0.72f * barFactor).coerceAtLeast(2f)
                drawRoundRect(
                    color = eyeColor.copy(alpha = if (isSpeaking) 0.95f else 0.55f),
                    topLeft = Offset(startX + s * segW + segW * 0.15f, mouthY - barH * 0.5f),
                    size = Size(segW * 0.7f, barH),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }
        }
    }
}

private fun DrawScope.drawRobotEye(
    center: Offset,
    radius: Float,
    irisColor: Color,
    lookX: Float,
    lookY: Float,
    openRatio: Float,
    isThinking: Boolean,
    scanAngle: Float
) {
    val h = (radius * 1.45f * openRatio).coerceAtLeast(radius * 0.14f)
    val w = radius * 2.1f
    // Dark recessed eye socket
    drawOval(
        color = Color(0xFF060B14),
        topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
        size = Size(w, h)
    )
    if (openRatio > 0.25f) {
        val irisCenter = Offset(
            center.x + lookX * radius * 0.32f,
            center.y + lookY * radius * 0.22f
        )
        // Glowing iris
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, irisColor, irisColor.copy(alpha = 0.2f)),
                center = irisCenter,
                radius = radius * 0.68f
            ),
            radius = radius * 0.62f * openRatio,
            center = irisCenter
        )
        // Crisp dark pupil
        drawCircle(
            color = ObsidianDeep,
            radius = radius * 0.24f * openRatio,
            center = irisCenter
        )
        // Specular catchlight for lifelike realism
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = radius * 0.11f * openRatio,
            center = Offset(irisCenter.x - radius * 0.18f, irisCenter.y - radius * 0.18f)
        )
        if (isThinking) {
            val rad = Math.toRadians(scanAngle.toDouble())
            val dotPos = Offset(
                irisCenter.x + (cos(rad) * radius * 0.55f).toFloat(),
                irisCenter.y + (sin(rad) * radius * 0.55f).toFloat()
            )
            drawCircle(color = Color.White, radius = radius * 0.1f, center = dotPos)
        }
    }
    // Socket outline
    drawOval(
        color = irisColor.copy(alpha = 0.55f),
        topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
        size = Size(w, h),
        style = Stroke(width = radius * 0.12f)
    )
}

private fun buildHeadPath(
    shape: RobotHeadShape,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float
): Path {
    val hw = w * 0.5f
    val hh = h * 0.5f
    return Path().apply {
        when (shape) {
            RobotHeadShape.SCULPTED_DIAMOND, RobotHeadShape.ANGULAR_APEX -> {
                moveTo(cx, cy - hh)
                cubicTo(cx + hw * 0.95f, cy - hh * 0.85f, cx + hw * 1.05f, cy - hh * 0.1f, cx + hw * 0.82f, cy + hh * 0.45f)
                lineTo(cx + hw * 0.34f, cy + hh * 0.96f)
                lineTo(cx - hw * 0.34f, cy + hh * 0.96f)
                lineTo(cx - hw * 0.82f, cy + hh * 0.45f)
                cubicTo(cx - hw * 1.05f, cy - hh * 0.1f, cx - hw * 0.95f, cy - hh * 0.85f, cx, cy - hh)
                close()
            }
            RobotHeadShape.CHROME_HEX, RobotHeadShape.ARMORED_TITAN -> {
                moveTo(cx - hw * 0.65f, cy - hh)
                lineTo(cx + hw * 0.65f, cy - hh)
                lineTo(cx + hw, cy - hh * 0.35f)
                lineTo(cx + hw * 0.88f, cy + hh * 0.58f)
                lineTo(cx + hw * 0.42f, cy + hh)
                lineTo(cx - hw * 0.42f, cy + hh)
                lineTo(cx - hw * 0.88f, cy + hh * 0.58f)
                lineTo(cx - hw, cy - hh * 0.35f)
                close()
            }
            RobotHeadShape.CROWN_REGAL, RobotHeadShape.SOVEREIGN_MASTER -> {
                moveTo(cx, cy - hh * 1.04f)
                cubicTo(cx + hw * 0.92f, cy - hh * 0.92f, cx + hw, cy - hh * 0.15f, cx + hw * 0.84f, cy + hh * 0.52f)
                cubicTo(cx + hw * 0.58f, cy + hh * 0.95f, cx + hw * 0.25f, cy + hh, cx, cy + hh)
                cubicTo(cx - hw * 0.25f, cy + hh, cx - hw * 0.58f, cy + hh * 0.95f, cx - hw * 0.84f, cy + hh * 0.52f)
                cubicTo(cx - hw, cy - hh * 0.15f, cx - hw * 0.92f, cy - hh * 0.92f, cx, cy - hh * 1.04f)
                close()
            }
            else -> {
                moveTo(cx, cy - hh)
                cubicTo(cx + hw * 0.98f, cy - hh * 0.92f, cx + hw, cy - hh * 0.05f, cx + hw * 0.78f, cy + hh * 0.55f)
                cubicTo(cx + hw * 0.48f, cy + hh * 0.96f, cx + hw * 0.2f, cy + hh, cx, cy + hh)
                cubicTo(cx - hw * 0.2f, cy + hh, cx - hw * 0.48f, cy + hh * 0.96f, cx - hw * 0.78f, cy + hh * 0.55f)
                cubicTo(cx - hw, cy - hh * 0.05f, cx - hw * 0.98f, cy - hh * 0.92f, cx, cy - hh)
                close()
            }
        }
    }
}

private fun DrawScope.drawHeadCrest(
    agent: AgentProfile,
    cx: Float,
    headY: Float,
    headW: Float,
    headH: Float
) {
    val crestColor = agent.accentColor.copy(alpha = 0.75f)
    when (agent.number) {
        0 -> {
            // Master AI Imperial Neural Crown Arc
            val crownPath = Path().apply {
                moveTo(cx - headW * 0.36f, headY - headH * 0.38f)
                lineTo(cx - headW * 0.18f, headY - headH * 0.52f)
                lineTo(cx, headY - headH * 0.36f)
                lineTo(cx + headW * 0.18f, headY - headH * 0.52f)
                lineTo(cx + headW * 0.36f, headY - headH * 0.38f)
            }
            drawPath(crownPath, color = crestColor, style = Stroke(width = headW * 0.045f, cap = StrokeCap.Round))
            drawCircle(color = agent.secondaryColor, radius = headW * 0.045f, center = Offset(cx, headY - headH * 0.36f))
        }
        1, 4, 8 -> {
            // Swept cyber-hair / geometric fin crest
            val finPath = Path().apply {
                moveTo(cx - headW * 0.45f, headY - headH * 0.25f)
                cubicTo(cx - headW * 0.15f, headY - headH * 0.5f, cx + headW * 0.25f, headY - headH * 0.52f, cx + headW * 0.48f, headY - headH * 0.3f)
                lineTo(cx + headW * 0.22f, headY - headH * 0.22f)
                close()
            }
            drawPath(finPath, brush = Brush.horizontalGradient(listOf(agent.outfitColor, crestColor)))
        }
        2, 6, 9 -> {
            // Sleek tactical forehead visor band
            drawRoundRect(
                color = crestColor.copy(alpha = 0.45f),
                topLeft = Offset(cx - headW * 0.38f, headY - headH * 0.36f),
                size = Size(headW * 0.76f, headH * 0.09f),
                cornerRadius = CornerRadius(12f, 12f)
            )
        }
        else -> {
            // Neural core node on forehead
            drawCircle(
                color = crestColor,
                radius = headW * 0.055f,
                center = Offset(cx, headY - headH * 0.34f)
            )
        }
    }
}

private fun DrawScope.drawRobotOutfit(
    agent: AgentProfile,
    cx: Float,
    w: Float,
    h: Float,
    breathY: Float
) {
    val shoulderTop = h * 0.67f + breathY
    val bottom = h * 0.99f
    val shoulderW = w * 0.86f
    val torsoPath = Path().apply {
        moveTo(cx - shoulderW * 0.5f, bottom)
        lineTo(cx - shoulderW * 0.46f, shoulderTop + h * 0.08f)
        cubicTo(
            cx - shoulderW * 0.34f, shoulderTop,
            cx - shoulderW * 0.16f, shoulderTop - h * 0.01f,
            cx, shoulderTop + h * 0.02f
        )
        cubicTo(
            cx + shoulderW * 0.16f, shoulderTop - h * 0.01f,
            cx + shoulderW * 0.34f, shoulderTop,
            cx + shoulderW * 0.46f, shoulderTop + h * 0.08f
        )
        lineTo(cx + shoulderW * 0.5f, bottom)
        close()
    }

    drawPath(
        path = torsoPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                agent.outfitColor.copy(alpha = 0.98f),
                Color(0xFF0A0F1A)
            ),
            startY = shoulderTop,
            endY = bottom
        )
    )

    // Outfit style lapels / armor trim
    val lapelColor = agent.accentColor.copy(alpha = 0.82f)
    when (agent.outfitStyle) {
        RobotOutfitStyle.IMPERIAL_SOVEREIGN, RobotOutfitStyle.TACTICAL_BLAZER, RobotOutfitStyle.DIPLOMATIC_COAT -> {
            val leftLapel = Path().apply {
                moveTo(cx - w * 0.14f, shoulderTop + h * 0.03f)
                lineTo(cx, shoulderTop + h * 0.25f)
                lineTo(cx - w * 0.22f, shoulderTop + h * 0.2f)
                close()
            }
            val rightLapel = Path().apply {
                moveTo(cx + w * 0.14f, shoulderTop + h * 0.03f)
                lineTo(cx, shoulderTop + h * 0.25f)
                lineTo(cx + w * 0.22f, shoulderTop + h * 0.2f)
                close()
            }
            drawPath(leftLapel, color = lapelColor.copy(alpha = 0.32f))
            drawPath(rightLapel, color = lapelColor.copy(alpha = 0.32f))
        }
        RobotOutfitStyle.ARMORED_VEST, RobotOutfitStyle.AERO_SUIT -> {
            drawArc(
                color = lapelColor,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.26f, shoulderTop),
                size = Size(w * 0.52f, h * 0.18f),
                style = Stroke(width = w * 0.018f)
            )
        }
        else -> {
            drawLine(
                color = lapelColor,
                start = Offset(cx - w * 0.28f, shoulderTop + h * 0.09f),
                end = Offset(cx, shoulderTop + h * 0.22f),
                strokeWidth = w * 0.014f
            )
            drawLine(
                color = lapelColor,
                start = Offset(cx + w * 0.28f, shoulderTop + h * 0.09f),
                end = Offset(cx, shoulderTop + h * 0.22f),
                strokeWidth = w * 0.014f
            )
        }
    }

    // Glowing Chest Telemetry Core
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, agent.accentColor, Color.Transparent),
            center = Offset(cx, shoulderTop + h * 0.19f),
            radius = w * 0.065f
        ),
        radius = w * 0.048f,
        center = Offset(cx, shoulderTop + h * 0.19f)
    )
}
