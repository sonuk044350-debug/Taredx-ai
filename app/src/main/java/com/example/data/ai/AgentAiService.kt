package com.example.data.ai

import android.util.Log
import com.example.domain.model.AgentAnalysisResult
import com.example.domain.model.AgentChatMessageDoc
import com.example.domain.model.AgentProfile
import com.example.domain.model.AgentRegistry
import com.example.domain.model.AgentRunStatus
import com.example.domain.model.LanguageMode
import com.example.domain.model.MarketSnapshot
import com.example.domain.model.MasterDecision
import com.example.domain.model.TradeSignalAction
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AgentAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class AgentAiService {

    private val agentAnalysisSchema = Schema.obj(
        properties = mapOf(
            "decision" to Schema.enumeration(
                values = listOf("BUY", "SELL", "WAIT"),
                description = "Independent trade stance from this specialist agent"
            ),
            "confidence" to Schema.integer(description = "Confidence score 0 to 100"),
            "headline" to Schema.string(description = "Short 6-12 word institutional finding headline"),
            "keyLevel" to Schema.string(description = "Key price level or zone identified by this agent"),
            "explanation" to Schema.string(description = "Detailed analytical explanation citing live telemetry"),
            "spokenScript" to Schema.string(description = "Concise 2-sentence natural voice briefing for conference room TTS")
        )
    )

    private val masterDecisionSchema = Schema.obj(
        properties = mapOf(
            "decision" to Schema.enumeration(
                values = listOf("BUY", "SELL", "WAIT"),
                description = "Final Master AI consensus decision"
            ),
            "confidence" to Schema.integer(description = "Overall consensus probability 0 to 100"),
            "entryPrice" to Schema.double(description = "Recommended entry price near current market price"),
            "stopLoss" to Schema.double(description = "Invalidation stop loss price"),
            "takeProfit1" to Schema.double(description = "First target price"),
            "takeProfit2" to Schema.double(description = "Second target price"),
            "takeProfit3" to Schema.double(description = "Third extended target price"),
            "riskReward" to Schema.string(description = "Formatted risk-reward ratio like 1:2.6"),
            "executiveSummary" to Schema.string(description = "Comprehensive synthesis reconciling all 9 agents"),
            "spokenSummary" to Schema.string(description = "Crisp 2-3 sentence executive voice announcement for Master AI")
        )
    )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemInstructionText) },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun buildChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemInstructionText) },
        generationConfig = generationConfig {
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeSingleAgent(
        agent: AgentProfile,
        snapshot: MarketSnapshot,
        userPrompt: String,
        memorySummary: String,
        languageMode: LanguageMode
    ): AgentAnalysisResult {
        val sysPrompt = """
            ${agent.systemPrompt}
            Permanent Memory Context for this user: ${memorySummary.ifBlank { "No prior memory yet." }}
            Language Directive: ${languageDirective(languageMode, userPrompt)}
        """.trimIndent()

        val primary by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt, agentAnalysisSchema) }
        val fallback by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt, agentAnalysisSchema) }

        val marketBrief = formatMarketContext(snapshot)
        val promptText = """
            User Command / Question: ${userPrompt.ifBlank { "Analyze ${snapshot.instrument.displaySymbol} on ${snapshot.timeframe.label}" }}
            
            $marketBrief
            
            Provide your independent specialist analysis strictly from your domain (${agent.roleTitle}).
        """.trimIndent()

        val jsonStr = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                chunk.text?.let { buf.append(it) }
            }
            buf.toString()
        }

        val json = JSONObject(jsonStr)
        val decision = parseDecision(json.optString("decision", "WAIT"))
        return AgentAnalysisResult(
            agentId = agent.id,
            agentNumber = agent.number,
            agentName = agent.codeName,
            decision = decision,
            confidence = json.optInt("confidence", 65).coerceIn(5, 99),
            headline = json.optString("headline", "${agent.shortName} ${decision.name} bias"),
            keyLevel = json.optString("keyLevel", formatPrice(snapshot.currentPrice, snapshot.instrument.decimals)),
            explanation = json.optString("explanation", ""),
            spokenScript = json.optString("spokenScript", json.optString("headline", "")),
            status = AgentRunStatus.COMPLETED
        )
    }

    suspend fun analyzeAllNineSimultaneously(
        snapshot: MarketSnapshot,
        userPrompt: String,
        memoriesByAgentId: Map<String, String>,
        languageMode: LanguageMode,
        onAgentStarted: (Int) -> Unit,
        onAgentCompleted: (AgentAnalysisResult) -> Unit,
        onAgentFailed: (Int, Throwable) -> Unit
    ): List<AgentAnalysisResult> = coroutineScope {
        // Run all 9 independent agent services simultaneously with controlled concurrency
        // so all 9 complete smoothly without triggering burst socket drops.
        val semaphore = Semaphore(5)
        AgentRegistry.agents.map { agent ->
            async {
                semaphore.withPermit {
                    onAgentStarted(agent.number)
                    try {
                        val result = analyzeSingleAgent(
                            agent = agent,
                            snapshot = snapshot,
                            userPrompt = userPrompt,
                            memorySummary = memoriesByAgentId[agent.id].orEmpty(),
                            languageMode = languageMode
                        )
                        onAgentCompleted(result)
                        result
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Agent ${agent.number} failed", e)
                        onAgentFailed(agent.number, e)
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull().sortedBy { it.agentNumber }
    }

    suspend fun synthesizeMasterDecision(
        snapshot: MarketSnapshot,
        agentResults: List<AgentAnalysisResult>,
        userPrompt: String,
        masterMemory: String,
        languageMode: LanguageMode
    ): MasterDecision {
        val master = AgentRegistry.masterAi
        val sysPrompt = """
            ${master.systemPrompt}
            Permanent Memory Context: ${masterMemory.ifBlank { "No prior memory yet." }}
            Language Directive: ${languageDirective(languageMode, userPrompt)}
        """.trimIndent()

        val primary by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt, masterDecisionSchema) }
        val fallback by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt, masterDecisionSchema) }

        val findingsText = agentResults.joinToString("\n") { res ->
            "Agent ${res.agentNumber} (${res.agentName}): ${res.decision.name} (${res.confidence}%) | Key: ${res.keyLevel} | ${res.headline} — ${res.explanation}"
        }

        val promptText = """
            User Directive: ${userPrompt.ifBlank { "Deliver final boardroom decision on ${snapshot.instrument.displaySymbol}" }}
            
            ${formatMarketContext(snapshot)}
            
            INDEPENDENT REPORTS FROM ALL ${agentResults.size} AGENTS:
            $findingsText
            
            Synthesize these findings into exact execution levels grounded in current price ${snapshot.currentPrice} and ATR ${formatPrice(snapshot.metrics.atr14, snapshot.instrument.decimals)}.
        """.trimIndent()

        val jsonStr = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                chunk.text?.let { buf.append(it) }
            }
            buf.toString()
        }

        val json = JSONObject(jsonStr)
        val decision = parseDecision(json.optString("decision", "WAIT"))
        val bullCount = agentResults.count { it.decision == TradeSignalAction.BUY }
        val bearCount = agentResults.count { it.decision == TradeSignalAction.SELL }
        val waitCount = agentResults.count { it.decision == TradeSignalAction.WAIT }

        val price = snapshot.currentPrice
        val atr = snapshot.metrics.atr14.takeIf { it > 0.0 } ?: (price * 0.008)
        val entry = json.optDouble("entryPrice", price).takeIf { !it.isNaN() && it > 0.0 } ?: price
        val defaultSl = if (decision == TradeSignalAction.SELL) entry + atr * 1.3 else entry - atr * 1.3
        val defaultTp1 = if (decision == TradeSignalAction.SELL) entry - atr * 1.8 else entry + atr * 1.8
        val defaultTp2 = if (decision == TradeSignalAction.SELL) entry - atr * 3.0 else entry + atr * 3.0
        val defaultTp3 = if (decision == TradeSignalAction.SELL) entry - atr * 4.5 else entry + atr * 4.5

        return MasterDecision(
            symbol = snapshot.instrument.displaySymbol,
            timeframe = snapshot.timeframe.label,
            decision = decision,
            confidence = json.optInt("confidence", 72).coerceIn(10, 99),
            entryPrice = entry,
            stopLoss = json.optDouble("stopLoss", defaultSl).takeIf { !it.isNaN() && it > 0.0 } ?: defaultSl,
            takeProfit1 = json.optDouble("takeProfit1", defaultTp1).takeIf { !it.isNaN() && it > 0.0 } ?: defaultTp1,
            takeProfit2 = json.optDouble("takeProfit2", defaultTp2).takeIf { !it.isNaN() && it > 0.0 } ?: defaultTp2,
            takeProfit3 = json.optDouble("takeProfit3", defaultTp3).takeIf { !it.isNaN() && it > 0.0 } ?: defaultTp3,
            riskReward = json.optString("riskReward", "1:2.3"),
            executiveSummary = json.optString("executiveSummary", ""),
            spokenSummary = json.optString("spokenSummary", ""),
            bullCount = bullCount,
            bearCount = bearCount,
            waitCount = waitCount
        )
    }

    fun streamPrivateAgentChat(
        agent: AgentProfile,
        userMessage: String,
        historyMessages: List<AgentChatMessageDoc>,
        memorySummary: String,
        snapshot: MarketSnapshot?,
        languageMode: LanguageMode
    ): Flow<String> = flow {
        val marketBlock = snapshot?.let { formatMarketContext(it) } ?: "No live market chart loaded yet."
        val sysPrompt = """
            ${agent.systemPrompt}
            Permanent User Memory: ${memorySummary.ifBlank { "Fresh session." }}
            Current Active Market Context:
            $marketBlock
            Language Directive: ${languageDirective(languageMode, userMessage)}
            Respond directly in a natural, conversational yet expert institutional tone. If asked for a trade setup, include clear BUY/SELL/WAIT reasoning, Entry, SL, and Targets.
        """.trimIndent()

        val primary by lazy { buildChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, sysPrompt) }
        val fallback by lazy { buildChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sysPrompt) }

        val chatHistory: List<Content> = historyMessages.takeLast(14).map { msg ->
            content(if (msg.role == "agent") "model" else "user") {
                text(msg.content)
            }
        }

        val fullBuffer = StringBuilder()
        runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    fullBuffer.append(delta)
                    emit(fullBuffer.toString())
                }
            }
        }
    }

    private fun languageDirective(mode: LanguageMode, prompt: String): String = when (mode) {
        LanguageMode.HI -> "Reply strictly in natural Hindi (Devanagari script) while keeping trading tickers/terms clear (e.g., BUY, SELL, SL, Order Block)."
        LanguageMode.HINGLISH -> "Reply in natural Hinglish (conversational Hindi written in Latin script mixed with crisp English trading terminology)."
        LanguageMode.EN -> "Reply in crisp, clear English."
        LanguageMode.AUTO -> "Detect the user's language (English, Hindi Devanagari, or Hinglish/other language) from '$prompt' and reply in that exact same language."
    }

    private fun parseDecision(raw: String): TradeSignalAction = when (raw.uppercase(Locale.US).trim()) {
        "BUY", "LONG" -> TradeSignalAction.BUY
        "SELL", "SHORT" -> TradeSignalAction.SELL
        else -> TradeSignalAction.WAIT
    }

    private fun formatMarketContext(snapshot: MarketSnapshot): String {
        val m = snapshot.metrics
        val d = snapshot.instrument.decimals
        return """
            LIVE MARKET TELEMETRY (${snapshot.sourceFeed}):
            - Instrument: ${snapshot.instrument.displaySymbol} (${snapshot.instrument.name}) | Category: ${snapshot.instrument.category.label}
            - Timeframe: ${snapshot.timeframe.label}
            - Current Price: ${formatPrice(snapshot.currentPrice, d)} (24h Change: ${String.format(Locale.US, "%+.2f", snapshot.change24hPercent)}%)
            - 24h Range: Low ${formatPrice(snapshot.low24h, d)} — High ${formatPrice(snapshot.high24h, d)}
            - Structure (SMC): ${m.marketStructure} | Zone: ${m.premiumDiscountZone}
            - Liquidity (ICT): ${m.liquiditySweep} | Fair Value Gaps: ${m.fvgs.size} | Order Blocks: ${m.orderBlocks.size}
            - Key Swing Range: Low ${formatPrice(m.swingLow, d)} — High ${formatPrice(m.swingHigh, d)}
            - EMA 20 / 50 / 200: ${formatPrice(m.ema20, d)} / ${formatPrice(m.ema50, d)} / ${formatPrice(m.ema200, d)}
            - RSI(14): ${String.format(Locale.US, "%.1f", m.rsi14)} | MACD Hist: ${String.format(Locale.US, "%.4f", m.macdHistogram)}
            - ATR(14): ${formatPrice(m.atr14, d)} | Z-Score(20): ${String.format(Locale.US, "%.2f", m.zScore20)}
            - VWAP: ${formatPrice(m.vwap, d)} | Volume Profile POC: ${formatPrice(m.volumeProfilePoc, d)}
            - Bollinger Bands: [${formatPrice(m.bollingerLower, d)}, ${formatPrice(m.bollingerUpper, d)}]
            - Quant Bullish Score: ${m.bullishProbabilityScore}/100
        """.trimIndent()
    }

    private fun formatPrice(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals.coerceIn(2, 5)}f", value)
}
