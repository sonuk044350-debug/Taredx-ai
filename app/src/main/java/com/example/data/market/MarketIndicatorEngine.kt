package com.example.data.market

import com.example.domain.model.Candle
import com.example.domain.model.FairValueGap
import com.example.domain.model.OrderBlockZone
import com.example.domain.model.TechnicalQuantMetrics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object MarketIndicatorEngine {

    fun compute(candles: List<Candle>): TechnicalQuantMetrics {
        if (candles.isEmpty()) {
            return TechnicalQuantMetrics(
                ema20 = 0.0, ema50 = 0.0, ema200 = 0.0, rsi14 = 50.0,
                macdLine = 0.0, macdSignal = 0.0, macdHistogram = 0.0,
                atr14 = 0.0, bollingerUpper = 0.0, bollingerLower = 0.0,
                vwap = 0.0, zScore20 = 0.0, swingHigh = 0.0, swingLow = 0.0,
                marketStructure = "Insufficient Data",
                liquiditySweep = "Balanced",
                premiumDiscountZone = "Equilibrium",
                fvgs = emptyList(),
                orderBlocks = emptyList(),
                volumeProfilePoc = 0.0,
                bullishProbabilityScore = 50
            )
        }

        val closes = candles.map { it.close }
        val lastClose = closes.last()

        val ema20Series = emaSeries(closes, 20)
        val ema50Series = emaSeries(closes, 50)
        val ema200Series = emaSeries(closes, 200)
        val ema12Series = emaSeries(closes, 12)
        val ema26Series = emaSeries(closes, 26)

        val macdSeries = ema12Series.zip(ema26Series) { a, b -> a - b }
        val macdSignalSeries = emaSeries(macdSeries, 9)

        val ema20 = ema20Series.last()
        val ema50 = ema50Series.last()
        val ema200 = ema200Series.last()
        val macdLine = macdSeries.last()
        val macdSignal = macdSignalSeries.last()
        val macdHist = macdLine - macdSignal

        val rsi14 = computeRsi(closes, 14)
        val atr14 = computeAtr(candles, 14)

        val window20 = closes.takeLast(min(20, closes.size))
        val mean20 = window20.average()
        val variance20 = window20.map { (it - mean20).pow(2) }.average()
        val std20 = sqrt(variance20)
        val bbUpper = mean20 + 2.0 * std20
        val bbLower = mean20 - 2.0 * std20
        val zScore = if (std20 > 1e-9) (lastClose - mean20) / std20 else 0.0

        val vwap = computeVwap(candles.takeLast(min(48, candles.size)))

        val lookback = candles.takeLast(min(40, candles.size))
        val swingHigh = lookback.maxOf { it.high }
        val swingLow = lookback.minOf { it.low }
        val midRange = (swingHigh + swingLow) / 2.0
        val pdZone = if (lastClose >= midRange) {
            val pct = if (swingHigh > swingLow) ((lastClose - swingLow) / (swingHigh - swingLow) * 100).toInt() else 50
            "Premium (${pct}%)"
        } else {
            val pct = if (swingHigh > swingLow) ((lastClose - swingLow) / (swingHigh - swingLow) * 100).toInt() else 50
            "Discount (${pct}%)"
        }

        val structure = detectMarketStructure(candles, ema20, ema50)
        val sweep = detectLiquiditySweep(candles)
        val fvgs = detectFairValueGaps(candles)
        val obs = detectOrderBlocks(candles)
        val poc = computeVolumeProfilePoc(lookback)

        // Quantitative probability score (0..100)
        var score = 50
        if (lastClose > ema20) score += 8 else score -= 8
        if (ema20 > ema50) score += 8 else score -= 8
        if (lastClose > ema200) score += 7 else score -= 7
        if (macdHist > 0) score += 6 else score -= 6
        if (rsi14 in 52.0..68.0) score += 7
        else if (rsi14 in 32.0..48.0) score -= 7
        else if (rsi14 < 30.0) score += 4 // oversold mean-reversion edge
        else if (rsi14 > 75.0) score -= 4 // overbought exhaustion
        if ("Bullish" in structure) score += 8
        if ("Bearish" in structure) score -= 8
        if ("SSL Swept" in sweep) score += 6
        if ("BSL Swept" in sweep) score -= 6

        return TechnicalQuantMetrics(
            ema20 = ema20,
            ema50 = ema50,
            ema200 = ema200,
            rsi14 = rsi14,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            atr14 = atr14,
            bollingerUpper = bbUpper,
            bollingerLower = bbLower,
            vwap = vwap,
            zScore20 = zScore,
            swingHigh = swingHigh,
            swingLow = swingLow,
            marketStructure = structure,
            liquiditySweep = sweep,
            premiumDiscountZone = pdZone,
            fvgs = fvgs,
            orderBlocks = obs,
            volumeProfilePoc = poc,
            bullishProbabilityScore = score.coerceIn(5, 95)
        )
    }

    fun emaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val result = ArrayList<Double>(values.size)
        var ema = values.first()
        result.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result.add(ema)
        }
        return result
    }

    private fun computeRsi(closes: List<Double>, period: Int): Double {
        if (closes.size <= period) return 50.0
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
        }
        if (avgLoss < 1e-12) return 99.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun computeAtr(candles: List<Candle>, period: Int): Double {
        if (candles.size < 2) return 0.0
        val trs = ArrayList<Double>(candles.size - 1)
        for (i in 1 until candles.size) {
            val curr = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                curr.high - curr.low,
                max(abs(curr.high - prevClose), abs(curr.low - prevClose))
            )
            trs.add(tr)
        }
        val slice = trs.takeLast(min(period, trs.size))
        return if (slice.isEmpty()) 0.0 else slice.average()
    }

    private fun computeVwap(candles: List<Candle>): Double {
        var pvSum = 0.0
        var vSum = 0.0
        for (c in candles) {
            val tp = (c.high + c.low + c.close) / 3.0
            val vol = if (c.volume > 0.0) c.volume else 1.0
            pvSum += tp * vol
            vSum += vol
        }
        return if (vSum > 0.0) pvSum / vSum else candles.last().close
    }

    private fun detectMarketStructure(candles: List<Candle>, ema20: Double, ema50: Double): String {
        if (candles.size < 15) return "Consolidation"
        val recent = candles.takeLast(10)
        val prior = candles.dropLast(10).takeLast(15)
        if (prior.isEmpty()) return "Consolidation"
        val priorHigh = prior.maxOf { it.high }
        val priorLow = prior.minOf { it.low }
        val lastClose = recent.last().close
        return when {
            lastClose > priorHigh && ema20 > ema50 -> "Bullish BOS (Break of Structure)"
            lastClose > priorHigh -> "Bullish CHoCH (Change of Character)"
            lastClose < priorLow && ema20 < ema50 -> "Bearish BOS (Break of Structure)"
            lastClose < priorLow -> "Bearish CHoCH (Change of Character)"
            ema20 > ema50 -> "Bullish Internal Trend"
            else -> "Bearish / Range Consolidation"
        }
    }

    private fun detectLiquiditySweep(candles: List<Candle>): String {
        if (candles.size < 12) return "Balanced"
        val recent = candles.takeLast(3)
        val reference = candles.dropLast(3).takeLast(20)
        if (reference.isEmpty()) return "Balanced"
        val refHigh = reference.maxOf { it.high }
        val refLow = reference.minOf { it.low }
        val sweptHigh = recent.any { it.high > refHigh && it.close < refHigh }
        val sweptLow = recent.any { it.low < refLow && it.close > refLow }
        return when {
            sweptLow && !sweptHigh -> "SSL Swept (Stop Hunt Below Low)"
            sweptHigh && !sweptLow -> "BSL Swept (Stop Hunt Above High)"
            sweptHigh && sweptLow -> "Dual Liquidity Sweep"
            else -> "Clean Liquidity Build"
        }
    }

    private fun detectFairValueGaps(candles: List<Candle>): List<FairValueGap> {
        if (candles.size < 5) return emptyList()
        val result = mutableListOf<FairValueGap>()
        val start = max(2, candles.size - 35)
        for (i in start until candles.size) {
            val c1 = candles[i - 2]
            val c3 = candles[i]
            if (c3.low > c1.high) {
                result.add(FairValueGap(i - 2, i, c3.low, c1.high, bullish = true))
            } else if (c3.high < c1.low) {
                result.add(FairValueGap(i - 2, i, c1.low, c3.high, bullish = false))
            }
        }
        return result.takeLast(6)
    }

    private fun detectOrderBlocks(candles: List<Candle>): List<OrderBlockZone> {
        if (candles.size < 6) return emptyList()
        val obs = mutableListOf<OrderBlockZone>()
        val start = max(1, candles.size - 35)
        for (i in start until candles.size - 2) {
            val c = candles[i]
            val next = candles[i + 1]
            val next2 = candles[i + 2]
            val body = abs(c.close - c.open)
            val impulseUp = c.close < c.open && next.close > next.open && next2.close > c.high && (next2.close - c.low) > body * 2.0
            val impulseDown = c.close > c.open && next.close < next.open && next2.close < c.low && (c.high - next2.close) > body * 2.0
            if (impulseUp) {
                obs.add(OrderBlockZone(i, c.high, c.low, bullish = true))
            } else if (impulseDown) {
                obs.add(OrderBlockZone(i, c.high, c.low, bullish = false))
            }
        }
        return obs.takeLast(4)
    }

    private fun computeVolumeProfilePoc(candles: List<Candle>): Double {
        if (candles.isEmpty()) return 0.0
        val minLow = candles.minOf { it.low }
        val maxHigh = candles.maxOf { it.high }
        val span = maxHigh - minLow
        if (span <= 1e-9) return candles.last().close
        val bins = 16
        val volBuckets = DoubleArray(bins)
        for (c in candles) {
            val mid = (c.high + c.low + c.close) / 3.0
            val idx = (((mid - minLow) / span) * (bins - 1)).toInt().coerceIn(0, bins - 1)
            volBuckets[idx] += if (c.volume > 0) c.volume else 1.0
        }
        var maxIdx = 0
        for (i in 1 until bins) {
            if (volBuckets[i] > volBuckets[maxIdx]) maxIdx = i
        }
        return minLow + (maxIdx + 0.5) * (span / bins)
    }
}
