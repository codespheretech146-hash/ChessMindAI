package com.chessmind.ai.core.chess.rules

import com.chessmind.ai.core.chess.model.CastlingRights
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.GameStatus
import com.chessmind.ai.core.chess.model.Move
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square

object AttackDetector {
    private val KNIGHT_DELTAS = arrayOf(
        1 to 2, 2 to 1, 2 to -1, 1 to -2,
        -1 to -2, -2 to -1, -2 to 1, -1 to 2,
    )
    private val KING_DELTAS = arrayOf(
        -1 to -1, 0 to -1, 1 to -1,
        -1 to 0,           1 to 0,
        -1 to 1,  0 to 1,  1 to 1,
    )
    val BISHOP_DIRS = arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
    val ROOK_DIRS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

    fun isSquareAttackedBy(position: ChessPosition, target: Square, attacker: Side): Boolean {
        val tf = target.file
        val tr = target.rank

        // Pawn attacks
        val pawnRank = if (attacker == Side.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = tf + df
                if (pf in 0..7) {
                    val p = position.pieceAt(pf, pawnRank)
                    if (p != null && p.side == attacker && p.type == PieceType.PAWN) return true
                }
            }
        }

        // Knight attacks
        for ((df, dr) in KNIGHT_DELTAS) {
            val f = tf + df
            val r = tr + dr
            if (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null && p.side == attacker && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks
        for ((df, dr) in KING_DELTAS) {
            val f = tf + df
            val r = tr + dr
            if (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null && p.side == attacker && p.type == PieceType.KING) return true
            }
        }

        // Sliding diagonal (Bishop / Queen)
        for ((df, dr) in BISHOP_DIRS) {
            var f = tf + df
            var r = tr + dr
            while (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null) {
                    if (p.side == attacker && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        // Sliding orthogonal (Rook / Queen)
        for ((df, dr) in ROOK_DIRS) {
            var f = tf + df
            var r = tr + dr
            while (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null) {
                    if (p.side == attacker && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        return false
    }

    fun attackersOf(position: ChessPosition, target: Square, attackerSide: Side): List<Square> {
        val result = mutableListOf<Square>()
        val tf = target.file
        val tr = target.rank

        val pawnRank = if (attackerSide == Side.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = tf + df
                if (pf in 0..7) {
                    val p = position.pieceAt(pf, pawnRank)
                    if (p != null && p.side == attackerSide && p.type == PieceType.PAWN) {
                        result.add(Square.of(pf, pawnRank))
                    }
                }
            }
        }

        for ((df, dr) in KNIGHT_DELTAS) {
            val f = tf + df
            val r = tr + dr
            if (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null && p.side == attackerSide && p.type == PieceType.KNIGHT) {
                    result.add(Square.of(f, r))
                }
            }
        }

        for ((df, dr) in KING_DELTAS) {
            val f = tf + df
            val r = tr + dr
            if (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null && p.side == attackerSide && p.type == PieceType.KING) {
                    result.add(Square.of(f, r))
                }
            }
        }

        for ((df, dr) in BISHOP_DIRS) {
            var f = tf + df
            var r = tr + dr
            while (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null) {
                    if (p.side == attackerSide && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        result.add(Square.of(f, r))
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        for ((df, dr) in ROOK_DIRS) {
            var f = tf + df
            var r = tr + dr
            while (f in 0..7 && r in 0..7) {
                val p = position.pieceAt(f, r)
                if (p != null) {
                    if (p.side == attackerSide && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        result.add(Square.of(f, r))
                    }
                    break
                }
                f += df
                r += dr
            }
        }

        return result
    }

    /** Returns all squares attacked (pseudo-legally) by the piece located at [origin]. */
    fun squaresAttackedByPiece(position: ChessPosition, origin: Square): List<Square> {
        val piece = position.pieceAt(origin) ?: return emptyList()
        val f0 = origin.file
        val r0 = origin.rank
        val targets = mutableListOf<Square>()

        when (piece.type) {
            PieceType.PAWN -> {
                val dr = if (piece.side == Side.WHITE) 1 else -1
                val nr = r0 + dr
                if (nr in 0..7) {
                    if (f0 - 1 in 0..7) targets.add(Square.of(f0 - 1, nr))
                    if (f0 + 1 in 0..7) targets.add(Square.of(f0 + 1, nr))
                }
            }
            PieceType.KNIGHT -> {
                for ((df, dr) in KNIGHT_DELTAS) {
                    val f = f0 + df
                    val r = r0 + dr
                    if (f in 0..7 && r in 0..7) targets.add(Square.of(f, r))
                }
            }
            PieceType.KING -> {
                for ((df, dr) in KING_DELTAS) {
                    val f = f0 + df
                    val r = r0 + dr
                    if (f in 0..7 && r in 0..7) targets.add(Square.of(f, r))
                }
            }
            PieceType.BISHOP -> addRayAttacks(position, f0, r0, BISHOP_DIRS, targets)
            PieceType.ROOK -> addRayAttacks(position, f0, r0, ROOK_DIRS, targets)
            PieceType.QUEEN -> addRayAttacks(position, f0, r0, QUEEN_DIRS, targets)
        }
        return targets
    }

    private fun addRayAttacks(
        position: ChessPosition,
        f0: Int,
        r0: Int,
        dirs: Array<Pair<Int, Int>>,
        out: MutableList<Square>,
    ) {
        for ((df, dr) in dirs) {
            var f = f0 + df
            var r = r0 + dr
            while (f in 0..7 && r in 0..7) {
                out.add(Square.of(f, r))
                if (position.pieceAt(f, r) != null) break
                f += df
                r += dr
            }
        }
    }

    fun isInCheck(position: ChessPosition, side: Side): Boolean {
        val kingSq = position.findKing(side) ?: return false
        return isSquareAttackedBy(position, kingSq, side.opposite())
    }
}

object MoveGenerator {
    private val KNIGHT_DELTAS = arrayOf(
        1 to 2, 2 to 1, 2 to -1, 1 to -2,
        -1 to -2, -2 to -1, -2 to 1, -1 to 2,
    )
    private val KING_DELTAS = arrayOf(
        -1 to -1, 0 to -1, 1 to -1,
        -1 to 0,           1 to 0,
        -1 to 1,  0 to 1,  1 to 1,
    )
    private val PROMOTIONS = arrayOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

    fun generateLegalMoves(position: ChessPosition): List<Move> {
        val side = position.sideToMove
        val pseudo = generatePseudoLegalMoves(position, side)
        return pseudo.filter { move ->
            val next = applyMove(position, move)
            !AttackDetector.isInCheck(next, side)
        }
    }

    fun generateLegalMovesFrom(position: ChessPosition, square: Square): List<Move> {
        val piece = position.pieceAt(square) ?: return emptyList()
        if (piece.side != position.sideToMove) return emptyList()
        return generateLegalMoves(position).filter { it.from == square }
    }

    fun gameStatus(position: ChessPosition): GameStatus {
        val inCheck = AttackDetector.isInCheck(position, position.sideToMove)
        val hasLegal = generateLegalMoves(position).isNotEmpty()
        return when {
            inCheck && !hasLegal -> GameStatus.CHECKMATE
            inCheck -> GameStatus.CHECK
            !hasLegal -> GameStatus.STALEMATE
            else -> GameStatus.ONGOING
        }
    }

    fun applyMove(position: ChessPosition, move: Move): ChessPosition {
        val board = position.board.toMutableList()
        val moving = board[move.from.index] ?: return position
        val captured = board[move.to.index]

        board[move.from.index] = null

        // En passant capture removes the opponent pawn on the passed square
        if (move.isEnPassant) {
            val capturedRank = if (moving.side == Side.WHITE) move.to.rank - 1 else move.to.rank + 1
            board[capturedRank * 8 + move.to.file] = null
        }

        // Castling rook shift
        if (move.isCastleKingSide) {
            val rank = move.from.rank
            board[rank * 8 + 5] = board[rank * 8 + 7]
            board[rank * 8 + 7] = null
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            board[rank * 8 + 3] = board[rank * 8 + 0]
            board[rank * 8 + 0] = null
        }

        val placedPiece = if (move.promotion != null) Piece(moving.side, move.promotion) else moving
        board[move.to.index] = placedPiece

        // Update castling rights
        var wk = position.castling.whiteKingSide
        var wq = position.castling.whiteQueenSide
        var bk = position.castling.blackKingSide
        var bq = position.castling.blackQueenSide

        if (moving.type == PieceType.KING) {
            if (moving.side == Side.WHITE) {
                wk = false; wq = false
            } else {
                bk = false; bq = false
            }
        }
        when (move.from.algebraic) {
            "h1" -> wk = false
            "a1" -> wq = false
            "h8" -> bk = false
            "a8" -> bq = false
        }
        when (move.to.algebraic) {
            "h1" -> wk = false
            "a1" -> wq = false
            "h8" -> bk = false
            "a8" -> bq = false
        }

        // Update en passant square for double pawn advance
        val ep = if (moving.type == PieceType.PAWN && kotlin.math.abs(move.to.rank - move.from.rank) == 2) {
            Square.of(move.from.file, (move.from.rank + move.to.rank) / 2)
        } else null

        val nextHalfMove = if (moving.type == PieceType.PAWN || captured != null || move.isEnPassant) {
            0
        } else {
            position.halfMoveClock + 1
        }
        val nextFullMove = if (moving.side == Side.BLACK) position.fullMoveNumber + 1 else position.fullMoveNumber

        return ChessPosition(
            board = board,
            sideToMove = moving.side.opposite(),
            castling = CastlingRights(wk, wq, bk, bq),
            enPassantSquare = ep,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
        )
    }

    private fun generatePseudoLegalMoves(position: ChessPosition, side: Side): List<Move> {
        val moves = mutableListOf<Move>()
        for (i in 0..63) {
            val piece = position.board[i] ?: continue
            if (piece.side != side) continue
            val from = Square(i)
            when (piece.type) {
                PieceType.PAWN -> addPawnMoves(position, from, side, moves)
                PieceType.KNIGHT -> addJumpMoves(position, from, side, KNIGHT_DELTAS, moves)
                PieceType.BISHOP -> addSliderMoves(position, from, side, AttackDetector.BISHOP_DIRS, moves)
                PieceType.ROOK -> addSliderMoves(position, from, side, AttackDetector.ROOK_DIRS, moves)
                PieceType.QUEEN -> addSliderMoves(position, from, side, AttackDetector.QUEEN_DIRS, moves)
                PieceType.KING -> {
                    addJumpMoves(position, from, side, KING_DELTAS, moves)
                    addCastlingMoves(position, side, moves)
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(position: ChessPosition, from: Square, side: Side, out: MutableList<Move>) {
        val dir = if (side == Side.WHITE) 1 else -1
        val startRank = if (side == Side.WHITE) 1 else 6
        val promoRank = if (side == Side.WHITE) 7 else 0
        val f = from.file
        val r = from.rank
        val oneRank = r + dir
        if (oneRank !in 0..7) return

        // Single push
        if (position.pieceAt(f, oneRank) == null) {
            val to = Square.of(f, oneRank)
            if (oneRank == promoRank) {
                for (promo in PROMOTIONS) out.add(Move(from, to, promotion = promo))
            } else {
                out.add(Move(from, to))
                // Double push
                val twoRank = r + 2 * dir
                if (r == startRank && twoRank in 0..7 && position.pieceAt(f, twoRank) == null) {
                    out.add(Move(from, Square.of(f, twoRank)))
                }
            }
        }

        // Captures & en passant
        for (df in intArrayOf(-1, 1)) {
            val cf = f + df
            if (cf !in 0..7) continue
            val targetSq = Square.of(cf, oneRank)
            val occupant = position.pieceAt(targetSq)
            if (occupant != null && occupant.side != side) {
                if (oneRank == promoRank) {
                    for (promo in PROMOTIONS) out.add(Move(from, targetSq, promotion = promo))
                } else {
                    out.add(Move(from, targetSq))
                }
            } else if (position.enPassantSquare == targetSq) {
                out.add(Move(from, targetSq, isEnPassant = true))
            }
        }
    }

    private fun addJumpMoves(
        position: ChessPosition,
        from: Square,
        side: Side,
        deltas: Array<Pair<Int, Int>>,
        out: MutableList<Move>,
    ) {
        val f0 = from.file
        val r0 = from.rank
        for ((df, dr) in deltas) {
            val f = f0 + df
            val r = r0 + dr
            if (f in 0..7 && r in 0..7) {
                val occ = position.pieceAt(f, r)
                if (occ == null || occ.side != side) {
                    out.add(Move(from, Square.of(f, r)))
                }
            }
        }
    }

    private fun addSliderMoves(
        position: ChessPosition,
        from: Square,
        side: Side,
        dirs: Array<Pair<Int, Int>>,
        out: MutableList<Move>,
    ) {
        val f0 = from.file
        val r0 = from.rank
        for ((df, dr) in dirs) {
            var f = f0 + df
            var r = r0 + dr
            while (f in 0..7 && r in 0..7) {
                val occ = position.pieceAt(f, r)
                val to = Square.of(f, r)
                if (occ == null) {
                    out.add(Move(from, to))
                } else {
                    if (occ.side != side) out.add(Move(from, to))
                    break
                }
                f += df
                r += dr
            }
        }
    }

    private fun addCastlingMoves(position: ChessPosition, side: Side, out: MutableList<Move>) {
        val rank = if (side == Side.WHITE) 0 else 7
        val enemy = side.opposite()
        val kingSq = Square.of(4, rank)
        val king = position.pieceAt(kingSq) ?: return
        if (king.side != side || king.type != PieceType.KING) return
        if (AttackDetector.isSquareAttackedBy(position, kingSq, enemy)) return

        val canKingSide = if (side == Side.WHITE) position.castling.whiteKingSide else position.castling.blackKingSide
        if (canKingSide) {
            val fSq = Square.of(5, rank)
            val gSq = Square.of(6, rank)
            val rook = position.pieceAt(7, rank)
            if (rook?.side == side && rook.type == PieceType.ROOK &&
                position.pieceAt(fSq) == null && position.pieceAt(gSq) == null &&
                !AttackDetector.isSquareAttackedBy(position, fSq, enemy) &&
                !AttackDetector.isSquareAttackedBy(position, gSq, enemy)
            ) {
                out.add(Move(kingSq, gSq, isCastleKingSide = true))
            }
        }

        val canQueenSide = if (side == Side.WHITE) position.castling.whiteQueenSide else position.castling.blackQueenSide
        if (canQueenSide) {
            val dSq = Square.of(3, rank)
            val cSq = Square.of(2, rank)
            val bSq = Square.of(1, rank)
            val rook = position.pieceAt(0, rank)
            if (rook?.side == side && rook.type == PieceType.ROOK &&
                position.pieceAt(dSq) == null && position.pieceAt(cSq) == null && position.pieceAt(bSq) == null &&
                !AttackDetector.isSquareAttackedBy(position, dSq, enemy) &&
                !AttackDetector.isSquareAttackedBy(position, cSq, enemy)
            ) {
                out.add(Move(kingSq, cSq, isCastleQueenSide = true))
            }
        }
    }
}
