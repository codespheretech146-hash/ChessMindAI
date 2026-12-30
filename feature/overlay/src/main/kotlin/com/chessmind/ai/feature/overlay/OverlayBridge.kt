package com.chessmind.ai.feature.overlay

import android.graphics.Bitmap
import com.chessmind.ai.core.ai.AiExplanationClient
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.data.settings.SettingsRepository
import com.chessmind.ai.core.engine.model.AnalysisSnapshot
import com.chessmind.ai.core.engine.uci.StockfishEngine
import com.chessmind.ai.core.vision.BoardRecognitionPipeline
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight singleton bridge connecting the app DI container with foreground services
 * (MediaProjection capture & Floating overlay window) without leaking Activity contexts.
 */
object OverlayBridge {
    lateinit var settingsRepository: SettingsRepository
    lateinit var stockfishEngine: StockfishEngine
    lateinit var recognitionPipeline: BoardRecognitionPipeline
    lateinit var aiClient: AiExplanationClient
    var launchMainActivityClass: Class<*>? = null

    fun isInitialized(): Boolean =
        ::settingsRepository.isInitialized &&
            ::stockfishEngine.isInitialized &&
            ::recognitionPipeline.isInitialized &&
            ::aiClient.isInitialized

    private val _isOverlayRunning = MutableStateFlow(false)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    private val _isProjectionActive = MutableStateFlow(false)
    val isProjectionActive: StateFlow<Boolean> = _isProjectionActive.asStateFlow()

    private val _activeUserSide = MutableStateFlow(Side.WHITE)
    val activeUserSide: StateFlow<Side> = _activeUserSide.asStateFlow()

    private val _latestSnapshot = MutableStateFlow<AnalysisSnapshot?>(null)
    val latestSnapshot: StateFlow<AnalysisSnapshot?> = _latestSnapshot.asStateFlow()

    private val _overlayStatusText = MutableStateFlow("Ready · Tap Scan on any board")
    val overlayStatusText: StateFlow<String> = _overlayStatusText.asStateFlow()

    private val _captureRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val captureRequests: SharedFlow<Unit> = _captureRequests.asSharedFlow()

    private val _capturedBitmaps = MutableSharedFlow<Bitmap>(extraBufferCapacity = 1)
    val capturedBitmaps: SharedFlow<Bitmap> = _capturedBitmaps.asSharedFlow()

    fun setOverlayRunning(running: Boolean) {
        _isOverlayRunning.value = running
    }

    fun setProjectionActive(active: Boolean) {
        _isProjectionActive.value = active
        if (!active) {
            _overlayStatusText.value = "Screen capture stopped"
        }
    }

    fun setActiveUserSide(side: Side) {
        _activeUserSide.value = side
    }

    fun publishSnapshot(snapshot: AnalysisSnapshot?) {
        _latestSnapshot.value = snapshot
    }

    fun setStatusText(text: String) {
        _overlayStatusText.value = text
    }

    fun requestSingleFrameCapture() {
        _captureRequests.tryEmit(Unit)
    }

    fun publishCapturedBitmap(bitmap: Bitmap) {
        _capturedBitmaps.tryEmit(bitmap)
    }
}
