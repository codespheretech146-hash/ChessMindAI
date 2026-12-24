package com.chessmind.ai.core.data.repository

import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.tactics.ArrowRole
import com.chessmind.ai.core.chess.tactics.DefensiveFinding
import com.chessmind.ai.core.chess.tactics.FindingSeverity
import com.chessmind.ai.core.chess.tactics.HighlightArrow
import com.chessmind.ai.core.chess.tactics.TacticalFinding
import com.chessmind.ai.core.chess.tactics.TacticalMotifType
import com.chessmind.ai.core.chess.tactics.ThreatFinding
import com.chessmind.ai.core.data.db.AnalysisDao
import com.chessmind.ai.core.data.db.AnalysisEntity
import com.chessmind.ai.core.engine.model.AnalysisSnapshot
import com.chessmind.ai.core.engine.model.CandidateLine
import com.chessmind.ai.core.engine.model.EngineScore
import com.chessmind.ai.core.engine.model.ScoreType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class AnalysisSource(val id: String, val label: String) {
    SCREENSHOT("SCREENSHOT", "Screenshot"),
    CAPTURE("CAPTURE", "Screen Capture"),
    FEN("FEN", "FEN Import"),
    MANUAL("MANUAL", "Manual Board");

    companion object {
        fun fromId(id: String): AnalysisSource = entries.firstOrNull { it.id == id } ?: MANUAL
    }
}

data class SavedAnalysis(
    val id: Long,
    val createdAtMs: Long,
    val fen: String,
    val userSide: Side,
    val sideToMove: Side,
    val source: AnalysisSource,
    val boardThemeId: String,
    val scoreWhite: EngineScore,
    val bestMoveUci: String?,
    val bestMoveSan: String?,
    val depth: Int,
    val nodes: Long,
    val nps: Long,
    val engineName: String,
    val candidateLines: List<CandidateLine>,
    val tactics: List<TacticalFinding>,
    val threats: List<ThreatFinding>,
    val defenses: List<DefensiveFinding>,
    val materialSummary: String,
    val aiExplanation: String?,
    val notes: String,
    val isPinned: Boolean,
) {
    val scoreForUser: EngineScore
        get() = if (userSide == Side.WHITE) scoreWhite else scoreWhite.flipped()
}

@Serializable
private data class LineDto(
    val multiPv: Int,
    val depth: Int,
    val selDepth: Int,
    val scoreType: String,
    val scoreWhite: Int,
    val nodes: Long,
    val nps: Long,
    val timeMs: Long,
    val pvUci: List<String>,
    val pvSan: List<String>,
    val formattedLine: String,
    val firstMoveFrom: String? = null,
    val firstMoveTo: String? = null,
)

@Serializable
private data class ArrowDto(val from: String, val to: String, val role: String)

@Serializable
private data class TacticDto(
    val id: String,
    val type: String,
    val title: String,
    val description: String,
    val severity: String,
    val moveUci: String? = null,
    val moveSan: String? = null,
    val focusSquares: List<String> = emptyList(),
    val arrows: List<ArrowDto> = emptyList(),
)

@Serializable
private data class ThreatDto(
    val id: String,
    val title: String,
    val description: String,
    val severity: String,
    val threatMoveUci: String? = null,
    val threatMoveSan: String? = null,
    val targetSquare: String? = null,
    val arrows: List<ArrowDto> = emptyList(),
)

@Serializable
private data class DefenseDto(
    val id: String,
    val title: String,
    val description: String,
    val moveUci: String? = null,
    val moveSan: String? = null,
    val focusSquares: List<String> = emptyList(),
    val arrows: List<ArrowDto> = emptyList(),
)

class AnalysisHistoryRepository(
    private val dao: AnalysisDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAll(): Flow<List<SavedAnalysis>> =
        dao.observeAll().map { list -> list.map(::toDomain) }

    fun observeRecent(limit: Int = 5): Flow<List<SavedAnalysis>> =
        dao.observeRecent(limit).map { list -> list.map(::toDomain) }

    fun observeCount(): Flow<Int> = dao.observeCount()

    fun search(query: String): Flow<List<SavedAnalysis>> =
        if (query.isBlank()) observeAll() else dao.search(query.trim()).map { it.map(::toDomain) }

    suspend fun getById(id: Long): SavedAnalysis? = dao.getById(id)?.let(::toDomain)

    suspend fun saveSnapshot(
        snapshot: AnalysisSnapshot,
        source: AnalysisSource,
        boardThemeId: String,
        aiExplanation: String? = null,
        notes: String = "",
    ): Long {
        val scoreWhite = snapshot.scoreForWhite ?: EngineScore(ScoreType.CENTIPAWNS, 0)
        val lineDtos = snapshot.candidateLines.map {
            LineDto(
                multiPv = it.multiPv,
                depth = it.depth,
                selDepth = it.selDepth,
                scoreType = it.scoreWhite.type.name,
                scoreWhite = it.scoreWhite.value,
                nodes = it.nodes,
                nps = it.nps,
                timeMs = it.timeMs,
                pvUci = it.pvUci,
                pvSan = it.pvSan,
                formattedLine = it.formattedLine,
                firstMoveFrom = it.firstMoveFrom,
                firstMoveTo = it.firstMoveTo,
            )
        }
        val tacticDtos = snapshot.tactics.map {
            TacticDto(
                id = it.id,
                type = it.type.name,
                title = it.title,
                description = it.description,
                severity = it.severity.name,
                moveUci = it.moveUci,
                moveSan = it.moveSan,
                focusSquares = it.focusSquares,
                arrows = it.arrows.map { a -> ArrowDto(a.from, a.to, a.role.name) },
            )
        }
        val threatDtos = snapshot.threats.map {
            ThreatDto(
                id = it.id,
                title = it.title,
                description = it.description,
                severity = it.severity.name,
                threatMoveUci = it.threatMoveUci,
                threatMoveSan = it.threatMoveSan,
                targetSquare = it.targetSquare,
                arrows = it.arrows.map { a -> ArrowDto(a.from, a.to, a.role.name) },
            )
        }
        val defenseDtos = snapshot.defenses.map {
            DefenseDto(
                id = it.id,
                title = it.title,
                description = it.description,
                moveUci = it.moveUci,
                moveSan = it.moveSan,
                focusSquares = it.focusSquares,
                arrows = it.arrows.map { a -> ArrowDto(a.from, a.to, a.role.name) },
            )
        }

        val matAdv = snapshot.material.advantageFor(snapshot.userSide)
        val matSummary = "${snapshot.material.gamePhase.label} · Material ${if (matAdv >= 0) "+$matAdv" else matAdv}"

        val entity = AnalysisEntity(
            createdAtMs = snapshot.timestampMs,
            fen = snapshot.fen,
            userSide = snapshot.userSide.name,
            sideToMove = snapshot.sideToMove.name,
            sourceType = source.id,
            boardThemeId = boardThemeId,
            evalScoreType = scoreWhite.type.name,
            evalWhiteValue = scoreWhite.value,
            bestMoveUci = snapshot.bestMoveUci,
            bestMoveSan = snapshot.bestMoveSan,
            depth = snapshot.currentDepth,
            nodes = snapshot.nodes,
            nps = snapshot.nps,
            engineName = snapshot.engineName,
            candidateLinesJson = json.encodeToString(lineDtos),
            tacticsJson = json.encodeToString(tacticDtos),
            threatsJson = json.encodeToString(threatDtos),
            defensesJson = json.encodeToString(defenseDtos),
            materialSummary = matSummary,
            aiExplanation = aiExplanation,
            notes = notes,
        )
        return dao.insert(entity)
    }

    suspend fun updateAiExplanation(id: Long, explanation: String) {
        dao.updateAiExplanation(id, explanation)
    }

    suspend fun updateNotes(id: Long, notes: String) {
        dao.updateNotes(id, notes)
    }

    suspend fun togglePin(id: Long) = dao.togglePin(id)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()

    private fun toDomain(e: AnalysisEntity): SavedAnalysis {
        val lines = runCatching {
            json.decodeFromString<List<LineDto>>(e.candidateLinesJson).map {
                CandidateLine(
                    multiPv = it.multiPv,
                    depth = it.depth,
                    selDepth = it.selDepth,
                    scoreWhite = EngineScore(
                        type = runCatching { ScoreType.valueOf(it.scoreType) }.getOrDefault(ScoreType.CENTIPAWNS),
                        value = it.scoreWhite,
                    ),
                    nodes = it.nodes,
                    nps = it.nps,
                    timeMs = it.timeMs,
                    pvUci = it.pvUci,
                    pvSan = it.pvSan,
                    formattedLine = it.formattedLine,
                    firstMoveFrom = it.firstMoveFrom,
                    firstMoveTo = it.firstMoveTo,
                )
            }
        }.getOrDefault(emptyList())

        val tactics = runCatching {
            json.decodeFromString<List<TacticDto>>(e.tacticsJson).map {
                TacticalFinding(
                    id = it.id,
                    type = runCatching { TacticalMotifType.valueOf(it.type) }.getOrDefault(TacticalMotifType.FORK),
                    title = it.title,
                    description = it.description,
                    severity = runCatching { FindingSeverity.valueOf(it.severity) }.getOrDefault(FindingSeverity.INFO),
                    moveUci = it.moveUci,
                    moveSan = it.moveSan,
                    focusSquares = it.focusSquares,
                    arrows = it.arrows.map { a ->
                        HighlightArrow(a.from, a.to, runCatching { ArrowRole.valueOf(a.role) }.getOrDefault(ArrowRole.TACTIC))
                    },
                )
            }
        }.getOrDefault(emptyList())

        val threats = runCatching {
            json.decodeFromString<List<ThreatDto>>(e.threatsJson).map {
                ThreatFinding(
                    id = it.id,
                    title = it.title,
                    description = it.description,
                    severity = runCatching { FindingSeverity.valueOf(it.severity) }.getOrDefault(FindingSeverity.MEDIUM),
                    threatMoveUci = it.threatMoveUci,
                    threatMoveSan = it.threatMoveSan,
                    targetSquare = it.targetSquare,
                    arrows = it.arrows.map { a ->
                        HighlightArrow(a.from, a.to, runCatching { ArrowRole.valueOf(a.role) }.getOrDefault(ArrowRole.THREAT))
                    },
                )
            }
        }.getOrDefault(emptyList())

        val defenses = runCatching {
            json.decodeFromString<List<DefenseDto>>(e.defensesJson).map {
                DefensiveFinding(
                    id = it.id,
                    title = it.title,
                    description = it.description,
                    moveUci = it.moveUci,
                    moveSan = it.moveSan,
                    focusSquares = it.focusSquares,
                    arrows = it.arrows.map { a ->
                        HighlightArrow(a.from, a.to, runCatching { ArrowRole.valueOf(a.role) }.getOrDefault(ArrowRole.DEFENSE))
                    },
                )
            }
        }.getOrDefault(emptyList())

        return SavedAnalysis(
            id = e.id,
            createdAtMs = e.createdAtMs,
            fen = e.fen,
            userSide = runCatching { Side.valueOf(e.userSide) }.getOrDefault(Side.WHITE),
            sideToMove = runCatching { Side.valueOf(e.sideToMove) }.getOrDefault(Side.WHITE),
            source = AnalysisSource.fromId(e.sourceType),
            boardThemeId = e.boardThemeId,
            scoreWhite = EngineScore(
                type = runCatching { ScoreType.valueOf(e.evalScoreType) }.getOrDefault(ScoreType.CENTIPAWNS),
                value = e.evalWhiteValue,
            ),
            bestMoveUci = e.bestMoveUci,
            bestMoveSan = e.bestMoveSan,
            depth = e.depth,
            nodes = e.nodes,
            nps = e.nps,
            engineName = e.engineName,
            candidateLines = lines,
            tactics = tactics,
            threats = threats,
            defenses = defenses,
            materialSummary = e.materialSummary,
            aiExplanation = e.aiExplanation,
            notes = e.notes,
            isPinned = e.isPinned,
        )
    }
}
