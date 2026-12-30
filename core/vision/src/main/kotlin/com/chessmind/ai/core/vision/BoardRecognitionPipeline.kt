package com.chessmind.ai.core.vision

import android.graphics.Bitmap
import com.chessmind.ai.core.chess.codec.FenSerializer
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.vision.classify.SquareClassifier
import com.chessmind.ai.core.vision.classify.TemplateLibrary
import com.chessmind.ai.core.vision.detect.BoardDetector
import com.chessmind.ai.core.vision.model.BoardThemePreset
import com.chessmind.ai.core.vision.model.CalibrationResult
import com.chessmind.ai.core.vision.model.RecognitionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * End-to-end computer-vision pipeline turning screenshots or MediaProjection frames
 * into validated [ChessPosition] / FEN objects aligned to the user's selected playing color.
 */
class BoardRecognitionPipeline(
    private val templateLibrary: TemplateLibrary,
    private val detector: BoardDetector = BoardDetector(),
    private val classifier: SquareClassifier = SquareClassifier(),
) {
    suspend fun recognize(
        screenshot: Bitmap,
        userSideBottom: Side,
        sideToMove: Side = userSideBottom,
        themePreset: BoardThemePreset = BoardThemePreset.AUTO,
        confidenceWarningThreshold: Float = 0.62f,
    ): Result<RecognitionResult> = withContext(Dispatchers.Default) {
        val startedAt = System.currentTimeMillis()
        runCatching {
            if (!OpenCvInitializer.ensureInitialized()) {
                throw IllegalStateException("OpenCV runtime is unavailable on this device.")
            }

            val detected = detector.detectAndWarp(screenshot)
                ?: throw IllegalStateException(
                    "Could not locate a chessboard grid. Ensure all 8×8 squares are clearly visible."
                )

            val (templates, calibrated) = templateLibrary.loadTemplates(themePreset.id)
            val rawPredictions = classifier.classifyBoard(detected.warpedBitmap, templates, calibrated)

            // Map image row/col (top-left to bottom-right) into algebraic Square(file, rank)
            val board = MutableList<Piece?>(64) { null }
            val confGrid = MutableList(64) { 0f }
            val warnings = mutableListOf<String>()
            val uncertain = mutableListOf<String>()

            for (imgRow in 0..7) {
                for (imgCol in 0..7) {
                    val file = if (userSideBottom == Side.WHITE) imgCol else 7 - imgCol
                    val rank = if (userSideBottom == Side.WHITE) 7 - imgRow else imgRow
                    val sq = Square.of(file, rank)
                    val pred = rawPredictions[imgRow * 8 + imgCol]
                    board[sq.index] = pred.piece
                    confGrid[sq.index] = pred.confidence
                    if (pred.piece != null && pred.confidence < confidenceWarningThreshold) {
                        uncertain.add(sq.algebraic)
                    }
                }
            }

            var position = ChessPosition(
                board = board,
                sideToMove = sideToMove,
            )
            position = position.copy(castling = FenSerializer.inferCastlingRights(position))

            if (!position.hasValidKings()) {
                warnings.add("King count check failed — tap Fix Squares to verify both Kings.")
            }
            if (position.hasInvalidPawns()) {
                warnings.add("Detected a pawn on rank 1 or 8 — please verify in the Board Editor.")
            }
            if (!calibrated) {
                warnings.add("Using universal templates. Calibrate this board theme in Settings for higher accuracy.")
            }
            if (uncertain.isNotEmpty()) {
                warnings.add("${uncertain.size} square(s) had lower confidence and are highlighted for quick review.")
            }

            val overallConf = confGrid.average().toFloat()
            val elapsed = System.currentTimeMillis() - startedAt
            RecognitionResult(
                position = position,
                fen = position.toFen(),
                userSideBottom = userSideBottom,
                squareConfidence = confGrid,
                overallConfidence = overallConf,
                uncertainSquares = uncertain.sorted(),
                detectedTheme = themePreset,
                usedCalibratedTemplates = calibrated,
                bounds = detected.bounds,
                warpedPreview = detected.warpedBitmap,
                warnings = warnings,
                processingTimeMs = elapsed,
            )
        }
    }

    /**
     * Calibrates piece templates for [themePreset] from a screenshot of a standard starting position
     * (White or Black at the bottom).
     */
    suspend fun calibrateFromStartingPosition(
        screenshot: Bitmap,
        userSideBottom: Side,
        themePreset: BoardThemePreset,
    ): CalibrationResult = withContext(Dispatchers.Default) {
        if (!OpenCvInitializer.ensureInitialized()) {
            return@withContext CalibrationResult(themePreset.id, 0, "OpenCV runtime unavailable", false)
        }
        val detected = detector.detectAndWarp(screenshot)
            ?: return@withContext CalibrationResult(themePreset.id, 0, "No chessboard detected in screenshot.", false)

        val cell = detected.warpedBitmap.width / 8
        val start = ChessPosition.starting()
        val seen = mutableSetOf<Piece>()

        // Crop one crisp sample per unique piece (preferring contrast against starting square)
        for (imgRow in 0..7) {
            for (imgCol in 0..7) {
                val file = if (userSideBottom == Side.WHITE) imgCol else 7 - imgCol
                val rank = if (userSideBottom == Side.WHITE) 7 - imgRow else imgRow
                val piece = start.pieceAt(file, rank) ?: continue
                if (piece in seen) continue
                val crop = Bitmap.createBitmap(
                    detected.warpedBitmap,
                    imgCol * cell + cell / 10,
                    imgRow * cell + cell / 10,
                    (cell * 0.8f).toInt(),
                    (cell * 0.8f).toInt(),
                )
                val scaled = Bitmap.createScaledBitmap(crop, 64, 64, true)
                templateLibrary.saveCalibratedTemplate(themePreset.id, piece, scaled)
                if (scaled !== crop) crop.recycle()
                seen.add(piece)
            }
        }
        detected.warpedBitmap.recycle()

        CalibrationResult(
            themeId = themePreset.id,
            templatesSaved = seen.size,
            message = "Saved ${seen.size}/12 templates for ${themePreset.displayName}.",
            success = seen.size == 12,
        )
    }
}
