package com.chessmind.ai.core.engine.uci

/**
 * Optional JNI bridge used when building Stockfish from source via `-PenableStockfishJni=true`.
 */
object StockfishJniBridge {
    val isLoaded: Boolean = runCatching {
        System.loadLibrary("stockfish_jni")
        true
    }.getOrDefault(false)

    external fun nativeVersion(): String
}
