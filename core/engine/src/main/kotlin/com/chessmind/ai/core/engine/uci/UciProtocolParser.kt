package com.chessmind.ai.core.engine.uci

import com.chessmind.ai.core.engine.model.EngineScore
import com.chessmind.ai.core.engine.model.ScoreType

sealed interface UciEvent {
    data class IdName(val name: String) : UciEvent
    data object UciOk : UciEvent
    data object ReadyOk : UciEvent
    data class Info(
        val depth: Int,
        val selDepth: Int,
        val multiPv: Int,
        val scoreSideToMove: EngineScore?,
        val nodes: Long,
        val nps: Long,
        val timeMs: Long,
        val pvUci: List<String>,
        val isBound: Boolean,
    ) : UciEvent
    data class BestMove(val bestMove: String?, val ponder: String?) : UciEvent
}

object UciProtocolParser {
    fun parseLine(rawLine: String): UciEvent? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null

        return when {
            line.startsWith("id name ") -> UciEvent.IdName(line.removePrefix("id name ").trim())
            line == "uciok" -> UciEvent.UciOk
            line == "readyok" -> UciEvent.ReadyOk
            line.startsWith("bestmove ") -> parseBestMove(line)
            line.startsWith("info ") -> parseInfo(line)
            else -> null
        }
    }

    private fun parseBestMove(line: String): UciEvent.BestMove {
        val tokens = line.split(Regex("\\s+"))
        val best = tokens.getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
        val ponderIdx = tokens.indexOf("ponder")
        val ponder = if (ponderIdx >= 0) tokens.getOrNull(ponderIdx + 1) else null
        return UciEvent.BestMove(best, ponder)
    }

    private fun parseInfo(line: String): UciEvent.Info? {
        // Ignore pure string diagnostic messages
        if (line.startsWith("info string ")) return null

        val tokens = line.split(Regex("\\s+"))
        var depth = 0
        var selDepth = 0
        var multiPv = 1
        var nodes = 0L
        var nps = 0L
        var timeMs = 0L
        var score: EngineScore? = null
        var isBound = false
        val pv = mutableListOf<String>()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> depth = tokens.getOrNull(++i)?.toIntOrNull() ?: depth
                "seldepth" -> selDepth = tokens.getOrNull(++i)?.toIntOrNull() ?: selDepth
                "multipv" -> multiPv = tokens.getOrNull(++i)?.toIntOrNull() ?: multiPv
                "nodes" -> nodes = tokens.getOrNull(++i)?.toLongOrNull() ?: nodes
                "nps" -> nps = tokens.getOrNull(++i)?.toLongOrNull() ?: nps
                "time" -> timeMs = tokens.getOrNull(++i)?.toLongOrNull() ?: timeMs
                "score" -> {
                    val kind = tokens.getOrNull(++i)
                    val value = tokens.getOrNull(++i)?.toIntOrNull()
                    if (value != null) {
                        score = when (kind) {
                            "cp" -> EngineScore(ScoreType.CENTIPAWNS, value)
                            "mate" -> EngineScore(ScoreType.MATE, value)
                            else -> score
                        }
                    }
                    val peek = tokens.getOrNull(i + 1)
                    if (peek == "lowerbound" || peek == "upperbound") {
                        isBound = true
                        i++
                    }
                }
                "pv" -> {
                    for (j in (i + 1) until tokens.size) {
                        pv.add(tokens[j])
                    }
                    break
                }
            }
            i++
        }

        if (pv.isEmpty() && score == null) return null
        return UciEvent.Info(
            depth = depth,
            selDepth = selDepth,
            multiPv = multiPv.coerceAtLeast(1),
            scoreSideToMove = score,
            nodes = nodes,
            nps = nps,
            timeMs = timeMs,
            pvUci = pv,
            isBound = isBound,
        )
    }
}
