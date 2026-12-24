package com.chessmind.ai.core.ai

import com.chessmind.ai.core.engine.model.AnalysisSnapshot

object AiPromptBuilder {
    const val SYSTEM_INSTRUCTION: String =
        "You are ChessMind AI, a concise chess-analysis interpreter. " +
            "Your ONLY job is to explain Stockfish's real calculations in plain, direct language for a player reviewing a practice position. " +
            "NEVER invent moves, evaluations, or tactics that contradict the provided Stockfish data. " +
            "Avoid lecturing or teaching fluff. Use short crisp bullet points: " +
            "1) Position Summary, 2) Why Top Move Works, 3) Key Tactics/Threats, 4) Practical Next Idea."

    fun buildPositionPrompt(snapshot: AnalysisSnapshot): String = buildString {
        appendLine("FEN: ${snapshot.fen}")
        appendLine("User playing side: ${snapshot.userSide}")
        appendLine("Side to move: ${snapshot.sideToMove}")
        appendLine("Engine: ${snapshot.engineName} (depth ${snapshot.currentDepth})")
        appendLine("Evaluation from user side (${snapshot.userSide}): ${snapshot.scoreForUser?.format() ?: "N/A"} (${snapshot.scoreForUser?.verdictLabel() ?: "Unknown"})")
        appendLine("Material balance (${snapshot.userSide} adv): ${snapshot.material.advantageFor(snapshot.userSide)} | Phase: ${snapshot.material.gamePhase.label}")
        appendLine("King safety — White: ${snapshot.material.whiteKingSafety}, Black: ${snapshot.material.blackKingSafety}")
        appendLine()
        appendLine("Top Stockfish Candidate Moves:")
        if (snapshot.candidateLines.isEmpty()) {
            appendLine("- (No engine lines available)")
        } else {
            snapshot.candidateLines.forEach { line ->
                appendLine("- #${line.multiPv} [${line.scoreFor(snapshot.userSide).format()}] depth ${line.depth}: ${line.formattedLine}")
            }
        }
        appendLine()
        appendLine("Detected Tactical Motifs:")
        if (snapshot.tactics.isEmpty()) {
            appendLine("- None detected")
        } else {
            snapshot.tactics.take(5).forEach { t ->
                appendLine("- ${t.type.label}: ${t.title} — ${t.description}")
            }
        }
        appendLine()
        appendLine("Opponent Threats:")
        if (snapshot.threats.isEmpty()) {
            appendLine("- None detected")
        } else {
            snapshot.threats.take(5).forEach { th ->
                appendLine("- ${th.title}: ${th.description}")
            }
        }
        if (snapshot.defenses.isNotEmpty()) {
            appendLine()
            appendLine("Defensive Options:")
            snapshot.defenses.take(4).forEach { d ->
                appendLine("- ${d.title}: ${d.description}")
            }
        }
        appendLine()
        append("Explain this position concisely based strictly on the engine data above (max 140 words).")
    }
}
