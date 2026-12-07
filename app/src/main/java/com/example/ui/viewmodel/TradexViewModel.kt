package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ParsedVoiceCommand
import com.example.core.VoiceCommandParser
import com.example.data.ai.AgentAiService
import com.example.data.export.ReportExportManager
import com.example.data.firebase.TradexFirestoreRepository
import com.example.data.market.MarketRepository
import com.example.data.voice.VoiceMeetingManager
import com.example.data.voice.VoiceQueueItem
import com.example.domain.model.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private const val TAG = "TradexViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class TradexViewModel(
    private val currentUserId: String,
    private val firestoreRepo: TradexFirestoreRepository,
    private val marketRepo: MarketRepository,
    private val aiService: AgentAiService,
    voiceManagerFactory: (kotlinx.coroutines.CoroutineScope) -> VoiceMeetingManager,
    private val exportManager: ReportExportManager
) : ViewModel() {

    private val voiceManager: VoiceMeetingManager = voiceManagerFactory(viewModelScope)

    private val _selectedCategory = MutableStateFlow(MarketCategory.CRYPTO)
    val selectedCategory: StateFlow<MarketCategory> = _selectedCategory.asStateFlow()

    private val _selectedInstrument = MutableStateFlow(GlobalMarkets.instruments.first())
    val selectedInstrument: StateFlow<MarketInstrument> = _selectedInstrument.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.M15)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _marketState = MutableStateFlow<UiState<MarketSnapshot>>(UiState.Loading)
    val marketState: StateFlow<UiState<MarketSnapshot>> = _marketState.asStateFlow()

    private val _boardroomState = MutableStateFlow(BoardroomSessionState())
    val boardroomState: StateFlow<BoardroomSessionState> = _boardroomState.asStateFlow()

    // Private Agent Chat & Voice Call State
    private val _privateAgentNumber = MutableStateFlow(1)
    val privateAgentNumber: StateFlow<Int> = _privateAgentNumber.asStateFlow()

    private val _privateStreamingText = MutableStateFlow("")
    val privateStreamingText: StateFlow<String> = _privateStreamingText.asStateFlow()

    private val _isPrivateSending = MutableStateFlow(false)
    val isPrivateSending: StateFlow<Boolean> = _isPrivateSending.asStateFlow()

    private val _privateCallActive = MutableStateFlow(false)
    val privateCallActive: StateFlow<Boolean> = _privateCallActive.asStateFlow()

    private val _toastBanner = MutableStateFlow<String?>(null)
    val toastBanner: StateFlow<String?> = _toastBanner.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val speakingAgentNumber: StateFlow<Int?> = voiceManager.speakingAgentNumber
    val lipSyncAmplitude: StateFlow<Float> = voiceManager.lipSyncAmplitude
    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val micLevel: StateFlow<Float> = voiceManager.micLevel
    val liveTranscript: StateFlow<String> = voiceManager.liveTranscript
    val isRecordingAudio: StateFlow<Boolean> = voiceManager.isRecordingAudio
    val playingRecordingName: StateFlow<String?> = voiceManager.playingRecordingName
    val voiceError: StateFlow<String?> = voiceManager.voiceError

    // Firestore-backed streams with Two-Tier CancellationException unwrapping
    val agentMemories: StateFlow<UiState<List<AgentMemoryDoc>>> = firestoreRepo
        .observeAgentMemories(currentUserId)
        .map<List<AgentMemoryDoc>, UiState<List<AgentMemoryDoc>>> { UiState.Success(it) }
        .catch { err -> emit(UiState.Error(unwrapFirestoreMsg(err, "Failed to load agent memories"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val privateChatMessages: StateFlow<UiState<List<AgentChatMessageDoc>>> = _privateAgentNumber
        .flatMapLatest { num ->
            val agentId = AgentRegistry.byNumber(num).id
            firestoreRepo.observeAgentMessages(currentUserId, agentId)
                .map<List<AgentChatMessageDoc>, UiState<List<AgentChatMessageDoc>>> { UiState.Success(it) }
                .catch { err -> emit(UiState.Error(unwrapFirestoreMsg(err, "Failed to load chat history"))) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val savedReports: StateFlow<UiState<List<TradingReportDoc>>> = firestoreRepo
        .observeReports(currentUserId)
        .map<List<TradingReportDoc>, UiState<List<TradingReportDoc>>> { UiState.Success(it) }
        .catch { err -> emit(UiState.Error(unwrapFirestoreMsg(err, "Failed to load saved reports"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val priceAlerts: StateFlow<UiState<List<PriceAlertDoc>>> = firestoreRepo
        .observeAlerts(currentUserId)
        .map<List<PriceAlertDoc>, UiState<List<PriceAlertDoc>>> { UiState.Success(it) }
        .catch { err -> emit(UiState.Error(unwrapFirestoreMsg(err, "Failed to load alerts"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val authorizedRecordings: StateFlow<UiState<List<AuthorizedRecordingDoc>>> = firestoreRepo
        .observeRecordings(currentUserId)
        .map<List<AuthorizedRecordingDoc>, UiState<List<AuthorizedRecordingDoc>>> { UiState.Success(it) }
        .catch { err -> emit(UiState.Error(unwrapFirestoreMsg(err, "Failed to load recordings"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private var activeAnalysisJob: Job? = null

    init {
        refreshMarketData()
        viewModelScope.launch {
            voiceManager.speakingAgentNumber.collect { speaker ->
                _boardroomState.update { it.copy(speakingAgentNumber = speaker) }
            }
        }
    }

    fun clearBanner() {
        _toastBanner.value = null
    }

    fun selectCategory(category: MarketCategory) {
        _selectedCategory.value = category
        val firstInCat = GlobalMarkets.instruments.firstOrNull { it.category == category }
        if (firstInCat != null && firstInCat.displaySymbol != _selectedInstrument.value.displaySymbol) {
            selectInstrument(firstInCat)
        }
    }

    fun selectInstrument(instrument: MarketInstrument) {
        _selectedInstrument.value = instrument
        _selectedCategory.value = instrument.category
        refreshMarketData()
    }

    fun selectTimeframe(timeframe: Timeframe) {
        _selectedTimeframe.value = timeframe
        refreshMarketData()
    }

    fun refreshMarketData() {
        val instrument = _selectedInstrument.value
        val tf = _selectedTimeframe.value
        viewModelScope.launch {
            _marketState.value = UiState.Loading
            val res = marketRepo.fetchLiveMarketSnapshot(instrument, tf)
            res.fold(
                onSuccess = { snap ->
                    _marketState.value = UiState.Success(snap)
                    evaluatePriceAlerts(snap)
                },
                onFailure = { e ->
                    _marketState.value = UiState.Error(e.localizedMessage ?: "Live market fetch failed")
                }
            )
        }
    }

    private fun evaluatePriceAlerts(snapshot: MarketSnapshot) {
        val currentList = (priceAlerts.value as? UiState.Success)?.data ?: return
        currentList.filter { it.active && !it.triggered && it.symbol == snapshot.instrument.displaySymbol }
            .forEach { alert ->
                val hit = (alert.condition == "ABOVE" && snapshot.currentPrice >= alert.targetPrice) ||
                    (alert.condition == "BELOW" && snapshot.currentPrice <= alert.targetPrice)
                if (hit && alert.id.isNotBlank()) {
                    viewModelScope.launch {
                        firestoreRepo.markAlertTriggered(currentUserId, alert.id)
                        _toastBanner.value = "ALERT HIT: ${alert.symbol} ${alert.condition} ${alert.targetPrice}"
                        voiceManager.speakSingle(
                            0,
                            "Price alert triggered on ${alert.symbol} at ${snapshot.currentPrice}.",
                            _boardroomState.value.languageMode
                        )
                    }
                }
            }
    }

    fun setSmartMode(mode: SmartAgentMode) {
        _boardroomState.update { it.copy(mode = mode) }
    }

    fun setLanguageMode(lang: LanguageMode) {
        _boardroomState.update { it.copy(languageMode = lang) }
    }

    fun selectBoardroomAgent(number: Int) {
        voiceManager.interruptSpeech()
        _boardroomState.update { it.copy(selectedAgentNumber = number.coerceIn(0, 9)) }
        _privateAgentNumber.value = number.coerceIn(0, 9)
    }

    fun selectPrivateAgent(number: Int) {
        _privateAgentNumber.value = number.coerceIn(0, 9)
    }

    fun handleCommandInput(rawCommand: String, autoSpeak: Boolean = true) {
        when (val parsed = VoiceCommandParser.parse(rawCommand)) {
            is ParsedVoiceCommand.InterruptSpeech -> {
                interruptVoiceMeeting()
            }
            is ParsedVoiceCommand.SelectMaster -> {
                selectBoardroomAgent(0)
                _toastBanner.value = "Focused Master AI (AURELIUS-M)"
            }
            is ParsedVoiceCommand.SelectAgent -> {
                selectBoardroomAgent(parsed.agentNumber)
                val agent = AgentRegistry.byNumber(parsed.agentNumber)
                _toastBanner.value = "Switched to Agent ${agent.number}: ${agent.codeName}"
                if (parsed.remainingQuery.isNotBlank()) {
                    _boardroomState.update { it.copy(mode = SmartAgentMode.SINGLE) }
                    runBoardroomAnalysis(parsed.remainingQuery, autoSpeak)
                }
            }
            is ParsedVoiceCommand.SwitchSymbol -> {
                val inst = GlobalMarkets.findBySymbol(parsed.symbol)
                selectInstrument(inst)
                _toastBanner.value = "Switched market to ${inst.displaySymbol}"
            }
            is ParsedVoiceCommand.SwitchTimeframe -> {
                val tf = Timeframe.entries.firstOrNull { it.label.equals(parsed.timeframe, ignoreCase = true) }
                if (tf != null) selectTimeframe(tf)
            }
            is ParsedVoiceCommand.RunAllNineAnalysis -> {
                _boardroomState.update { it.copy(mode = SmartAgentMode.ALL_NINE) }
                runBoardroomAnalysis(parsed.query, autoSpeak)
            }
            is ParsedVoiceCommand.GeneralQuery -> {
                runBoardroomAnalysis(parsed.query, autoSpeak)
            }
        }
    }

    fun runBoardroomAnalysis(userPrompt: String, autoSpeak: Boolean = true) {
        val snap = (_marketState.value as? UiState.Success)?.data
        if (snap == null) {
            _toastBanner.value = "Waiting for live market data before analysis."
            refreshMarketData()
            return
        }

        activeAnalysisJob?.cancel()
        voiceManager.interruptSpeech()

        val state = _boardroomState.value
        val memoriesMap = ((agentMemories.value as? UiState.Success)?.data ?: emptyList())
            .associate { it.agentId to it.memorySummary }

        activeAnalysisJob = viewModelScope.launch {
            if (state.mode == SmartAgentMode.SINGLE) {
                val targetNum = if (state.selectedAgentNumber in 1..9) state.selectedAgentNumber else 1
                val agent = AgentRegistry.byNumber(targetNum)
                _boardroomState.update {
                    it.copy(
                        isAnalyzing = true,
                        errorMessage = null,
                        agentStatuses = it.agentStatuses + (targetNum to AgentRunStatus.ANALYZING)
                    )
                }
                try {
                    val result = aiService.analyzeSingleAgent(
                        agent = agent,
                        snapshot = snap,
                        userPrompt = userPrompt,
                        memorySummary = memoriesMap[agent.id].orEmpty(),
                        languageMode = state.languageMode
                    )
                    _boardroomState.update {
                        it.copy(
                            isAnalyzing = false,
                            completedCount = it.agentResults.size,
                            agentStatuses = it.agentStatuses + (targetNum to AgentRunStatus.COMPLETED),
                            agentResults = it.agentResults + (targetNum to result)
                        )
                    }
                    persistAgentMemorySnapshot(agent, snap.instrument.displaySymbol, result.headline)
                    if (autoSpeak) {
                        voiceManager.speakSingle(targetNum, "${agent.shortName}: ${result.spokenScript}", state.languageMode)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Single agent analysis failed", e)
                    _boardroomState.update {
                        it.copy(
                            isAnalyzing = false,
                            agentStatuses = it.agentStatuses + (targetNum to AgentRunStatus.ERROR),
                            errorMessage = e.localizedMessage ?: "Agent analysis failed."
                        )
                    }
                }
            } else {
                // ALL 9 MODE: Activate all 9 simultaneously -> explain findings 1-by-1 via voice -> Master AI final decision
                _boardroomState.update {
                    it.copy(
                        isAnalyzing = true,
                        completedCount = 0,
                        errorMessage = null,
                        agentStatuses = (1..9).associateWith { AgentRunStatus.ANALYZING },
                        agentResults = emptyMap(),
                        masterStatus = AgentRunStatus.ANALYZING,
                        masterDecision = null
                    )
                }

                try {
                    val results = aiService.analyzeAllNineSimultaneously(
                        snapshot = snap,
                        userPrompt = userPrompt,
                        memoriesByAgentId = memoriesMap,
                        languageMode = state.languageMode,
                        onAgentStarted = { num ->
                            _boardroomState.update {
                                it.copy(agentStatuses = it.agentStatuses + (num to AgentRunStatus.ANALYZING))
                            }
                        },
                        onAgentCompleted = { res ->
                            _boardroomState.update { cur ->
                                val updated = cur.agentResults + (res.agentNumber to res)
                                cur.copy(
                                    completedCount = updated.size,
                                    agentStatuses = cur.agentStatuses + (res.agentNumber to AgentRunStatus.COMPLETED),
                                    agentResults = updated
                                )
                            }
                        },
                        onAgentFailed = { num, _ ->
                            _boardroomState.update {
                                it.copy(agentStatuses = it.agentStatuses + (num to AgentRunStatus.ERROR))
                            }
                        }
                    )

                    if (results.isEmpty()) {
                        _boardroomState.update {
                            it.copy(
                                isAnalyzing = false,
                                masterStatus = AgentRunStatus.ERROR,
                                errorMessage = "All agents failed to respond. Check network & App Check status."
                            )
                        }
                        return@launch
                    }

                    val masterDecision = aiService.synthesizeMasterDecision(
                        snapshot = snap,
                        agentResults = results,
                        userPrompt = userPrompt,
                        masterMemory = memoriesMap[AgentRegistry.masterAi.id].orEmpty(),
                        languageMode = state.languageMode
                    )

                    _boardroomState.update {
                        it.copy(
                            isAnalyzing = false,
                            masterStatus = AgentRunStatus.COMPLETED,
                            masterDecision = masterDecision
                        )
                    }

                    // Persist permanent memory summaries for agents + Master AI
                    results.forEach { res ->
                        persistAgentMemorySnapshot(
                            AgentRegistry.byNumber(res.agentNumber),
                            snap.instrument.displaySymbol,
                            "${res.decision.name} (${res.confidence}%): ${res.headline}"
                        )
                    }
                    persistAgentMemorySnapshot(
                        AgentRegistry.masterAi,
                        snap.instrument.displaySymbol,
                        "Final ${masterDecision.decision.name} (${masterDecision.confidence}%) Entry ${masterDecision.entryPrice}"
                    )

                    if (autoSpeak) {
                        val queue = results.map { res ->
                            val agent = AgentRegistry.byNumber(res.agentNumber)
                            VoiceQueueItem(
                                agentNumber = res.agentNumber,
                                text = "Agent ${res.agentNumber}, ${agent.shortName}: ${res.spokenScript}",
                                languageHint = state.languageMode
                            )
                        } + VoiceQueueItem(
                            agentNumber = 0,
                            text = "Master AI Aurelius final decision: ${masterDecision.decision.name} with ${masterDecision.confidence} percent confidence. ${masterDecision.spokenSummary}",
                            languageHint = state.languageMode
                        )
                        voiceManager.speakQueue(queue)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "All-9 boardroom analysis failed", e)
                    _boardroomState.update {
                        it.copy(
                            isAnalyzing = false,
                            masterStatus = AgentRunStatus.ERROR,
                            errorMessage = e.localizedMessage ?: "Boardroom analysis failed."
                        )
                    }
                }
            }
        }
    }

    private fun persistAgentMemorySnapshot(agent: AgentProfile, symbol: String, latestNote: String) {
        val currentMem = ((agentMemories.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.agentId == agent.id }?.memorySummary.orEmpty()
        val combined = buildString {
            append("[$symbol] $latestNote")
            if (currentMem.isNotBlank()) {
                append("\n")
                append(currentMem.take(2800))
            }
        }.take(4000)

        viewModelScope.launch {
            firestoreRepo.upsertAgentMemory(
                userId = currentUserId,
                agentId = agent.id,
                agentNumber = agent.number,
                memorySummary = combined,
                preferredLanguage = _boardroomState.value.languageMode.code,
                lastSymbol = symbol,
                incrementAnalysisCount = true
            )
        }
    }

    fun sendPrivateMessage(messageText: String, speakReply: Boolean = _privateCallActive.value) {
        val trimmed = messageText.trim()
        if (trimmed.isEmpty() || _isPrivateSending.value) return

        val agent = AgentRegistry.byNumber(_privateAgentNumber.value)
        val langCode = VoiceCommandParser.detectLanguageCode(trimmed)
        val snap = (_marketState.value as? UiState.Success)?.data
        val history = ((privateChatMessages.value as? UiState.Success)?.data ?: emptyList())
        val mem = ((agentMemories.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.agentId == agent.id }?.memorySummary.orEmpty()

        viewModelScope.launch {
            _isPrivateSending.value = true
            _privateStreamingText.value = ""

            firestoreRepo.addAgentMessage(
                userId = currentUserId,
                agentId = agent.id,
                role = "user",
                content = trimmed,
                language = langCode,
                symbol = snap?.instrument?.displaySymbol
            )

            try {
                var finalReply = ""
                aiService.streamPrivateAgentChat(
                    agent = agent,
                    userMessage = trimmed,
                    historyMessages = history,
                    memorySummary = mem,
                    snapshot = snap,
                    languageMode = _boardroomState.value.languageMode
                ).collect { streamed ->
                    finalReply = streamed
                    _privateStreamingText.value = streamed
                }

                if (finalReply.isNotBlank()) {
                    firestoreRepo.addAgentMessage(
                        userId = currentUserId,
                        agentId = agent.id,
                        role = "agent",
                        content = finalReply,
                        language = langCode,
                        symbol = snap?.instrument?.displaySymbol
                    )
                    persistAgentMemorySnapshot(
                        agent = agent,
                        symbol = snap?.instrument?.displaySymbol ?: "GLOBAL",
                        latestNote = "User asked: ${trimmed.take(120)} | Reply: ${finalReply.take(160)}"
                    )
                    if (speakReply) {
                        voiceManager.speakSingle(agent.number, finalReply.take(800), _boardroomState.value.languageMode)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Private chat failed", e)
                _toastBanner.value = e.localizedMessage ?: "Agent reply failed"
            } finally {
                _privateStreamingText.value = ""
                _isPrivateSending.value = false
            }
        }
    }

    fun togglePrivateCall(active: Boolean) {
        _privateCallActive.value = active
        if (!active) {
            voiceManager.interruptSpeech()
            if (isRecordingAudio.value) stopAndSaveAuthorizedRecording()
        } else {
            val agent = AgentRegistry.byNumber(_privateAgentNumber.value)
            voiceManager.speakSingle(
                agent.number,
                "Private voice line connected with ${agent.codeName}. How can I assist your trade?",
                _boardroomState.value.languageMode
            )
        }
    }

    fun startVoiceCommandCapture(forPrivateChat: Boolean = false) {
        voiceManager.startVoiceListening(_boardroomState.value.languageMode) { spoken ->
            if (forPrivateChat) {
                val parsed = VoiceCommandParser.parse(spoken)
                if (parsed is ParsedVoiceCommand.SelectAgent) {
                    selectPrivateAgent(parsed.agentNumber)
                    if (parsed.remainingQuery.isNotBlank()) {
                        sendPrivateMessage(parsed.remainingQuery, speakReply = true)
                    }
                } else if (parsed is ParsedVoiceCommand.InterruptSpeech) {
                    interruptVoiceMeeting()
                } else {
                    sendPrivateMessage(spoken, speakReply = true)
                }
            } else {
                handleCommandInput(spoken, autoSpeak = true)
            }
        }
    }

    fun stopVoiceCommandCapture() = voiceManager.stopVoiceListening()

    fun interruptVoiceMeeting() = voiceManager.interruptSpeech()

    fun skipCurrentSpeaker() = voiceManager.skipCurrentSpeaker()

    fun speakSingleAgentResult(agentNumber: Int) {
        val res = _boardroomState.value.agentResults[agentNumber] ?: return
        val agent = AgentRegistry.byNumber(agentNumber)
        voiceManager.speakSingle(agentNumber, "${agent.shortName}: ${res.spokenScript}", _boardroomState.value.languageMode)
    }

    fun startAuthorizedRecording(agentId: String) {
        val res = voiceManager.startAuthorizedRecording(agentId)
        res.fold(
            onSuccess = { _toastBanner.value = "Authorized recording started" },
            onFailure = { _toastBanner.value = it.localizedMessage ?: "Unable to start recording" }
        )
    }

    fun stopAndSaveAuthorizedRecording(agentId: String = AgentRegistry.byNumber(_privateAgentNumber.value).id) {
        val result = voiceManager.stopAuthorizedRecording(discard = false) ?: return
        val (fileName, durationSec) = result
        val agent = AgentRegistry.byId(agentId)
        viewModelScope.launch {
            firestoreRepo.saveRecordingMetadata(
                userId = currentUserId,
                title = "${agent.codeName} Authorized Session",
                agentId = agentId,
                durationSec = durationSec,
                fileName = fileName
            ).fold(
                onSuccess = { _toastBanner.value = "Recording saved (${durationSec}s)" },
                onFailure = { _toastBanner.value = "Failed to save recording metadata" }
            )
        }
    }

    fun toggleRecordingPlayback(fileName: String) = voiceManager.togglePlaybackRecording(fileName)

    fun deleteRecording(rec: AuthorizedRecordingDoc) {
        viewModelScope.launch {
            firestoreRepo.deleteRecordingMetadata(currentUserId, rec.id)
        }
    }

    fun saveBoardroomReportAndSnapshot(shareSnapshot: Boolean) {
        val snap = (_marketState.value as? UiState.Success)?.data
        val dec = _boardroomState.value.masterDecision
        val results = _boardroomState.value.agentResults.values.sortedBy { it.agentNumber }
        if (snap == null || dec == null) {
            _toastBanner.value = "Run All 9 Boardroom analysis first to save a report."
            return
        }

        viewModelScope.launch {
            val pngResult = exportManager.generateSnapshotPng(dec, results)
            val screenshotName = pngResult.getOrNull()?.name
            val agentDigest = results.joinToString("\n") { r ->
                "#${r.agentNumber} ${r.agentName}: ${r.decision.name} (${r.confidence}%) [${r.keyLevel}] - ${r.headline}"
            }

            val report = TradingReportDoc(
                userId = currentUserId,
                symbol = dec.symbol,
                marketCategory = snap.instrument.category.label,
                timeframe = dec.timeframe,
                decision = dec.decision.name,
                confidence = dec.confidence.toLong(),
                entryPrice = dec.entryPrice,
                stopLoss = dec.stopLoss,
                takeProfit1 = dec.takeProfit1,
                takeProfit2 = dec.takeProfit2,
                riskReward = dec.riskReward,
                masterSummary = dec.executiveSummary,
                agentFindingsSummary = agentDigest,
                screenshotFileName = screenshotName
            )

            firestoreRepo.saveTradingReport(currentUserId, report).fold(
                onSuccess = {
                    _toastBanner.value = if (screenshotName != null) {
                        "Report & snapshot saved to Vault"
                    } else {
                        "Trading report saved to Vault"
                    }
                    if (shareSnapshot) {
                        pngResult.getOrNull()?.let { file ->
                            exportManager.shareSnapshotFile(file, dec.symbol)
                        }
                    }
                },
                onFailure = { err ->
                    _toastBanner.value = err.localizedMessage ?: "Failed to save report"
                }
            )
        }
    }

    fun shareSavedReport(report: TradingReportDoc) {
        exportManager.shareSavedReportText(report)
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteReport(currentUserId, reportId)
        }
    }

    fun createPriceAlert(symbol: String, targetPrice: Double, condition: String, note: String) {
        viewModelScope.launch {
            firestoreRepo.createAlert(currentUserId, symbol, targetPrice, condition, note).fold(
                onSuccess = { _toastBanner.value = "Price alert armed for $symbol" },
                onFailure = { _toastBanner.value = it.localizedMessage ?: "Failed to create alert" }
            )
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteAlert(currentUserId, alertId)
        }
    }

    fun clearAgentMemoryAndHistory(agentId: String) {
        val agent = AgentRegistry.byId(agentId)
        viewModelScope.launch {
            firestoreRepo.clearAgentHistory(currentUserId, agentId)
            firestoreRepo.upsertAgentMemory(
                userId = currentUserId,
                agentId = agentId,
                agentNumber = agent.number,
                memorySummary = "",
                preferredLanguage = _boardroomState.value.languageMode.code,
                lastSymbol = null,
                incrementAnalysisCount = false
            )
            _toastBanner.value = "Cleared permanent memory for ${agent.codeName}"
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }

    private fun unwrapFirestoreMsg(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return (firestoreError ?: error).message ?: fallback
    }

    companion object {
        fun create(context: Context, currentUserId: String): TradexViewModel {
            val appCtx = context.applicationContext
            return TradexViewModel(
                currentUserId = currentUserId,
                firestoreRepo = TradexFirestoreRepository(appCtx),
                marketRepo = MarketRepository(),
                aiService = AgentAiService(),
                voiceManagerFactory = { vmScope -> VoiceMeetingManager(appCtx, vmScope) },
                exportManager = ReportExportManager(appCtx)
            )
        }
    }
}
