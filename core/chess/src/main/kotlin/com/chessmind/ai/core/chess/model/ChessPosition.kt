package com.chessmind.ai.core.chess.model

import com.chessmind.ai.core.chess.codec.FenSerializer

data class ChessPosition(
    val board: List<Piece?>,
    val sideToMove: Side = Side.WHITE,
    val castling: CastlingRights = CastlingRights(),
    val enPassantSquare: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
) {
    init {
        require(board.size == 64) { "Board must contain 64 squares, got ${board.size}" }
    }

    fun pieceAt(square: Square): Piece? = board[square.index]

    fun pieceAt(file: Int, rank: Int): Piece? {
        if (file !in 0..7 || rank !in 0..7) return null
        return board[rank * 8 + file]
    }

    fun findKing(side: Side): Square? {
        for (i in 0..63) {
            val p = board[i]
            if (p != null && p.side == side && p.type == PieceType.KING) {
                return Square(i)
            }
        }
        return null
    }

    fun piecesOf(side: Side): List<Pair<Square, Piece>> = buildList {
        for (i in 0..63) {
            val p = board[i]
            if (p != null && p.side == side) {
                add(Square(i) to p)
            }
        }
    }

    fun withPieceAt(square: Square, piece: Piece?): ChessPosition {
        val next = board.toMutableList()
        next[square.index] = piece
        return copy(board = next)
    }

    fun withSideToMove(side: Side): ChessPosition = copy(sideToMove = side, enPassantSquare = null)

    fun toFen(): String = FenSerializer.serialize(this)

    fun hasValidKings(): Boolean {
        val whiteKings = board.count { it?.side == Side.WHITE && it.type == PieceType.KING }
        val blackKings = board.count { it?.side == Side.BLACK && it.type == PieceType.KING }
        return whiteKings == 1 && blackKings == 1
    }

    fun hasInvalidPawns(): Boolean {
        for (file in 0..7) {
            val rank1 = pieceAt(file, 0)
            val rank8 = pieceAt(file, 7)
            if (rank1?.type == PieceType.PAWN || rank8?.type == PieceType.PAWN) return true
        }
        return false
    }

    companion object {
        const val STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun empty(sideToMove: Side = Side.WHITE): ChessPosition =
            ChessPosition(
                board = List(64) { null },
                sideToMove = sideToMove,
                castling = CastlingRights.NONE,
            )

        fun starting(): ChessPosition =
            com.chessmind.ai.core.chess.codec.FenParser.parse(STARTING_FEN)
    }
}
