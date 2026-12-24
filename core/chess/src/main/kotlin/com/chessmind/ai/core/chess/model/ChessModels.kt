package com.chessmind.ai.core.chess.model

enum class Side {
    WHITE,
    BLACK;

    fun opposite(): Side = if (this == WHITE) BLACK else WHITE

    val fenChar: Char
        get() = if (this == WHITE) 'w' else 'b'

    companion object {
        fun fromFenChar(c: Char): Side = when (c.lowercaseChar()) {
            'w' -> WHITE
            'b' -> BLACK
            else -> throw IllegalArgumentException("Invalid side character: '$c'")
        }
    }
}

enum class PieceType(
    val fenChar: Char,
    val sanLetter: String,
    val value: Int,
    val displayName: String,
) {
    PAWN('p', "", 1, "Pawn"),
    KNIGHT('n', "N", 3, "Knight"),
    BISHOP('b', "B", 3, "Bishop"),
    ROOK('r', "R", 5, "Rook"),
    QUEEN('q', "Q", 9, "Queen"),
    KING('k', "K", 100, "King");

    companion object {
        fun fromFenChar(c: Char): PieceType = when (c.lowercaseChar()) {
            'p' -> PAWN
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            'k' -> KING
            else -> throw IllegalArgumentException("Invalid piece character: '$c'")
        }
    }
}

data class Piece(
    val side: Side,
    val type: PieceType,
) {
    val fenChar: Char
        get() = if (side == Side.WHITE) type.fenChar.uppercaseChar() else type.fenChar.lowercaseChar()

    val shortCode: String
        get() = "${if (side == Side.WHITE) 'w' else 'b'}${type.fenChar}"

    val displayName: String
        get() = "${side.name.lowercase().replaceFirstChar(Char::uppercase)} ${type.displayName}"

    companion object {
        fun fromFenChar(c: Char): Piece {
            val side = if (c.isUpperCase()) Side.WHITE else Side.BLACK
            return Piece(side, PieceType.fromFenChar(c))
        }

        fun fromShortCode(code: String): Piece? {
            if (code.length != 2) return null
            val side = when (code[0]) {
                'w' -> Side.WHITE
                'b' -> Side.BLACK
                else -> return null
            }
            val type = runCatching { PieceType.fromFenChar(code[1]) }.getOrNull() ?: return null
            return Piece(side, type)
        }
    }
}

@JvmInline
value class Square(val index: Int) {
    init {
        require(index in 0..63) { "Square index out of range: $index" }
    }

    val file: Int get() = index and 7 // 0 = a, 7 = h
    val rank: Int get() = index shr 3 // 0 = 1, 7 = 8
    val fileChar: Char get() = ('a' + file)
    val rankChar: Char get() = ('1' + rank)
    val algebraic: String get() = "$fileChar$rankChar"
    val isLight: Boolean get() = ((file + rank) and 1) == 1

    override fun toString(): String = algebraic

    companion object {
        fun of(file: Int, rank: Int): Square {
            require(file in 0..7 && rank in 0..7) { "Invalid file/rank: ($file, $rank)" }
            return Square(rank * 8 + file)
        }

        fun fromAlgebraic(notation: String): Square {
            require(notation.length == 2) { "Invalid square notation: '$notation'" }
            val file = notation[0].lowercaseChar() - 'a'
            val rank = notation[1] - '1'
            require(file in 0..7 && rank in 0..7) { "Invalid square notation: '$notation'" }
            return of(file, rank)
        }

        fun tryFromAlgebraic(notation: String): Square? =
            runCatching { fromAlgebraic(notation) }.getOrNull()

        val ALL: List<Square> = List(64) { Square(it) }
    }
}

data class Move(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false,
) {
    val uci: String
        get() = buildString {
            append(from.algebraic)
            append(to.algebraic)
            if (promotion != null) append(promotion.fenChar.lowercaseChar())
        }

    override fun toString(): String = uci
}

data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true,
) {
    fun isEmpty(): Boolean = !whiteKingSide && !whiteQueenSide && !blackKingSide && !blackQueenSide

    val fenString: String
        get() = buildString {
            if (whiteKingSide) append('K')
            if (whiteQueenSide) append('Q')
            if (blackKingSide) append('k')
            if (blackQueenSide) append('q')
            if (isEmpty()) append('-')
        }

    companion object {
        val NONE = CastlingRights(false, false, false, false)

        fun fromFen(token: String): CastlingRights {
            if (token == "-") return NONE
            return CastlingRights(
                whiteKingSide = 'K' in token,
                whiteQueenSide = 'Q' in token,
                blackKingSide = 'k' in token,
                blackQueenSide = 'q' in token,
            )
        }
    }
}

enum class GameStatus {
    ONGOING,
    CHECK,
    CHECKMATE,
    STALEMATE,
}
