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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.data.repository.SavedAnalysis
import com.chessmind.ai.core.data.settings.AppSettings
import com.chessmind.ai.core.engine.model.EngineState
import com.chessmind.ai.core.engine.model.EngineStatus
import com.chessmind.ai.core.ui.board.InteractiveChessboard
import com.chessmind.ai.core.ui.components.GlowCard
import com.chessmind.ai.core.ui.components.StatusPulseBadge
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import com.chessmind.ai.core.vision.model.VisionRuntimeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    engineState: EngineState,
    visionState: VisionRuntimeState,
    visionMessage: String,
    settings: AppSettings,
    isOverlayRunning: Boolean,
    recentHistory: List<SavedAnalysis>,
    onStartAnalysis: () -> Unit,
    onImportScreenshot: () -> Unit,
    onOpenFenInput: () -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSavedAnalysis: (SavedAnalysis) -> Unit,
) {
    val palette = ChessMindTokens.palette
    val engineColor = when (engineState.status) {
        EngineStatus.READY -> palette.accent
        EngineStatus.ANALYZING -> palette.cyan
        EngineStatus.INITIALIZING -> palette.amber
        EngineStatus.UNAVAILABLE, EngineStatus.ERROR -> palette.crimson
    }
    val engineLabel = when (engineState.status) {
        EngineStatus.READY -> "ENGINE READY"
        EngineStatus.ANALYZING -> "ANALYZING"
        EngineStatus.INITIALIZING -> "BOOTING"
        EngineStatus.UNAVAILABLE -> "BINARY MISSING"
        EngineStatus.ERROR -> "ENGINE ERROR"
    }
    val visionColor = when (visionState) {
        VisionRuntimeState.READY -> palette.accent
        VisionRuntimeState.NOT_INITIALIZED -> palette.amber
        VisionRuntimeState.UNAVAILABLE, VisionRuntimeState.ERROR -> palette.crimson
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.backgroundElevated, palette.background, palette.background)
                )
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "ChessMind",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.accent,
                        )
                    }
                    Text(
                        text = "Practice Analysis Companion",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = palette.textPrimary)
                }
            }
        }

        // Prominent AI & Engine Status Hero Card
        item {
            GlowCard(
                highlighted = true,
                accentColor = engineColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPulseBadge(
                        label = engineLabel,
                        color = engineColor,
                        isPulsing = engineState.status == EngineStatus.READY || engineState.status == EngineStatus.ANALYZING,
                    )
                    StatusPulseBadge(
                        label = if (settings.aiConfig.isConfigured) settings.aiConfig.provider.displayName else "AI Key Optional",
                        color = if (settings.aiConfig.isConfigured) palette.cyan else palette.textSecondary,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = engineState.engineName,
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = engineState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onStartAnalysis,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color(0xFF021A0C),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Start Analysis",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionTile(
                    title = "Scan Shot",
                    subtitle = "OpenCV",
                    icon = Icons.Rounded.DocumentScanner,
                    accent = palette.cyan,
                    onClick = onImportScreenshot,
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    title = "Paste FEN",
                    subtitle = "Direct",
                    icon = Icons.Rounded.Code,
                    accent = palette.amber,
                    onClick = onOpenFenInput,
                    modifier = Modifier.weight(1f),
                )
                QuickActionTile(
                    title = if (isOverlayRunning) "Overlay On" else "Floating UI",
                    subtitle = if (isOverlayRunning) "Tap to stop" else "Launch",
                    icon = Icons.Rounded.Layers,
                    accent = if (isOverlayRunning) palette.accent else palette.textPrimary,
                    onClick = onToggleOverlay,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Engine & Vision Telemetry Strip
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("System Telemetry", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Text(
                        text = "Configure",
                        color = palette.accent,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable(onClick = onOpenSettings),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TelemetryChip("Depth", "${settings.engineConfig.depth}", palette.accent, Modifier.weight(1f))
                    TelemetryChip("MultiPV", "${settings.engineConfig.multiPv}", palette.cyan, Modifier.weight(1f))
                    TelemetryChip("Threads", "${settings.engineConfig.threads}", palette.textPrimary, Modifier.weight(1f))
                    TelemetryChip("Hash", "${settings.engineConfig.hashMb}M", palette.amber, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.backgroundElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = visionColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = visionMessage,
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (visionState == VisionRuntimeState.READY) "ACTIVE" else "CHECK",
                        color = visionColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (settings.aiConfig.isConfigured) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.cyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Explainer: ${settings.aiConfig.model}",
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Recent Analysis History Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recent Analyses", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                if (recentHistory.isNotEmpty()) {
                    Text(
                        text = "View all",
                        color = palette.accent,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable(onClick = onOpenHistory),
                    )
                }
            }
        }

        if (recentHistory.isEmpty()) {
            item {
                GlowCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No saved analyses yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Start a session, scan a screenshot, or paste a FEN position to calculate variations and tactical threats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
        } else {
            items(recentHistory, key = { it.id }) { item ->
                RecentHistoryCard(item = item, onClick = { onOpenSavedAnalysis(item) })
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            color = palette.textTertiary,
            fontSize = 10.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = ChessMindTokens.palette
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.backgroundElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
        Text(
            text = label,
            color = palette.textTertiary,
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun RecentHistoryCard(
    item: SavedAnalysis,
    onClick: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    val pos = remember(item.fen) { FenParser.tryParse(item.fen).getOrElse { ChessPosition.starting() } }
    val eval = item.scoreForUser
    val evalColor = when {
        eval.value >= 50 -> palette.accent
        eval.value <= -50 -> palette.crimson
        else -> palette.textSecondary
    }
    val dateLabel = remember(item.createdAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.createdAtMs))
    }

    GlowCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InteractiveChessboard(
                position = pos,
                orientation = item.userSide,
                showCoordinates = false,
                boardCornerRadius = 6.dp,
                modifier = Modifier.size(56.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.bestMoveSan ?: "Analyzed",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = item.userSide.name,
                        color = palette.textTertiary,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.surfaceHigh)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${item.source.label} · Depth ${item.depth} · $dateLabel",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = eval.format(),
                color = evalColor,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
    }
}
