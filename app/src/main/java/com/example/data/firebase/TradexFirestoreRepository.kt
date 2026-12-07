package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.AgentChatMessageDoc
import com.example.domain.model.AgentMemoryDoc
import com.example.domain.model.AuthorizedRecordingDoc
import com.example.domain.model.PriceAlertDoc
import com.example.domain.model.TradingReportDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TradexFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        }
        return uid
    }

    // --- 1. Agent Permanent Memory ---

    fun observeAgentMemories(userId: String): Flow<List<AgentMemoryDoc>> = flow {
        requireUserId(userId)
        val path = "users/$userId/agents"
        emitAll(
            db.collection("users").document(userId).collection("agents")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AgentMemoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun upsertAgentMemory(
        userId: String,
        agentId: String,
        agentNumber: Int,
        memorySummary: String,
        preferredLanguage: String,
        lastSymbol: String?,
        incrementAnalysisCount: Boolean
    ): Result<Unit> {
        val path = "users/$userId/agents/$agentId"
        return try {
            requireUserId(userId)
            val docRef = db.collection("users").document(userId).collection("agents").document(agentId)
            val existing = docRef.get().await()
            val safeSummary = memorySummary.take(4000)
            val safeLang = if (preferredLanguage in setOf("AUTO", "EN", "HI", "HINGLISH")) preferredLanguage else "AUTO"
            val safeSymbol = lastSymbol?.take(32)?.takeIf { it.isNotBlank() }

            if (existing.exists()) {
                val currentTotal = (existing.getLong("totalAnalyses") ?: 0L)
                val newTotal = if (incrementAnalysisCount) currentTotal + 1L else currentTotal
                val updateMap = mutableMapOf<String, Any>(
                    "memorySummary" to safeSummary,
                    "preferredLanguage" to safeLang,
                    "totalAnalyses" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeSymbol != null) {
                    updateMap["lastSymbol"] = safeSymbol
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any?>(
                    "userId" to userId,
                    "agentId" to agentId,
                    "agentNumber" to agentNumber.toLong(),
                    "memorySummary" to safeSummary,
                    "preferredLanguage" to safeLang,
                    "lastSymbol" to safeSymbol,
                    "totalAnalyses" to if (incrementAnalysisCount) 1L else 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 2. Private Agent Chat History ---

    fun observeAgentMessages(userId: String, agentId: String): Flow<List<AgentChatMessageDoc>> = flow {
        requireUserId(userId)
        val path = "users/$userId/agents/$agentId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("agents").document(agentId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AgentChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addAgentMessage(
        userId: String,
        agentId: String,
        role: String,
        content: String,
        language: String,
        symbol: String? = null,
        signalDecision: String? = null
    ): Result<Unit> {
        val colRef = db.collection("users").document(userId)
            .collection("agents").document(agentId)
            .collection("messages")
        val docRef = colRef.document()
        return try {
            requireUserId(userId)
            val safeRole = if (role == "agent") "agent" else "user"
            val safeContent = content.trim().take(8000)
            require(safeContent.isNotEmpty()) { "Message content cannot be empty" }
            val safeLang = language.take(20).ifBlank { "EN" }
            val safeSymbol = symbol?.take(32)?.takeIf { it.isNotBlank() }
            val safeSignal = signalDecision?.takeIf { it in setOf("BUY", "SELL", "WAIT", "NONE") }

            val payload = mapOf<String, Any?>(
                "userId" to userId,
                "agentId" to agentId,
                "role" to safeRole,
                "content" to safeContent,
                "language" to safeLang,
                "symbol" to safeSymbol,
                "signalDecision" to safeSignal,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearAgentHistory(userId: String, agentId: String): Result<Unit> {
        val path = "users/$userId/agents/$agentId/messages"
        return try {
            requireUserId(userId)
            val snap = db.collection("users").document(userId)
                .collection("agents").document(agentId)
                .collection("messages")
                .get()
                .await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 3. Saved Trading Reports ---

    fun observeReports(userId: String): Flow<List<TradingReportDoc>> = flow {
        requireUserId(userId)
        val path = "users/$userId/reports"
        emitAll(
            db.collection("users").document(userId).collection("reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TradingReportDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveTradingReport(
        userId: String,
        report: TradingReportDoc
    ): Result<String> {
        val docRef = db.collection("users").document(userId).collection("reports").document()
        return try {
            requireUserId(userId)
            val payload = mapOf<String, Any?>(
                "userId" to userId,
                "symbol" to report.symbol.take(32),
                "marketCategory" to report.marketCategory.take(32),
                "timeframe" to report.timeframe.take(16),
                "decision" to if (report.decision in setOf("BUY", "SELL", "WAIT")) report.decision else "WAIT",
                "confidence" to report.confidence.coerceIn(0L, 100L),
                "entryPrice" to report.entryPrice,
                "stopLoss" to report.stopLoss,
                "takeProfit1" to report.takeProfit1,
                "takeProfit2" to report.takeProfit2,
                "riskReward" to report.riskReward.take(32).ifBlank { "1:2.0" },
                "masterSummary" to report.masterSummary.take(8000).ifBlank { "Analysis saved." },
                "agentFindingsSummary" to report.agentFindingsSummary.take(12000).ifBlank { "All 9 agents evaluated." },
                "screenshotFileName" to report.screenshotFileName?.take(256)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(userId: String, reportId: String): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("reports").document(reportId)
        return try {
            requireUserId(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 4. Live Price Alerts ---

    fun observeAlerts(userId: String): Flow<List<PriceAlertDoc>> = flow {
        requireUserId(userId)
        val path = "users/$userId/alerts"
        emitAll(
            db.collection("users").document(userId).collection("alerts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PriceAlertDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createAlert(
        userId: String,
        symbol: String,
        targetPrice: Double,
        condition: String,
        note: String?
    ): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("alerts").document()
        return try {
            requireUserId(userId)
            require(targetPrice > 0.0) { "Target price must be greater than zero" }
            val safeCondition = if (condition == "BELOW") "BELOW" else "ABOVE"
            val payload = mapOf<String, Any?>(
                "userId" to userId,
                "symbol" to symbol.take(32),
                "targetPrice" to targetPrice,
                "condition" to safeCondition,
                "active" to true,
                "triggered" to false,
                "note" to note?.take(200)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markAlertTriggered(userId: String, alertId: String): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("alerts").document(alertId)
        return try {
            requireUserId(userId)
            docRef.update(
                mapOf(
                    "triggered" to true,
                    "active" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlert(userId: String, alertId: String): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("alerts").document(alertId)
        return try {
            requireUserId(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 5. Authorized Voice Recordings ---

    fun observeRecordings(userId: String): Flow<List<AuthorizedRecordingDoc>> = flow {
        requireUserId(userId)
        val path = "users/$userId/recordings"
        emitAll(
            db.collection("users").document(userId).collection("recordings")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuthorizedRecordingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveRecordingMetadata(
        userId: String,
        title: String,
        agentId: String,
        durationSec: Long,
        fileName: String
    ): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("recordings").document()
        return try {
            requireUserId(userId)
            val payload = mapOf<String, Any>(
                "userId" to userId,
                "title" to title.take(120).ifBlank { "Authorized Voice Session" },
                "agentId" to agentId.take(32),
                "durationSec" to durationSec.coerceAtLeast(0L),
                "fileName" to fileName.take(256),
                "authorized" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecordingMetadata(userId: String, recordingId: String): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("recordings").document(recordingId)
        return try {
            requireUserId(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
