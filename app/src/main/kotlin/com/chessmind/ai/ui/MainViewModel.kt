package com.chessmind.ai.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chessmind.ai.core.ai.AiConfig
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.codec.PgnExporter
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.chess.rules.MoveGenerator
import com.chessmind.ai.core.chess.tactics.ArrowRole
import com.chessmind.ai.core.chess.tactics.HighlightArrow
import com.chessmind.ai.core.data.repository.AnalysisSource
import com.chessmind.ai.core.data.repository.SavedAnalysis
import com.chessmind.ai.core.data.settings.AppSettings
import com.chessmind.ai.core.data.settings.AppVisualTheme
import com.chessmind.ai.core.data.settings.OverlayPreferences
import com.chessmind.ai.core.engine.model.AnalysisSnapshot
import com.chessmind.ai.core.engine.model.EngineConfig
import com.chessmind.ai.core.engine.model.EngineState
import com.chessmind.ai.core.vision.OpenCvInitializer
import com.chessmind.ai.core.vision.model.BoardThemePreset
import com.chessmind.ai.core.vision.model.VisionRuntimeState
import com.chessmind.ai.di.AppContainer
import com.chessmind.ai.feature.overlay.OverlayBridge
import com.chessmind.ai.util.BitmapDecoder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class HistoryFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    WHITE("White"),
    BLACK("Black"),
    SCREENSHOT("Scans"),
}

data class RecognitionBanner(
    val overallConfidencePct: Int,
    val method: String,
    val usedCalibratedTemplates: Boolean,
    val warnings: List<String>,
    val processingTimeMs: Long,
)

data class AiTestStatus(
    val isTesting: Boolean = false,
    val message: String? = null,
    val isSuccess: Boolean = false,
)

data class SessionUiState(
    val userSide: Side = Side.WHITE,
    val boardOrientation: Side = Side.WHITE,
    val basePosition: ChessPosition = ChessPosition.starting(),
    val displayPosition: ChessPosition = ChessPosition.starting(),
    val source: AnalysisSource = AnalysisSource.MANUAL,
    val snapshot: AnalysisSnapshot? = null,
    val savedRecordId: Long? = null,
    val selectedSquare: Square? = null,
    val legalTargets: Set<Square> = emptySet(),
    val lastMoveSquares: Set<Square> = emptySet(),
    val focusSquares: Set<Square> = emptySet(),
    val extraArrows: List<HighlightArrow> = emptyList(),
    val uncertainSquares: Set<Square> = emptySet(),
    val selectedLineMultiPv: Int = 1,
    val previewStepIndex: Int = 0, // 0 = basePosition, 1..N = along selected PV line
    val isRecognizing: Boolean = false,
    val recognitionBanner: RecognitionBanner? = null,
    val aiExplanation: String? = null,
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val statusBanner: String? = null,
    val isSavedFeedback: Boolean = false,
    val showBoardEditor: Boolean = false,
    val showFenDialog: Boolean = false,
    val calibratedThemes: List<String> = emptyList(),
    val calibrationStatus: String? = null,
    val aiTestStatus: AiTestStatus = AiTestStatus(),
    val showCandidateArrows: Boolean = true,
    val showThreatArrows: Boolean = true,
) {
    val activePvLine get() = snapshot?.candidateLines?.firstOrNull { it.multiPv == selectedLineMultiPv }
        ?: snapshot?.candidateLines?.firstOrNull()
    val isPreviewingVariation: Boolean get() = previewStepIndex > 0
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val engineState: StateFlow<EngineState> = container.stockfishEngine.state
    val visionState: StateFlow<VisionRuntimeState> = OpenCvInitializer.state
    val visionMessage: StateFlow<String> = OpenCvInitializer.detailMessage
    val isOverlayRunning: StateFlow<Boolean> = OverlayBridge.isOverlayRunning
    val isProjectionActive: StateFlow<Boolean> = OverlayBridge.isProjectionActive

    val recentHistory: StateFlow<List<SavedAnalysis>> = container.historyRepository.observeRecent(5)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalHistoryCount: StateFlow<Int> = container.historyRepository.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    val historyItems: StateFlow<List<SavedAnalysis>> = _historyQuery
        .flatMapLatest { q -> container.historyRepository.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _session = MutableStateFlow(
        SessionUiState(
            calibratedThemes = container.templateLibrary.listCalibratedThemes(),
        )
    )
    val session: StateFlow<SessionUiState> = _session.asStateFlow()

    private var analysisJob: Job? = null

    init {
        viewModelScope.launch {
            // Warm up Stockfish in the background so Start Analysis feels instant
            val cfg = settings.value.engineConfig
            container.stockfishEngine.initialize(cfg)
        }
        viewModelScope.launch {
            container.settingsRepository.settings.collect { s ->
                OverlayBridge.setActiveUserSide(s.lastSelectedSide)
                _session.update {
                    it.copy(
                        showCandidateArrows = s.showCandidateArrows,
                        showThreatArrows = s.showThreatArrows,
                    )
                }
            }
        }
    }

    fun selectUserSide(side: Side) {
        OverlayBridge.setActiveUserSide(side)
        viewModelScope.launch {
            container.settingsRepository.updateLastSelectedSide(side)
        }
        _session.update {
            it.copy(
                userSide = side,
                boardOrientation = side,
            )
        }
        // Re-evaluate tactical perspective if a session is open
        if (_session.value.snapshot != null) {
            runEngineAnalysis(_session.value.basePosition, side, _session.value.source)
        }
    }

    fun acknowledgePracticeMode() {
        viewModelScope.launch {
            container.settingsRepository.acknowledgePracticeMode()
        }
    }

    fun startFreshSession(
        position: ChessPosition = ChessPosition.starting(),
        source: AnalysisSource = AnalysisSource.MANUAL,
        side: Side = _session.value.userSide,
    ) {
        OverlayBridge.setActiveUserSide(side)
        _session.update {
            it.copy(
                userSide = side,
                boardOrientation = side,
                basePosition = position,
                displayPosition = position,
                source = source,
                savedRecordId = null,
                selectedSquare = null,
                legalTargets = emptySet(),
                lastMoveSquares = emptySet(),
                focusSquares = emptySet(),
                extraArrows = emptyList(),
                uncertainSquares = if (source == AnalysisSource.SCREENSHOT || source == AnalysisSource.CAPTURE) it.uncertainSquares else emptySet(),
                recognitionBanner = if (source == AnalysisSource.SCREENSHOT || source == AnalysisSource.CAPTURE) it.recognitionBanner else null,
                selectedLineMultiPv = 1,
                previewStepIndex = 0,
                aiExplanation = null,
                aiError = null,
                statusBanner = null,
                isSavedFeedback = false,
            )
        }
        runEngineAnalysis(position, side, source)
    }

    fun applyFenAndAnalyze(fenText: String, userSide: Side = _session.value.userSide): Result<Unit> {
        return FenParser.tryParse(fenText).map { pos ->
            _session.update { it.copy(showFenDialog = false) }
            startFreshSession(pos, AnalysisSource.FEN, userSide)
        }
    }

    fun importScreenshotAndAnalyze(
        context: Context,
        uri: Uri,
        userSide: Side = _session.value.userSide,
        sideToMove: Side = userSide,
        onReady: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _session.update {
                it.copy(
                    userSide = userSide,
                    boardOrientation = userSide,
                    isRecognizing = true,
                    statusBanner = "Scanning chessboard with OpenCV...",
                    uncertainSquares = emptySet(),
                    recognitionBanner = null,
                )
            }
            val decodeResult = BitmapDecoder.decodeSoftwareBitmap(context, uri)
            val bitmap = decodeResult.getOrElse { err ->
                _session.update {
                    it.copy(
                        isRecognizing = false,
                        statusBanner = err.message ?: "Unable to read image",
                    )
                }
                return@launch
            }
            try {
                val curSettings = settings.value
                val recResult = container.recognitionPipeline.recognize(
                    screenshot = bitmap,
                    userSideBottom = userSide,
                    sideToMove = sideToMove,
                    themePreset = curSettings.boardThemePreset,
                    confidenceWarningThreshold = curSettings.confidenceWarningThreshold,
                )
                recResult.onSuccess { rec ->
                    val uncertainSet = rec.uncertainSquares.mapNotNull { Square.tryFromAlgebraic(it) }.toSet()
                    _session.update {
                        it.copy(
                            isRecognizing = false,
                            userSide = userSide,
                            boardOrientation = userSide,
                            basePosition = rec.position,
                            displayPosition = rec.position,
                            source = AnalysisSource.SCREENSHOT,
                            uncertainSquares = uncertainSet,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMoveSquares = emptySet(),
                            focusSquares = emptySet(),
                            extraArrows = emptyList(),
                            previewStepIndex = 0,
                            savedRecordId = null,
                            aiExplanation = null,
                            aiError = null,
                            statusBanner = null,
                            recognitionBanner = RecognitionBanner(
                                overallConfidencePct = (rec.overallConfidence * 100f).roundToInt(),
                                method = rec.bounds?.detectionMethod ?: "OpenCV",
                                usedCalibratedTemplates = rec.usedCalibratedTemplates,
                                warnings = rec.warnings,
                                processingTimeMs = rec.processingTimeMs,
                            ),
                        )
                    }
                    rec.warpedPreview?.recycle()
                    onReady()
                    runEngineAnalysis(rec.position, userSide, AnalysisSource.SCREENSHOT)
                }.onFailure { err ->
                    _session.update {
                        it.copy(
                            isRecognizing = false,
                            statusBanner = err.message ?: "Could not recognize chessboard.",
                        )
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    fun calibrateThemeFromScreenshot(
        context: Context,
        uri: Uri,
        themePreset: BoardThemePreset,
        sideBottom: Side,
    ) {
        viewModelScope.launch {
            _session.update { it.copy(calibrationStatus = "Calibrating ${themePreset.displayName}...") }
            val bmp = BitmapDecoder.decodeSoftwareBitmap(context, uri).getOrElse { err ->
                _session.update { it.copy(calibrationStatus = "Failed to load image: ${err.message}") }
                return@launch
            }
            try {
                val res = container.recognitionPipeline.calibrateFromStartingPosition(bmp, sideBottom, themePreset)
                _session.update {
                    it.copy(
                        calibrationStatus = res.message,
                        calibratedThemes = container.templateLibrary.listCalibratedThemes(),
                    )
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    fun clearCalibratedTheme(themeId: String) {
        container.templateLibrary.clearCalibratedTheme(themeId)
        _session.update {
            it.copy(
                calibratedThemes = container.templateLibrary.listCalibratedThemes(),
                calibrationStatus = "Cleared calibration for $themeId",
            )
        }
    }

    fun openSavedAnalysis(saved: SavedAnalysis) {
        val pos = FenParser.tryParse(saved.fen).getOrElse { ChessPosition.starting() }
        val snap = AnalysisSnapshot(
            fen = saved.fen,
            userSide = saved.userSide,
            sideToMove = saved.sideToMove,
            engineName = saved.engineName,
            isSearching = false,
            isComplete = true,
            currentDepth = saved.depth,
            targetDepth = saved.depth,
            bestMoveUci = saved.bestMoveUci,
            bestMoveSan = saved.bestMoveSan,
            candidateLines = saved.candidateLines,
            tactics = saved.tactics,
            threats = saved.threats,
            defenses = saved.defenses,
            material = com.chessmind.ai.core.chess.tactics.TacticalAnalyzer.computeMaterial(pos),
            elapsedMs = 0L,
            timestampMs = saved.createdAtMs,
        )
        _session.update {
            it.copy(
                userSide = saved.userSide,
                boardOrientation = saved.userSide,
                basePosition = pos,
                displayPosition = pos,
                source = saved.source,
                snapshot = snap,
                savedRecordId = saved.id,
                selectedSquare = null,
                legalTargets = emptySet(),
                lastMoveSquares = emptySet(),
                focusSquares = emptySet(),
                extraArrows = emptyList(),
                uncertainSquares = emptySet(),
                recognitionBanner = null,
                selectedLineMultiPv = 1,
                previewStepIndex = 0,
                aiExplanation = saved.aiExplanation,
                aiError = null,
                statusBanner = "Loaded from history · Tap Re-analyze to deepen search",
                isSavedFeedback = true,
            )
        }
    }

    fun reanalyzeCurrentPosition() {
        val cur = _session.value
        runEngineAnalysis(cur.basePosition, cur.userSide, cur.source)
    }

    fun stopEngineSearch() {
        analysisJob?.cancel()
        viewModelScope.launch { container.stockfishEngine.stopAnalysis() }
    }

    fun flipOrientation() {
        _session.update { it.copy(boardOrientation = it.boardOrientation.opposite()) }
    }

    fun toggleSideToMove() {
        val next = _session.value.basePosition.copy(sideToMove = _session.value.basePosition.sideToMove.opposite())
        startFreshSession(next, _session.value.source, _session.value.userSide)
    }

    fun onSquareTap(square: Square) {
        val cur = _session.value
        val activePos = cur.displayPosition

        // Make legal move if user tapped a highlighted destination
        if (cur.selectedSquare != null && square in cur.legalTargets) {
            val legal = MoveGenerator.generateLegalMovesFrom(activePos, cur.selectedSquare)
            val chosen = legal.firstOrNull { it.to == square && (it.promotion == null || it.promotion == com.chessmind.ai.core.chess.model.PieceType.QUEEN) }
            if (chosen != null) {
                val moved = MoveGenerator.applyMove(activePos, chosen)
                _session.update {
                    it.copy(
                        basePosition = moved,
                        displayPosition = moved,
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        lastMoveSquares = setOf(chosen.from, chosen.to),
                        focusSquares = emptySet(),
                        extraArrows = emptyList(),
                        previewStepIndex = 0,
                        savedRecordId = null,
                        aiExplanation = null,
                        aiError = null,
                        isSavedFeedback = false,
                    )
                }
                runEngineAnalysis(moved, cur.userSide, AnalysisSource.MANUAL)
                return
            }
        }

        val piece = activePos.pieceAt(square)
        if (piece != null && piece.side == activePos.sideToMove) {
            val targets = MoveGenerator.generateLegalMovesFrom(activePos, square).map { it.to }.toSet()
            _session.update {
                it.copy(
                    selectedSquare = square,
                    legalTargets = targets,
                )
            }
        } else {
            _session.update {
                it.copy(
                    selectedSquare = null,
                    legalTargets = emptySet(),
                )
            }
        }
    }

    fun selectCandidateLine(multiPv: Int) {
        val line = _session.value.snapshot?.candidateLines?.firstOrNull { it.multiPv == multiPv } ?: return
        _session.update {
            it.copy(
                selectedLineMultiPv = multiPv,
                previewStepIndex = 0,
                displayPosition = it.basePosition,
                focusSquares = emptySet(),
                extraArrows = listOfNotNull(
                    if (line.firstMoveFrom != null && line.firstMoveTo != null) {
                        HighlightArrow(line.firstMoveFrom.orEmpty(), line.firstMoveTo.orEmpty(), ArrowRole.BEST_MOVE)
                    } else null
                ),
                lastMoveSquares = emptySet(),
                selectedSquare = null,
                legalTargets = emptySet(),
            )
        }
    }

    fun stepVariation(stepIndex: Int) {
        val cur = _session.value
        val pv = cur.activePvLine?.pvUci.orEmpty()
        val clamped = stepIndex.coerceIn(0, pv.size)
        var pos = cur.basePosition
        var lastMove: Set<Square> = emptySet()
        for (i in 0 until clamped) {
            val uci = pv[i]
            val move = MoveGenerator.generateLegalMoves(pos).firstOrNull { it.uci.equals(uci, true) } ?: break
            lastMove = setOf(move.from, move.to)
            pos = MoveGenerator.applyMove(pos, move)
        }
        _session.update {
            it.copy(
                previewStepIndex = clamped,
                displayPosition = pos,
                lastMoveSquares = lastMove,
                selectedSquare = null,
                legalTargets = emptySet(),
            )
        }
    }

    fun highlightMotif(focusSquares: List<String>, arrows: List<HighlightArrow>) {
        _session.update {
            it.copy(
                displayPosition = it.basePosition,
                previewStepIndex = 0,
                focusSquares = focusSquares.mapNotNull { s -> Square.tryFromAlgebraic(s) }.toSet(),
                extraArrows = arrows,
                selectedSquare = null,
                legalTargets = emptySet(),
            )
        }
    }

    fun clearHighlights() {
        _session.update {
            it.copy(
                focusSquares = emptySet(),
                extraArrows = emptyList(),
                displayPosition = it.basePosition,
                previewStepIndex = 0,
            )
        }
    }

    fun showBoardEditor(visible: Boolean) {
        _session.update { it.copy(showBoardEditor = visible) }
    }

    fun showFenDialog(visible: Boolean) {
        _session.update { it.copy(showFenDialog = visible) }
    }

    fun applyEditedBoard(position: ChessPosition) {
        _session.update {
            it.copy(
                showBoardEditor = false,
                uncertainSquares = emptySet(),
                recognitionBanner = null,
            )
        }
        startFreshSession(position, AnalysisSource.MANUAL, _session.value.userSide)
    }

    fun requestAiExplanation() {
        val snap = _session.value.snapshot ?: return
        viewModelScope.launch {
            _session.update { it.copy(aiLoading = true, aiError = null) }
            val cfg = settings.value.aiConfig
            container.aiClient.explainPosition(cfg, snap)
                .onSuccess { res ->
                    _session.update {
                        it.copy(
                            aiLoading = false,
                            aiExplanation = res.text,
                            aiError = null,
                        )
                    }
                    _session.value.savedRecordId?.let { id ->
                        container.historyRepository.updateAiExplanation(id, res.text)
                    }
                }
                .onFailure { err ->
                    _session.update {
                        it.copy(
                            aiLoading = false,
                            aiError = err.message ?: "AI explanation failed.",
                        )
                    }
                }
        }
    }

    fun saveCurrentAnalysis() {
        val cur = _session.value
        val snap = cur.snapshot ?: return
        viewModelScope.launch {
            val id = container.historyRepository.saveSnapshot(
                snapshot = snap,
                source = cur.source,
                boardThemeId = settings.value.boardThemePreset.id,
                aiExplanation = cur.aiExplanation,
            )
            _session.update {
                it.copy(
                    savedRecordId = id,
                    isSavedFeedback = true,
                    statusBanner = "Saved to Analysis History",
                )
            }
        }
    }

    fun exportCurrentPgn(): String {
        val cur = _session.value
        val snap = cur.snapshot
        return PgnExporter.exportAnalysis(
            fen = cur.basePosition.toFen(),
            pvSan = cur.activePvLine?.pvSan.orEmpty(),
            evalLabel = snap?.scoreForUser?.format() ?: "0.00",
            engineName = snap?.engineName ?: "Stockfish",
            userSide = cur.userSide,
        )
    }

    fun toggleCandidateArrows() {
        val cur = settings.value
        viewModelScope.launch {
            container.settingsRepository.updateArrowVisibility(!cur.showCandidateArrows, cur.showThreatArrows)
        }
    }

    fun toggleThreatArrows() {
        val cur = settings.value
        viewModelScope.launch {
            container.settingsRepository.updateArrowVisibility(cur.showCandidateArrows, !cur.showThreatArrows)
        }
    }

    // History actions
    fun updateHistoryQuery(q: String) {
        _historyQuery.value = q
    }

    fun updateHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun togglePin(id: Long) {
        viewModelScope.launch { container.historyRepository.togglePin(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { container.historyRepository.deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { container.historyRepository.deleteAll() }
    }

    // Settings actions
    fun updateEngineConfig(config: EngineConfig) {
        viewModelScope.launch {
            container.settingsRepository.updateEngineConfig(config)
            container.stockfishEngine.initialize(config)
        }
    }

    fun updateAiConfig(config: AiConfig) {
        viewModelScope.launch { container.settingsRepository.updateAiConfig(config) }
    }

    fun clearAiApiKey() {
        viewModelScope.launch {
            container.settingsRepository.clearAiApiKey()
            _session.update { it.copy(aiTestStatus = AiTestStatus()) }
        }
    }

    fun testAiConnection(config: AiConfig) {
        viewModelScope.launch {
            _session.update { it.copy(aiTestStatus = AiTestStatus(isTesting = true, message = "Testing endpoint...")) }
            container.aiClient.testConnection(config)
                .onSuccess { res ->
                    _session.update {
                        it.copy(aiTestStatus = AiTestStatus(false, "Verified (${res.latencyMs}ms): ${res.model}", true))
                    }
                }
                .onFailure { err ->
                    _session.update {
                        it.copy(aiTestStatus = AiTestStatus(false, err.message ?: "Connection failed", false))
                    }
                }
        }
    }

    fun updateVisualTheme(theme: AppVisualTheme) {
        viewModelScope.launch { container.settingsRepository.updateVisualTheme(theme) }
    }

    fun updateBoardTheme(preset: BoardThemePreset) {
        viewModelScope.launch { container.settingsRepository.updateBoardTheme(preset) }
    }

    fun updateConfidenceThreshold(value: Float) {
        viewModelScope.launch { container.settingsRepository.updateConfidenceThreshold(value) }
    }

    fun updateOverlayPreferences(prefs: OverlayPreferences) {
        viewModelScope.launch { container.settingsRepository.updateOverlay(prefs) }
    }

    fun updateAutoSave(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoSave(enabled) }
    }

    private fun runEngineAnalysis(position: ChessPosition, userSide: Side, source: AnalysisSource) {
        analysisJob?.cancel()
        val fen = position.toFen()
        val cfg = settings.value.engineConfig
        analysisJob = viewModelScope.launch {
            container.stockfishEngine.analyzePosition(fen, userSide, cfg).collect { snap ->
                OverlayBridge.publishSnapshot(snap)
                _session.update { it.copy(snapshot = snap) }
                if (snap.isComplete && settings.value.autoSaveHistory && _session.value.savedRecordId == null) {
                    val savedId = container.historyRepository.saveSnapshot(
                        snapshot = snap,
                        source = source,
                        boardThemeId = settings.value.boardThemePreset.id,
                    )
                    _session.update { it.copy(savedRecordId = savedId, isSavedFeedback = true) }
                }
            }
        }
    }

    override fun onCleared() {
        analysisJob?.cancel()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
