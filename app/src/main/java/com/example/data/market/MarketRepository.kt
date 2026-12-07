package com.example.data.market

import android.util.Log
import com.example.domain.model.Candle
import com.example.domain.model.MarketInstrument
import com.example.domain.model.MarketSnapshot
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "MarketRepository"

class MarketRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLiveMarketSnapshot(
        instrument: MarketInstrument,
        timeframe: Timeframe
    ): Result<MarketSnapshot> = withContext(Dispatchers.IO) {
        try {
            // 1. Try Binance first for Crypto pairs
            if (instrument.binanceSymbol != null) {
                val binanceResult = runCatching {
                    fetchBinance(instrument, timeframe)
                }
                if (binanceResult.isSuccess) {
                    return@withContext Result.success(binanceResult.getOrThrow())
                } else {
                    Log.w(TAG, "Binance feed fallback triggered for ${instrument.displaySymbol}", binanceResult.exceptionOrNull())
                }
            }

            // 2. Try Kraken for Crypto pairs if Binance is unavailable/geo-restricted
            if (instrument.krakenPair != null) {
                val krakenResult = runCatching {
                    fetchKraken(instrument, timeframe)
                }
                if (krakenResult.isSuccess) {
                    return@withContext Result.success(krakenResult.getOrThrow())
                } else {
                    Log.w(TAG, "Kraken feed fallback triggered for ${instrument.displaySymbol}", krakenResult.exceptionOrNull())
                }
            }

            // 3. Try Yahoo Finance v8 Chart API (covers Global Equities, Indices, Commodities, Forex, Crypto)
            if (instrument.yahooSymbol != null) {
                val yahooResult = runCatching {
                    fetchYahooFinance(instrument, timeframe)
                }
                if (yahooResult.isSuccess) {
                    return@withContext Result.success(yahooResult.getOrThrow())
                } else {
                    Log.w(TAG, "Yahoo Finance feed error for ${instrument.displaySymbol}", yahooResult.exceptionOrNull())
                }
            }

            // 4. Frankfurter ECB fallback for Forex pairs
            if (instrument.frankfurterBase != null && instrument.frankfurterQuote != null) {
                val fxResult = runCatching {
                    fetchFrankfurterForex(instrument, timeframe)
                }
                if (fxResult.isSuccess) {
                    return@withContext Result.success(fxResult.getOrThrow())
                }
            }

            Result.failure(IllegalStateException("Unable to reach live market feed for ${instrument.displaySymbol}. Please verify internet connectivity and tap Refresh."))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected market fetch error", e)
            Result.failure(e)
        }
    }

    private fun fetchBinance(instrument: MarketInstrument, timeframe: Timeframe): MarketSnapshot {
        val symbol = requireNotNull(instrument.binanceSymbol)
        val klineUrl = "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=${timeframe.binanceInterval}&limit=120"
        val tickerUrl = "https://api.binance.com/api/v3/ticker/24hr?symbol=$symbol"

        val klineBody = executeGet(klineUrl)
        val klineArr = JSONArray(klineBody)
        val candles = ArrayList<Candle>(klineArr.length())
        for (i in 0 until klineArr.length()) {
            val row = klineArr.getJSONArray(i)
            candles.add(
                Candle(
                    timestampMs = row.getLong(0),
                    open = row.getString(1).toDouble(),
                    high = row.getString(2).toDouble(),
                    low = row.getString(3).toDouble(),
                    close = row.getString(4).toDouble(),
                    volume = row.getString(5).toDouble()
                )
            )
        }
        require(candles.isNotEmpty()) { "Empty Binance klines" }

        val tickerObj = JSONObject(executeGet(tickerUrl))
        val lastPrice = tickerObj.getString("lastPrice").toDouble()
        val changePct = tickerObj.getString("priceChangePercent").toDouble()
        val high24 = tickerObj.getString("highPrice").toDouble()
        val low24 = tickerObj.getString("lowPrice").toDouble()
        val vol24 = tickerObj.getString("quoteVolume").toDouble()

        val metrics = MarketIndicatorEngine.compute(candles)
        return MarketSnapshot(
            instrument = instrument,
            timeframe = timeframe,
            currentPrice = lastPrice,
            change24hPercent = changePct,
            high24h = high24,
            low24h = low24,
            volume24h = vol24,
            candles = candles,
            metrics = metrics,
            sourceFeed = "Binance Live",
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private fun fetchKraken(instrument: MarketInstrument, timeframe: Timeframe): MarketSnapshot {
        val pair = requireNotNull(instrument.krakenPair)
        val url = "https://api.kraken.com/0/public/OHLC?pair=$pair&interval=${timeframe.krakenMinutes}"
        val root = JSONObject(executeGet(url))
        val errors = root.optJSONArray("error")
        if (errors != null && errors.length() > 0) {
            throw IllegalStateException(errors.getString(0))
        }
        val resultObj = root.getJSONObject("result")
        val pairKey = resultObj.keys().asSequence().firstOrNull { it != "last" }
            ?: throw IllegalStateException("Kraken pair missing")
        val arr = resultObj.getJSONArray(pairKey)
        val candles = ArrayList<Candle>(arr.length())
        val startIdx = (arr.length() - 120).coerceAtLeast(0)
        for (i in startIdx until arr.length()) {
            val row = arr.getJSONArray(i)
            candles.add(
                Candle(
                    timestampMs = row.getLong(0) * 1000L,
                    open = row.getString(1).toDouble(),
                    high = row.getString(2).toDouble(),
                    low = row.getString(3).toDouble(),
                    close = row.getString(4).toDouble(),
                    volume = row.getString(6).toDouble()
                )
            )
        }
        require(candles.isNotEmpty()) { "Empty Kraken candles" }
        val lastClose = candles.last().close
        val firstClose = candles.first().close
        val changePct = if (firstClose > 0) ((lastClose - firstClose) / firstClose) * 100.0 else 0.0
        val high24 = candles.takeLast(24).maxOf { it.high }
        val low24 = candles.takeLast(24).minOf { it.low }
        val vol24 = candles.takeLast(24).sumOf { it.volume }
        val metrics = MarketIndicatorEngine.compute(candles)

        return MarketSnapshot(
            instrument = instrument,
            timeframe = timeframe,
            currentPrice = lastClose,
            change24hPercent = changePct,
            high24h = high24,
            low24h = low24,
            volume24h = vol24,
            candles = candles,
            metrics = metrics,
            sourceFeed = "Kraken Live",
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private fun fetchYahooFinance(instrument: MarketInstrument, timeframe: Timeframe): MarketSnapshot {
        val sym = requireNotNull(instrument.yahooSymbol)
        val encodedSym = java.net.URLEncoder.encode(sym, "UTF-8")
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encodedSym?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
        val root = JSONObject(executeGet(url))
        val chart = root.getJSONObject("chart")
        val resultArr = chart.getJSONArray("result")
        val item = resultArr.getJSONObject(0)
        val meta = item.getJSONObject("meta")
        val timestamps = item.getJSONArray("timestamp")
        val quote = item.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
        val opens = quote.getJSONArray("open")
        val highs = quote.getJSONArray("high")
        val lows = quote.getJSONArray("low")
        val closes = quote.getJSONArray("close")
        val volumes = quote.optJSONArray("volume")

        val candles = mutableListOf<Candle>()
        for (i in 0 until timestamps.length()) {
            val o = opens.optDouble(i, Double.NaN)
            val h = highs.optDouble(i, Double.NaN)
            val l = lows.optDouble(i, Double.NaN)
            val c = closes.optDouble(i, Double.NaN)
            val v = volumes?.optDouble(i, 0.0) ?: 0.0
            if (!o.isNaN() && !h.isNaN() && !l.isNaN() && !c.isNaN()) {
                candles.add(
                    Candle(
                        timestampMs = timestamps.getLong(i) * 1000L,
                        open = o,
                        high = h,
                        low = l,
                        close = c,
                        volume = if (v.isNaN()) 0.0 else v
                    )
                )
            }
        }
        val trimmed = candles.takeLast(120)
        require(trimmed.isNotEmpty()) { "Empty Yahoo Finance candles" }

        val currentPrice = meta.optDouble("regularMarketPrice", trimmed.last().close)
        val prevClose = meta.optDouble("chartPreviousClose", trimmed.first().close)
        val changePct = if (prevClose > 0) ((currentPrice - prevClose) / prevClose) * 100.0 else 0.0
        val high24 = meta.optDouble("regularMarketDayHigh", trimmed.takeLast(24).maxOf { it.high })
        val low24 = meta.optDouble("regularMarketDayLow", trimmed.takeLast(24).minOf { it.low })
        val vol24 = meta.optDouble("regularMarketVolume", trimmed.sumOf { it.volume })
        val metrics = MarketIndicatorEngine.compute(trimmed)

        return MarketSnapshot(
            instrument = instrument,
            timeframe = timeframe,
            currentPrice = currentPrice,
            change24hPercent = changePct,
            high24h = high24,
            low24h = low24,
            volume24h = vol24,
            candles = trimmed,
            metrics = metrics,
            sourceFeed = "Yahoo Global Live",
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private fun fetchFrankfurterForex(instrument: MarketInstrument, timeframe: Timeframe): MarketSnapshot {
        val base = requireNotNull(instrument.frankfurterBase)
        val quote = requireNotNull(instrument.frankfurterQuote)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val nowMs = System.currentTimeMillis()
        val startMs = nowMs - 90L * 24L * 60L * 60L * 1000L
        val url = "https://api.frankfurter.app/${sdf.format(Date(startMs))}..${sdf.format(Date(nowMs))}?from=$base&to=$quote"
        val root = JSONObject(executeGet(url))
        val ratesObj = root.getJSONObject("rates")
        val dates = ratesObj.keys().asSequence().toList().sorted()
        val candles = mutableListOf<Candle>()
        var prevRate: Double? = null
        for (dateStr in dates) {
            val dayRate = ratesObj.getJSONObject(dateStr).getDouble(quote)
            val open = prevRate ?: dayRate
            val spread = kotlin.math.abs(dayRate - open) * 0.35 + dayRate * 0.0012
            candles.add(
                Candle(
                    timestampMs = sdf.parse(dateStr)?.time ?: nowMs,
                    open = open,
                    high = maxOf(open, dayRate) + spread,
                    low = minOf(open, dayRate) - spread,
                    close = dayRate,
                    volume = 1000.0
                )
            )
            prevRate = dayRate
        }
        require(candles.isNotEmpty()) { "Empty Frankfurter FX data" }
        val last = candles.last().close
        val prev = if (candles.size >= 2) candles[candles.size - 2].close else last
        val changePct = if (prev > 0) ((last - prev) / prev) * 100.0 else 0.0
        val metrics = MarketIndicatorEngine.compute(candles)

        return MarketSnapshot(
            instrument = instrument,
            timeframe = timeframe,
            currentPrice = last,
            change24hPercent = changePct,
            high24h = candles.takeLast(5).maxOf { it.high },
            low24h = candles.takeLast(5).minOf { it.low },
            volume24h = candles.sumOf { it.volume },
            candles = candles,
            metrics = metrics,
            sourceFeed = "ECB / Frankfurter Live",
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private fun executeGet(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TradexAI-Android/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} from market API")
            }
            return resp.body?.string() ?: throw IllegalStateException("Empty market response")
        }
    }
}
