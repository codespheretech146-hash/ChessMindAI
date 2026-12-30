package com.chessmind.ai.core.engine

import com.chessmind.ai.core.engine.model.ScoreType
import com.chessmind.ai.core.engine.uci.UciEvent
import com.chessmind.ai.core.engine.uci.UciProtocolParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UciProtocolParserTest {
    @Test
    fun parsesMultiPvInfoLine() {
        val line = "info depth 18 seldepth 24 multipv 2 score cp 84 nodes 124500 nps 310000 time 402 pv e2e4 e7e5 g1f3"
        val event = UciProtocolParser.parseLine(line) as UciEvent.Info
        assertEquals(18, event.depth)
        assertEquals(24, event.selDepth)
        assertEquals(2, event.multiPv)
        assertEquals(ScoreType.CENTIPAWNS, event.scoreSideToMove?.type)
        assertEquals(84, event.scoreSideToMove?.value)
        assertEquals(124500L, event.nodes)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), event.pvUci)
    }

    @Test
    fun parsesMateAndBestMoveLines() {
        val mateInfo = UciProtocolParser.parseLine("info depth 12 score mate -3 pv d8h4 g2g3") as UciEvent.Info
        assertEquals(ScoreType.MATE, mateInfo.scoreSideToMove?.type)
        assertEquals(-3, mateInfo.scoreSideToMove?.value)

        val best = UciProtocolParser.parseLine("bestmove e2e4 ponder e7e5") as UciEvent.BestMove
        assertEquals("e2e4", best.bestMove)
        assertEquals("e7e5", best.ponder)
        assertTrue(UciProtocolParser.parseLine("uciok") is UciEvent.UciOk)
    }
}
