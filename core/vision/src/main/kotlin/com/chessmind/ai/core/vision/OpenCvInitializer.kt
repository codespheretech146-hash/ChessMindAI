package com.chessmind.ai.core.vision

import android.util.Log
import com.chessmind.ai.core.vision.model.VisionRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.opencv.android.OpenCVLoader

object OpenCvInitializer {
    private const val TAG = "OpenCvInitializer"

    private val _state = MutableStateFlow(VisionRuntimeState.NOT_INITIALIZED)
    val state: StateFlow<VisionRuntimeState> = _state.asStateFlow()

    private val _detailMessage = MutableStateFlow("OpenCV not yet loaded")
    val detailMessage: StateFlow<String> = _detailMessage.asStateFlow()

    @Synchronized
    fun ensureInitialized(): Boolean {
        if (_state.value == VisionRuntimeState.READY) return true
        return try {
            val ok = OpenCVLoader.initLocal()
            if (ok) {
                _state.value = VisionRuntimeState.READY
                _detailMessage.value = "OpenCV local runtime active"
                Log.i(TAG, "OpenCV initialized via initLocal()")
            } else {
                _state.value = VisionRuntimeState.UNAVAILABLE
                _detailMessage.value = "OpenCV initLocal() returned false"
                Log.w(TAG, "OpenCV initLocal() returned false")
            }
            ok
        } catch (t: Throwable) {
            _state.value = VisionRuntimeState.ERROR
            _detailMessage.value = "OpenCV unavailable: ${t.message ?: t.javaClass.simpleName}"
            Log.e(TAG, "Failed to initialize OpenCV", t)
            false
        }
    }
}
