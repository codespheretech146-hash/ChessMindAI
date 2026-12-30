package com.chessmind.ai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.chess.model.Piece
import com.chessmind.ai.core.chess.model.PieceType
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.ui.board.PieceDrawables
import com.chessmind.ai.core.ui.theme.ChessMindTokens

enum class AnalysisLaunchSource(val label: String, val icon: ImageVector) {
    SCREENSHOT("Scan Image", Icons.Rounded.DocumentScanner),
    OVERLAY("Floating UI", Icons.Rounded.Layers),
    FEN("Paste FEN", Icons.Rounded.Code),
    MANUAL("Edit Board", Icons.Rounded.Edit),
}

@Composable
fun ColorSelectionScreen(
    initialSide: Side,
    onBack: () -> Unit,
    onSideSelected: (Side) -> Unit,
    onContinue: (Side, AnalysisLaunchSource) -> Unit,
) {
    val palette = ChessMindTokens.palette
    var selectedSide by remember(initialSide) { mutableStateOf(initialSide) }
    var selectedSource by remember { mutableStateOf(AnalysisLaunchSource.MANUAL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(palette.backgroundElevated, palette.background))
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.border, CircleShape),
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Select Your Side",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Locks board orientation & evaluation perspective",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }

        // Two Large Interactive Chess-Piece Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SidePieceCard(
                side = Side.WHITE,
                title = "WHITE",
                subtitle = "Play from ranks 1–2",
                selected = selectedSide == Side.WHITE,
                onClick = {
                    selectedSide = Side.WHITE
                    onSideSelected(Side.WHITE)
                },
                modifier = Modifier.weight(1f),
            )
            SidePieceCard(
                side = Side.BLACK,
                title = "BLACK",
                subtitle = "Play from ranks 7–8",
                selected = selectedSide == Side.BLACK,
                onClick = {
                    selectedSide = Side.BLACK
                    onSideSelected(Side.BLACK)
                },
                modifier = Modifier.weight(1f),
            )
        }

        // Source Selection
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Analysis Input Source",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalysisLaunchSource.entries.take(2).forEach { src ->
                    SourceOptionTile(
                        source = src,
                        selected = selectedSource == src,
                        onClick = { selectedSource = src },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalysisLaunchSource.entries.drop(2).forEach { src ->
                    SourceOptionTile(
                        source = src,
                        selected = selectedSource == src,
                        onClick = { selectedSource = src },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Permitted Practice Compliance Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Text(
                text = "Designed for post-game review, puzzles, and permitted practice environments. Live analysis is user-triggered with no automated moves.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = { onContinue(selectedSide, selectedSource) },
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = Color(0xFF021A0C),
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            Text(
                text = "Analyze as ${selectedSide.name.lowercase().replaceFirstChar(Char::uppercase)}",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SidePieceCard(
    side: Side,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.border,
        animationSpec = tween(220),
        label = "sideBorder",
    )
    val bgBrush = if (side == Side.WHITE) {
        Brush.verticalGradient(
            listOf(
                Color(0xFF28343C),
                Color(0xFF172026),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xFF10161A),
                Color(0xFF050708),
            )
        )
    }

    Surface(
        modifier = modifier
            .height(236.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(if (selected) 2.2.dp else 1.2.dp, borderColor),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = palette.accent,
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.TopEnd),
                )
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .background(
                            if (side == Side.WHITE) Color(0x28F4F7FA) else Color(0x2400F57A)
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.accent.copy(alpha = 0.7f) else palette.border,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(PieceDrawables.resFor(Piece(side, PieceType.KING))),
                        contentDescription = "$title King",
                        modifier = Modifier.size(78.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    color = if (selected) palette.accent else palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SourceOptionTile(
    source: AnalysisLaunchSource,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.accentSoft else palette.surface)
            .border(1.2.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = source.icon,
            contentDescription = null,
            tint = if (selected) palette.accent else palette.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = source.label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
