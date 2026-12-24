package com.chessmind.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.chess.tactics.ArrowRole
import com.chessmind.ai.core.chess.tactics.HighlightArrow
import com.chessmind.ai.core.data.settings.AppSettings
import com.chessmind.ai.core.ui.board.InteractiveChessboard
import com.chessmind.ai.core.ui.board.VerticalEvalBar
import com.chessmind.ai.core.ui.components.ExpandableAnalysisSection
import com.chessmind.ai.core.ui.components.GlowCard
import com.chessmind.ai.core.ui.components.StatusPulseBadge
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import com.chessmind.ai.ui.SessionUiState

@Composable
fun AnalysisScreen(
    state: SessionUiState,
    settings: AppSettings,
    isOverlayRunning: Boolean,
    onBack: () -> Unit,
    onSquareTap: (Square) -> Unit,
    onFlipOrientation: () -> Unit,
    onToggleSideToMove: () -> Unit,
    onSwitchUserSide: (Side) -> Unit,
    onReanalyze: () -> Unit,
    onStopSearch: () -> Unit,
    onImportScreenshot: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenFenDialog: () -> Unit,
    onLaunchOverlay: () -> Unit,
    onSaveHistory: () -> Unit,
    onSharePgn: () -> Unit,
    onSelectCandidateLine: (Int) -> Unit,
    onStepVariation: (Int) -> Unit,
    onHighlightMotif: (List<String>, List<HighlightArrow>) -> Unit,
    onClearHighlights: () -> Unit,
    onToggleCandidateArrows: () -> Unit,
    onToggleThreatArrows: () -> Unit,
    onRequestAiExplanation: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    val snapshot = state.snapshot

    var expandCandidates by remember { mutableStateOf(true) }
    var expandTactics by remember { mutableStateOf(true) }
    var expandThreats by remember { mutableStateOf(true) }
    var expandDefenses by remember { mutableStateOf(false) }
    var expandEval by remember { mutableStateOf(true) }
    var expandAi by remember { mutableStateOf(false) }

    val boardArrows = remember(
        snapshot,
        state.selectedLineMultiPv,
        state.previewStepIndex,
        state.extraArrows,
        state.showCandidateArrows,
        state.showThreatArrows,
    ) {
        if (state.isPreviewingVariation) {
            emptyList()
        } else if (state.extraArrows.isNotEmpty()) {
            state.extraArrows
        } else {
            buildList {
                if (state.showCandidateArrows) {
                    snapshot?.candidateLines?.take(3)?.forEachIndexed { idx, line ->
                        val f = line.firstMoveFrom
                        val t = line.firstMoveTo
                        if (f != null && t != null) {
                            val role = if (line.multiPv == state.selectedLineMultiPv || idx == 0) {
                                ArrowRole.BEST_MOVE
                            } else {
                                ArrowRole.CANDIDATE
                            }
                            add(HighlightArrow(f, t, role))
                        }
                    }
                }
                if (state.showThreatArrows) {
                    snapshot?.threats?.take(2)?.forEach { threat ->
                        threat.arrows.firstOrNull()?.let { add(it) }
                    }
                }
            }
        }
    }

    val scoreUser = snapshot?.scoreForUser
    val evalColor = when {
        scoreUser == null -> palette.textSecondary
        scoreUser.value > 35 -> palette.accent
        scoreUser.value < -35 -> palette.crimson
        else -> palette.textPrimary
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Top Navigation & Status Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape),
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = scoreUser?.format() ?: "—",
                            color = evalColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        )
                        Text(
                            text = "D${snapshot?.currentDepth ?: 0}/${snapshot?.targetDepth ?: settings.engineConfig.depth}",
                            color = palette.textSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                        )
                        if (snapshot?.isSearching == true) {
                            StatusPulseBadge(label = "LIVE", color = palette.accent, isPulsing = true)
                        }
                    }
                    Text(
                        text = "You: ${state.userSide.name} · Turn: ${state.basePosition.sideToMove.name}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onSaveHistory, modifier = Modifier.size(38.dp)) {
                    Icon(
                        if (state.isSavedFeedback) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Save to History",
                        tint = if (state.isSavedFeedback) palette.accent else palette.textPrimary,
                    )
                }
                IconButton(onClick = onSharePgn, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share PGN", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Progress bar while searching or scanning
        if (state.isRecognizing || snapshot?.isSearching == true) {
            item {
                val target = (snapshot?.targetDepth ?: 16).coerceAtLeast(1)
                val progress = if (state.isRecognizing) null else (snapshot?.currentDepth ?: 0).toFloat() / target.toFloat()
                if (progress == null) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(4.dp)),
                        color = palette.cyan,
                        trackColor = palette.surfaceHigh,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(4.dp)),
                        color = palette.accent,
                        trackColor = palette.surfaceHigh,
                    )
                }
            }
        }

        // Status / Error Banner
        if (!state.statusBanner.isNullOrBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceHigh)
                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.statusBanner,
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Vision Recognition Confidence Banner
        state.recognitionBanner?.let { banner ->
            item {
                GlowCard(
                    accentColor = if (banner.warnings.isEmpty()) palette.accent else palette.amber,
                    highlighted = true,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Vision Scan · ${banner.overallConfidencePct}% (${banner.processingTimeMs}ms)",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                        )
                        Text(
                            text = "Fix Squares",
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable(onClick = onOpenEditor),
                        )
                    }
                    Text(
                        text = "${banner.method} · ${if (banner.usedCalibratedTemplates) "Calibrated templates" else "Universal templates"}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                    )
                    banner.warnings.take(2).forEach { w ->
                        Spacer(Modifier.height(2.dp))
                        Text("• $w", color = palette.amber, fontSize = 11.sp)
                    }
                }
            }
        }

        // Interactive Chessboard + Animated Vertical Eval Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VerticalEvalBar(
                    scoreWhite = snapshot?.scoreForWhite,
                    userSide = state.userSide,
                    modifier = Modifier.height(312.dp),
                )
                InteractiveChessboard(
                    position = state.displayPosition,
                    orientation = state.boardOrientation,
                    selectedSquare = state.selectedSquare,
                    legalTargets = state.legalTargets,
                    lastMoveSquares = state.lastMoveSquares,
                    focusSquares = state.focusSquares,
                    uncertainSquares = state.uncertainSquares,
                    arrows = boardArrows,
                    modifier = Modifier.weight(1f),
                    onSquareTap = onSquareTap,
                )
            }
        }

        // Variation Preview Stepper (shows active PV line moves as clickable chips)
        state.activePvLine?.let { line ->
            if (line.pvSan.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { onStepVariation(0) },
                                enabled = state.previewStepIndex > 0,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.FirstPage, contentDescription = "Reset line", tint = palette.textPrimary)
                            }
                            IconButton(
                                onClick = { onStepVariation(state.previewStepIndex - 1) },
                                enabled = state.previewStepIndex > 0,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Prev ply", tint = palette.textPrimary)
                            }
                            Text(
                                text = if (state.previewStepIndex == 0) "Line #${line.multiPv} · Current Position"
                                else "Preview ply ${state.previewStepIndex}/${line.pvSan.size}",
                                color = palette.accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            IconButton(
                                onClick = { onStepVariation(state.previewStepIndex + 1) },
                                enabled = state.previewStepIndex < line.pvSan.size,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next ply", tint = palette.textPrimary)
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(line.pvSan) { idx, san ->
                                val active = state.previewStepIndex == idx + 1
                                Text(
                                    text = san,
                                    color = if (active) Color(0xFF021A0C) else palette.textPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) palette.accent else palette.surfaceHigh)
                                        .clickable { onStepVariation(idx + 1) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact Control Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ActionPill(
                        label = if (snapshot?.isSearching == true) "Stop" else "Analyze",
                        icon = if (snapshot?.isSearching == true) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        tint = if (snapshot?.isSearching == true) palette.crimson else palette.accent,
                        onClick = { if (snapshot?.isSearching == true) onStopSearch() else onReanalyze() },
                    )
                }
                item {
                    ActionPill("Scan Shot", Icons.Rounded.DocumentScanner, palette.cyan, onImportScreenshot)
                }
                item {
                    ActionPill("Edit Board", Icons.Rounded.Edit, palette.textPrimary, onOpenEditor)
                }
                item {
                    ActionPill("FEN", Icons.Rounded.Code, palette.amber, onOpenFenDialog)
                }
                item {
                    ActionPill("Flip", Icons.Rounded.SwapVert, palette.textPrimary, onFlipOrientation)
                }
                item {
                    ActionPill(
                        label = "Turn: ${state.basePosition.sideToMove.fenChar.uppercase()}",
                        icon = Icons.Rounded.Refresh,
                        tint = palette.textPrimary,
                        onClick = onToggleSideToMove,
                    )
                }
                item {
                    ActionPill(
                        label = if (isOverlayRunning) "Overlay On" else "Floating UI",
                        icon = Icons.Rounded.Layers,
                        tint = if (isOverlayRunning) palette.accent else palette.textSecondary,
                        onClick = onLaunchOverlay,
                    )
                }
            }
        }

        // Arrow toggles & side switch
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.showCandidateArrows,
                    onClick = onToggleCandidateArrows,
                    label = { Text("Move Arrows", fontSize = 11.5.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accentSoft,
                        selectedLabelColor = palette.accent,
                    ),
                )
                FilterChip(
                    selected = state.showThreatArrows,
                    onClick = onToggleThreatArrows,
                    label = { Text("Threat Arrows", fontSize = 11.5.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.crimson.copy(alpha = 0.2f),
                        selectedLabelColor = palette.crimson,
                    ),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Side: ${state.userSide.name.take(1)}",
                    color = palette.cyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceHigh)
                        .clickable { onSwitchUserSide(state.userSide.opposite()) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Section 1: Best Candidate Moves
        item {
            ExpandableAnalysisSection(
                title = "Best Candidate Moves",
                icon = Icons.Rounded.TrendingUp,
                accentColor = palette.accent,
                expanded = expandCandidates,
                onToggle = { expandCandidates = !expandCandidates },
                badgeText = snapshot?.candidateLines?.size?.takeIf { it > 0 }?.toString(),
            ) {
                if (snapshot?.candidateLines.isNullOrEmpty()) {
                    Text(
                        text = if (snapshot?.isSearching == true) "Calculating best lines with Stockfish..."
                        else "No engine lines yet. Verify Stockfish binary or tap Analyze.",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot?.candidateLines?.forEach { line ->
                            val isSelected = line.multiPv == state.selectedLineMultiPv
                            val lScore = line.scoreFor(state.userSide)
                            val lColor = when {
                                lScore.value > 25 -> palette.accent
                                lScore.value < -25 -> palette.crimson
                                else -> palette.textSecondary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) palette.accentSoft else palette.backgroundElevated)
                                    .border(
                                        1.dp,
                                        if (isSelected) palette.accent.copy(alpha = 0.7f) else palette.border,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onSelectCandidateLine(line.multiPv) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "#${line.multiPv}",
                                    color = palette.textTertiary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = lScore.format(),
                                    color = lColor,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(52.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.formattedLine,
                                        color = palette.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Depth ${line.depth} · ${formatNodes(line.nodes)} nodes",
                                        color = palette.textTertiary,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Tactical Opportunities
        item {
            ExpandableAnalysisSection(
                title = "Tactical Opportunities",
                icon = Icons.Rounded.FlashOn,
                accentColor = palette.amber,
                expanded = expandTactics,
                onToggle = { expandTactics = !expandTactics },
                badgeText = snapshot?.tactics?.size?.takeIf { it > 0 }?.toString(),
            ) {
                if (snapshot?.tactics.isNullOrEmpty()) {
                    Text(
                        text = "No immediate forks, pins, skewers, discovered attacks, or forced mates detected.",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot?.tactics?.forEach { t ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.backgroundElevated)
                                    .border(1.dp, palette.amber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable { onHighlightMotif(t.focusSquares, t.arrows) }
                                    .padding(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(t.title, color = palette.amber, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        text = t.type.label,
                                        color = palette.textSecondary,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.surfaceHigh)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(t.description, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (state.focusSquares.isNotEmpty() || state.extraArrows.isNotEmpty()) {
                            Text(
                                text = "Clear board highlights",
                                color = palette.cyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(onClick = onClearHighlights),
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Opponent Threats
        item {
            ExpandableAnalysisSection(
                title = "Opponent Threats",
                icon = Icons.Rounded.Warning,
                accentColor = palette.crimson,
                expanded = expandThreats,
                onToggle = { expandThreats = !expandThreats },
                badgeText = snapshot?.threats?.size?.takeIf { it > 0 }?.toString(),
            ) {
                if (snapshot?.threats.isNullOrEmpty()) {
                    Text(
                        text = "No hanging pieces or immediate tactical threats against your side.",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot?.threats?.forEach { th ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.backgroundElevated)
                                    .border(1.dp, palette.crimson.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        onHighlightMotif(listOfNotNull(th.targetSquare), th.arrows)
                                    }
                                    .padding(10.dp),
                            ) {
                                Text(th.title, color = palette.crimson, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.height(3.dp))
                                Text(th.description, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Defensive Opportunities
        item {
            ExpandableAnalysisSection(
                title = "Defensive Opportunities",
                icon = Icons.Rounded.Security,
                accentColor = Color(0xFF60A5FA),
                expanded = expandDefenses,
                onToggle = { expandDefenses = !expandDefenses },
                badgeText = snapshot?.defenses?.size?.takeIf { it > 0 }?.toString(),
            ) {
                if (snapshot?.defenses.isNullOrEmpty()) {
                    Text(
                        text = "Position is structurally stable — no urgent defensive rescues flagged.",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot?.defenses?.forEach { d ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.backgroundElevated)
                                    .border(1.dp, Color(0xFF60A5FA).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable { onHighlightMotif(d.focusSquares, d.arrows) }
                                    .padding(10.dp),
                            ) {
                                Text(d.title, color = Color(0xFF93C5FD), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(d.description, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Section 5: Position Evaluation
        item {
            ExpandableAnalysisSection(
                title = "Position Evaluation",
                icon = Icons.Rounded.Speed,
                accentColor = palette.cyan,
                expanded = expandEval,
                onToggle = { expandEval = !expandEval },
                badgeText = scoreUser?.format(),
            ) {
                val mat = snapshot?.material
                if (snapshot == null || mat == null) {
                    Text("Run engine analysis to populate evaluation metrics.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    val adv = mat.advantageFor(state.userSide)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EvalMetric("Verdict", scoreUser?.verdictLabel() ?: "Evaluating", evalColor, Modifier.weight(1.3f))
                            EvalMetric("Phase", mat.gamePhase.label, palette.cyan, Modifier.weight(0.7f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EvalMetric("Material", "${if (adv >= 0) "+$adv" else adv} pts", if (adv >= 0) palette.accent else palette.crimson, Modifier.weight(1f))
                            EvalMetric("W King", mat.whiteKingSafety, palette.textPrimary, Modifier.weight(1f))
                            EvalMetric("B King", mat.blackKingSafety, palette.textPrimary, Modifier.weight(1f))
                        }
                        Text(
                            text = "Nodes: ${formatNodes(snapshot.nodes)} · Speed: ${formatNodes(snapshot.nps)} nps · Engine: ${snapshot.engineName}",
                            color = palette.textTertiary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
        }

        // Section 6: Optional AI Plain-Language Explanation
        item {
            ExpandableAnalysisSection(
                title = "AI Explanation",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = palette.cyan,
                expanded = expandAi,
                onToggle = { expandAi = !expandAi },
                badgeText = if (settings.aiConfig.isConfigured) settings.aiConfig.provider.displayName.take(6) else "BYO KEY",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Translates Stockfish's real calculations into concise plain language using your configured API key.",
                        color = palette.textTertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!settings.aiConfig.isConfigured) {
                        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Configure AI API Key in Settings")
                        }
                    } else {
                        if (state.aiExplanation != null) {
                            Text(
                                text = state.aiExplanation,
                                color = palette.textPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.backgroundElevated)
                                    .padding(10.dp),
                            )
                        }
                        if (state.aiError != null) {
                            Text(state.aiError, color = palette.crimson, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = onRequestAiExplanation,
                            enabled = !state.aiLoading && snapshot != null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentSoft,
                                contentColor = palette.accent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.aiLoading) {
                                CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Explaining engine output...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.aiExplanation == null) "Explain Engine Results" else "Regenerate Explanation")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun EvalMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(palette.backgroundElevated)
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
        Text(label, color = palette.textTertiary, fontSize = 10.sp)
        Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatNodes(n: Long): String = when {
    n >= 1_000_000L -> "${"%.1f".format(java.util.Locale.US, n / 1_000_000.0)}M"
    n >= 1_000L -> "${"%.1f".format(java.util.Locale.US, n / 1_000.0)}k"
    else -> n.toString()
}
