package com.chessmind.ai.core.vision.model

import android.graphics.Bitmap
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Side

enum class VisionRuntimeState {
    NOT_INITIALIZED,
    READY,
    UNAVAILABLE,
    ERROR,
}

enum class BoardThemePreset(
    val id: String,
    val displayName: String,
    val platform: String,
    val lightRgbHex: Int,
    val darkRgbHex: Int,
) {
    AUTO("auto", "Auto-Detect", "Universal", 0xFFEEEED2.toInt(), 0xFF769656.toInt()),
    CHESS_COM_GREEN("chess_com_green", "Chess.com Green", "Chess.com", 0xFFEBECD0.toInt(), 0xFF739552.toInt()),
    CHESS_COM_BROWN("chess_com_brown", "Chess.com Brown", "Chess.com", 0xFFF0D9B5.toInt(), 0xFFB58863.toInt()),
    CHESS_COM_BLUE("chess_com_blue", "Chess.com Blue", "Chess.com", 0xFFDEE3E6.toInt(), 0xFF8CA2AD.toInt()),
    LICHESS_BROWN("lichess_brown", "Lichess Classic", "Lichess", 0xFFF0D9B5.toInt(), 0xFFB58863.toInt()),
    LICHESS_GREEN("lichess_green", "Lichess Green", "Lichess", 0xFFFFFFDD.toInt(), 0xFF86A666.toInt()),
    LICHESS_BLUE("lichess_blue", "Lichess Slate", "Lichess", 0xFFDEE3E6.toInt(), 0xFF788A94.toInt()),
    DARK_SLATE("dark_slate", "Dark Neon", "Practice", 0xFF28343C.toInt(), 0xFF172026.toInt());

    companion object {
        fun fromId(id: String): BoardThemePreset = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class NormalizedCorner(val x: Float, val y: Float)

data class BoardBounds(
    val topLeft: NormalizedCorner,
    val topRight: NormalizedCorner,
    val bottomRight: NormalizedCorner,
    val bottomLeft: NormalizedCorner,
    val detectionMethod: String,
    val checkerScore: Float,
)

data class RecognitionResult(
    val position: ChessPosition,
    val fen: String,
    val userSideBottom: Side,
    /** Row-major 64-element confidence grid indexed identically to ChessPosition.board (0=a1..63=h8). */
    val squareConfidence: List<Float>,
    val overallConfidence: Float,
    val uncertainSquares: List<String>,
    val detectedTheme: BoardThemePreset,
    val usedCalibratedTemplates: Boolean,
    val bounds: BoardBounds?,
    val warpedPreview: Bitmap?,
    val warnings: List<String>,
    val processingTimeMs: Long,
)

data class CalibrationResult(
    val themeId: String,
    val templatesSaved: Int,
    val message: String,
    val success: Boolean,
)
