package com.example.core

sealed interface ParsedVoiceCommand {
    data class SelectAgent(val agentNumber: Int, val remainingQuery: String) : ParsedVoiceCommand
    data object SelectMaster : ParsedVoiceCommand
    data class RunAllNineAnalysis(val query: String) : ParsedVoiceCommand
    data object InterruptSpeech : ParsedVoiceCommand
    data class SwitchSymbol(val symbol: String) : ParsedVoiceCommand
    data class SwitchTimeframe(val timeframe: String) : ParsedVoiceCommand
    data class GeneralQuery(val query: String) : ParsedVoiceCommand
}

object VoiceCommandParser {

    private val stopWords = setOf(
        "stop", "halt", "quiet", "silence", "pause", "interrupt",
        "रुको", "रुक", "बंद", "चुप", "रोको"
    )

    private val allNineTriggers = listOf(
        "all 9", "all nine", "all agents", "boardroom", "everyone", "meeting",
        "सभी 9", "सभी एजेंट", "सब लोग", "मीटिंग", "sabhi", "all"
    )

    private val agentNumberRegex = Regex(
        """(?:agent|एजेंट|number|no\.?|seat|#)\s*([1-9])\b""",
        RegexOption.IGNORE_CASE
    )

    private val leadingDigitRegex = Regex("""^\s*([1-9])(?:\s+(.*))?$""")

    private val hindiDigitMap = mapOf(
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5,
        "पाँच" to 5, "छह" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9
    )

    private val symbolAliases = mapOf(
        "btc" to "BTC/USDT", "bitcoin" to "BTC/USDT", "बिटकॉइन" to "BTC/USDT",
        "eth" to "ETH/USDT", "ethereum" to "ETH/USDT",
        "sol" to "SOL/USDT", "solana" to "SOL/USDT",
        "xrp" to "XRP/USDT", "ripple" to "XRP/USDT",
        "gold" to "XAU/USD", "xau" to "XAU/USD", "सोना" to "XAU/USD",
        "oil" to "WTI/USD", "crude" to "WTI/USD",
        "eurusd" to "EUR/USD", "eur/usd" to "EUR/USD", "euro" to "EUR/USD",
        "gbpusd" to "GBP/USD", "gbp/usd" to "GBP/USD",
        "usdjpy" to "USD/JPY", "usd/jpy" to "USD/JPY",
        "usdinr" to "USD/INR", "usd/inr" to "USD/INR",
        "nifty" to "NIFTY 50", "निफ्टी" to "NIFTY 50",
        "s&p" to "S&P 500", "sp500" to "S&P 500", "spx" to "S&P 500",
        "nasdaq" to "NASDAQ", "qqq" to "NASDAQ",
        "nvidia" to "NVDA", "nvda" to "NVDA",
        "apple" to "AAPL", "aapl" to "AAPL",
        "reliance" to "RELIANCE.NS"
    )

    private val timeframeRegex = Regex("""\b(1m|5m|15m|1h|4h|1d|1w)\b""", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): ParsedVoiceCommand {
        val text = rawInput.trim()
        if (text.isEmpty()) return ParsedVoiceCommand.GeneralQuery("")

        val lower = text.lowercase()

        // 1. Immediate interrupt check
        if (stopWords.any { lower == it || lower.startsWith("$it ") || lower.endsWith(" $it") }) {
            return ParsedVoiceCommand.InterruptSpeech
        }

        // 2. Master AI selection
        if (lower == "master" || lower == "master ai" || lower == "aurelius" || lower == "agent 0") {
            return ParsedVoiceCommand.SelectMaster
        }

        // 3. Number-based Agent 1-9 command
        val explicitMatch = agentNumberRegex.find(text)
        if (explicitMatch != null) {
            val num = explicitMatch.groupValues[1].toIntOrNull()
            if (num in 1..9) {
                val remainder = text.removeRange(explicitMatch.range).trim()
                return ParsedVoiceCommand.SelectAgent(num!!, remainder)
            }
        }

        val leadingMatch = leadingDigitRegex.find(text)
        if (leadingMatch != null) {
            val num = leadingMatch.groupValues[1].toIntOrNull()
            if (num in 1..9) {
                return ParsedVoiceCommand.SelectAgent(num!!, leadingMatch.groupValues[2].trim())
            }
        }

        for ((word, num) in hindiDigitMap) {
            if (Regex("""(?:agent|एजेंट)\s+$word\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
                val cleaned = lower.replace(Regex("""(?:agent|एजेंट)\s+$word\b""", RegexOption.IGNORE_CASE), "").trim()
                return ParsedVoiceCommand.SelectAgent(num, cleaned)
            }
        }

        // 4. All 9 Mode trigger
        if (allNineTriggers.any { it in lower } && (lower.contains("analyze") || lower.contains("meeting") || lower.contains("all 9") || lower.contains("सभी"))) {
            return ParsedVoiceCommand.RunAllNineAnalysis(text)
        }

        // 5. Direct symbol switch if short command
        if (text.split(" ").size <= 3) {
            for ((alias, canonical) in symbolAliases) {
                if (lower.contains(alias) && (lower.startsWith("switch") || lower.startsWith("open") || lower.startsWith("show") || lower == alias)) {
                    return ParsedVoiceCommand.SwitchSymbol(canonical)
                }
            }
            val tfMatch = timeframeRegex.find(lower)
            if (tfMatch != null && (lower.startsWith("tf") || lower.startsWith("timeframe") || lower == tfMatch.value)) {
                val normalized = when (tfMatch.value.lowercase()) {
                    "1d" -> "1D"
                    "1w" -> "1W"
                    else -> tfMatch.value.lowercase()
                }
                return ParsedVoiceCommand.SwitchTimeframe(normalized)
            }
        }

        return ParsedVoiceCommand.GeneralQuery(text)
    }

    fun detectLanguageCode(text: String): String {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return "HI"
        val hinglishHints = listOf(
            "kya", "hai", "kaise", "karo", "batao", "samjhao", "khareed", "becho",
            "kitna", "bhai", "mera", "tera", "aaj", "market", "nahi", "haan"
        )
        val tokens = text.lowercase().split(Regex("""\W+"""))
        if (tokens.count { it in hinglishHints } >= 2) return "HINGLISH"
        return "EN"
    }
}
