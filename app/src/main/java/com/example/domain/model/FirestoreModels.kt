package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class AgentMemoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = "",
    val agentNumber: Long = 0L,
    val memorySummary: String = "",
    val preferredLanguage: String = "AUTO",
    val lastSymbol: String? = null,
    val totalAnalyses: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = "",
    val role: String = "user",
    val content: String = "",
    val language: String = "EN",
    val symbol: String? = null,
    val signalDecision: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TradingReportDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val marketCategory: String = "",
    val timeframe: String = "",
    val decision: String = "WAIT",
    val confidence: Long = 0L,
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit1: Double = 0.0,
    val takeProfit2: Double = 0.0,
    val riskReward: String = "1:2.0",
    val masterSummary: String = "",
    val agentFindingsSummary: String = "",
    val screenshotFileName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PriceAlertDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val targetPrice: Double = 0.0,
    val condition: String = "ABOVE",
    val active: Boolean = true,
    val triggered: Boolean = false,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuthorizedRecordingDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val agentId: String = "",
    val durationSec: Long = 0L,
    val fileName: String = "",
    val authorized: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)
