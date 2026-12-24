package com.chessmind.ai.core.chess.tactics

import com.chessmind.ai.core.chess.codec.SanFormatter
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.GameStatus
import com.chessmind.ai.core.chess.model.Move
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.chess.rules.AttackDetector
import com.chessmind.ai.core.chess.rules.MoveGenerator

enum class TacticalMotifType(val label: String) {
    CHECKMATE_PATTERN("Mate Pattern"),
    FORK("Fork"),
    PIN("Pin"),
    SKEWER("Skewer"),
    DISCOVERED_ATTACK("Discovered Attack"),
    HANGING_PIECE("Hanging Piece"),
    BACK_RANK_THREAT("Back-Rank Threat"),
    CHECK_OPPORTUNITY("Check Opportunity"),
}

enum class FindingSeverity {
    CRITICAL,
    HIGH,
    MEDIUM,
    INFO,
}

data class HighlightArrow(
    val from: String,
    val to: String,
    val role: ArrowRole,
)

enum class ArrowRole {
    BEST_MOVE,
    CANDIDATE,
    TACTIC,
    THREAT,
    DEFENSE,
}

data class TacticalFinding(
    val id: String,
    val type: TacticalMotifType,
    val title: String,
    val description: String,
    val severity: FindingSeverity,
    val moveUci: String? = null,
    val moveSan: String? = null,
    val focusSquares: List<String> = emptyList(),
    val arrows: List<HighlightArrow> = emptyList(),
)

data class ThreatFinding(
    val id: String,
    val title: String,
    val description: String,
    val severity: FindingSeverity,
    val threatMoveUci: String? = null,
    val threatMoveSan: String? = null,
    val targetSquare: String? = null,
    val arrows: List<HighlightArrow> = emptyList(),
)

data class DefensiveFinding(
    val id: String,
    val title: String,
    val description: String,
    val moveUci: String? = null,
    val moveSan: String? = null,
    val focusSquares: List<String> = emptyList(),
    val arrows: List<HighlightArrow> = emptyList(),
)

enum class GamePhase(val label: String) {
    OPENING("Opening"),
    MIDDLEGAME("Middlegame"),
    ENDGAME("Endgame"),
}

data class MaterialBalance(
    val whitePoints: Int,
    val blackPoints: Int,
    val whiteAdvantage: Int,
    val gamePhase: GamePhase,
    val whiteKingSafety: String,
    val blackKingSafety: String,
) {
    fun advantageFor(side: Side): Int = if (side == Side.WHITE) whiteAdvantage else -whiteAdvantage
}

data class TacticalReport(
    val tactics: List<TacticalFinding>,
    val threats: List<ThreatFinding>,
    val defenses: List<DefensiveFinding>,
    val material: MaterialBalance,
)

object TacticalAnalyzer {

    fun analyze(
        position: ChessPosition,
        userSide: Side,
        candidateMovesUci: List<String> = emptyList(),
        mateScore: Int? = null,
    ): TacticalReport {
        val tactics = mutableListOf<TacticalFinding>()
        val threats = mutableListOf<ThreatFinding>()
        val defenses = mutableListOf<DefensiveFinding>()

        val sideToMove = position.sideToMove
        val legalMoves = MoveGenerator.generateLegalMoves(position)

        // 1. Mate pattern detection (engine mate score or immediate mate in 1)
        if (mateScore != null && mateScore != 0) {
            val winningSide = if (mateScore > 0) sideToMove else sideToMove.opposite()
            val plies = kotlin.math.abs(mateScore)
            val isUserWinning = winningSide == userSide
            val bestUci = candidateMovesUci.firstOrNull()
            val bestMove = bestUci?.let { u -> legalMoves.firstOrNull { it.uci.equals(u, true) } }
            val finding = TacticalFinding(
                id = "mate_engine_$plies",
                type = TacticalMotifType.CHECKMATE_PATTERN,
                title = if (isUserWinning) "Forced Mate in $plies" else "Opponent Has Mate in $plies",
                description = if (isUserWinning) {
                    "Engine detected a forced checkmate sequence in $plies move${if (plies == 1) "" else "s"}."
                } else {
                    "Critical warning: opponent can force checkmate in $plies move${if (plies == 1) "" else "s"}."
                },
                severity = FindingSeverity.CRITICAL,
                moveUci = bestMove?.uci,
                moveSan = bestMove?.let { SanFormatter.toSan(position, it) },
                focusSquares = listOfNotNull(
                    position.findKing(winningSide.opposite())?.algebraic,
                    bestMove?.to?.algebraic,
                ),
                arrows = listOfNotNull(
                    bestMove?.let { HighlightArrow(it.from.algebraic, it.to.algebraic, if (isUserWinning) ArrowRole.TACTIC else ArrowRole.THREAT) }
                ),
            )
            tactics.add(finding)
        } else {
            val mateInOne = legalMoves.firstOrNull { MoveGenerator.gameStatus(MoveGenerator.applyMove(position, it)) == GameStatus.CHECKMATE }
            if (mateInOne != null) {
                val san = SanFormatter.toSan(position, mateInOne)
                tactics.add(
                    TacticalFinding(
                        id = "mate1_${mateInOne.uci}",
                        type = TacticalMotifType.CHECKMATE_PATTERN,
                        title = "Checkmate in 1 ($san)",
                        description = "${sideToMove.name.lowercase().replaceFirstChar(Char::uppercase)} delivers immediate checkmate with $san.",
                        severity = FindingSeverity.CRITICAL,
                        moveUci = mateInOne.uci,
                        moveSan = san,
                        focusSquares = listOf(mateInOne.from.algebraic, mateInOne.to.algebraic),
                        arrows = listOf(HighlightArrow(mateInOne.from.algebraic, mateInOne.to.algebraic, ArrowRole.TACTIC)),
                    )
                )
            }
        }

        // 2. Existing pins & skewers on the board (both sides, prioritized for user)
        detectPinsAndSkewers(position, sideToMove, tactics)

        // 3. Tactical motifs created by candidate moves (or all forcing moves if few candidates)
        val movesToInspect = if (candidateMovesUci.isNotEmpty()) {
            val matched = candidateMovesUci.mapNotNull { uci -> legalMoves.firstOrNull { it.uci.equals(uci, true) } }
            (matched + legalMoves.filter { it !in matched && (position.pieceAt(it.to) != null || MoveGenerator.gameStatus(MoveGenerator.applyMove(position, it)) == GameStatus.CHECK) }).take(24)
        } else {
            legalMoves.take(40)
        }

        for (move in movesToInspect) {
            val movedPiece = position.pieceAt(move.from) ?: continue
            val next = MoveGenerator.applyMove(position, move)
            val san = SanFormatter.toSan(position, move)

            // Skip moves that hang the moving piece for free to a weaker attacker (unless mate)
            val nextAttackers = AttackDetector.attackersOf(next, move.to, sideToMove.opposite())
            val nextDefenders = AttackDetector.attackersOf(next, move.to, sideToMove)
            val isCheck = AttackDetector.isInCheck(next, sideToMove.opposite())
            val isBlunderIntoCapture = nextAttackers.isNotEmpty() &&
                nextDefenders.isEmpty() &&
                !isCheck &&
                movedPiece.type != PieceType.PAWN

            // Fork detection on resulting square
            if (!isBlunderIntoCapture) {
                detectForkAfterMove(next, move, movedPiece, san, sideToMove, tactics)
                detectDiscoveredAttack(position, next, move, san, sideToMove, tactics)
            }

            // Back-rank check/threat
            if (isCheck) {
                val enemyKing = next.findKing(sideToMove.opposite())
                val enemyBackRank = if (sideToMove == Side.WHITE) 7 else 0
                if (enemyKing != null && enemyKing.rank == enemyBackRank && move.to.rank == enemyBackRank &&
                    (movedPiece.type == PieceType.ROOK || movedPiece.type == PieceType.QUEEN)
                ) {
                    val escaped = MoveGenerator.generateLegalMoves(next).any { it.from == enemyKing }
                    if (!escaped) {
                        tactics.add(
                            TacticalFinding(
                                id = "backrank_${move.uci}",
                                type = TacticalMotifType.BACK_RANK_THREAT,
                                title = "Back-Rank Assault ($san)",
                                description = "$san attacks the opponent king trapped on the back rank.",
                                severity = FindingSeverity.HIGH,
                                moveUci = move.uci,
                                moveSan = san,
                                focusSquares = listOf(move.to.algebraic, enemyKing.algebraic),
                                arrows = listOf(HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.TACTIC)),
                            )
                        )
                    }
                }
            }
        }

        // 4. Hanging / undefended pieces currently on board
        detectHangingPieces(position, userSide, tactics, threats)

        // 5. Opponent threats (simulated on opponent's turn when opponent can move)
        detectOpponentThreats(position, userSide, threats)

        // 6. Defensive opportunities for the side to move (or user side when threatened)
        detectDefensiveOpportunities(position, sideToMove, legalMoves, threats, defenses)

        // 7. Deduplicate and sort by severity
        val uniqueTactics = tactics.distinctBy { "${it.type}_${it.moveUci}_${it.focusSquares.sorted()}" }
            .sortedBy { it.severity.ordinal }
            .take(10)
        val uniqueThreats = threats.distinctBy { "${it.targetSquare}_${it.threatMoveUci}" }
            .sortedBy { it.severity.ordinal }
            .take(8)
        val uniqueDefenses = defenses.distinctBy { it.moveUci ?: it.title }
            .take(6)

        val material = computeMaterial(position)
        return TacticalReport(uniqueTactics, uniqueThreats, uniqueDefenses, material)
    }

    private fun detectForkAfterMove(
        next: ChessPosition,
        move: Move,
        movedPiece: Piece,
        san: String,
        mover: Side,
        out: MutableList<TacticalFinding>,
    ) {
        val enemy = mover.opposite()
        val pieceOnTo = next.pieceAt(move.to) ?: return
        val attackedSquares = AttackDetector.squaresAttackedByPiece(next, move.to)
        val valuableTargets = attackedSquares.mapNotNull { sq ->
            val target = next.pieceAt(sq) ?: return@mapNotNull null
            if (target.side != enemy) return@mapNotNull null
            val defenders = AttackDetector.attackersOf(next, sq, enemy)
            val isValuable = target.type == PieceType.KING ||
                target.type.value >= pieceOnTo.type.value ||
                (defenders.isEmpty() && target.type.value >= 3) ||
                (target.type == PieceType.ROOK && pieceOnTo.type == PieceType.KNIGHT)
            if (isValuable) sq to target else null
        }

        if (valuableTargets.size >= 2) {
            val sorted = valuableTargets.sortedByDescending { it.second.type.value }
            val names = sorted.take(3).joinToString(" & ") { "${it.second.type.displayName} (${it.first.algebraic})" }
            val hasKing = sorted.any { it.second.type == PieceType.KING }
            val arrows = buildList {
                add(HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.TACTIC))
                sorted.take(2).forEach { (sq, _) ->
                    add(HighlightArrow(move.to.algebraic, sq.algebraic, ArrowRole.TACTIC))
                }
            }
            out.add(
                TacticalFinding(
                    id = "fork_${move.uci}",
                    type = TacticalMotifType.FORK,
                    title = "${pieceOnTo.type.displayName} Fork ($san)",
                    description = "$san simultaneously targets $names.",
                    severity = if (hasKing) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                    moveUci = move.uci,
                    moveSan = san,
                    focusSquares = listOf(move.to.algebraic) + sorted.map { it.first.algebraic },
                    arrows = arrows,
                )
            )
        }
    }

    private fun detectPinsAndSkewers(
        position: ChessPosition,
        sideToMove: Side,
        out: MutableList<TacticalFinding>,
    ) {
        val allDirs = AttackDetector.QUEEN_DIRS
        for (i in 0..63) {
            val slider = position.board[i] ?: continue
            if (slider.type != PieceType.BISHOP && slider.type != PieceType.ROOK && slider.type != PieceType.QUEEN) continue
            val origin = Square(i)
            val dirs = when (slider.type) {
                PieceType.BISHOP -> AttackDetector.BISHOP_DIRS
                PieceType.ROOK -> AttackDetector.ROOK_DIRS
                else -> allDirs
            }

            for ((df, dr) in dirs) {
                var f = origin.file + df
                var r = origin.rank + dr
                var first: Pair<Square, Piece>? = null
                var second: Pair<Square, Piece>? = null
                while (f in 0..7 && r in 0..7) {
                    val p = position.pieceAt(f, r)
                    if (p != null) {
                        if (first == null) {
                            first = Square.of(f, r) to p
                        } else {
                            second = Square.of(f, r) to p
                            break
                        }
                    }
                    f += df
                    r += dr
                }

                if (first != null && second != null &&
                    first.second.side != slider.side &&
                    second.second.side != slider.side
                ) {
                    val fVal = first.second.type.value
                    val sVal = second.second.type.value
                    val isAbsolutePin = second.second.type == PieceType.KING && fVal < 100
                    val isRelativePin = second.second.type != PieceType.KING && sVal >= fVal + 2 && sVal >= 5
                    val isSkewer = (first.second.type == PieceType.KING || fVal >= 5) && fVal > sVal && sVal >= 3

                    when {
                        isAbsolutePin -> out.add(
                            TacticalFinding(
                                id = "pin_${origin.algebraic}_${first.first.algebraic}",
                                type = TacticalMotifType.PIN,
                                title = "Absolute Pin on ${first.second.type.displayName} (${first.first.algebraic})",
                                description = "${slider.displayName} on ${origin.algebraic} pins the ${first.second.type.displayName} to the King on ${second.first.algebraic}.",
                                severity = if (slider.side == sideToMove) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                                focusSquares = listOf(origin.algebraic, first.first.algebraic, second.first.algebraic),
                                arrows = listOf(
                                    HighlightArrow(origin.algebraic, first.first.algebraic, ArrowRole.TACTIC),
                                    HighlightArrow(first.first.algebraic, second.first.algebraic, ArrowRole.TACTIC),
                                ),
                            )
                        )
                        isRelativePin -> out.add(
                            TacticalFinding(
                                id = "rpin_${origin.algebraic}_${first.first.algebraic}",
                                type = TacticalMotifType.PIN,
                                title = "Relative Pin (${first.first.algebraic} → ${second.first.algebraic})",
                                description = "${slider.displayName} pins ${first.second.type.displayName} against ${second.second.type.displayName} behind it.",
                                severity = FindingSeverity.MEDIUM,
                                focusSquares = listOf(origin.algebraic, first.first.algebraic, second.first.algebraic),
                                arrows = listOf(
                                    HighlightArrow(origin.algebraic, second.first.algebraic, ArrowRole.TACTIC),
                                ),
                            )
                        )
                        isSkewer -> out.add(
                            TacticalFinding(
                                id = "skewer_${origin.algebraic}_${first.first.algebraic}",
                                type = TacticalMotifType.SKEWER,
                                title = "Skewer Through ${first.second.type.displayName} (${first.first.algebraic})",
                                description = "${slider.displayName} skewers ${first.second.type.displayName} (${first.first.algebraic}) exposing ${second.second.type.displayName} (${second.first.algebraic}).",
                                severity = FindingSeverity.HIGH,
                                focusSquares = listOf(origin.algebraic, first.first.algebraic, second.first.algebraic),
                                arrows = listOf(
                                    HighlightArrow(origin.algebraic, second.first.algebraic, ArrowRole.TACTIC),
                                ),
                            )
                        )
                    }
                }
            }
        }
    }

    private fun detectDiscoveredAttack(
        before: ChessPosition,
        after: ChessPosition,
        move: Move,
        san: String,
        mover: Side,
        out: MutableList<TacticalFinding>,
    ) {
        val enemy = mover.opposite()
        val enemyKing = after.findKing(enemy)
        val beforeKingAttackers = enemyKing?.let { AttackDetector.attackersOf(before, it, mover).toSet() }.orEmpty()
        val afterKingAttackers = enemyKing?.let { AttackDetector.attackersOf(after, it, mover) }.orEmpty()

        val newSliderCheckers = afterKingAttackers.filter { sq ->
            sq != move.to && sq !in beforeKingAttackers &&
                after.pieceAt(sq)?.type in listOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)
        }

        if (newSliderCheckers.isNotEmpty() && enemyKing != null) {
            val checker = newSliderCheckers.first()
            val checkerPiece = after.pieceAt(checker) ?: return
            out.add(
                TacticalFinding(
                    id = "dcheck_${move.uci}_${checker.algebraic}",
                    type = TacticalMotifType.DISCOVERED_ATTACK,
                    title = "Discovered Check ($san)",
                    description = "Moving off ${move.from.algebraic} reveals a check from ${checkerPiece.type.displayName} on ${checker.algebraic}.",
                    severity = FindingSeverity.HIGH,
                    moveUci = move.uci,
                    moveSan = san,
                    focusSquares = listOf(move.from.algebraic, move.to.algebraic, checker.algebraic, enemyKing.algebraic),
                    arrows = listOf(
                        HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.TACTIC),
                        HighlightArrow(checker.algebraic, enemyKing.algebraic, ArrowRole.TACTIC),
                    ),
                )
            )
            return
        }

        // Discovered attack on Queen or Rook
        for (i in 0..63) {
            val targetPiece = after.board[i] ?: continue
            if (targetPiece.side != enemy || targetPiece.type.value < 5 || targetPiece.type == PieceType.KING) continue
            val targetSq = Square(i)
            val prevAtk = AttackDetector.attackersOf(before, targetSq, mover).toSet()
            val nextAtk = AttackDetector.attackersOf(after, targetSq, mover)
            val revealed = nextAtk.firstOrNull { sq ->
                sq != move.to && sq !in prevAtk &&
                    after.pieceAt(sq)?.type in listOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)
            }
            if (revealed != null) {
                val slider = after.pieceAt(revealed) ?: continue
                out.add(
                    TacticalFinding(
                        id = "dattack_${move.uci}_${revealed.algebraic}_${targetSq.algebraic}",
                        type = TacticalMotifType.DISCOVERED_ATTACK,
                        title = "Discovered Attack on ${targetPiece.type.displayName} ($san)",
                        description = "$san uncovers ${slider.type.displayName} (${revealed.algebraic}) attacking ${targetPiece.type.displayName} on ${targetSq.algebraic}.",
                        severity = FindingSeverity.MEDIUM,
                        moveUci = move.uci,
                        moveSan = san,
                        focusSquares = listOf(move.from.algebraic, revealed.algebraic, targetSq.algebraic),
                        arrows = listOf(
                            HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.TACTIC),
                            HighlightArrow(revealed.algebraic, targetSq.algebraic, ArrowRole.TACTIC),
                        ),
                    )
                )
                break
            }
        }
    }

    private fun detectHangingPieces(
        position: ChessPosition,
        userSide: Side,
        tactics: MutableList<TacticalFinding>,
        threats: MutableList<ThreatFinding>,
    ) {
        for (i in 0..63) {
            val piece = position.board[i] ?: continue
            if (piece.type == PieceType.KING) continue
            val sq = Square(i)
            val attackers = AttackDetector.attackersOf(position, sq, piece.side.opposite())
            if (attackers.isEmpty()) continue
            val defenders = AttackDetector.attackersOf(position, sq, piece.side)
            val cheapestAttacker = attackers.minByOrNull { position.pieceAt(it)?.type?.value ?: 99 } ?: continue
            val attackerPiece = position.pieceAt(cheapestAttacker) ?: continue

            val isHanging = defenders.isEmpty() && piece.type.value >= 1
            val isUnequalTrade = piece.type.value > attackerPiece.type.value + 1

            if (isHanging || isUnequalTrade) {
                if (piece.side == userSide) {
                    threats.add(
                        ThreatFinding(
                            id = "hang_user_${sq.algebraic}",
                            title = if (isHanging) "Undefended ${piece.type.displayName} (${sq.algebraic})" else "Vulnerable ${piece.type.displayName} (${sq.algebraic})",
                            description = "${attackerPiece.displayName} on ${cheapestAttacker.algebraic} targets your ${piece.type.displayName} on ${sq.algebraic}.",
                            severity = if (piece.type.value >= 5) FindingSeverity.CRITICAL else FindingSeverity.HIGH,
                            targetSquare = sq.algebraic,
                            arrows = listOf(HighlightArrow(cheapestAttacker.algebraic, sq.algebraic, ArrowRole.THREAT)),
                        )
                    )
                } else {
                    tactics.add(
                        TacticalFinding(
                            id = "hang_opp_${sq.algebraic}",
                            type = TacticalMotifType.HANGING_PIECE,
                            title = "Loose Opponent ${piece.type.displayName} (${sq.algebraic})",
                            description = "${attackerPiece.displayName} (${cheapestAttacker.algebraic}) can capture the ${if (isHanging) "undefended" else "overloaded"} ${piece.type.displayName} on ${sq.algebraic}.",
                            severity = if (piece.type.value >= 5) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                            moveUci = "${cheapestAttacker.algebraic}${sq.algebraic}",
                            focusSquares = listOf(cheapestAttacker.algebraic, sq.algebraic),
                            arrows = listOf(HighlightArrow(cheapestAttacker.algebraic, sq.algebraic, ArrowRole.TACTIC)),
                        )
                    )
                }
            }
        }
    }

    private fun detectOpponentThreats(
        position: ChessPosition,
        userSide: Side,
        threats: MutableList<ThreatFinding>,
    ) {
        val opponent = userSide.opposite()
        val simulated = position.withSideToMove(opponent)
        if (AttackDetector.isInCheck(simulated, simulated.sideToMove.opposite())) return
        val oppMoves = runCatching { MoveGenerator.generateLegalMoves(simulated) }.getOrDefault(emptyList())

        for (move in oppMoves) {
            val captured = simulated.pieceAt(move.to)
            val next = MoveGenerator.applyMove(simulated, move)
            val status = MoveGenerator.gameStatus(next)
            if (status == GameStatus.CHECKMATE) {
                val san = SanFormatter.toSan(simulated, move)
                threats.add(
                    ThreatFinding(
                        id = "opp_mate_${move.uci}",
                        title = "Immediate Mate Threat ($san)",
                        description = "If left unchecked, opponent threatens checkmate with $san.",
                        severity = FindingSeverity.CRITICAL,
                        threatMoveUci = move.uci,
                        threatMoveSan = san,
                        targetSquare = next.findKing(userSide)?.algebraic,
                        arrows = listOf(HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.THREAT)),
                    )
                )
            } else if (captured != null && captured.side == userSide && captured.type.value >= 3) {
                val attackerPiece = simulated.pieceAt(move.from) ?: continue
                val defenders = AttackDetector.attackersOf(next, move.to, userSide)
                if (defenders.isEmpty() || captured.type.value > attackerPiece.type.value) {
                    val san = SanFormatter.toSan(simulated, move)
                    threats.add(
                        ThreatFinding(
                            id = "opp_cap_${move.uci}",
                            title = "Threatens ${captured.type.displayName} ($san)",
                            description = "Opponent eyes $san to win material on ${move.to.algebraic}.",
                            severity = if (captured.type.value >= 5) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                            threatMoveUci = move.uci,
                            threatMoveSan = san,
                            targetSquare = move.to.algebraic,
                            arrows = listOf(HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.THREAT)),
                        )
                    )
                }
            }
        }
    }

    private fun detectDefensiveOpportunities(
        position: ChessPosition,
        sideToMove: Side,
        legalMoves: List<Move>,
        threats: List<ThreatFinding>,
        out: MutableList<DefensiveFinding>,
    ) {
        val inCheck = AttackDetector.isInCheck(position, sideToMove)
        if (inCheck) {
            legalMoves.take(4).forEach { move ->
                val san = SanFormatter.toSan(position, move)
                val piece = position.pieceAt(move.from)
                val label = when {
                    position.pieceAt(move.to) != null -> "Capture checking piece ($san)"
                    piece?.type == PieceType.KING -> "Evade check with King ($san)"
                    else -> "Block the check ($san)"
                }
                out.add(
                    DefensiveFinding(
                        id = "def_chk_${move.uci}",
                        title = label,
                        description = "Resolves the active check against your King.",
                        moveUci = move.uci,
                        moveSan = san,
                        focusSquares = listOf(move.from.algebraic, move.to.algebraic),
                        arrows = listOf(HighlightArrow(move.from.algebraic, move.to.algebraic, ArrowRole.DEFENSE)),
                    )
                )
            }
            return
        }

        val threatenedSquares = threats.mapNotNull { it.targetSquare }.toSet()
        for (sqAlg in threatenedSquares) {
            val targetSq = Square.tryFromAlgebraic(sqAlg) ?: continue
            val targetPiece = position.pieceAt(targetSq) ?: continue
            if (targetPiece.side != sideToMove) continue

            // Option A: Move the threatened piece to a safe square
            val escape = legalMoves.firstOrNull { m ->
                if (m.from != targetSq) return@firstOrNull false
                val next = MoveGenerator.applyMove(position, m)
                val atk = AttackDetector.attackersOf(next, m.to, sideToMove.opposite())
                atk.isEmpty()
            }
            if (escape != null) {
                val san = SanFormatter.toSan(position, escape)
                out.add(
                    DefensiveFinding(
                        id = "def_esc_${escape.uci}",
                        title = "Retreat ${targetPiece.type.displayName} ($san)",
                        description = "Moves the attacked ${targetPiece.type.displayName} from $sqAlg to safety on ${escape.to.algebraic}.",
                        moveUci = escape.uci,
                        moveSan = san,
                        focusSquares = listOf(escape.from.algebraic, escape.to.algebraic),
                        arrows = listOf(HighlightArrow(escape.from.algebraic, escape.to.algebraic, ArrowRole.DEFENSE)),
                    )
                )
            }

            // Option B: Defend the attacked piece with another piece
            val defender = legalMoves.firstOrNull { m ->
                if (m.from == targetSq) return@firstOrNull false
                val next = MoveGenerator.applyMove(position, m)
                val nextDef = AttackDetector.attackersOf(next, targetSq, sideToMove)
                val curDef = AttackDetector.attackersOf(position, targetSq, sideToMove)
                nextDef.size > curDef.size && AttackDetector.attackersOf(next, m.to, sideToMove.opposite()).isEmpty()
            }
            if (defender != null) {
                val san = SanFormatter.toSan(position, defender)
                out.add(
                    DefensiveFinding(
                        id = "def_guard_${defender.uci}_$sqAlg",
                        title = "Reinforce $sqAlg ($san)",
                        description = "Adds protection to your ${targetPiece.type.displayName} on $sqAlg.",
                        moveUci = defender.uci,
                        moveSan = san,
                        focusSquares = listOf(defender.to.algebraic, sqAlg),
                        arrows = listOf(
                            HighlightArrow(defender.from.algebraic, defender.to.algebraic, ArrowRole.DEFENSE),
                            HighlightArrow(defender.to.algebraic, sqAlg, ArrowRole.DEFENSE),
                        ),
                    )
                )
            }
        }
    }

    fun computeMaterial(position: ChessPosition): MaterialBalance {
        var whitePts = 0
        var blackPts = 0
        var nonPawnMinorMajor = 0
        var hasQueens = false
        for (p in position.board) {
            if (p == null || p.type == PieceType.KING) continue
            val v = p.type.value
            if (p.side == Side.WHITE) whitePts += v else blackPts += v
            if (p.type != PieceType.PAWN) nonPawnMinorMajor += v
            if (p.type == PieceType.QUEEN) hasQueens = true
        }

        val phase = when {
            !hasQueens || nonPawnMinorMajor <= 24 -> GamePhase.ENDGAME
            position.fullMoveNumber <= 10 && nonPawnMinorMajor >= 50 -> GamePhase.OPENING
            else -> GamePhase.MIDDLEGAME
        }

        return MaterialBalance(
            whitePoints = whitePts,
            blackPoints = blackPts,
            whiteAdvantage = whitePts - blackPts,
            gamePhase = phase,
            whiteKingSafety = evaluateKingSafety(position, Side.WHITE),
            blackKingSafety = evaluateKingSafety(position, Side.BLACK),
        )
    }

    private fun evaluateKingSafety(position: ChessPosition, side: Side): String {
        val kingSq = position.findKing(side) ?: return "Missing"
        if (AttackDetector.isInCheck(position, side)) return "In Check"

        val enemy = side.opposite()
        var nearbyAttacks = 0
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val f = kingSq.file + df
                val r = kingSq.rank + dr
                if (f in 0..7 && r in 0..7 && AttackDetector.isSquareAttackedBy(position, Square.of(f, r), enemy)) {
                    nearbyAttacks++
                }
            }
        }
        val shieldRank = if (side == Side.WHITE) kingSq.rank + 1 else kingSq.rank - 1
        var pawnShield = 0
        if (shieldRank in 0..7) {
            for (df in -1..1) {
                val f = kingSq.file + df
                if (f in 0..7) {
                    val p = position.pieceAt(f, shieldRank)
                    if (p?.side == side && p.type == PieceType.PAWN) pawnShield++
                }
            }
        }
        return when {
            nearbyAttacks >= 3 -> "Exposed"
            nearbyAttacks >= 1 && pawnShield == 0 -> "Vulnerable"
            pawnShield >= 2 && (kingSq.file <= 2 || kingSq.file >= 5) -> "Sheltered"
            else -> "Stable"
        }
    }
}
