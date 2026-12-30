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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.data.repository.AnalysisSource
import com.chessmind.ai.core.data.repository.SavedAnalysis
import com.chessmind.ai.core.ui.board.InteractiveChessboard
import com.chessmind.ai.core.ui.components.GlowCard
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import com.chessmind.ai.ui.HistoryFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<SavedAnalysis>,
    query: String,
    activeFilter: HistoryFilter,
    onQueryChange: (String) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onOpenItem: (SavedAnalysis) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    var confirmClear by remember { mutableStateOf(false) }

    val filtered = remember(items, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> items
            HistoryFilter.PINNED -> items.filter { it.isPinned }
            HistoryFilter.WHITE -> items.filter { it.userSide == Side.WHITE }
            HistoryFilter.BLACK -> items.filter { it.userSide == Side.BLACK }
            HistoryFilter.SCREENSHOT -> items.filter { it.source == AnalysisSource.SCREENSHOT || it.source == AnalysisSource.CAPTURE }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Analysis History?") },
            text = { Text("All locally saved positions, lines, and explanations will be removed permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearAll()
                }) {
                    Text("Clear All", color = palette.crimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Analysis History", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                Text("${filtered.size} saved position${if (filtered.size == 1) "" else "s"} · Local Room DB", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
            if (items.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear all", tint = palette.crimson)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search FEN, move, tactic, or threat...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(HistoryFilter.entries) { filter ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accentSoft,
                        selectedLabelColor = palette.accent,
                    ),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                GlowCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (query.isBlank()) "No saved analyses match this filter." else "No results for \"$query\".",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap the Save button during any analysis session to keep it here for offline review.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    HistoryItemCard(
                        item = item,
                        onOpen = { onOpenItem(item) },
                        onPin = { onTogglePin(item.id) },
                        onDelete = { onDeleteItem(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: SavedAnalysis,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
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
        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(item.createdAtMs))
    }

    GlowCard(
        highlighted = item.isPinned,
        accentColor = palette.accent,
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InteractiveChessboard(
                position = pos,
                orientation = item.userSide,
                showCoordinates = false,
                boardCornerRadius = 8.dp,
                modifier = Modifier.size(68.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = eval.format(),
                        color = evalColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Text(
                        text = item.bestMoveSan ?: "—",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    )
                    Text(
                        text = "D${item.depth}",
                        color = palette.textTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                    )
                }
                Text(
                    text = item.materialSummary,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.tactics.isNotEmpty()) {
                        Text(
                            text = "${item.tactics.size} tactic${if (item.tactics.size == 1) "" else "s"}",
                            color = palette.amber,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.amber.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    if (item.threats.isNotEmpty()) {
                        Text(
                            text = "${item.threats.size} threat${if (item.threats.size == 1) "" else "s"}",
                            color = palette.crimson,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.crimson.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = "${item.source.label} · ${item.userSide.name} · $dateLabel",
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onPin, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (item.isPinned) "Unpin" else "Pin",
                        tint = if (item.isPinned) palette.accent else palette.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
