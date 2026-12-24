package com.chessmind.ai.core.engine.model

import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.tactics.DefensiveFinding
import com.chessmind.ai.core.chess.tactics.MaterialBalance
import com.chessmind.ai.core.chess.tactics.TacticalFinding
import com.chessmind.ai.core.chess.tactics.ThreatFinding

enum class ScoreType {
    CENTIPAWNS,
    MATE,
}

data class EngineScore(
    val type: ScoreType,
    /** Positive = advantage for the perspective side (White by default after normalization). */
    val value: Int,
) {
    fun format(): String = when (type) {
        ScoreType.MATE -> if (value > 0) "+M$value" else "-M${kotlin.math.abs(value)}"
        ScoreType.CENTIPAWNS -> {
            val pawns = value / 100.0
            val sign = if (value > 0) "+" else ""
            "$sign${"%.2f".format(java.util.Locale.US, pawns)}"
        }
    }

    /** Normalized [0f..1f] where 1f is completely winning for the perspective side. */
    fun toWinBarFraction(): Float = when (type) {
        ScoreType.MATE -> if (value > 0) 0.98f else 0.02f
        ScoreType.CENTIPAWNS -> {
            val clamped = value.coerceIn(-1200, 1200)
            // Logistic sigmoid mapping ~+300cp -> ~0.78
            (1.0 / (1.0 + kotlin.math.exp(-clamped / 320.0))).toFloat().coerceIn(0.03f, 0.97f)
        }
    }

    fun flipped(): EngineScore = copy(value = -value)

    fun verdictLabel(): String = when (type) {
        ScoreType.MATE -> if (value > 0) "Winning Mate" else "Facing Forced Mate"
        ScoreType.CENTIPAWNS -> when {
            value >= 400 -> "Decisive Advantage"
            value >= 180 -> "Strong Advantage"
            value >= 75 -> "Clear Edge"
            value >= 25 -> "Slight Edge"
            value > -25 -> "Balanced Position"
            value > -75 -> "Slightly Worse"
            value > -180 -> "Under Pressure"
            value > -400 -> "Serious Trouble"
            else -> "Losing Position"
        }
    }
}

data class EngineConfig(
    val depth: Int = 16,
    val multiPv: Int = 3,
    val threads: Int = 2,
    val hashMb: Int = 64,
    val moveTimeMs: Int = 0, // 0 = search by depth
    val useNnue: Boolean = true,
) {
    fun clamped(): EngineConfig = copy(
        depth = depth.coerceIn(6, 26),
        multiPv = multiPv.coerceIn(1, 5),
        threads = threads.coerceIn(1, Runtime.getRuntime().availableProcessors().coerceAtLeast(1)),
        hashMb = hashMb.coerceIn(16, 512),
        moveTimeMs = moveTimeMs.coerceIn(0, 30_000),
    )
}

enum class EngineStatus {
    INITIALIZING,
    READY,
    ANALYZING,
    UNAVAILABLE,
    ERROR,
}

data class EngineState(
    val status: EngineStatus = EngineStatus.UNAVAILABLE,
    val engineName: String = "Stockfish",
    val binaryPath: String? = null,
    val message: String = "Engine not initialized",
    val isUsingNnue: Boolean = true,
)

data class CandidateLine(
    val multiPv: Int,
    val depth: Int,
    val selDepth: Int,
    /** Normalized to White perspective so eval bar is consistent regardless of turn. */
    val scoreWhite: EngineScore,
    val nodes: Long,
    val nps: Long,
    val timeMs: Long,
    val pvUci: List<String>,
    val pvSan: List<String>,
    val formattedLine: String,
    val firstMoveFrom: String?,
    val firstMoveTo: String?,
) {
    fun scoreFor(side: Side): EngineScore = if (side == Side.WHITE) scoreWhite else scoreWhite.flipped()
}

data class AnalysisSnapshot(
    val fen: String,
    val userSide: Side,
    val sideToMove: Side,
    val engineName: String,
    val isSearching: Boolean,
    val isComplete: Boolean,
    val currentDepth: Int,
    val targetDepth: Int,
    val bestMoveUci: String?,
    val bestMoveSan: String?,
    val candidateLines: List<CandidateLine>,
    val tactics: List<TacticalFinding>,
    val threats: List<ThreatFinding>,
    val defenses: List<DefensiveFinding>,
    val material: MaterialBalance,
    val elapsedMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    val bestLine: CandidateLine? get() = candidateLines.firstOrNull()
    val scoreForUser: EngineScore? get() = bestLine?.scoreFor(userSide)
    val scoreForWhite: EngineScore? get() = bestLine?.scoreWhite
    val nodes: Long get() = bestLine?.nodes ?: 0L
    val nps: Long get() = bestLine?.nps ?: 0L
}
