package com.example.domain.model

enum class SmartAgentMode {
    SINGLE,
    ALL_NINE
}

enum class LanguageMode(val code: String, val label: String) {
    AUTO("AUTO", "Auto"),
    EN("EN", "English"),
    HI("HI", "हिंदी"),
    HINGLISH("HINGLISH", "Hinglish")
}

enum class TradeSignalAction {
    BUY,
    SELL,
    WAIT
}

enum class AgentRunStatus {
    IDLE,
    ANALYZING,
    COMPLETED,
    SPEAKING,
    ERROR
}

data class AgentAnalysisResult(
    val agentId: String,
    val agentNumber: Int,
    val agentName: String,
    val decision: TradeSignalAction,
    val confidence: Int, // 0..100
    val headline: String,
    val keyLevel: String,
    val explanation: String,
    val spokenScript: String,
    val status: AgentRunStatus = AgentRunStatus.COMPLETED
)

data class MasterDecision(
    val symbol: String,
    val timeframe: String,
    val decision: TradeSignalAction,
    val confidence: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val takeProfit3: Double,
    val riskReward: String,
    val executiveSummary: String,
    val spokenSummary: String,
    val bullCount: Int,
    val bearCount: Int,
    val waitCount: Int
)

data class BoardroomSessionState(
    val mode: SmartAgentMode = SmartAgentMode.ALL_NINE,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val selectedAgentNumber: Int = 1, // 1..9 or 0 for Master AI
    val speakingAgentNumber: Int? = null,
    val speakingProgressText: String = "",
    val isAnalyzing: Boolean = false,
    val completedCount: Int = 0,
    val agentStatuses: Map<Int, AgentRunStatus> = (1..9).associateWith { AgentRunStatus.IDLE },
    val agentResults: Map<Int, AgentAnalysisResult> = emptyMap(),
    val masterStatus: AgentRunStatus = AgentRunStatus.IDLE,
    val masterDecision: MasterDecision? = null,
    val errorMessage: String? = null
)
