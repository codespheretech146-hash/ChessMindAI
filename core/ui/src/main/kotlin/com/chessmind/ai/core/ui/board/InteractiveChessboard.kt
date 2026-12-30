package com.chessmind.ai.core.ui.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.chess.rules.AttackDetector
import com.chessmind.ai.core.chess.tactics.ArrowRole
import com.chessmind.ai.core.chess.tactics.HighlightArrow
import com.chessmind.ai.core.engine.model.EngineScore
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun InteractiveChessboard(
    position: ChessPosition,
    orientation: Side,
    modifier: Modifier = Modifier,
    selectedSquare: Square? = null,
    legalTargets: Set<Square> = emptySet(),
    lastMoveSquares: Set<Square> = emptySet(),
    focusSquares: Set<Square> = emptySet(),
    uncertainSquares: Set<Square> = emptySet(),
    arrows: List<HighlightArrow> = emptyList(),
    showCoordinates: Boolean = true,
    boardCornerRadius: Dp = 14.dp,
    onSquareTap: ((Square) -> Unit)? = null,
) {
    val palette = ChessMindTokens.palette
    val checkKingSquare = remember(position) {
        if (AttackDetector.isInCheck(position, position.sideToMove)) {
            position.findKing(position.sideToMove)
        } else null
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(boardCornerRadius))
            .border(1.2.dp, palette.border, RoundedCornerShape(boardCornerRadius)),
    ) {
        val squareSize = maxWidth / 8

        // Layer 1: Squares & Highlights
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0..7) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (col in 0..7) {
                        val file = if (orientation == Side.WHITE) col else 7 - col
                        val rank = if (orientation == Side.WHITE) 7 - row else row
                        val sq = Square.of(file, rank)
                        val isLight = sq.isLight
                        val baseColor = if (isLight) palette.boardLight else palette.boardDark
                        val piece = position.pieceAt(sq)

                        val isSelected = sq == selectedSquare
                        val isLastMove = sq in lastMoveSquares
                        val isFocus = sq in focusSquares
                        val isUncertain = sq in uncertainSquares
                        val isCheck = sq == checkKingSquare
                        val isLegalTarget = sq in legalTargets

                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(baseColor)
                                .then(
                                    if (onSquareTap != null) {
                                        Modifier.clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { onSquareTap(sq) },
                                        )
                                    } else Modifier
                                ),
                        ) {
                            if (isLastMove) {
                                Box(Modifier.fillMaxSize().background(palette.accent.copy(alpha = 0.22f)))
                            }
                            if (isFocus) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(palette.amber.copy(alpha = 0.24f))
                                        .border(1.2.dp, palette.amber.copy(alpha = 0.85f))
                                )
                            }
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(palette.cyan.copy(alpha = 0.26f))
                                        .border(1.8.dp, palette.cyan)
                                )
                            }
                            if (isCheck) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(palette.crimson.copy(alpha = 0.42f))
                                        .border(1.5.dp, palette.crimson)
                                )
                            }
                            if (isUncertain) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .border(1.8.dp, palette.amber)
                                )
                            }

                            // Piece
                            if (piece != null) {
                                Image(
                                    painter = painterResource(PieceDrawables.resFor(piece)),
                                    contentDescription = "${piece.displayName} on ${sq.algebraic}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding((squareSize * 0.06f).coerceAtLeast(1.dp)),
                                )
                            }

                            // Legal move target dot or capture ring
                            if (isLegalTarget) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (piece == null) {
                                        drawCircle(
                                            color = palette.accent.copy(alpha = 0.72f),
                                            radius = size.minDimension * 0.16f,
                                        )
                                    } else {
                                        drawCircle(
                                            color = palette.accent.copy(alpha = 0.78f),
                                            radius = size.minDimension * 0.42f,
                                            style = Stroke(width = size.minDimension * 0.085f),
                                        )
                                    }
                                }
                            }

                            // Rank & File coordinates
                            if (showCoordinates) {
                                val labelColor = if (isLight) palette.boardDark else palette.textSecondary.copy(alpha = 0.8f)
                                if (col == 0) {
                                    Text(
                                        text = sq.rankChar.toString(),
                                        color = labelColor,
                                        fontSize = (squareSize.value * 0.20f).coerceIn(7f, 10f).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 2.dp, top = 1.dp),
                                    )
                                }
                                if (row == 7) {
                                    Text(
                                        text = sq.fileChar.toString(),
                                        color = labelColor,
                                        fontSize = (squareSize.value * 0.20f).coerceIn(7f, 10f).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 2.dp, bottom = 0.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layer 2: Directional Arrows
        if (arrows.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellPx = size.width / 8f
                for (arrow in arrows) {
                    val fromSq = Square.tryFromAlgebraic(arrow.from) ?: continue
                    val toSq = Square.tryFromAlgebraic(arrow.to) ?: continue
                    val color = when (arrow.role) {
                        ArrowRole.BEST_MOVE -> palette.accent.copy(alpha = 0.88f)
                        ArrowRole.CANDIDATE -> palette.cyan.copy(alpha = 0.72f)
                        ArrowRole.TACTIC -> palette.amber.copy(alpha = 0.85f)
                        ArrowRole.THREAT -> palette.crimson.copy(alpha = 0.86f)
                        ArrowRole.DEFENSE -> Color(0xFF60A5FA).copy(alpha = 0.85f)
                    }
                    val start = squareCenter(fromSq, orientation, cellPx)
                    val end = squareCenter(toSq, orientation, cellPx)
                    val df = abs(fromSq.file - toSq.file)
                    val dr = abs(fromSq.rank - toSq.rank)
                    val isKnightJump = (df == 1 && dr == 2) || (df == 2 && dr == 1)
                    if (isKnightJump) {
                        drawKnightArrow(start, end, cellPx, color, df, dr, fromSq, toSq, orientation)
                    } else {
                        drawStraightArrow(start, end, cellPx, color)
                    }
                }
            }
        }
    }
}

private fun squareCenter(square: Square, orientation: Side, cellPx: Float): Offset {
    val col = if (orientation == Side.WHITE) square.file else 7 - square.file
    val row = if (orientation == Side.WHITE) 7 - square.rank else square.rank
    return Offset((col + 0.5f) * cellPx, (row + 0.5f) * cellPx)
}

private fun DrawScope.drawStraightArrow(
    start: Offset,
    end: Offset,
    cellPx: Float,
    color: Color,
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val angle = atan2(dy, dx)
    val headLength = cellPx * 0.34f
    val strokeW = cellPx * 0.145f
    val lineEnd = Offset(
        end.x - cos(angle) * (headLength * 0.62f),
        end.y - sin(angle) * (headLength * 0.62f),
    )

    drawLine(
        color = color,
        start = start,
        end = lineEnd,
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
    )
    drawArrowHead(tip = end, angle = angle, headLength = headLength, color = color)
}

private fun DrawScope.drawKnightArrow(
    start: Offset,
    end: Offset,
    cellPx: Float,
    color: Color,
    df: Int,
    dr: Int,
    fromSq: Square,
    toSq: Square,
    orientation: Side,
) {
    val elbowSq = if (dr == 2) {
        Square.of(fromSq.file, toSq.rank)
    } else {
        Square.of(toSq.file, fromSq.rank)
    }
    val elbow = squareCenter(elbowSq, orientation, cellPx)
    val angle = atan2(end.y - elbow.y, end.x - elbow.x)
    val headLength = cellPx * 0.34f
    val strokeW = cellPx * 0.14f
    val lineEnd = Offset(
        end.x - cos(angle) * (headLength * 0.62f),
        end.y - sin(angle) * (headLength * 0.62f),
    )
    val path = Path().apply {
        moveTo(start.x, start.y)
        lineTo(elbow.x, elbow.y)
        lineTo(lineEnd.x, lineEnd.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawArrowHead(tip = end, angle = angle, headLength = headLength, color = color)
}

private fun DrawScope.drawArrowHead(
    tip: Offset,
    angle: Float,
    headLength: Float,
    color: Color,
) {
    val spread = 0.52f
    val left = Offset(
        tip.x - headLength * cos(angle - spread),
        tip.y - headLength * sin(angle - spread),
    )
    val right = Offset(
        tip.x - headLength * cos(angle + spread),
        tip.y - headLength * sin(angle + spread),
    )
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = head, color = color)
}

@Composable
fun VerticalEvalBar(
    scoreWhite: EngineScore?,
    userSide: Side,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    val whiteFraction = scoreWhite?.toWinBarFraction() ?: 0.5f
    val bottomFractionTarget = if (userSide == Side.WHITE) whiteFraction else 1f - whiteFraction
    val animatedBottom by animateFloatAsState(
        targetValue = bottomFractionTarget.coerceIn(0.03f, 0.97f),
        animationSpec = tween(durationMillis = 360),
        label = "evalBar",
    )
    val userScore = scoreWhite?.let { if (userSide == Side.WHITE) it else it.flipped() }
    val bottomColor = if (userSide == Side.WHITE) Color(0xFFECF4F1) else Color(0xFF141C21)
    val topColor = if (userSide == Side.WHITE) Color(0xFF141C21) else Color(0xFFECF4F1)

    Column(
        modifier = modifier
            .width(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .background(topColor),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(animatedBottom)
                    .background(bottomColor),
            )
            // Accent midline marker
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.accent.copy(alpha = 0.55f)),
            )
            val labelText = userScore?.format()?.replace("+", "") ?: "0.0"
            val labelColor = if (bottomFractionTarget >= 0.5f) {
                if (userSide == Side.WHITE) Color(0xFF0A1412) else palette.accent
            } else {
                if (userSide == Side.WHITE) palette.accent else Color(0xFF0A1412)
            }
            Text(
                text = labelText.take(4),
                color = labelColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .align(if (bottomFractionTarget >= 0.5f) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(vertical = 4.dp),
            )
        }
    }
}
