package com.chessmind.ai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.chessmind.ai.core.chess.model.ChessPosition
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.model.Square
import com.chessmind.ai.core.data.repository.AnalysisSource
import com.chessmind.ai.core.ui.components.BoardEditorDialog
import com.chessmind.ai.core.ui.theme.ChessMindTheme
import com.chessmind.ai.core.ui.theme.ChessMindTokens
import com.chessmind.ai.core.vision.model.BoardThemePreset
import com.chessmind.ai.feature.overlay.FloatingAssistantService
import com.chessmind.ai.feature.overlay.MediaProjectionCaptureService
import com.chessmind.ai.feature.overlay.OverlayPermissionHelper
import com.chessmind.ai.ui.MainViewModel
import com.chessmind.ai.ui.screens.AnalysisLaunchSource
import com.chessmind.ai.ui.screens.AnalysisScreen
import com.chessmind.ai.ui.screens.ColorSelectionScreen
import com.chessmind.ai.ui.screens.HistoryScreen
import com.chessmind.ai.ui.screens.HomeScreen
import com.chessmind.ai.ui.screens.SettingsScreen

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val COLOR_SELECTION = "color_selection"
    const val ANALYSIS = "analysis"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab(Routes.HOME, "Home", Icons.Rounded.Home),
    BottomTab(Routes.HISTORY, "History", Icons.Rounded.History),
    BottomTab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as ChessMindApp).container)
    }

    private var pendingCalibrationTheme: BoardThemePreset? = null
    private var pendingNavigateToAnalysis by mutableStateOf(false)
    private var overlayPermissionRefreshTick by mutableStateOf(0)

    private val pickScreenshotLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val side = viewModel.session.value.userSide
            viewModel.importScreenshotAndAnalyze(
                context = this,
                uri = uri,
                userSide = side,
                sideToMove = side,
                onReady = {
                    pendingNavigateToAnalysis = true
                },
            )
        }
    }

    private val pickCalibrationImageLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val theme = pendingCalibrationTheme
        pendingCalibrationTheme = null
        if (uri != null && theme != null) {
            viewModel.calibrateThemeFromScreenshot(
                context = this,
                uri = uri,
                themePreset = theme,
                sideBottom = viewModel.session.value.userSide,
            )
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        overlayPermissionRefreshTick++
    }

    private val screenCaptureConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            // Android 14+: start the mediaProjection foreground service first
            ContextCompat.startForegroundService(
                this,
                MediaProjectionCaptureService.createStartIntent(this, result.resultCode, data),
            )
            // Launch floating panel right after consent
            ContextCompat.startForegroundService(
                this,
                FloatingAssistantService.createStartIntent(this),
            )
            Toast.makeText(this, "Floating Assistant started — switch to your practice board", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Screen capture permission was not granted", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val engineState by viewModel.engineState.collectAsState()
            val visionState by viewModel.visionState.collectAsState()
            val visionMessage by viewModel.visionMessage.collectAsState()
            val isOverlayRunning by viewModel.isOverlayRunning.collectAsState()
            val isProjectionActive by viewModel.isProjectionActive.collectAsState()
            val recentHistory by viewModel.recentHistory.collectAsState()
            val historyItems by viewModel.historyItems.collectAsState()
            val historyQuery by viewModel.historyQuery.collectAsState()
            val historyFilter by viewModel.historyFilter.collectAsState()
            val historyCount by viewModel.totalHistoryCount.collectAsState()
            val session by viewModel.session.collectAsState()

            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)

            // Navigate deterministically when an imported or shared screenshot finishes parsing
            LaunchedEffect(pendingNavigateToAnalysis, currentRoute) {
                if (pendingNavigateToAnalysis) {
                    pendingNavigateToAnalysis = false
                    if (currentRoute != Routes.ANALYSIS) {
                        navController.navigate(Routes.ANALYSIS)
                    }
                }
            }

            // Force re-read permission flags whenever Activity resumes
            val refreshTick = overlayPermissionRefreshTick
            val canDrawOverlays = remember(refreshTick) { OverlayPermissionHelper.canDrawOverlays(this) }
            val hasNotifPerm = remember(refreshTick) { OverlayPermissionHelper.hasNotificationPermission(this) }

            val context = LocalContext.current

            ChessMindTheme(visualTheme = settings.visualTheme) {
                val palette = ChessMindTokens.palette

                // Global FEN Input Dialog
                if (session.showFenDialog) {
                    FenInputDialog(
                        initialFen = session.basePosition.toFen(),
                        onDismiss = { viewModel.showFenDialog(false) },
                        onApply = { fenText ->
                            val res = viewModel.applyFenAndAnalyze(fenText, session.userSide)
                            if (res.isSuccess && currentRoute != Routes.ANALYSIS) {
                                navController.navigate(Routes.ANALYSIS)
                            }
                            res.exceptionOrNull()?.message
                        },
                    )
                }

                // Global One-Tap Board Correction Editor
                if (session.showBoardEditor) {
                    BoardEditorDialog(
                        initialPosition = session.basePosition,
                        orientation = session.boardOrientation,
                        uncertainSquares = session.uncertainSquares,
                        onDismiss = { viewModel.showBoardEditor(false) },
                        onApply = { edited ->
                            viewModel.applyEditedBoard(edited)
                            if (currentRoute != Routes.ANALYSIS) {
                                navController.navigate(Routes.ANALYSIS)
                            }
                        },
                    )
                }

                Scaffold(
                    containerColor = palette.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar(
                                containerColor = palette.backgroundElevated,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .border(width = 1.dp, color = palette.border)
                                    .windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                bottomTabs.forEach { tab ->
                                    val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = {
                                            Text(
                                                tab.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.accent,
                                            selectedTextColor = palette.accent,
                                            indicatorColor = palette.accentSoft,
                                            unselectedIconColor = palette.textTertiary,
                                            unselectedTextColor = palette.textTertiary,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.HOME,
                        ) {
                            composable(Routes.HOME) {
                                HomeScreen(
                                    engineState = engineState,
                                    visionState = visionState,
                                    visionMessage = visionMessage,
                                    settings = settings,
                                    isOverlayRunning = isOverlayRunning,
                                    recentHistory = recentHistory,
                                    onStartAnalysis = {
                                        navController.navigate(Routes.COLOR_SELECTION)
                                    },
                                    onImportScreenshot = { launchScreenshotPicker() },
                                    onOpenFenInput = { viewModel.showFenDialog(true) },
                                    onToggleOverlay = { toggleFloatingAssistant(isOverlayRunning) },
                                    onOpenHistory = {
                                        navController.navigate(Routes.HISTORY) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.SETTINGS) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onOpenSavedAnalysis = { saved ->
                                        viewModel.openSavedAnalysis(saved)
                                        navController.navigate(Routes.ANALYSIS)
                                    },
                                )
                            }

                            composable(Routes.COLOR_SELECTION) {
                                ColorSelectionScreen(
                                    initialSide = settings.lastSelectedSide,
                                    onBack = { navController.popBackStack() },
                                    onSideSelected = { side -> viewModel.selectUserSide(side) },
                                    onContinue = { side: Side, source: AnalysisLaunchSource ->
                                        viewModel.selectUserSide(side)
                                        viewModel.acknowledgePracticeMode()
                                        when (source) {
                                            AnalysisLaunchSource.MANUAL -> {
                                                viewModel.startFreshSession(ChessPosition.starting(), AnalysisSource.MANUAL, side)
                                                navController.navigate(Routes.ANALYSIS) {
                                                    popUpTo(Routes.HOME)
                                                }
                                            }
                                            AnalysisLaunchSource.FEN -> {
                                                viewModel.showFenDialog(true)
                                            }
                                            AnalysisLaunchSource.SCREENSHOT -> {
                                                launchScreenshotPicker()
                                            }
                                            AnalysisLaunchSource.OVERLAY -> {
                                                toggleFloatingAssistant(isOverlayRunning)
                                            }
                                        }
                                    },
                                )
                            }

                            composable(Routes.ANALYSIS) {
                                AnalysisScreen(
                                    state = session,
                                    settings = settings,
                                    isOverlayRunning = isOverlayRunning,
                                    onBack = { navController.popBackStack() },
                                    onSquareTap = { sq: Square -> viewModel.onSquareTap(sq) },
                                    onFlipOrientation = { viewModel.flipOrientation() },
                                    onToggleSideToMove = { viewModel.toggleSideToMove() },
                                    onSwitchUserSide = { side -> viewModel.selectUserSide(side) },
                                    onReanalyze = { viewModel.reanalyzeCurrentPosition() },
                                    onStopSearch = { viewModel.stopEngineSearch() },
                                    onImportScreenshot = { launchScreenshotPicker() },
                                    onOpenEditor = { viewModel.showBoardEditor(true) },
                                    onOpenFenDialog = { viewModel.showFenDialog(true) },
                                    onLaunchOverlay = { toggleFloatingAssistant(isOverlayRunning) },
                                    onSaveHistory = { viewModel.saveCurrentAnalysis() },
                                    onSharePgn = {
                                        val pgn = viewModel.exportCurrentPgn()
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, pgn)
                                            putExtra(Intent.EXTRA_SUBJECT, "ChessMind AI Analysis")
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Analysis PGN"))
                                    },
                                    onSelectCandidateLine = { mpv -> viewModel.selectCandidateLine(mpv) },
                                    onStepVariation = { step -> viewModel.stepVariation(step) },
                                    onHighlightMotif = { sqs, arrows -> viewModel.highlightMotif(sqs, arrows) },
                                    onClearHighlights = { viewModel.clearHighlights() },
                                    onToggleCandidateArrows = { viewModel.toggleCandidateArrows() },
                                    onToggleThreatArrows = { viewModel.toggleThreatArrows() },
                                    onRequestAiExplanation = { viewModel.requestAiExplanation() },
                                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                )
                            }

                            composable(Routes.HISTORY) {
                                HistoryScreen(
                                    items = historyItems,
                                    query = historyQuery,
                                    activeFilter = historyFilter,
                                    onQueryChange = { viewModel.updateHistoryQuery(it) },
                                    onFilterChange = { viewModel.updateHistoryFilter(it) },
                                    onOpenItem = { saved ->
                                        viewModel.openSavedAnalysis(saved)
                                        navController.navigate(Routes.ANALYSIS)
                                    },
                                    onTogglePin = { viewModel.togglePin(it) },
                                    onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                    onClearAll = { viewModel.clearAllHistory() },
                                )
                            }

                            composable(Routes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    engineState = engineState,
                                    calibratedThemes = session.calibratedThemes,
                                    calibrationStatus = session.calibrationStatus,
                                    aiTestStatus = session.aiTestStatus,
                                    historyCount = historyCount,
                                    canDrawOverlays = canDrawOverlays,
                                    hasNotificationPermission = hasNotifPerm,
                                    isProjectionActive = isProjectionActive,
                                    isOverlayRunning = isOverlayRunning,
                                    onSaveAiConfig = {
                                        viewModel.updateAiConfig(it)
                                        Toast.makeText(context, "AI settings saved", Toast.LENGTH_SHORT).show()
                                    },
                                    onClearAiKey = { viewModel.clearAiApiKey() },
                                    onTestAiConnection = { viewModel.testAiConnection(it) },
                                    onSaveEngineConfig = {
                                        viewModel.updateEngineConfig(it)
                                        Toast.makeText(context, "Engine config applied", Toast.LENGTH_SHORT).show()
                                    },
                                    onSelectVisualTheme = { viewModel.updateVisualTheme(it) },
                                    onSelectBoardTheme = { viewModel.updateBoardTheme(it) },
                                    onUpdateConfidenceThreshold = { viewModel.updateConfidenceThreshold(it) },
                                    onCalibrateTheme = { theme ->
                                        pendingCalibrationTheme = theme
                                        pickCalibrationImageLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearCalibration = { viewModel.clearCalibratedTheme(it) },
                                    onUpdateOverlay = {
                                        viewModel.updateOverlayPreferences(it)
                                        Toast.makeText(context, "Overlay preferences saved", Toast.LENGTH_SHORT).show()
                                    },
                                    onUpdateAutoSave = { viewModel.updateAutoSave(it) },
                                    onOpenOverlayPermissionSettings = {
                                        startActivity(OverlayPermissionHelper.createOverlayPermissionIntent(this@MainActivity))
                                    },
                                    onRequestNotificationPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onToggleOverlay = { toggleFloatingAssistant(isOverlayRunning) },
                                    onStopProjection = {
                                        startService(MediaProjectionCaptureService.createStopIntent(this@MainActivity))
                                    },
                                    onClearHistory = { viewModel.clearAllHistory() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayPermissionRefreshTick++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (uri != null) {
                val side = viewModel.session.value.userSide
                viewModel.importScreenshotAndAnalyze(
                    context = this,
                    uri = uri,
                    userSide = side,
                    sideToMove = side,
                    onReady = { pendingNavigateToAnalysis = true },
                )
            }
        }
    }

    private fun launchScreenshotPicker() {
        pickScreenshotLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    private fun toggleFloatingAssistant(currentlyRunning: Boolean) {
        if (currentlyRunning) {
            startService(FloatingAssistantService.createStopIntent(this))
            startService(MediaProjectionCaptureService.createStopIntent(this))
            Toast.makeText(this, "Floating Assistant stopped", Toast.LENGTH_SHORT).show()
            return
        }
        if (!OverlayPermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant 'Display over other apps' permission first", Toast.LENGTH_LONG).show()
            startActivity(OverlayPermissionHelper.createOverlayPermissionIntent(this))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !OverlayPermissionHelper.hasNotificationPermission(this)) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Prompt user-authorized MediaProjection single-use consent dialog
        screenCaptureConsentLauncher.launch(OverlayPermissionHelper.createScreenCaptureIntent(this))
    }
}

@Composable
private fun FenInputDialog(
    initialFen: String,
    onDismiss: () -> Unit,
    onApply: (String) -> String?,
) {
    val palette = ChessMindTokens.palette
    var text by remember { mutableStateOf(initialFen) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.backgroundElevated,
        title = { Text("Paste FEN Position", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste any standard Forsyth-Edwards Notation string to jump directly into Stockfish analysis.",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp),
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error.orEmpty(), color = palette.crimson, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val errMsg = onApply(text.trim())
                    if (errMsg != null) error = errMsg
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF021A0C)),
            ) {
                Text("Analyze", fontWeight = FontWeight.Bold)
            }
        },
    )
}
