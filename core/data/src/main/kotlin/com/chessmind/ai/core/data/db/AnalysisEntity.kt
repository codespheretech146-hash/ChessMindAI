package com.chessmind.ai.core.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analysis_history")
data class AnalysisEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val createdAtMs: Long,
    val fen: String,
    val userSide: String, // "WHITE" or "BLACK"
    val sideToMove: String,
    val sourceType: String, // "SCREENSHOT", "CAPTURE", "MANUAL", "FEN"
    val boardThemeId: String,
    val evalScoreType: String, // "CENTIPAWNS" or "MATE"
    val evalWhiteValue: Int,
    val bestMoveUci: String?,
    val bestMoveSan: String?,
    val depth: Int,
    val nodes: Long,
    val nps: Long,
    val engineName: String,
    val candidateLinesJson: String,
    val tacticsJson: String,
    val threatsJson: String,
    val defensesJson: String,
    val materialSummary: String,
    val aiExplanation: String?,
    val notes: String,
    val isPinned: Boolean = false,
)
