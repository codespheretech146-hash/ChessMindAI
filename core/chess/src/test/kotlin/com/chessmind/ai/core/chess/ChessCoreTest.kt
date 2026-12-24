package com.chessmind.ai.core.chess

import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.codec.SanFormatter
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.GameStatus
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.rules.MoveGenerator
import com.chessmind.ai.core.chess.tactics.TacticalAnalyzer
import com.chessmind.ai.core.chess.tactics.TacticalMotifType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessCoreTest {
    @Test
    fun startingPositionHas20LegalMoves() {
        val pos = ChessPosition.starting()
        assertEquals(20, MoveGenerator.generateLegalMoves(pos).size)
        assertEquals(ChessPosition.STARTING_FEN, pos.toFen())
    }

    @Test
    fun fenRoundTripPreservesEnPassantAndCastling() {
        val fen = "rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2"
        val pos = FenParser.parse(fen)
        assertEquals(fen, pos.toFen())
        val epMoves = MoveGenerator.generateLegalMoves(pos).filter { it.isEnPassant }
        assertEquals(1, epMoves.size)
        assertEquals("e5d6", epMoves.first().uci)
    }

    @Test
    fun detectsFoolsMateAsCheckmate() {
        val fen = "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3"
        val pos = FenParser.parse(fen)
        assertEquals(GameStatus.CHECKMATE, MoveGenerator.gameStatus(pos))
    }

    @Test
    fun detectsKnightForkMotif() {
        // White knight on d5 can fork Black king on e8 and rook on c8 via ... no, Nc7+!
        val fen = "r1bqkb1r/pppp1ppp/2n5/3N4/8/8/PPPPPPPP/R1BQKBNR w KQkq - 0 1"
        val pos = FenParser.parse(fen)
        val report = TacticalAnalyzer.analyze(pos, Side.WHITE, listOf("d5c7"))
        assertTrue(report.tactics.any { it.type == TacticalMotifType.FORK && it.moveUci == "d5c7" })
    }

    @Test
    fun formatsSanAndPvNumbersCorrectly() {
        val pos = ChessPosition.starting()
        val san = SanFormatter.pvUciToSan(pos, listOf("e2e4", "e7e5", "g1f3"))
        assertEquals(listOf("e4", "e5", "Nf3"), san)
        assertEquals("1. e4 e5 2. Nf3", SanFormatter.formatLineWithMoveNumbers(pos, san))
    }
}
