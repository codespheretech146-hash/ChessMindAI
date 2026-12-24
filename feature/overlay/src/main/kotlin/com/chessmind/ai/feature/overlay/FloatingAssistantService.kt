package com.chessmind.ai.feature.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.tactics.ArrowRole
import com.chessmind.ai.core.chess.tactics.HighlightArrow
import com.chessmind.ai.core.data.settings.AppSettings
import com.chessmind.ai.core.ui.board.InteractiveChessboard
import com.chessmind.ai.core.ui.theme.ChessMindTheme
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class OverlayMode {
    MINIMIZED,
    COMPACT,
    EXPANDED,
}

private enum class OverlayTab(val label: String) {
    MOVES("Moves"),
    TACTICS("Tactics"),
    THREATS("Threats"),
    AI("AI"),
}

/**
 * Draggable, resizable, collapsible floating assistant overlay for permitted practice study.
 * Strictly user-triggered: no auto-move execution, no hidden mode, no accessibility injection.
 */
class FloatingAssistantService : Service() {

    companion object {
        private const val TAG = "FloatingAssistantSvc"
        const val CHANNEL_ID = "chessmind_overlay_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.chessmind.ai.action.OVERLAY_START"
        const val ACTION_STOP = "com.chessmind.ai.action.OVERLAY_STOP"

        fun createStartIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).setAction(ACTION_START)

        fun createStopIntent(context: Context): Intent =
            Intent(context, FloatingAssistantService::class.java).setAction(ACTION_STOP)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var analysisJob: Job? = null

    private var modeState by mutableStateOf(OverlayMode.COMPACT)
    private var widthDeltaDp by mutableIntStateOf(0)
    private var aiTextState by mutableStateOf<String?>(null)
    private var aiLoadingState by mutableStateOf(false)
    private var aiErrorState by mutableStateOf<String?>(null)
    private var isScanningState by mutableStateOf(false)

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundSpecialUse()

        if (!OverlayPermissionHelper.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW permission not granted.")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!OverlayBridge.isInitialized()) {
            Log.w(TAG, "OverlayBridge not initialized.")
            stopSelf()
            return START_NOT_STICKY
        }

        if (composeView == null) {
            attachOverlayView()
            observeCaptureFrames()
        }
        OverlayBridge.setOverlayRunning(true)
        return START_NOT_STICKY
    }

    private fun startForegroundSpecialUse() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachOverlayView() {
        val density = resources.displayMetrics.density
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).roundToInt()
            y = (120 * density).roundToInt()
        }

        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        lifecycleOwner = owner

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val settings by OverlayBridge.settingsRepository.settings.collectAsState(initial = AppSettings())
                val snapshot by OverlayBridge.latestSnapshot.collectAsState()
                val projectionActive by OverlayBridge.isProjectionActive.collectAsState()
                val statusText by OverlayBridge.overlayStatusText.collectAsState()
                val userSide by OverlayBridge.activeUserSide.collectAsState()

                ChessMindTheme(visualTheme = settings.visualTheme) {
                    FloatingPanelContent(
                        mode = modeState,
                        widthDp = (settings.overlay.widthDp + widthDeltaDp).coerceIn(216, 360),
                        opacity = settings.overlay.opacity,
                        snapshot = snapshot,
                        userSide = userSide,
                        projectionActive = projectionActive,
                        isScanning = isScanningState,
                        statusText = statusText,
                        aiText = aiTextState,
                        aiLoading = aiLoadingState,
                        aiError = aiErrorState,
                        onDrag = { dx, dy -> moveOverlay(dx, dy) },
                        onDragEnd = { if (settings.overlay.snapToEdge) snapToNearestEdge() },
                        onModeChange = { modeState = it },
                        onResize = { delta -> widthDeltaDp = (widthDeltaDp + delta).coerceIn(-60, 84) },
                        onScanClick = {
                            if (projectionActive) {
                                isScanningState = true
                                OverlayBridge.requestSingleFrameCapture()
                            } else {
                                openMainApp()
                            }
                        },
                        onRequestAiExplain = { triggerAiExplanation() },
                        onOpenApp = { openMainApp() },
                        onClose = { stopSelf() },
                    )
                }
            }
        }
        composeView = view
        runCatching { windowManager.addView(view, layoutParams) }
            .onFailure {
                Log.e(TAG, "Failed adding overlay view", it)
                stopSelf()
            }
    }

    private fun observeCaptureFrames() {
        scope.launch {
            OverlayBridge.capturedBitmaps.collect { bmp ->
                try {
                    val settings = OverlayBridge.settingsRepository.settings.first()
                    val userSide = OverlayBridge.activeUserSide.first()
                    val result = OverlayBridge.recognitionPipeline.recognize(
                        screenshot = bmp,
                        userSideBottom = userSide,
                        sideToMove = userSide,
                        themePreset = settings.boardThemePreset,
                        confidenceWarningThreshold = settings.confidenceWarningThreshold,
                    )
                    result.onSuccess { rec ->
                        OverlayBridge.setStatusText("Recognized ${(rec.overallConfidence * 100).roundToInt()}% · Analyzing...")
                        aiTextState = null
                        aiErrorState = null
                        if (settings.overlay.autoMinimizeAfterCapture) {
                            modeState = OverlayMode.MINIMIZED
                        }
                        analysisJob?.cancel()
                        analysisJob = launch {
                            OverlayBridge.stockfishEngine.analyzePosition(
                                fen = rec.fen,
                                userSide = userSide,
                                config = settings.engineConfig,
                            ).collect { snap ->
                                OverlayBridge.publishSnapshot(snap)
                                val evalLabel = snap.scoreForUser?.format() ?: "..."
                                OverlayBridge.setStatusText(
                                    if (snap.isSearching) "Depth ${snap.currentDepth}/${snap.targetDepth} · $evalLabel"
                                    else "Best ${snap.bestMoveSan ?: "-"} ($evalLabel)"
                                )
                            }
                        }
                    }.onFailure { err ->
                        OverlayBridge.setStatusText(err.message ?: "Board not recognized")
                    }
                } finally {
                    isScanningState = false
                    bmp.recycle()
                }
            }
        }
    }

    private fun triggerAiExplanation() {
        val snap = OverlayBridge.latestSnapshot.value ?: return
        scope.launch {
            aiLoadingState = true
            aiErrorState = null
            val cfg = OverlayBridge.settingsRepository.settings.first().aiConfig
            OverlayBridge.aiClient.explainPosition(cfg, snap)
                .onSuccess { aiTextState = it.text }
                .onFailure { aiErrorState = it.message ?: "AI explanation failed" }
            aiLoadingState = false
        }
    }

    private fun moveOverlay(dx: Float, dy: Float) {
        val view = composeView ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - view.width).coerceAtLeast(0)
        val maxY = (dm.heightPixels - view.height).coerceAtLeast(0)
        layoutParams.x = (layoutParams.x + dx.roundToInt()).coerceIn(0, maxX)
        layoutParams.y = (layoutParams.y + dy.roundToInt()).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, layoutParams) }
    }

    private fun snapToNearestEdge() {
        val view = composeView ?: return
        val dm = resources.displayMetrics
        val margin = (10 * dm.density).roundToInt()
        val maxX = (dm.widthPixels - view.width - margin).coerceAtLeast(margin)
        layoutParams.x = if (layoutParams.x + view.width / 2 < dm.widthPixels / 2) margin else maxX
        runCatching { windowManager.updateViewLayout(view, layoutParams) }
    }

    private fun openMainApp() {
        val cls = OverlayBridge.launchMainActivityClass ?: return
        val intent = Intent(this, cls).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        OverlayBridge.setOverlayRunning(false)
        analysisJob?.cancel()
        composeView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        composeView = null
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "ChessMind Floating Assistant",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Active while the ChessMind floating analysis panel is open."
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            10,
            createStopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_chess)
            .setContentTitle("ChessMind AI Floating Assistant")
            .setContentText("Practice analysis overlay is active.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Close Overlay", stopIntent)
            .build()
    }
}

@Composable
private fun FloatingPanelContent(
    mode: OverlayMode,
    widthDp: Int,
    opacity: Float,
    snapshot: com.chessmind.ai.core.engine.model.AnalysisSnapshot?,
    userSide: com.chessmind.ai.core.chess.model.Side,
    projectionActive: Boolean,
    isScanning: Boolean,
    statusText: String,
    aiText: String?,
    aiLoading: Boolean,
    aiError: String?,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onModeChange: (OverlayMode) -> Unit,
    onResize: (Int) -> Unit,
    onScanClick: () -> Unit,
    onRequestAiExplain: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = ChessMindTokens.palette
    val evalLabel = snapshot?.scoreForUser?.format() ?: "--"

    if (mode == OverlayMode.MINIMIZED) {
        Row(
            modifier = Modifier
                .alpha(opacity)
                .clip(RoundedCornerShape(50))
                .background(palette.backgroundElevated.copy(alpha = 0.96f))
                .border(1.4.dp, palette.accent.copy(alpha = 0.85f), RoundedCornerShape(50))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onDragEnd() },
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.x, amount.y)
                        },
                    )
                }
                .clickable { onModeChange(OverlayMode.COMPACT) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = evalLabel,
                color = palette.accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
            if (snapshot?.bestMoveSan != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = snapshot.bestMoveSan.orEmpty(),
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                )
            }
        }
        return
    }

    var activeTab by remember { mutableStateOf(OverlayTab.MOVES) }
    val pos = remember(snapshot?.fen) {
        snapshot?.fen?.let { FenParser.tryParse(it).getOrNull() } ?: ChessPosition.starting()
    }
    val arrows = remember(snapshot) {
        buildList {
            snapshot?.candidateLines?.take(2)?.forEachIndexed { idx, line ->
                val f = line.firstMoveFrom
                val t = line.firstMoveTo
                if (f != null && t != null) {
                    add(HighlightArrow(f, t, if (idx == 0) ArrowRole.BEST_MOVE else ArrowRole.CANDIDATE))
                }
            }
            snapshot?.threats?.firstOrNull()?.arrows?.firstOrNull()?.let { add(it) }
        }
    }

    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .alpha(opacity)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.backgroundElevated)
            .border(1.2.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        // Draggable header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceHigh)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onDragEnd() },
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.x, amount.y)
                        },
                    )
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (projectionActive) palette.accent else palette.amber),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "ChessMind · $evalLabel",
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onResize(-24) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.ZoomOut, contentDescription = "Smaller", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = { onResize(24) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.ZoomIn, contentDescription = "Larger", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
            }
            IconButton(
                onClick = {
                    onModeChange(if (mode == OverlayMode.EXPANDED) OverlayMode.COMPACT else OverlayMode.EXPANDED)
                },
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    if (mode == OverlayMode.EXPANDED) Icons.Rounded.UnfoldLess else Icons.Rounded.OpenInFull,
                    contentDescription = "Toggle size",
                    tint = palette.accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            IconButton(onClick = { onModeChange(OverlayMode.MINIMIZED) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Remove, contentDescription = "Minimize", tint = palette.cyan, modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close overlay", tint = palette.crimson, modifier = Modifier.size(15.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Study Mode · ${userSide.name} · $statusText",
                color = palette.textSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                InteractiveChessboard(
                    position = pos,
                    orientation = userSide,
                    arrows = arrows,
                    showCoordinates = false,
                    boardCornerRadius = 8.dp,
                    modifier = Modifier.size(if (mode == OverlayMode.EXPANDED) 132.dp else 96.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = snapshot?.bestMoveSan?.let { "Best: $it" } ?: "Tap Scan",
                        color = palette.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                    snapshot?.candidateLines?.take(3)?.forEach { line ->
                        Text(
                            text = "#${line.multiPv} ${line.pvSan.firstOrNull() ?: "-"} (${line.scoreFor(userSide).format()})",
                            color = palette.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!snapshot?.threats.isNullOrEmpty()) {
                        Text(
                            text = "⚠ ${snapshot?.threats?.firstOrNull()?.title.orEmpty()}",
                            color = palette.crimson,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (mode == OverlayMode.EXPANDED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OverlayTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) palette.accentSoft else palette.surface)
                                .border(
                                    1.dp,
                                    if (selected) palette.accent else palette.border,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { activeTab = tab }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) palette.accent else palette.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when (activeTab) {
                        OverlayTab.MOVES -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (snapshot?.candidateLines.isNullOrEmpty()) {
                                Text("No engine lines yet.", color = palette.textSecondary, fontSize = 11.sp)
                            } else {
                                snapshot?.candidateLines?.forEach { l ->
                                    Text(
                                        "#${l.multiPv} [${l.scoreFor(userSide).format()}] ${l.formattedLine}",
                                        color = palette.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                    )
                                }
                            }
                        }
                        OverlayTab.TACTICS -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (snapshot?.tactics.isNullOrEmpty()) {
                                Text("No tactical motifs flagged.", color = palette.textSecondary, fontSize = 11.sp)
                            } else {
                                snapshot?.tactics?.forEach { t ->
                                    Text("• ${t.title}: ${t.description}", color = palette.amber, fontSize = 10.5.sp)
                                }
                            }
                        }
                        OverlayTab.THREATS -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (snapshot?.threats.isNullOrEmpty()) {
                                Text("No immediate threats.", color = palette.textSecondary, fontSize = 11.sp)
                            } else {
                                snapshot?.threats?.forEach { th ->
                                    Text("• ${th.title}: ${th.description}", color = palette.crimson, fontSize = 10.5.sp)
                                }
                            }
                        }
                        OverlayTab.AI -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (aiLoading) {
                                CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else if (aiText != null) {
                                Text(aiText, color = palette.textPrimary, fontSize = 11.sp)
                            } else {
                                if (aiError != null) {
                                    Text(aiError, color = palette.crimson, fontSize = 10.5.sp)
                                }
                                Button(
                                    onClick = onRequestAiExplain,
                                    enabled = snapshot != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentSoft, contentColor = palette.accent),
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Explain with AI", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onScanClick,
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = Color(0xFF021A0C),
                    ),
                    modifier = Modifier.weight(1f).height(34.dp),
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(color = Color(0xFF021A0C), modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (projectionActive) "Scan" else "Setup", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onOpenApp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.surfaceHigh,
                        contentColor = palette.textPrimary,
                    ),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Open app", modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}
