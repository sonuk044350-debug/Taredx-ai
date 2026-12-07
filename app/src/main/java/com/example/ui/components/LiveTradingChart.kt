package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.market.MarketIndicatorEngine
import com.example.domain.model.Candle
import com.example.domain.model.MarketSnapshot
import com.example.domain.model.MasterDecision
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun LiveTradingChart(
    snapshot: MarketSnapshot,
    masterDecision: MasterDecision?,
    modifier: Modifier = Modifier
) {
    val visibleCandles = remember(snapshot.candles) { snapshot.candles.takeLast(60) }
    var inspectedIndex by remember(visibleCandles) { mutableStateOf<Int?>(null) }

    val ema20 = remember(visibleCandles) {
        MarketIndicatorEngine.emaSeries(visibleCandles.map { it.close }, 20)
    }
    val ema50 = remember(visibleCandles) {
        MarketIndicatorEngine.emaSeries(visibleCandles.map { it.close }, 50)
    }

    val inspectedCandle: Candle? = inspectedIndex?.let { idx ->
        visibleCandles.getOrNull(idx)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val c = inspectedCandle ?: visibleCandles.lastOrNull()
                if (c != null) {
                    val dec = snapshot.instrument.decimals.coerceIn(2, 5)
                    Text(
                        text = "O ${fmt(c.open, dec)}  H ${fmt(c.high, dec)}  L ${fmt(c.low, dec)}  C ${fmt(c.close, dec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inspectedCandle != null) ElectricCyan else TextSecondary
                    )
                }
                Text(
                    text = snapshot.sourceFeed,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .pointerInput(visibleCandles) {
                        detectHorizontalDragGestures(
                            onDragEnd = { inspectedIndex = null },
                            onDragCancel = { inspectedIndex = null }
                        ) { change, _ ->
                            if (visibleCandles.isNotEmpty()) {
                                val ratio = (change.position.x / size.width).coerceIn(0f, 0.999f)
                                inspectedIndex = (ratio * visibleCandles.size).toInt().coerceIn(0, visibleCandles.lastIndex)
                            }
                        }
                    }
            ) {
                if (visibleCandles.isEmpty()) return@Canvas

                val w = size.width
                val h = size.height
                val chartH = h * 0.80f
                val volTop = h * 0.84f
                val volH = h * 0.15f

                var minP = visibleCandles.minOf { it.low }
                var maxP = visibleCandles.maxOf { it.high }
                masterDecision?.let { d ->
                    minP = min(minP, min(d.stopLoss, d.takeProfit2))
                    maxP = max(maxP, max(d.stopLoss, d.takeProfit2))
                }
                val pad = (maxP - minP).coerceAtLeast(1e-6) * 0.08
                minP -= pad
                maxP += pad
                val range = (maxP - minP).coerceAtLeast(1e-6)

                fun priceToY(p: Double): Float = (chartH - ((p - minP) / range) * chartH).toFloat()

                // Horizontal grid lines
                for (g in 0..4) {
                    val gy = chartH * (g / 4f)
                    drawLine(
                        color = ObsidianBorder.copy(alpha = 0.45f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1f
                    )
                }

                // FVG zones
                val offsetIndex = max(0, snapshot.candles.size - visibleCandles.size)
                snapshot.metrics.fvgs.forEach { fvg ->
                    val localStart = (fvg.startIndex - offsetIndex).coerceAtLeast(0)
                    val x1 = (localStart.toFloat() / visibleCandles.size) * w
                    val yTop = priceToY(fvg.top)
                    val yBot = priceToY(fvg.bottom)
                    drawRect(
                        color = (if (fvg.bullish) BullishEmerald else BearishCrimson).copy(alpha = 0.14f),
                        topLeft = Offset(x1, min(yTop, yBot)),
                        size = Size((w - x1).coerceAtLeast(12f), kotlin.math.abs(yBot - yTop).coerceAtLeast(2f))
                    )
                }

                // Order Blocks
                snapshot.metrics.orderBlocks.forEach { ob ->
                    val localIdx = (ob.candleIndex - offsetIndex).coerceAtLeast(0)
                    val x1 = (localIdx.toFloat() / visibleCandles.size) * w
                    val yTop = priceToY(ob.high)
                    val yBot = priceToY(ob.low)
                    drawRect(
                        color = (if (ob.bullish) ElectricCyan else WaitAmber).copy(alpha = 0.13f),
                        topLeft = Offset(x1, min(yTop, yBot)),
                        size = Size((w - x1).coerceAtLeast(10f), kotlin.math.abs(yBot - yTop).coerceAtLeast(2f))
                    )
                }

                // Candlesticks & Volume Bars
                val step = w / visibleCandles.size.toFloat()
                val bodyW = (step * 0.62f).coerceAtLeast(2f)
                val maxVol = visibleCandles.maxOf { it.volume }.coerceAtLeast(1.0)

                visibleCandles.forEachIndexed { idx, c ->
                    val cx = idx * step + step * 0.5f
                    val bullish = c.close >= c.open
                    val col = if (bullish) BullishEmerald else BearishCrimson

                    // Wick
                    drawLine(
                        color = col,
                        start = Offset(cx, priceToY(c.high)),
                        end = Offset(cx, priceToY(c.low)),
                        strokeWidth = 1.6f
                    )

                    // Body
                    val topY = priceToY(max(c.open, c.close))
                    val botY = priceToY(min(c.open, c.close))
                    drawRect(
                        color = col,
                        topLeft = Offset(cx - bodyW * 0.5f, topY),
                        size = Size(bodyW, (botY - topY).coerceAtLeast(2.2f))
                    )

                    // Volume bar
                    val barH = ((c.volume / maxVol) * volH).toFloat().coerceAtLeast(2f)
                    drawRect(
                        color = col.copy(alpha = 0.42f),
                        topLeft = Offset(cx - bodyW * 0.5f, volTop + volH - barH),
                        size = Size(bodyW, barH)
                    )
                }

                // EMA 20 & EMA 50 Curves
                if (ema20.size == visibleCandles.size) {
                    val p20 = Path()
                    val p50 = Path()
                    visibleCandles.indices.forEach { idx ->
                        val cx = idx * step + step * 0.5f
                        val y20 = priceToY(ema20[idx])
                        val y50 = priceToY(ema50[idx])
                        if (idx == 0) {
                            p20.moveTo(cx, y20)
                            p50.moveTo(cx, y50)
                        } else {
                            p20.lineTo(cx, y20)
                            p50.lineTo(cx, y50)
                        }
                    }
                    drawPath(p20, color = ElectricCyan, style = Stroke(width = 2.2f))
                    drawPath(p50, color = ChampagneGold, style = Stroke(width = 2.2f))
                }

                // Master AI Entry / SL / TP1 overlay lines
                masterDecision?.let { d ->
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    drawLine(
                        color = ElectricCyan,
                        start = Offset(0f, priceToY(d.entryPrice)),
                        end = Offset(w, priceToY(d.entryPrice)),
                        strokeWidth = 2f,
                        pathEffect = dash
                    )
                    drawLine(
                        color = BearishCrimson,
                        start = Offset(0f, priceToY(d.stopLoss)),
                        end = Offset(w, priceToY(d.stopLoss)),
                        strokeWidth = 2f,
                        pathEffect = dash
                    )
                    drawLine(
                        color = BullishEmerald,
                        start = Offset(0f, priceToY(d.takeProfit1)),
                        end = Offset(w, priceToY(d.takeProfit1)),
                        strokeWidth = 2f,
                        pathEffect = dash
                    )
                }

                // Crosshair on drag
                inspectedIndex?.let { idx ->
                    val cx = idx * step + step * 0.5f
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, h),
                        strokeWidth = 1.5f
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendChip("EMA20", ElectricCyan)
                LegendChip("EMA50", ChampagneGold)
                LegendChip("Bull FVG/OB", BullishEmerald)
                LegendChip("Bear FVG/SL", BearishCrimson)
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.size(8.dp)) {
            drawCircle(color = color)
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun fmt(v: Double, dec: Int): String = String.format(Locale.US, "%.${dec}f", v)
