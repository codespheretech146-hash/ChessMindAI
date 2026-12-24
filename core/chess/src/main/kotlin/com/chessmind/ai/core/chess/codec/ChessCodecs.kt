package com.chessmind.ai.core.chess.codec

import com.chessmind.ai.core.chess.model.CastlingRights
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Move
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.chess.rules.MoveGenerator

object FenParser {
    fun parse(fen: String): ChessPosition {
        val trimmed = fen.trim()
        require(trimmed.isNotEmpty()) { "FEN cannot be empty" }
        val parts = trimmed.split(Regex("\\s+"))
        require(parts.size >= 1) { "Invalid FEN format" }

        val ranks = parts[0].split('/')
        require(ranks.size == 8) { "FEN board must have 8 ranks, got ${ranks.size}" }

        val board = MutableList<Piece?>(64) { null }
        for (fenRankIdx in 0..7) {
            val boardRank = 7 - fenRankIdx
            var file = 0
            for (ch in ranks[fenRankIdx]) {
                when {
                    ch in '1'..'8' -> file += ch - '0'
                    ch.lowercaseChar() in listOf('p', 'n', 'b', 'r', 'q', 'k') -> {
                        require(file in 0..7) { "Rank ${boardRank + 1} overflows 8 files" }
                        board[boardRank * 8 + file] = Piece.fromFenChar(ch)
                        file++
                    }
                    else -> throw IllegalArgumentException("Invalid FEN piece symbol '$ch'")
                }
            }
            require(file == 8) { "Rank ${boardRank + 1} must sum to 8 squares, got $file" }
        }

        val side = if (parts.size >= 2) Side.fromFenChar(parts[1].first()) else Side.WHITE
        val castling = if (parts.size >= 3) CastlingRights.fromFen(parts[2]) else CastlingRights.NONE
        val ep = if (parts.size >= 4 && parts[3] != "-") Square.tryFromAlgebraic(parts[3]) else null
        val halfMove = if (parts.size >= 5) parts[4].toIntOrNull()?.coerceAtLeast(0) ?: 0 else 0
        val fullMove = if (parts.size >= 6) parts[5].toIntOrNull()?.coerceAtLeast(1) ?: 1 else 1

        return ChessPosition(
            board = board,
            sideToMove = side,
            castling = castling,
            enPassantSquare = ep,
            halfMoveClock = halfMove,
            fullMoveNumber = fullMove,
        )
    }

    fun tryParse(fen: String): Result<ChessPosition> = runCatching { parse(fen) }
}

object FenSerializer {
    fun serialize(position: ChessPosition): String = buildString {
        for (rank in 7 downTo 0) {
            var emptyRun = 0
            for (file in 0..7) {
                val piece = position.pieceAt(file, rank)
                if (piece == null) {
                    emptyRun++
                } else {
                    if (emptyRun > 0) {
                        append(emptyRun)
                        emptyRun = 0
                    }
                    append(piece.fenChar)
                }
            }
            if (emptyRun > 0) append(emptyRun)
            if (rank > 0) append('/')
        }
        append(' ')
        append(position.sideToMove.fenChar)
        append(' ')
        append(position.castling.fenString)
        append(' ')
        append(position.enPassantSquare?.algebraic ?: "-")
        append(' ')
        append(position.halfMoveClock)
        append(' ')
        append(position.fullMoveNumber)
    }

    /** Infers reasonable default castling rights after manual/vision board entry. */
    fun inferCastlingRights(position: ChessPosition): CastlingRights {
        val wk = position.pieceAt(Square.fromAlgebraic("e1")) == Piece(Side.WHITE, PieceType.KING)
        val bk = position.pieceAt(Square.fromAlgebraic("e8")) == Piece(Side.BLACK, PieceType.KING)
        return CastlingRights(
            whiteKingSide = wk && position.pieceAt(Square.fromAlgebraic("h1")) == Piece(Side.WHITE, PieceType.ROOK),
            whiteQueenSide = wk && position.pieceAt(Square.fromAlgebraic("a1")) == Piece(Side.WHITE, PieceType.ROOK),
            blackKingSide = bk && position.pieceAt(Square.fromAlgebraic("h8")) == Piece(Side.BLACK, PieceType.ROOK),
            blackQueenSide = bk && position.pieceAt(Square.fromAlgebraic("a8")) == Piece(Side.BLACK, PieceType.ROOK),
        )
    }
}

object UciCodec {
    fun parseMove(uci: String, position: ChessPosition? = null): Move? {
        val clean = uci.trim().lowercase()
        if (clean.length < 4 || clean.length > 5) return null
        val from = Square.tryFromAlgebraic(clean.substring(0, 2)) ?: return null
        val to = Square.tryFromAlgebraic(clean.substring(2, 4)) ?: return null
        val promo = if (clean.length == 5) {
            when (clean[4]) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> return null
            }
        } else null

        if (position == null) {
            return Move(from, to, promo)
        }
        val legal = MoveGenerator.generateLegalMoves(position)
        return legal.firstOrNull { it.from == from && it.to == to && it.promotion == promo }
            ?: Move(from, to, promo)
    }
}

object SanFormatter {
    fun toSan(position: ChessPosition, move: Move): String {
        if (move.isCastleKingSide) {
            return appendCheckSuffix(position, move, "O-O")
        }
        if (move.isCastleQueenSide) {
            return appendCheckSuffix(position, move, "O-O-O")
        }

        val movingPiece = position.pieceAt(move.from) ?: return move.uci
        val isCapture = move.isEnPassant || position.pieceAt(move.to) != null

        val sb = StringBuilder()
        if (movingPiece.type == PieceType.PAWN) {
            if (isCapture) {
                sb.append(move.from.fileChar)
                sb.append('x')
            }
            sb.append(move.to.algebraic)
            if (move.promotion != null) {
                sb.append('=')
                sb.append(move.promotion.sanLetter)
            }
        } else {
            sb.append(movingPiece.type.sanLetter)
            val legalPeers = MoveGenerator.generateLegalMoves(position).filter { other ->
                other.to == move.to &&
                    other.from != move.from &&
                    position.pieceAt(other.from) == movingPiece
            }
            if (legalPeers.isNotEmpty()) {
                val sameFile = legalPeers.any { it.from.file == move.from.file }
                val sameRank = legalPeers.any { it.from.rank == move.from.rank }
                when {
                    !sameFile -> sb.append(move.from.fileChar)
                    !sameRank -> sb.append(move.from.rankChar)
                    else -> sb.append(move.from.algebraic)
                }
            }
            if (isCapture) sb.append('x')
            sb.append(move.to.algebraic)
        }

        return appendCheckSuffix(position, move, sb.toString())
    }

    fun pvUciToSan(startPosition: ChessPosition, pvUci: List<String>, maxPlies: Int = 10): List<String> {
        val result = mutableListOf<String>()
        var current = startPosition
        for (uci in pvUci.take(maxPlies)) {
            val legal = MoveGenerator.generateLegalMoves(current)
            val match = legal.firstOrNull { it.uci.equals(uci, ignoreCase = true) } ?: break
            result.add(toSan(current, match))
            current = MoveGenerator.applyMove(current, match)
        }
        return result
    }

    fun formatLineWithMoveNumbers(startPosition: ChessPosition, sanMoves: List<String>): String {
        if (sanMoves.isEmpty()) return ""
        val sb = StringBuilder()
        var moveNo = startPosition.fullMoveNumber
        var turn = startPosition.sideToMove
        sanMoves.forEachIndexed { idx, san ->
            if (idx > 0) sb.append(' ')
            if (turn == Side.WHITE) {
                sb.append(moveNo).append(". ").append(san)
            } else if (idx == 0) {
                sb.append(moveNo).append("... ").append(san)
            } else {
                sb.append(san)
            }
            if (turn == Side.BLACK) moveNo++
            turn = turn.opposite()
        }
        return sb.toString()
    }

    private fun appendCheckSuffix(position: ChessPosition, move: Move, base: String): String {
        val next = MoveGenerator.applyMove(position, move)
        val status = MoveGenerator.gameStatus(next)
        return when (status) {
            com.chessmind.ai.core.chess.model.GameStatus.CHECKMATE -> "$base#"
            com.chessmind.ai.core.chess.model.GameStatus.CHECK -> "$base+"
            else -> base
        }
    }
}

object PgnExporter {
    fun exportAnalysis(
        fen: String,
        pvSan: List<String>,
        evalLabel: String,
        engineName: String,
        userSide: Side,
    ): String {
        val pos = FenParser.tryParse(fen).getOrElse { ChessPosition.starting() }
        val movesText = SanFormatter.formatLineWithMoveNumbers(pos, pvSan)
        return buildString {
            appendLine("[Event \"ChessMind AI Analysis\"]")
            appendLine("[Site \"ChessMind AI Practice Companion\"]")
            appendLine("[White \"${if (userSide == Side.WHITE) "Player" else "Opponent"}\"]")
            appendLine("[Black \"${if (userSide == Side.BLACK) "Player" else "Opponent"}\"]")
            appendLine("[SetUp \"1\"]")
            appendLine("[FEN \"$fen\"]")
            appendLine("[Annotator \"$engineName ($evalLabel)\"]")
            appendLine()
            append(if (movesText.isNotBlank()) movesText else "*")
            appendLine(" *")
        }
    }
}
