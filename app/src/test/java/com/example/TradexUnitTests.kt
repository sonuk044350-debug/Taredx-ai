package com.example

import com.example.core.ParsedVoiceCommand
import com.example.core.VoiceCommandParser
import com.example.data.market.MarketIndicatorEngine
import com.example.domain.model.AgentRegistry
import com.example.domain.model.Candle
import com.example.domain.model.GlobalMarkets
import org.junit.Assert.*
import org.junit.Test

class TradexUnitTests {

    @Test
    fun `agent registry has 9 unique numbered agents plus master ai`() {
        assertEquals(9, AgentRegistry.agents.size)
        assertEquals((1..9).toList(), AgentRegistry.agents.map { it.number })
        assertEquals(0, AgentRegistry.masterAi.number)
        assertEquals(10, AgentRegistry.allIncludingMaster.map { it.codeName }.distinct().size)
    }

    @Test
    fun `voice command parser handles english hindi number commands and interrupts`() {
        val cmd1 = VoiceCommandParser.parse("Agent 4 check price action")
        assertTrue(cmd1 is ParsedVoiceCommand.SelectAgent)
        assertEquals(4, (cmd1 as ParsedVoiceCommand.SelectAgent).agentNumber)
        assertEquals("check price action", cmd1.remainingQuery)

        val cmd2 = VoiceCommandParser.parse("एजेंट 7 रिस्क बताओ")
        assertTrue(cmd2 is ParsedVoiceCommand.SelectAgent)
        assertEquals(7, (cmd2 as ParsedVoiceCommand.SelectAgent).agentNumber)

        val stopEn = VoiceCommandParser.parse("stop")
        assertTrue(stopEn is ParsedVoiceCommand.InterruptSpeech)

        val stopHi = VoiceCommandParser.parse("रुको")
        assertTrue(stopHi is ParsedVoiceCommand.InterruptSpeech)

        val all9 = VoiceCommandParser.parse("All 9 analyze BTC/USDT")
        assertTrue(all9 is ParsedVoiceCommand.RunAllNineAnalysis)

        assertEquals("HI", VoiceCommandParser.detectLanguageCode("बिटकॉइन का ट्रेंड क्या है?"))
        assertEquals("HINGLISH", VoiceCommandParser.detectLanguageCode("aaj market kya hai bhai batao"))
        assertEquals("EN", VoiceCommandParser.detectLanguageCode("Analyze BTC liquidity sweep"))
    }

    @Test
    fun `market indicator engine computes valid smc ict and quant metrics`() {
        val candles = (0 until 60).map { idx ->
            val base = 100.0 + idx * 0.45
            Candle(
                timestampMs = 1_700_000_000_000L + idx * 60_000L,
                open = base,
                high = base + 1.2,
                low = base - 0.8,
                close = base + 0.5,
                volume = 500.0 + idx * 10.0
            )
        }
        val metrics = MarketIndicatorEngine.compute(candles)
        assertTrue(metrics.ema20 > metrics.ema50)
        assertTrue(metrics.rsi14 in 0.0..100.0)
        assertTrue(metrics.atr14 > 0.0)
        assertTrue(metrics.bullishProbabilityScore in 5..95)
        assertFalse(metrics.zScore20.isNaN())
        assertTrue(GlobalMarkets.instruments.size >= 20)
    }
}
