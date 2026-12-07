package com.example.domain.model

enum class MarketCategory(val label: String) {
    CRYPTO("Crypto"),
    FOREX("Forex"),
    INDICES("Indices"),
    COMMODITIES("Commodities"),
    EQUITIES("Equities")
}

enum class Timeframe(val label: String, val binanceInterval: String, val yahooInterval: String, val yahooRange: String, val krakenMinutes: Int) {
    M1("1m", "1m", "1m", "1d", 1),
    M5("5m", "5m", "5m", "5d", 5),
    M15("15m", "15m", "15m", "5d", 15),
    H1("1h", "1h", "60m", "1mo", 60),
    H4("4h", "4h", "60m", "3mo", 240),
    D1("1D", "1d", "1d", "1y", 1440),
    W1("1W", "1w", "1wk", "5y", 10080)
}

data class MarketInstrument(
    val displaySymbol: String,
    val name: String,
    val category: MarketCategory,
    val binanceSymbol: String? = null,
    val krakenPair: String? = null,
    val yahooSymbol: String? = null,
    val frankfurterBase: String? = null,
    val frankfurterQuote: String? = null,
    val decimals: Int = 2
)

object GlobalMarkets {
    val instruments: List<MarketInstrument> = listOf(
        // Crypto
        MarketInstrument("BTC/USDT", "Bitcoin", MarketCategory.CRYPTO, binanceSymbol = "BTCUSDT", krakenPair = "XBTUSD", yahooSymbol = "BTC-USD", decimals = 2),
        MarketInstrument("ETH/USDT", "Ethereum", MarketCategory.CRYPTO, binanceSymbol = "ETHUSDT", krakenPair = "ETHUSD", yahooSymbol = "ETH-USD", decimals = 2),
        MarketInstrument("SOL/USDT", "Solana", MarketCategory.CRYPTO, binanceSymbol = "SOLUSDT", krakenPair = "SOLUSD", yahooSymbol = "SOL-USD", decimals = 2),
        MarketInstrument("XRP/USDT", "Ripple", MarketCategory.CRYPTO, binanceSymbol = "XRPUSDT", krakenPair = "XRPUSD", yahooSymbol = "XRP-USD", decimals = 4),
        MarketInstrument("BNB/USDT", "BNB", MarketCategory.CRYPTO, binanceSymbol = "BNBUSDT", yahooSymbol = "BNB-USD", decimals = 2),

        // Forex
        MarketInstrument("EUR/USD", "Euro / US Dollar", MarketCategory.FOREX, yahooSymbol = "EURUSD=X", frankfurterBase = "EUR", frankfurterQuote = "USD", decimals = 5),
        MarketInstrument("GBP/USD", "British Pound / USD", MarketCategory.FOREX, yahooSymbol = "GBPUSD=X", frankfurterBase = "GBP", frankfurterQuote = "USD", decimals = 5),
        MarketInstrument("USD/JPY", "US Dollar / Yen", MarketCategory.FOREX, yahooSymbol = "USDJPY=X", frankfurterBase = "USD", frankfurterQuote = "JPY", decimals = 3),
        MarketInstrument("USD/INR", "US Dollar / Rupee", MarketCategory.FOREX, yahooSymbol = "INR=X", frankfurterBase = "USD", frankfurterQuote = "INR", decimals = 4),
        MarketInstrument("AUD/USD", "Australian Dollar / USD", MarketCategory.FOREX, yahooSymbol = "AUDUSD=X", frankfurterBase = "AUD", frankfurterQuote = "USD", decimals = 5),

        // Commodities
        MarketInstrument("XAU/USD", "Gold Futures", MarketCategory.COMMODITIES, yahooSymbol = "GC=F", decimals = 2),
        MarketInstrument("XAG/USD", "Silver Futures", MarketCategory.COMMODITIES, yahooSymbol = "SI=F", decimals = 3),
        MarketInstrument("WTI/USD", "Crude Oil WTI", MarketCategory.COMMODITIES, yahooSymbol = "CL=F", decimals = 2),

        // Global Indices
        MarketInstrument("S&P 500", "US S&P 500 Index", MarketCategory.INDICES, yahooSymbol = "^GSPC", decimals = 2),
        MarketInstrument("NASDAQ", "NASDAQ Composite", MarketCategory.INDICES, yahooSymbol = "^IXIC", decimals = 2),
        MarketInstrument("NIFTY 50", "India NIFTY 50", MarketCategory.INDICES, yahooSymbol = "^NSEI", decimals = 2),
        MarketInstrument("BANKNIFTY", "India Bank Nifty", MarketCategory.INDICES, yahooSymbol = "^NSEBANK", decimals = 2),
        MarketInstrument("DAX", "Germany DAX 40", MarketCategory.INDICES, yahooSymbol = "^GDAXI", decimals = 2),

        // Global Equities
        MarketInstrument("NVDA", "NVIDIA Corp", MarketCategory.EQUITIES, yahooSymbol = "NVDA", decimals = 2),
        MarketInstrument("AAPL", "Apple Inc", MarketCategory.EQUITIES, yahooSymbol = "AAPL", decimals = 2),
        MarketInstrument("TSLA", "Tesla Inc", MarketCategory.EQUITIES, yahooSymbol = "TSLA", decimals = 2),
        MarketInstrument("RELIANCE.NS", "Reliance Industries", MarketCategory.EQUITIES, yahooSymbol = "RELIANCE.NS", decimals = 2),
        MarketInstrument("TCS.NS", "Tata Consultancy", MarketCategory.EQUITIES, yahooSymbol = "TCS.NS", decimals = 2)
    )

    fun findBySymbol(symbol: String): MarketInstrument =
        instruments.firstOrNull { it.displaySymbol.equals(symbol, ignoreCase = true) } ?: instruments.first()
}

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class FairValueGap(
    val startIndex: Int,
    val endIndex: Int,
    val top: Double,
    val bottom: Double,
    val bullish: Boolean
)

data class OrderBlockZone(
    val candleIndex: Int,
    val high: Double,
    val low: Double,
    val bullish: Boolean
)

data class TechnicalQuantMetrics(
    val ema20: Double,
    val ema50: Double,
    val ema200: Double,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val atr14: Double,
    val bollingerUpper: Double,
    val bollingerLower: Double,
    val vwap: Double,
    val zScore20: Double,
    val swingHigh: Double,
    val swingLow: Double,
    val marketStructure: String, // e.g., "Bullish BOS", "Bearish CHoCH", "Consolidation"
    val liquiditySweep: String, // e.g., "SSL Swept Below Swing Low", "BSL Swept Above Equal Highs", "Balanced"
    val premiumDiscountZone: String, // "Discount (<50%)" or "Premium (>50%)"
    val fvgs: List<FairValueGap>,
    val orderBlocks: List<OrderBlockZone>,
    val volumeProfilePoc: Double,
    val bullishProbabilityScore: Int // 0..100 derived quantitatively
)

data class MarketSnapshot(
    val instrument: MarketInstrument,
    val timeframe: Timeframe,
    val currentPrice: Double,
    val change24hPercent: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val candles: List<Candle>,
    val metrics: TechnicalQuantMetrics,
    val sourceFeed: String,
    val fetchedAtMs: Long
)
