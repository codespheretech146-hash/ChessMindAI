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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessmind.ai.core.ai.AiConfig
import com.chessmind.ai.core.ai.AiProvider
import com.chessmind.ai.core.data.settings.AppSettings
import com.chessmind.ai.core.data.settings.AppVisualTheme
import com.chessmind.ai.core.data.settings.OverlayPreferences
import com.chessmind.ai.core.engine.model.EngineConfig
import com.chessmind.ai.core.engine.model.EngineState
import com.chessmind.ai.core.ui.components.GlowCard
import com.chessmind.ai.core.ui.components.StatusPulseBadge
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import com.chessmind.ai.core.vision.model.BoardThemePreset
import com.chessmind.ai.ui.AiTestStatus
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    engineState: EngineState,
    calibratedThemes: List<String>,
    calibrationStatus: String?,
    aiTestStatus: AiTestStatus,
    historyCount: Int,
    canDrawOverlays: Boolean,
    hasNotificationPermission: Boolean,
    isProjectionActive: Boolean,
    isOverlayRunning: Boolean,
    onSaveAiConfig: (AiConfig) -> Unit,
    onClearAiKey: () -> Unit,
    onTestAiConnection: (AiConfig) -> Unit,
    onSaveEngineConfig: (EngineConfig) -> Unit,
    onSelectVisualTheme: (AppVisualTheme) -> Unit,
    onSelectBoardTheme: (BoardThemePreset) -> Unit,
    onUpdateConfidenceThreshold: (Float) -> Unit,
    onCalibrateTheme: (BoardThemePreset) -> Unit,
    onClearCalibration: (String) -> Unit,
    onUpdateOverlay: (OverlayPreferences) -> Unit,
    onUpdateAutoSave: (Boolean) -> Unit,
    onOpenOverlayPermissionSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleOverlay: () -> Unit,
    onStopProjection: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    val maxCores = remember { Runtime.getRuntime().availableProcessors().coerceAtLeast(1) }

    // Local editable AI API draft state
    var aiEnabled by remember(settings.aiConfig.enabled) { mutableStateOf(settings.aiConfig.enabled) }
    var aiProvider by remember(settings.aiConfig.provider) { mutableStateOf(settings.aiConfig.provider) }
    var aiBaseUrl by remember(settings.aiConfig.baseUrl) { mutableStateOf(settings.aiConfig.baseUrl) }
    var aiModel by remember(settings.aiConfig.model) { mutableStateOf(settings.aiConfig.model) }
    var aiApiKey by remember(settings.aiConfig.apiKey) { mutableStateOf(settings.aiConfig.apiKey) }
    var aiTemp by remember(settings.aiConfig.temperature) { mutableFloatStateOf(settings.aiConfig.temperature) }
    var keyVisible by remember { mutableStateOf(false) }

    // Local engine sliders for smooth dragging before committing
    var depth by remember(settings.engineConfig.depth) { mutableIntStateOf(settings.engineConfig.depth) }
    var multiPv by remember(settings.engineConfig.multiPv) { mutableIntStateOf(settings.engineConfig.multiPv) }
    var threads by remember(settings.engineConfig.threads) { mutableIntStateOf(settings.engineConfig.threads) }
    var hashMb by remember(settings.engineConfig.hashMb) { mutableIntStateOf(settings.engineConfig.hashMb) }
    var moveTimeSec by remember(settings.engineConfig.moveTimeMs) { mutableIntStateOf(settings.engineConfig.moveTimeMs / 1000) }
    var useNnue by remember(settings.engineConfig.useNnue) { mutableStateOf(settings.engineConfig.useNnue) }

    // Overlay prefs
    var overlayWidth by remember(settings.overlay.widthDp) { mutableIntStateOf(settings.overlay.widthDp) }
    var overlayOpacity by remember(settings.overlay.opacity) { mutableFloatStateOf(settings.overlay.opacity) }

    var confirmClearHistory by remember { mutableStateOf(false) }

    LaunchedEffect(aiProvider) {
        if (aiBaseUrl.isBlank()) aiBaseUrl = aiProvider.defaultBaseUrl
        if (aiModel.isBlank()) aiModel = aiProvider.defaultModel
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Delete All History?") },
            text = { Text("This clears all $historyCount locally stored Room records.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    onClearHistory()
                }) { Text("Delete", color = palette.crimson) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") }
            },
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                Text("Engine, Vision, AI API, Overlay & Visual Themes", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }

        // 1. AI Explanation API (Multi-Provider BYO Key)
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("AI Explanation API", Icons.Rounded.AutoAwesome, palette.cyan)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enable Plain-Language Explanations", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = aiEnabled,
                        onCheckedChange = { aiEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.accent, checkedTrackColor = palette.accentSoft),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Provider", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProvider.entries.forEach { p ->
                        val selected = aiProvider == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accentSoft else palette.backgroundElevated)
                                .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    aiProvider = p
                                    aiBaseUrl = p.defaultBaseUrl
                                    aiModel = p.defaultModel
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when (p) {
                                    AiProvider.GEMINI -> "Gemini"
                                    AiProvider.OPENAI_COMPATIBLE -> "OpenAI+"
                                    AiProvider.ANTHROPIC -> "Claude"
                                },
                                color = if (selected) palette.accent else palette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = aiBaseUrl,
                    onValueChange = { aiBaseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = { aiModel = it },
                    label = { Text("Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = aiApiKey,
                    onValueChange = { aiApiKey = it },
                    label = { Text("API Key (${aiProvider.keyHint}) · Keystore Encrypted") },
                    singleLine = true,
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Temperature", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    Text("${"%.2f".format(java.util.Locale.US, aiTemp)}", color = palette.accent, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Slider(
                    value = aiTemp,
                    onValueChange = { aiTemp = it },
                    valueRange = 0f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                )
                val draftConfig = AiConfig(
                    enabled = aiEnabled,
                    provider = aiProvider,
                    baseUrl = aiBaseUrl,
                    model = aiModel,
                    apiKey = aiApiKey,
                    temperature = aiTemp,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveAiConfig(draftConfig) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF021A0C)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save AI", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onTestAiConnection(draftConfig) },
                        enabled = !aiTestStatus.isTesting && aiApiKey.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (aiTestStatus.isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = palette.cyan)
                        } else {
                            Text("Test Key")
                        }
                    }
                }
                if (settings.aiConfig.apiKey.isNotBlank()) {
                    TextButton(
                        onClick = {
                            aiApiKey = ""
                            aiEnabled = false
                            onClearAiKey()
                        },
                    ) {
                        Text("Remove stored API key", color = palette.crimson, fontSize = 12.sp)
                    }
                }
                aiTestStatus.message?.let { msg ->
                    Text(
                        text = msg,
                        color = if (aiTestStatus.isSuccess) palette.accent else palette.crimson,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // 2. Chess Engine Configuration (Stockfish)
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Stockfish Chess Engine", Icons.Rounded.Memory, palette.accent)
                Spacer(Modifier.height(4.dp))
                Text(engineState.message, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))

                LabeledSlider("Analysis Depth", "$depth plies", depth.toFloat(), 6f..26f, { depth = it.roundToInt() })
                LabeledSlider("Candidate Lines (MultiPV)", "$multiPv", multiPv.toFloat(), 1f..5f, { multiPv = it.roundToInt() })
                LabeledSlider("CPU Threads", "$threads / $maxCores", threads.toFloat(), 1f..maxCores.toFloat(), { threads = it.roundToInt() })
                LabeledSlider("Hash Memory", "$hashMb MB", hashMb.toFloat(), 16f..512f, { hashMb = (it / 16f).roundToInt() * 16 })
                LabeledSlider(
                    "Move Time Limit",
                    if (moveTimeSec == 0) "Off (depth)" else "${moveTimeSec}s",
                    moveTimeSec.toFloat(),
                    0f..20f,
                    { moveTimeSec = it.roundToInt() },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Use NNUE Evaluation", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useNnue, onCheckedChange = { useNnue = it })
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onSaveEngineConfig(
                            EngineConfig(
                                depth = depth,
                                multiPv = multiPv,
                                threads = threads,
                                hashMb = hashMb,
                                moveTimeMs = moveTimeSec * 1000,
                                useNnue = useNnue,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF021A0C)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Apply Engine Settings", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. Computer Vision & Theme Calibration
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Board Recognition (OpenCV)", Icons.Rounded.DocumentScanner, palette.amber)
                Spacer(Modifier.height(8.dp))
                Text("Board Theme Preset", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BoardThemePreset.entries.chunked(2).forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { preset ->
                                val selected = settings.boardThemePreset == preset
                                val isCalibrated = preset.id in calibratedThemes
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectBoardTheme(preset) },
                                    label = {
                                        Text(
                                            text = if (isCalibrated) "✓ ${preset.displayName}" else preset.displayName,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.accentSoft,
                                        selectedLabelColor = palette.accent,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    "Low-Confidence Warning",
                    "${(settings.confidenceWarningThreshold * 100).roundToInt()}%",
                    settings.confidenceWarningThreshold,
                    0.35f..0.90f,
                    onUpdateConfidenceThreshold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tip: Upload a starting-position screenshot to calibrate exact piece templates for ${settings.boardThemePreset.displayName}.",
                    color = palette.textTertiary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCalibrateTheme(settings.boardThemePreset) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Calibrate Theme")
                    }
                    if (settings.boardThemePreset.id in calibratedThemes) {
                        OutlinedButton(onClick = { onClearCalibration(settings.boardThemePreset.id) }) {
                            Text("Reset", color = palette.crimson)
                        }
                    }
                }
                if (!calibrationStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(calibrationStatus, color = palette.accent, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 4. Floating Assistant Customization
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Floating Assistant UI", Icons.Rounded.Layers, palette.accent)
                Spacer(Modifier.height(8.dp))
                LabeledSlider("Panel Width", "${overlayWidth}dp", overlayWidth.toFloat(), 220f..360f, { overlayWidth = it.roundToInt() })
                LabeledSlider("Opacity", "${(overlayOpacity * 100).roundToInt()}%", overlayOpacity, 0.45f..1.0f, { overlayOpacity = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Snap to Screen Edge", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.overlay.snapToEdge,
                        onCheckedChange = { onUpdateOverlay(settings.overlay.copy(snapToEdge = it)) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Auto-Minimize After Scan", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.overlay.autoMinimizeAfterCapture,
                        onCheckedChange = { onUpdateOverlay(settings.overlay.copy(autoMinimizeAfterCapture = it)) },
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateOverlay(settings.overlay.copy(widthDp = overlayWidth, opacity = overlayOpacity))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentSoft, contentColor = palette.accent),
                        modifier = Modifier.weight(1f),
                    ) { Text("Save Size/Alpha") }
                    OutlinedButton(onClick = onToggleOverlay, modifier = Modifier.weight(1f)) {
                        Text(if (isOverlayRunning) "Stop Overlay" else "Preview Panel")
                    }
                }
            }
        }

        // 5. Visual Themes
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Visual Theme", Icons.Rounded.Palette, palette.cyan)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppVisualTheme.entries.forEach { theme ->
                        val selected = settings.visualTheme == theme
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentSoft else palette.backgroundElevated)
                                .border(1.2.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                                .clickable { onSelectVisualTheme(theme) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(theme.displayName, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(theme.subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Active theme", tint = palette.accent)
                            }
                        }
                    }
                }
            }
        }

        // 6. Permissions & Compliance
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Permissions & Practice Mode", Icons.Rounded.Security, palette.accent)
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "Display Over Other Apps",
                    granted = canDrawOverlays,
                    actionLabel = if (canDrawOverlays) "Manage" else "Grant",
                    onAction = onOpenOverlayPermissionSettings,
                )
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "Notifications (Android 13+)",
                    granted = hasNotificationPermission,
                    actionLabel = if (hasNotificationPermission) "Allowed" else "Allow",
                    onAction = onRequestNotificationPermission,
                )
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "Screen Capture (MediaProjection)",
                    granted = isProjectionActive,
                    actionLabel = if (isProjectionActive) "Stop" else "Start via UI",
                    onAction = { if (isProjectionActive) onStopProjection() else onToggleOverlay() },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "ChessMind AI respects Android background-execution limits. Screen capture uses a single-use user consent token with a persistent notification and stops cleanly when revoked or locked.",
                    color = palette.textTertiary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // 7. Local Storage (Room)
        item {
            GlowCard(modifier = Modifier.fillMaxWidth()) {
                SettingsHeader("Local Storage", Icons.Rounded.Storage, palette.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Auto-Save Completed Analyses", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = settings.autoSaveHistory, onCheckedChange = onUpdateAutoSave)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("$historyCount saved record(s) · No cloud DB", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { confirmClearHistory = true }, enabled = historyCount > 0) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = palette.crimson, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", color = palette.crimson)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun SettingsHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
) {
    val palette = ChessMindTokens.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val palette = ChessMindTokens.palette
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            Text(valueText, color = palette.accent, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.backgroundElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            StatusPulseBadge(
                label = if (granted) "ACTIVE" else "NOT GRANTED",
                color = if (granted) palette.accent else palette.amber,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onAction) {
            Text(actionLabel, fontSize = 12.sp)
        }
    }
}
