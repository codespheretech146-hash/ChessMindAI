package com.chessmind.ai.core.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.codec.FenSerializer
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.ui.board.InteractiveChessboard
import com.chessmind.ai.core.ui.board.PieceDrawables
import com.chessmind.ai.core.ui.theme.ChessMindTokens

/**
 * Interactive one-tap board correction editor used after screenshot recognition
 * or manual board setup. Allows placing/erasing any piece, editing side-to-move,
 * castling rights, or applying a FEN directly.
 */
@Composable
fun BoardEditorDialog(
    initialPosition: ChessPosition,
    orientation: Side,
    uncertainSquares: Set<Square> = emptySet(),
    onDismiss: () -> Unit,
    onApply: (ChessPosition) -> Unit,
) {
    val palette = ChessMindTokens.palette
    var draft by remember { mutableStateOf(initialPosition) }
    var selectedTool by remember { mutableStateOf<Piece?>(Piece(Side.WHITE, PieceType.PAWN)) }
    var eraseMode by remember { mutableStateOf(false) }
    var fenInput by remember { mutableStateOf(initialPosition.toFen()) }
    var fenError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(22.dp),
            color = palette.backgroundElevated,
            border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Board Editor", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        Text(
                            if (uncertainSquares.isNotEmpty()) {
                                "Tap highlighted amber squares to fix recognition"
                            } else {
                                "Select a piece below, then tap any square"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textSecondary)
                    }
                }

                InteractiveChessboard(
                    position = draft,
                    orientation = orientation,
                    uncertainSquares = uncertainSquares,
                    modifier = Modifier.fillMaxWidth(),
                    onSquareTap = { sq ->
                        val nextPiece = if (eraseMode) null else selectedTool
                        val updated = draft.withPieceAt(sq, nextPiece)
                        draft = updated
                        fenInput = updated.toFen()
                        fenError = null
                    },
                )

                // White piece palette
                PiecePaletteRow(
                    side = Side.WHITE,
                    selectedTool = if (eraseMode) null else selectedTool,
                    onSelect = { piece ->
                        eraseMode = false
                        selectedTool = piece
                    },
                )
                // Black piece palette + Erase tool
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PieceType.entries.forEach { type ->
                        val piece = Piece(Side.BLACK, type)
                        val active = !eraseMode && selectedTool == piece
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accentSoft else palette.surfaceHigh)
                                .border(1.2.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    eraseMode = false
                                    selectedTool = piece
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(PieceDrawables.resFor(piece)),
                                contentDescription = piece.displayName,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (eraseMode) palette.crimson.copy(alpha = 0.22f) else palette.surfaceHigh)
                            .border(1.2.dp, if (eraseMode) palette.crimson else palette.border, RoundedCornerShape(10.dp))
                            .clickable { eraseMode = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Backspace, contentDescription = "Erase square", tint = palette.crimson, modifier = Modifier.size(20.dp))
                    }
                }

                // Side to move + quick board resets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Turn:", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                    Side.entries.forEach { side ->
                        FilterChip(
                            selected = draft.sideToMove == side,
                            onClick = {
                                draft = draft.copy(sideToMove = side)
                                fenInput = draft.toFen()
                            },
                            label = { Text(side.name.lowercase().replaceFirstChar(Char::uppercase)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accentSoft,
                                selectedLabelColor = palette.accent,
                            ),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        draft = ChessPosition.starting()
                        fenInput = draft.toFen()
                        fenError = null
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Starting position", tint = palette.textSecondary)
                    }
                    IconButton(onClick = {
                        draft = ChessPosition.empty(draft.sideToMove)
                        fenInput = draft.toFen()
                        fenError = null
                    }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear board", tint = palette.crimson)
                    }
                }

                // FEN field
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = fenInput,
                        onValueChange = {
                            fenInput = it
                            fenError = null
                        },
                        label = { Text("FEN") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = {
                        FenParser.tryParse(fenInput)
                            .onSuccess {
                                draft = it
                                fenError = null
                            }
                            .onFailure { fenError = it.message ?: "Invalid FEN" }
                    }) {
                        Text("Load")
                    }
                }
                if (fenError != null) {
                    Text(fenError.orEmpty(), color = palette.crimson, style = MaterialTheme.typography.bodySmall)
                }

                val isValid = draft.hasValidKings() && !draft.hasInvalidPawns()
                if (!isValid) {
                    Text(
                        "Position needs exactly 1 White King, 1 Black King, and no pawns on rank 1 or 8.",
                        color = palette.amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val finalized = draft.copy(
                                castling = FenSerializer.inferCastlingRights(draft),
                            )
                            onApply(finalized)
                        },
                        enabled = isValid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color(0xFF021A0C),
                        ),
                        modifier = Modifier.weight(1.4f),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Analyze Position", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PiecePaletteRow(
    side: Side,
    selectedTool: Piece?,
    onSelect: (Piece) -> Unit,
) {
    val palette = ChessMindTokens.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PieceType.entries.forEach { type ->
            val piece = Piece(side, type)
            val active = selectedTool == piece
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) palette.accentSoft else palette.surfaceHigh)
                    .border(1.2.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                    .clickable { onSelect(piece) },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(PieceDrawables.resFor(piece)),
                    contentDescription = piece.displayName,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
    }
}
